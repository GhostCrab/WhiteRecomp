// SPDX-License-Identifier: GPL-3.0-or-later
// What the Companion's pages show of the running game (tickets 54 and 55): read on the game's own thread, once a frame at most, and
// handed to the App as lines of text (the core's GameState takes them apart); and the one thing the App asks of the game, a
// paradigm shift (ticket 56). Linked into the game by the Build. Its test is
// device-checks/game_state_hook_test.c (device-checks/game-state-check.sh --hook), against a made-up memory, and every address
// and function it uses is in docs/upstream-touchpoints.md, with what to check on a new release.
//
// Where it runs: -Wl,--wrap=xrc_translation_of. Upstream's overrides ask it once for the original of a game function they
// replace; for two of those they get a function of ours that calls the original:
//   00e8b910, the game's update phases: at the main loop's logic call (return address 00e8a657) our frame's point, once a
//             frame, after the game's own update. The shift the App asked for is carried out there, and then what it asked for
//             is read.
//   00a234d0, the title menu's update: while it runs, no game is loaded, whatever the memory still holds.
//
// The rules, for what is added to this too:
//   - Nothing is read unless the App has asked since the last read: with the Companion hidden, or another page up, nothing.
//     The party page and the battle page ask apart, and each gets only its own. Whether a battle is on is the Runtime's own sign
//     (xrc_gui_battle_up), which the App asks without any read; what was read of a battle is dropped with that sign.
//   - Every byte is read through take(), which the kernel refuses for an address that isn't there, so a bad pointer can't end
//     the game. A pointer to a record is checked for its range and its alignment before it is followed (follow()). Every loop
//     has its bound. A value that can't be had, or can't be right, is left out: the page shows that field empty.
//   - Nothing of the game's is written by us. The game's own functions are called for a name and for the shift, with the CPU's
//     state saved and put back around all of it.
//   - A game that isn't the pinned release is told apart by its data (release_here) and nothing else is read or called.
//
// The lines (tab-separated, each ended by a newline; names are the game's bytes, in its own characters):
//   state <release|none|game>     always the first line; "release": not the pinned release
// for the party page:
//   time <seconds>                the play time
//   gil <n>
//   member <record> <cp> <name>   a character of the party, in the game's order; <cp> empty when unknown
//   role <0..5> <level> <name>    a role of the member above: SEN COM RAV SYN SAB MED
//   equip <name>                  a thing the member above has equipped, the weapon first; empty name: it couldn't be had
// for the battle page:
//   battle                        a battle is on
//   unit <place> <record> <hp> <max> <role> <name> <role's name>
//                                 one of the Player's side in it (an Eidolon isn't), in the game's order: <place> 0 to 2 in the
//                                 party, 0 the leader, empty for a guest; <role> the present one, 0 to 5, empty before the game
//                                 has paradigms; every field that can't be had is empty
//   deck <no> <leader> <sign> <active> <allowed>
//                                 the paradigm deck, once the game has paradigms: <no> and <leader> say which battle (the how
//                                 manieth since the game began, the leader's handle), <sign> which deck (of its roles),
//                                 <active> the entry that counts now, <allowed> 1 when the game would take a shift now
//   paradigm <role> <role> <role> <role's name> <role's name> <role's name> <name>
//                                 an entry of the deck above, in the game's order: the roles of places 0 to 2, empty for none
//
// The shift. The App hands over the entry's number with the sign and the battle of the picture it was tapped in, and the tap's
// time (whiterecomp_shift_ask: a queue of one, the last tap stands). At the next frame's point everything is looked at again
// and the game is asked for the shift, or the tap is dropped: older than half a second (a held game runs no frames), another
// battle, another deck, the active entry, or a moment at which no shift is allowed (shift_allowed, which the deck's <allowed>
// goes by too). Nothing is tried again.
//
// How it is asked: the way the game's own GUI shifts. 004be3d0(entry) posts message 10 into the battle manager's queue (the
// one at [027fd208], the same object as [027fd20c]), and the game's handler of it, a frame or so later, stores the entry at
// manager+4dc and calls its shift. So the game keeps that word right itself (its message 12 shifts to it once more), and the
// deck's <active> moves when the game has shifted, not before.
#include <android/log.h>
#include <jni.h>
#include <pthread.h>
#include <stdarg.h>
#include <stdint.h>
#include <stdio.h>
#include <string.h>
#include <time.h>
#include <unistd.h>

typedef uint32_t u32;
typedef struct XCtx { // (the Bundle's include/xrc.h, which a hook doesn't include)
	u32 eax, ecx, edx, ebx, esp, ebp, esi, edi;
	u32 eip, pad;
	double st0, fa[2];
	unsigned char x[8][16] __attribute__((aligned(16)));
	u32 fcw, mxcsr, eflags_sys, pre_n;
} XCtx;
_Static_assert(sizeof(XCtx) == 208, "XCtx's layout");
typedef void (*XFn)(XCtx *);

// ---- the Runtime's
extern unsigned char *xrc_mem; // (the game's memory: a guest address is an offset into it)
u32 xrc_call_guest(XCtx *c, u32 fn, int nargs, const u32 *args);
u32 xrc_alloc(u32 size, u32 align);
int xrc_gui_battle_up(void); // (hle_d3d9.c: the battle's HUD was updated this frame or the two before)
XFn __real_xrc_translation_of(u32 addr);
XFn __wrap_xrc_translation_of(u32 addr);

// ---- ours, for companion.c and the test
void whiterecomp_state_start(JNIEnv *env, jclass activity);
int whiterecomp_state_ask(char *out, size_t cap);
int whiterecomp_battle_ask(char *out, size_t cap);
void whiterecomp_shift_ask(int index, u32 sign, unsigned long long battle, long long at_ms);
int whiterecomp_release_here(void); // (for prepare.c, which writes to the game's memory)

#define LOG(...) __android_log_print(ANDROID_LOG_INFO, "whiterecomp", __VA_ARGS__)

// ---- reading

// The one way to the game's memory: through a pipe, so that the kernel looks at the address before it is read, and an address
// with nothing behind it is an error here instead of the end of the game. 1 when all n bytes were had; n is small (a pipe
// takes 4096 at once without waiting).
static int pipe_end[2] = {-1, -1};
static int take(u32 addr, void *out, u32 n) {
	if (addr < 0x10000u || addr > 0xfff00000u - n) return 0;
	if (pipe_end[0] < 0 && pipe(pipe_end) != 0) return 0;
	ssize_t in = write(pipe_end[1], xrc_mem + addr, n);
	if (in <= 0) return 0;
	ssize_t back = read(pipe_end[0], out, (size_t)in); // (all that went in, also when not all n did)
	return in == (ssize_t)n && back == in;
}
static int word(u32 addr, u32 *v) { return (addr & 3u) == 0 && take(addr, v, 4); }
// the pointer to a record at addr, or 0 when what is there can't be one
static u32 follow(u32 addr) {
	u32 p;
	if (!word(addr, &p) || p < 0x10000u || p >= 0xfff00000u || (p & 3u)) return 0;
	return p;
}
// the string at addr into out, without the game's one-byte codes; 0 when it can't be read or doesn't end within cap bytes
static int text_at(u32 addr, char *out, size_t cap) {
	size_t n = 0;
	out[0] = 0;
	if (addr < 0x10000u) return 0;
	for (size_t i = 0; i + 1 < cap; i++) {
		unsigned char ch;
		if (!take(addr + (u32)i, &ch, 1)) break;
		if (ch == 0) {
			out[n] = 0;
			return 1;
		}
		if (ch >= 32) out[n++] = (char)ch;
	}
	out[0] = 0;
	return 0;
}

// ---- the release

static int release_ok = -1; // (not looked at yet; asked at the first read, when the game's data is there)

// The image's code isn't in the game's memory (it reads as zeros), so the release is told by its data: the program's build time
// in its header, and a source file's name that the battle's asserts carry, at its address in the pinned release
static int release_here(void) {
	static const char file[] = "C:\\project\\tredi-white\\white\\src\\app\\common\\battle\\BattleMain.cpp";
	u32 pe, stamp;
	char there[sizeof file];
	if (release_ok < 0) {
		release_ok = word(0x0040003cu, &pe) && pe < 0x1000u && word(0x00400000u + pe + 8u, &stamp) && stamp == 0x545c8a57u &&
		             take(0x010a4b50u, there, sizeof file) && memcmp(there, file, sizeof file) == 0;
		if (!release_ok) LOG("state: not the pinned release of the game: nothing of it is read, called or written");
	}
	return release_ok;
}

int whiterecomp_release_here(void) { return release_here(); }

// ---- names

// A name is asked of the game once and kept: the game's text lookup leaves a few bytes behind each time. One that doesn't come
// is asked again a few times, a second apart, then left. With all places taken, a new name has the one used longest ago, which
// is far from any that a line is being written with.
enum { NAMES = 192, TRIES = 5 };
static struct Name {
	char key[32], text[96];
	int tries;
	unsigned again; // (the frame from which it may be asked again)
	unsigned used;  // (when it was last looked up, by the count of lookups)
} names[NAMES];
static int names_had;
static unsigned name_uses;
static unsigned frames; // (the main loop's logic calls so far)
static u32 scratch;     // (32 bytes of the game's memory, for the id a function of the game's writes)

static struct Name *name_at(const char *key) {
	struct Name *n = &names[0]; // (the one used longest ago, as the loop finds it)
	for (int i = 0; i < names_had; i++) {
		if (strcmp(names[i].key, key) == 0) {
			names[i].used = ++name_uses;
			return &names[i];
		}
		if (names[i].used < n->used) n = &names[i];
	}
	if (names_had < NAMES) n = &names[names_had++];
	memset(n, 0, sizeof *n);
	snprintf(n->key, sizeof n->key, "%s", key);
	n->used = ++name_uses;
	return n;
}
static int name_wanted(const struct Name *n) { return !n->text[0] && n->tries < TRIES && frames >= n->again; }
// the text of the id that stands at id_at (the game's: "$..."), by the function the game's screens use
static void name_ask(XCtx *c, struct Name *n, u32 id_at) {
	char id[32];
	u32 gui = follow(0x02826a4cu);
	n->tries++;
	n->again = frames + 60u;
	if (!gui || !text_at(id_at, id, sizeof id) || id[0] != '$') return;
	c->ecx = gui;
	u32 text = xrc_call_guest(c, 0x008f6dc0u, 1, &id_at);
	if (!text_at(text, n->text, sizeof n->text)) n->text[0] = 0;
}
// a name whose id the game writes by its number: fn(buffer, number), cdecl
static const char *name_by_number(XCtx *c, char kind, u32 fn, u32 number) {
	char key[8];
	snprintf(key, sizeof key, "%c%u", kind, number);
	struct Name *n = name_at(key);
	if (name_wanted(n)) {
		u32 args[2] = {scratch, number};
		memset(xrc_mem + scratch, 0, 32); // (ours, from the Runtime's allocator: nothing of the game's)
		xrc_call_guest(c, fn, 2, args);
		name_ask(c, n, scratch);
	}
	return n->text;
}
static const char *character_name(XCtx *c, u32 character) { return name_by_number(c, 'c', 0x0090a200u, character); }
static const char *role_name(XCtx *c, u32 role) { return name_by_number(c, 'r', 0x0090a1c0u, role); }
// An item by its number in the equipment: its row in the items' table, whose data begins with the id of its name (the way
// the Equipment screen's rows are filled, 009aabb0). Empty when anything on the way isn't as expected.
static const char *item_name(XCtx *c, u32 item) {
	u32 table = follow(0x0282b174u), data, id_at;
	if (!table || item >= 0x200u) return "";
	u32 object = follow(table + 0x30u + item * 0x38u + 0x28u);
	if (!object) return "";
	data = follow(object + 4u);
	if (!data) data = follow(object);
	if (!data || !word(data, &id_at)) return "";
	char id[32];
	if (!text_at(id_at, id, sizeof id) || id[0] != '$') return "";
	struct Name *n = name_at(id);
	if (name_wanted(n)) name_ask(c, n, id_at);
	return n->text;
}

// ---- the lines

typedef struct {
	char text[8192];
	size_t n;
} Lines;
__attribute__((format(printf, 2, 3))) static void line(Lines *l, const char *format, ...) {
	va_list args;
	va_start(args, format);
	int got = vsnprintf(l->text + l->n, sizeof l->text - l->n, format, args);
	va_end(args);
	if (got > 0 && (size_t)got < sizeof l->text - l->n) l->n += (size_t)got; // (a line that doesn't fit is left out whole)
	else l->text[l->n] = 0;
}

// ---- the title

static unsigned title_frame; // (the frame the title menu was last updated in; 0: never)
static int at_title(void) { return title_frame && frames - title_frame <= 30u; }

// ---- the party

// The six a Player plays, by their records' numbers: Lightning, Snow, Sazh, Fang, Vanille, Hope (the game's characters 1 to 6).
// Guests and enemies have records too.
static u32 character_of(u32 record) {
	static const u32 records[6] = {13, 16, 14, 9, 17, 11};
	for (u32 i = 0; i < 6u; i++)
		if (records[i] == record) return i + 1u;
	return 0;
}

// The party that is the game's now: the active block of the progress data, and its members, whom alone the game's menus show
static int members_of(u32 g, u32 record[6]) {
	u32 active, member;
	int n = 0;
	if (!word(g + 0xbc0u, &active) || active >= 8u) return 0;
	for (u32 i = 0; i < 6u; i++) {
		if (!word(g + 0x3cu + 0x1fcu * active + 0x2cu + 4u * i, &member) || !character_of(member)) continue;
		int twice = 0;
		for (int k = 0; k < n; k++) twice |= record[k] == member;
		if (!twice) record[n++] = member;
	}
	return n;
}

static void member_lines(XCtx *c, Lines *l, u32 g, u32 record) {
	u32 r = g + 0x8be0u + record * 0xf30u, v;
	char cp[12] = "";
	if (word(r + 0xc80u, &v) && v <= 999999u) snprintf(cp, sizeof cp, "%u", v);
	line(l, "member\t%u\t%s\t%s\n", record, cp, character_name(c, character_of(record)));
	for (u32 role = 0; role < 6u; role++)
		if (word(r + 0xc40u + 4u * role, &v) && v >= 1u && v <= 5u) line(l, "role\t%u\t%u\t%s\n", role, v, role_name(c, role));
	for (u32 slot = 0; slot < 8u; slot++) // (the weapon, four accessories; three more with Upstream's Accessorize)
		if (word(r + 0xd88u + 4u * slot, &v) && v != 0xffffffffu) line(l, "equip\t%s\n", item_name(c, v));
}

static void party_lines(XCtx *c, Lines *l) {
	u32 g = follow(0x0282b230u), record[6], low, high, gil;
	int n = g && !at_title() ? members_of(g, record) : 0;
	if (!n) {
		line(l, "state\tnone\n");
		return;
	}
	line(l, "state\tgame\n");
	if (word(g + 0x2580u, &low) && word(g + 0x2584u, &high)) { // (64 bits, in 300000ths of a second)
		unsigned long long seconds = (((unsigned long long)high << 32) | low) / 300000u;
		if (seconds < 100000ull * 3600) line(l, "time\t%llu\n", seconds);
	}
	if (word(g + 0x2578u, &gil) && gil <= 999999999u) line(l, "gil\t%u\n", gil);
	for (int i = 0; i < n; i++) member_lines(c, l, g, record[i]);
}

// ---- the battle

static u32 iterator; // (32 bytes of the game's memory for its walk through the battle's units: ours, as scratch)

// The paradigm deck of the battle object: how many entries, the active one, and each one's roles by place; 0 when it isn't
// there or can't be right. The sign tells one deck from another.
struct Deck {
	u32 count, active, sign, roles[8][3];
};
static int deck_read(struct Deck *d) {
	u32 battle = follow(0x028337b4u), at = battle + 0xd78u;
	if (!battle || !word(at + 0x40u, &d->count) || d->count < 1u || d->count > 8u || !word(at + 0x3cu, &d->active) || d->active >= d->count) return 0;
	d->sign = (2166136261u ^ d->count) * 16777619u; // (FNV-1a, a word at a time)
	for (u32 e = 0; e < d->count; e++)
		for (u32 s = 0; s < 3u; s++) {
			u32 r;
			if (!word(at + 0x44u + 12u * e + 4u * s, &r) || (r >= 6u && r != 0xffffffffu)) return 0;
			d->roles[e][s] = r;
			d->sign = (d->sign ^ r) * 16777619u;
		}
	return 1;
}

// Whether the game would take a shift now: its flags 0f (manager+38 bit 15: gestalt mode, where the game shows no shift), 28
// (+3c bit 8: the pause, which the game's function doesn't refuse), 34 (+3c bit 20) and 4b (+40 bit 11: a time-stop technique),
// the last two of which it refuses itself
static int shift_allowed(u32 manager) {
	u32 a, b, c;
	return word(manager + 0x38u, &a) && word(manager + 0x3cu, &b) && word(manager + 0x40u, &c) && !(a & 1u << 15) &&
	       !(b & (1u << 8 | 1u << 20)) && !(c & 1u << 11);
}

// Which battle is on: how often the battle's HUD has come up since the game began, and the leader's handle (manager+14c), which
// was seen to be another in each battle and so tells a Retry, should the HUD stay up through one (neither is seen at a Retry)
static u32 battles;
static int hud_was_up;
static unsigned long long battle_now(u32 manager) {
	u32 leader = 0;
	word(manager + 0x14cu, &leader);
	return (unsigned long long)battles << 32 | leader;
}

// the name of a paradigm, which the game writes by its three roles
static const char *paradigm_name(XCtx *c, const u32 roles[3]) {
	char key[32];
	snprintf(key, sizeof key, "p%d.%d.%d", (int)roles[0], (int)roles[1], (int)roles[2]);
	struct Name *n = name_at(key);
	if (name_wanted(n)) {
		u32 args[4] = {scratch, roles[0], roles[1], roles[2]};
		memset(xrc_mem + scratch, 0, 32);
		xrc_call_guest(c, 0x0090a130u, 4, args);
		name_ask(c, n, scratch);
	}
	return n->text;
}

static void deck_lines(XCtx *c, Lines *l, u32 manager) {
	struct Deck d;
	if (!deck_read(&d)) return;
	unsigned long long battle = battle_now(manager);
	line(l, "deck\t%u\t%u\t%u\t%u\t%d\n", (u32)(battle >> 32), (u32)battle, d.sign, d.active, shift_allowed(manager));
	for (u32 e = 0; e < d.count; e++) {
		char number[3][4];
		const char *word_of[3];
		for (u32 s = 0; s < 3u; s++) {
			u32 r = d.roles[e][s];
			number[s][0] = 0;
			word_of[s] = "";
			if (r >= 6u) continue;
			snprintf(number[s], sizeof number[s], "%u", r);
			word_of[s] = role_name(c, r);
		}
		const char *name = paradigm_name(c, d.roles[e]);
		line(l, "paradigm\t%s\t%s\t%s\t%s\t%s\t%s\t%s\n", number[0], number[1], number[2], word_of[0], word_of[1], word_of[2], name);
	}
}

// A member of the Player's side: the unit's HP, and by its place in the party who they are and what role the deck gives them.
// 1 when they have a role: the sign of a game that has paradigms.
static int unit_line(XCtx *c, Lines *l, u32 g, u32 unit, u32 sides) {
	int place = (int)(sides << 24) >> 28;
	char where[4] = "", record[12] = "", hp[12] = "", max[12] = "", role[4] = "";
	const char *name = "", *role_word = "";
	u32 active, v, most, who = 0;
	if (place >= 0 && place <= 2) {
		snprintf(where, sizeof where, "%d", place);
		if (word(g + 0xbc0u, &active) && active < 8u && word(g + 0x3cu + 0x1fcu * active + 0x44u + 4u * (u32)place, &v) && character_of(v)) who = v;
	}
	if (who) {
		snprintf(record, sizeof record, "%u", who);
		name = character_name(c, character_of(who));
	}
	if (word(unit + 0x290u, &v) && word(unit + 0x6c8u, &most) && most >= 1u && most <= 9999999u && v <= 9999999u) {
		snprintf(hp, sizeof hp, "%u", v);
		snprintf(max, sizeof max, "%u", most);
	}
	// The role: the active paradigm's for that place, if the member has a level in it, which is what tells a game that has
	// paradigms from one that doesn't have them yet
	u32 battle = follow(0x028337b4u), deck = battle + 0xd78u, count, entry, r, level;
	if (who && battle && word(deck + 0x40u, &count) && count >= 1u && count <= 8u && word(deck + 0x3cu, &entry) && entry < count &&
	    word(deck + 0x44u + 12u * entry + 4u * (u32)place, &r) && r < 6u && word(g + 0x8be0u + who * 0xf30u + 0xc40u + 4u * r, &level) &&
	    level >= 1u && level <= 5u) {
		snprintf(role, sizeof role, "%u", r);
		role_word = role_name(c, r);
	}
	line(l, "unit\t%s\t%s\t%s\t%s\t%s\t%s\t%s\n", where, record, hp, max, role, name, role_word);
	return role[0] != 0;
}

// The battle's units, by the game's own iterator (thiscall: 004aa0e0(0, 4) begins, 004aa390(0) goes on; the unit is at +8 until
// that is no pointer), in a block of our own. Only called while the battle's HUD is up and its manager is there.
static void battle_lines(XCtx *c, Lines *l) {
	u32 g = follow(0x0282b230u), units[16], args[2] = {0, 4}, sides[16];
	if (!g || at_title()) {
		line(l, "state\tnone\n");
		return;
	}
	line(l, "state\tgame\n");
	u32 manager = follow(0x027fd20cu);
	if (!xrc_gui_battle_up() || !manager) return;
	line(l, "battle\n");
	if (!iterator) iterator = xrc_alloc(32, 16);
	if (!iterator) return;
	memset(xrc_mem + iterator, 0, 32);
	c->ecx = iterator;
	xrc_call_guest(c, 0x004aa0e0u, 2, args);
	int n = 0;
	for (int k = 0; k < 256 && n < 16; k++) {
		u32 unit = follow(iterator + 8u), v;
		if (!unit) break;
		if (word(unit + 0x270u, &v) && ((int)(v << 16) >> 28) == 0) { // (the side: 0 the Player's)
			units[n] = unit;
			sides[n++] = v;
		}
		args[0] = 0;
		c->ecx = iterator;
		xrc_call_guest(c, 0x004aa390u, 1, args);
	}
	int paradigms = 0;
	for (int i = 0; i < n; i++) paradigms |= unit_line(c, l, g, units[i], sides[i]); // (names are asked once the walk is done)
	if (paradigms) deck_lines(c, l, manager);
}

// ---- the frame's point, and the App's side

// What each page asks for, apart: the page that isn't up asks nothing, and so has nothing read for it
enum { PARTY, BATTLE, ASKS };
static pthread_mutex_t lock = PTHREAD_MUTEX_INITIALIZER;
static Lines read_now; // (the game thread's alone, as the next)
static int battle_kept; // (a battle's lines are in its snapshot)
static struct Ask {
	char snapshot[sizeof read_now.text]; // (under the lock, as all here)
	size_t n;
	long long ms; // (the App's last ask; 0: none)
	int wanted;   // (asked since the last read)
} asks[ASKS];

static long long now_ms(void) {
	struct timespec t;
	clock_gettime(CLOCK_MONOTONIC, &t);
	return t.tv_sec * 1000LL + t.tv_nsec / 1000000;
}

// The App's ask: what was last read for that page, and a new read at the next frame. 0 bytes: nothing yet. After a second without asking,
// what was read before is dropped, as the game may be another by then. A game that stands still (the Dock) keeps the last read.
static int ask(struct Ask *a, char *out, size_t cap) {
	long long now = now_ms();
	pthread_mutex_lock(&lock);
	if (!a->ms || now - a->ms > 1000) a->n = 0;
	a->ms = now;
	a->wanted = 1;
	size_t n = a->n < cap ? a->n : 0;
	memcpy(out, a->snapshot, n);
	pthread_mutex_unlock(&lock);
	return (int)n;
}
int whiterecomp_state_ask(char *out, size_t cap) { return ask(&asks[PARTY], out, cap); }
int whiterecomp_battle_ask(char *out, size_t cap) { return ask(&asks[BATTLE], out, cap); }

// ---- the shift

static struct Shift { // (under the lock)
	int asked, index;
	u32 sign;
	unsigned long long battle;
	long long at_ms; // (by CLOCK_MONOTONIC, Android's uptime)
} queued;

static void shift_if_asked(XCtx *c) { // (our conditions first, as the game's post looks at less than we do)
	pthread_mutex_lock(&lock);
	struct Shift s = queued;
	queued.asked = 0;
	pthread_mutex_unlock(&lock);
	if (!s.asked) return;
	long long age = now_ms() - s.at_ms;
	struct Deck d;
	u32 manager = 0;
	const char *dropped = NULL;
	if (age > 500) dropped = "too old";
	else if (!release_here()) dropped = "another release";
	else if (!xrc_gui_battle_up() || at_title() || !(manager = follow(0x027fd20cu)) || follow(0x027fd208u) != manager) dropped = "no battle";
	else if (battle_now(manager) != s.battle) dropped = "another battle";
	else if (!deck_read(&d) || d.sign != s.sign) dropped = "another deck";
	else if (s.index < 0 || (u32)s.index >= d.count || (u32)s.index == d.active) dropped = "not another entry of the deck";
	else if (!shift_allowed(manager)) dropped = "not allowed now";
	if (dropped) {
		LOG("state: shift to %d dropped: %s (%lld ms old)", s.index, dropped, age);
		return;
	}
	u32 index = (u32)s.index;
	XCtx saved = *c;
	u32 posted = xrc_call_guest(c, 0x004be3d0u, 1, &index); // (cdecl; 0: the game's own post refused, its flag 6 down)
	*c = saved;
	LOG("state: shift from %u to %u, %lld ms after the tap: %s", d.active, index, age, posted ? "posted to the game" : "the game took no message");
}

static void read_if_wanted(XCtx *c, int which) { // (after shift_if_asked, so that the picture has the shift)
	struct Ask *a = &asks[which];
	pthread_mutex_lock(&lock);
	int go = a->wanted;
	a->wanted = 0;
	pthread_mutex_unlock(&lock);
	if (!go) return;
	XCtx saved = *c;
	read_now.n = 0;
	read_now.text[0] = 0;
	if (!release_here()) line(&read_now, "state\trelease\n");
	else {
		if (!scratch) scratch = xrc_alloc(32, 16);
		if (scratch) (which == PARTY ? party_lines : battle_lines)(c, &read_now);
	}
	*c = saved;
	pthread_mutex_lock(&lock);
	memcpy(a->snapshot, read_now.text, read_now.n);
	a->n = read_now.n;
	pthread_mutex_unlock(&lock);
	if (which == BATTLE) battle_kept = strstr(read_now.text, "\nbattle\n") != NULL;
}

void whiterecomp_shift_ask(int index, u32 sign, unsigned long long battle, long long at_ms) {
	pthread_mutex_lock(&lock);
	queued = (struct Shift){1, index, sign, battle, at_ms};
	pthread_mutex_unlock(&lock);
}

// The battle's HUD comes up: another battle. It is gone: what was read of the battle goes at once, so that nothing of it meets
// the next one.
static void forget_battle(void) {
	int up = xrc_gui_battle_up();
	if (up && !hud_was_up) battles++;
	hud_was_up = up;
	if (!battle_kept || up) return;
	battle_kept = 0;
	pthread_mutex_lock(&lock);
	asks[BATTLE].n = 0;
	pthread_mutex_unlock(&lock);
}

static XFn update, title_update;
static void frame_update(XCtx *c) {
	u32 ra = 0;
	int logic = word(c->esp, &ra) && ra == 0x00e8a657u;
	update(c);
	if (!logic) return;
	frames++;
	forget_battle();
	shift_if_asked(c);
	for (int which = 0; which < ASKS; which++) read_if_wanted(c, which);
}
static void title_menu(XCtx *c) {
	title_frame = frames ? frames : 1u;
	title_update(c);
}

XFn __wrap_xrc_translation_of(u32 addr) {
	XFn real = __real_xrc_translation_of(addr);
	if (!real) return real;
	if (addr == 0x00e8b910u) {
		update = real;
		LOG("state: at the game's update");
		return frame_update;
	}
	if (addr == 0x00a234d0u) {
		title_update = real;
		return title_menu;
	}
	return real;
}

// ---- the App

static jbyteArray answer(JNIEnv *env, int (*asked)(char *, size_t)) {
	static char out[sizeof read_now.text]; // (the App asks from its main thread alone)
	int n = asked(out, sizeof out);
	if (!n) return NULL;
	jbyteArray bytes = (*env)->NewByteArray(env, n);
	if (bytes) (*env)->SetByteArrayRegion(env, bytes, 0, n, (const jbyte *)out);
	return bytes;
}
static jbyteArray JNICALL game(JNIEnv *env, jobject self) {
	(void)self;
	return answer(env, whiterecomp_state_ask);
}
static jbyteArray JNICALL fight(JNIEnv *env, jobject self) {
	(void)self;
	return answer(env, whiterecomp_battle_ask);
}
static jboolean JNICALL battle(JNIEnv *env, jobject self) {
	(void)env;
	(void)self;
	return xrc_gui_battle_up() ? JNI_TRUE : JNI_FALSE;
}

static void JNICALL shift(JNIEnv *env, jobject self, jint index, jlong sign, jlong battle, jlong at_ms) {
	(void)env;
	(void)self;
	whiterecomp_shift_ask(index, (u32)sign, (unsigned long long)battle, at_ms);
}

void whiterecomp_state_start(JNIEnv *env, jclass activity) {
	static const JNINativeMethod methods[] = {
		{"companionGame", "()[B", (void *)game}, {"companionFight", "()[B", (void *)fight}, {"companionBattle", "()Z", (void *)battle},
		{"companionShift", "(IJJJ)V", (void *)shift}};
	(*env)->RegisterNatives(env, activity, methods, sizeof methods / sizeof methods[0]);
	if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env); // (an App without it: left pending, the next JNI call would abort)
}
