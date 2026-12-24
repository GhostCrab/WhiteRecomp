// SPDX-License-Identifier: GPL-3.0-or-later
// The test of game-hooks/game_state.c (tickets 54, 55 and 56), run on a device by game-state-check.sh --hook. The game is a made-up memory:
// the 4 GB of its addresses reserved, and only the pages that hold something there, so that a pointer to nowhere is one. The
// Runtime's side is stood in for by the second part of this file (-DSTAND_IN, an object of its own: --wrap redirects a call only
// when the function is in another one), which also plays the game's functions the hook calls. The values are those read in the
// running game on 2026-12-23 (ticket 51: chapter 8, Sazh and Vanille). The hook keeps what it learned for the process, so each
// case is a run of its own, named by the argument. Prints "ok", or each failed line and "FAILED".
#include <jni.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/mman.h>
#include <time.h>

typedef uint32_t u32;
typedef struct XCtx {
	u32 eax, ecx, edx, ebx, esp, ebp, esi, edi;
	u32 eip, pad;
	double st0, fa[2];
	unsigned char x[8][16] __attribute__((aligned(16)));
	u32 fcw, mxcsr, eflags_sys, pre_n;
} XCtx;
typedef void (*XFn)(XCtx *);

extern struct Side {
	int updates, titles; // (runs of the originals)
	int calls;           // (of the game's functions)
	int lookups;         // (of those, the text lookup)
	int no_text;         // (the text lookup gives nothing)
	int battle;          // (the battle's HUD is up)
	int walks;           // (of the battle's units, by the game's iterator)
	int shifts;          // (shift messages asked of the game's post)
	u32 shifted_to;      // (the last one's entry)
	int refuses;         // (the post returns 0: no message)
	int pending;         // (a message waits for the game's next update)
	u32 units[300];      // (what that goes through, a 0 at its end)
	long long ms;        // (the time on the clock)
} side;
extern unsigned char *xrc_mem;
XFn xrc_translation_of(u32 addr);
void whiterecomp_state_start(JNIEnv *env, jclass activity);
int whiterecomp_state_ask(char *out, size_t cap);
int whiterecomp_battle_ask(char *out, size_t cap);
void whiterecomp_shift_ask(int index, u32 sign, unsigned long long battle, long long at_ms);

#define GUI 0x23000000u
#define STRINGS 0x22000000u

#ifdef STAND_IN
struct Side side;
unsigned char *xrc_mem;
static u32 heap = 0x30000000u;
u32 xrc_alloc(u32 size, u32 align) {
	u32 at = (heap + align - 1) & ~(align - 1);
	heap = at + size;
	return at;
}
int __android_log_print(int priority, const char *tag, const char *format, ...) { // (no logcat in the test)
	(void)priority, (void)tag, (void)format;
	return 0;
}
int clock_gettime(clockid_t clock, struct timespec *t) { // (the test turns the clock itself)
	(void)clock;
	t->tv_sec = side.ms / 1000;
	t->tv_nsec = side.ms % 1000 * 1000000;
	return 0;
}
int xrc_gui_battle_up(void) { return side.battle; }
u32 xrc_call_guest(XCtx *c, u32 fn, int nargs, const u32 *args) {
	static u32 at; // (the iterator's place among the units)
	static const char *const pc[] = {"", "000", "001", "002", "005", "004", "003"};
	static const char *const role[] = {"08", "06", "07", "10", "09", "11"};
	static const struct { const char *id, *text; } texts[] = {
		{"$pc_002", "Sazh"}, {"$pc_004", "Vanille"}, {"$pc_000", "Lightning"}, {"$role_06", "Commando"}, {"$role_07", "Ravager"},
		{"$role_10", "Synergist"}, {"$it_pistols", "Vega 42s"}, {"$it_ring", "Iron Bangle"},
		{"$opt_1_1", "Double Time"}, {"$opt_2_2", "Dualcasting"}};
	u32 result = 0;
	side.calls++;
	if (fn == 0x004aa0e0u && nargs == 2 && args[0] == 0 && args[1] == 4) {
		side.walks++;
		at = 0;
		memcpy(xrc_mem + c->ecx + 8, &side.units[at], 4);
	} else if (fn == 0x004aa390u && nargs == 1 && args[0] == 0) {
		if (at < 299u) at++;
		memcpy(xrc_mem + c->ecx + 8, &side.units[at], 4);
	} else if (fn == 0x0090a130u && nargs == 4) sprintf((char *)xrc_mem + args[0], "$opt_%u_%u", args[1], args[2]);
	else if (fn == 0x004be3d0u && nargs == 1) { // the game's post of a shift: handled at a later update
		side.shifts++;
		side.shifted_to = args[0];
		if (!side.refuses) {
			side.pending = 1;
			result = 1;
		}
	} else if (fn == 0x0090a200u && nargs == 2) sprintf((char *)xrc_mem + args[0], "$pc_%s", pc[args[1]]);
	else if (fn == 0x0090a1c0u && nargs == 2) sprintf((char *)xrc_mem + args[0], "$role_%s", role[args[1]]);
	else if (fn == 0x008f6dc0u && nargs == 1 && c->ecx == GUI) {
		side.lookups++;
		for (size_t i = 0; i < sizeof texts / sizeof texts[0]; i++)
			if (!side.no_text && strcmp((char *)xrc_mem + args[0], texts[i].id) == 0) {
				result = STRINGS + 0x100u * (u32)i;
				strcpy((char *)xrc_mem + result, texts[i].text);
			}
	} else {
		printf("an unexpected call of %08x\n", fn);
		exit(1);
	}
	memset(c, 0xa5, sizeof *c); // (a call leaves nothing as it was)
	c->eax = result;
	return result;
}
static void update(XCtx *c) {
	side.updates++;
	c->eax = 77;
	if (side.pending) { // the game's handler of the message: it keeps the entry at manager+4dc and shifts the deck to it
		side.pending = 0;
		memcpy(xrc_mem + 0x24000000u + 0x4dcu, &side.shifted_to, 4);
		memcpy(xrc_mem + 0x25000000u + 0xd78u + 0x3cu, &side.shifted_to, 4);
	}
}
static void title(XCtx *c) { side.titles++; (void)c; }
static void other(XCtx *c) { (void)c; }
XFn xrc_translation_of(u32 addr) { return addr == 0x00e8b910u ? update : addr == 0x00a234d0u ? title : other; }
#else
static int failed;
#define CHECK(x) do { if (!(x)) { printf("line %d: %s\n", __LINE__, #x); failed = 1; } } while (0)

static void there(u32 addr, size_t n) { // the pages of these addresses come to be
	u32 from = addr & ~0xfffu;
	mprotect(xrc_mem + from, ((addr + n + 0xfffu) & ~0xfffu) - from, PROT_READ | PROT_WRITE);
}
static void put(u32 addr, u32 v) { memcpy(xrc_mem + addr, &v, 4); }
static void put_text(u32 addr, const char *s) { strcpy((char *)xrc_mem + addr, s); }

#define G 0x100004f0u // (so that a page begins within a record, for the case "half_there")
#define TABLE 0x20000000u
#define OBJECTS 0x21000000u
#define STACK 0x31000000u
#define RECORD(n) (G + 0x8be0u + (n) * 0xf30u)
#define ITEM(n) (TABLE + 0x30u + (n) * 0x38u)
#define MANAGER 0x24000000u
#define BATTLE 0x25000000u
#define DECK (BATTLE + 0xd78u)
#define UNIT(n) (0x26000000u + (n) * 0x1000u)

// a unit of the battle: its side (0 the party, 1 the enemy, 3 an Eidolon), its place (-1: none), its HP
static void unit(u32 n, u32 sides, int place, u32 hp, u32 max) {
	there(UNIT(n), 0x1000);
	put(UNIT(n) + 0x270u, sides << 12 | (u32)(place & 15) << 4 | 0x5000000u);
	put(UNIT(n) + 0x290u, hp);
	put(UNIT(n) + 0x6c8u, max);
}
// a battle of chapter 8's two, with a guest, an enemy and an Eidolon; their deck of two paradigms, the second active
static void battle(void) {
	there(MANAGER, 0x1000);
	there(BATTLE, 0x2000);
	there(0x027fd000u, 0x1000);
	there(0x02833000u, 0x1000);
	put(0x027fd20cu, MANAGER);
	put(0x027fd208u, MANAGER);
	put(MANAGER + 0x14cu, 4); // (the leader's handle, another in every battle)
	put(MANAGER + 0x4dcu, 0xffffffffu);
	put(0x028337b4u, BATTLE);
	put(DECK + 0x3cu, 1);
	put(DECK + 0x40u, 2);
	u32 roles[2][3] = {{1, 1, 0xffffffffu}, {2, 2, 0xffffffffu}};
	for (u32 e = 0; e < 2; e++)
		for (u32 s = 0; s < 3; s++) put(DECK + 0x44u + 12 * e + 4 * s, roles[e][s]);
	put(G + 0x3cu + 0x44u, 14); // (who is in the battle)
	put(G + 0x3cu + 0x48u, 17);
	put(G + 0x3cu + 0x4cu, 0xffffffffu);
	unit(0, 1, 0, 5000, 5000);   // an enemy, which comes first in the game's list
	unit(1, 0, 0, 310, 910);
	unit(2, 3, 0, 99999, 99999); // the Eidolon
	unit(3, 0, 1, 825, 825);
	unit(4, 0, -1, 50, 60);      // a guest
	for (u32 i = 0; i < 5; i++) side.units[i] = UNIT(i);
	side.battle = 1;
}

static void item(u32 n, const char *id) { // an item's row, its object, its data and the id of its name
	u32 object = OBJECTS + n * 0x100u, data = object + 0x20u, text = object + 0x40u;
	put(ITEM(n) + 0x28u, object);
	put(object + 4u, data);
	put(data, text);
	put_text(text, id);
}
static void record(u32 n, u32 cp, const u32 levels[6], u32 weapon, u32 accessory) {
	put(RECORD(n) + 0xc80u, cp);
	for (u32 i = 0; i < 6; i++) put(RECORD(n) + 0xc40u + 4 * i, levels[i]);
	for (u32 i = 0; i < 8; i++) put(RECORD(n) + 0xd88u + 4 * i, 0xffffffffu);
	put(RECORD(n) + 0xd88u, weapon);
	put(RECORD(n) + 0xd8cu, accessory);
}

static void game(void) { // the pinned release, with a game of chapter 8 loaded
	xrc_mem = mmap(NULL, 1ull << 32, PROT_NONE, MAP_PRIVATE | MAP_ANONYMOUS | MAP_NORESERVE, -1, 0);
	if (xrc_mem == MAP_FAILED) exit((puts("no room for the made-up memory"), 1));
	there(0x00400000u, 0x1000); // (the program's header: its build time)
	put(0x0040003cu, 0x100);
	put(0x00400108u, 0x545c8a57u);
	there(0x010a4b50u, 0x100);
	put_text(0x010a4b50u, "C:\\project\\tredi-white\\white\\src\\app\\common\\battle\\BattleMain.cpp");
	there(0x0282b000u, 0x1000);
	there(0x02826000u, 0x1000);
	there(G, 0x28000);
	there(TABLE, 0x8000);
	there(OBJECTS, 0x20000);
	there(STRINGS, 0x1000);
	there(GUI, 0x100);
	there(0x30000000u, 0x1000);
	there(STACK, 0x1000);
	put(0x0282b230u, G);
	put(0x0282b174u, TABLE);
	put(0x02826a4cu, GUI);
	put(G + 0x2578u, 620);
	put(G + 0x2580u, 403586574u); // (12:18:15: 64 bits, in 300000ths of a second)
	put(G + 0x2584u, 3);
	put(G + 0xbc0u, 0);
	u32 members[6] = {14, 17, 0xffffffffu, 0xffffffffu, 0xffffffffu, 0xffffffffu};
	for (u32 i = 0; i < 6; i++) put(G + 0x3cu + 0x2cu + 4 * i, members[i]);
	record(14, 10918, (const u32[6]){0, 1, 2, 1, 0, 0}, 0x18, 0x11);
	record(17, 10918, (const u32[6]){0, 0, 2, 0, 0, 0}, 0x0c, 0xffffffffu);
	record(13, 2760, (const u32[6]){0, 2, 2, 0, 0, 1}, 0, 0xffffffffu); // (Lightning: not with them)
	item(0x18, "$it_pistols");
	item(0x11, "$it_ring");
	item(0x0c, "$it_rod"); // (an item whose text the game doesn't have)
}

static XFn update_hook, title_hook;
static XCtx cpu;
static void hooks(void) {
	update_hook = xrc_translation_of(0x00e8b910u);
	title_hook = xrc_translation_of(0x00a234d0u);
}
static void frame_from(u32 ra) {
	memset(&cpu, 0x5a, sizeof cpu);
	cpu.esp = STACK + 0x800u;
	put(cpu.esp, ra);
	XCtx want = cpu;
	want.eax = 77; // (what the game's own function left)
	update_hook(&cpu);
	CHECK(memcmp(&cpu, &want, sizeof cpu) == 0);
}
static void frame(void) { frame_from(0x00e8a657u); }
static char answer[9000];
static int (*asker)(char *, size_t) = whiterecomp_state_ask; // (the party page's ask, or the battle page's)
static const char *ask(void) {
	int n = asker(answer, sizeof answer - 1);
	answer[n] = 0;
	return answer;
}
static const char *read_once(void) { // an ask, the frame that reads for it, and the ask that gets it
	ask();
	side.ms += 100;
	frame();
	return ask();
}
static void says(const char *got, const char *want, int line) {
	if (strcmp(got, want) != 0) {
		printf("line %d: not as wanted:\n%s", line, got);
		failed = 1;
	}
}
#define SAYS(want) says(read_once(), want, __LINE__)

#define HEAD "state\tgame\ntime\t44294\ngil\t620\n"
#define SAZH "member\t14\t10918\tSazh\nrole\t1\t1\tCommando\nrole\t2\t2\tRavager\nrole\t3\t1\tSynergist\n"
#define SAZH_WEARS "equip\tVega 42s\nequip\tIron Bangle\n"
#define VANILLE "member\t17\t10918\tVanille\nrole\t2\t2\tRavager\nequip\t\n"

static void good(void) {
	unsigned char *before = malloc(0x28000);
	memcpy(before, xrc_mem + G, 0x28000);
	CHECK(update_hook != NULL && side.updates == 0);
	SAYS(HEAD SAZH SAZH_WEARS VANILLE);
	CHECK(side.updates == 1);
	CHECK(memcmp(before, xrc_mem + G, 0x28000) == 0); // (nothing of the game's written)
}

static void nothing_asked(void) {
	for (int i = 0; i < 5; i++) frame();
	CHECK(side.updates == 5 && side.calls == 0);
	SAYS(HEAD SAZH SAZH_WEARS VANILLE);
	frame(); // (reads for the last ask)
	put(G + 0x2578u, 999);
	for (int i = 0; i < 5; i++) frame(); // (no ask since: the new gil isn't read)
	CHECK(strstr(ask(), "gil\t620\n") != NULL); // (and what was read is still there, for a game that stands still)
	side.ms += 1001;
	CHECK(ask()[0] == 0); // (after a second without asking, what was read before is dropped)
	side.ms += 100;
	frame_from(0x00e8a6b4u); // (the game's other call of its update: not the frame's point)
	CHECK(ask()[0] == 0);
}

static void asked_once(void) {
	read_once();
	int lookups = side.lookups;
	read_once();
	read_once();
	CHECK(side.lookups == lookups); // (each name once; the rod, which has none, waits a second)
	for (int i = 0; i < 2000; i++) read_once();
	CHECK(side.lookups == lookups + 4); // (and is then left)
}

// more names than are kept: each battle below has 27 paradigms of its own, which the game is asked for and has no text for, so
// that the party's go out. They are had again, and are then kept as before
static void names_full(void) {
	battle();
	asker = whiterecomp_battle_ask;
	for (u32 role = 0; role < 6u; role++) put(RECORD(14) + 0xc40u + 4u * role, 1u); // (a role whatever the deck: there is one then)
	put(DECK + 0x40u, 8u);
	for (u32 set = 0; set < 216u; set += 8u) {
		for (u32 e = 0; e < 8u; e++) {
			u32 n = set + e;
			put(DECK + 0x44u + 12u * e, n / 36u);
			put(DECK + 0x44u + 12u * e + 4u, n / 6u % 6u);
			put(DECK + 0x44u + 12u * e + 8u, n % 6u);
		}
		read_once();
	}
	put(DECK + 0x40u, 2u); // (the battle's own two entries again, of two roles each: their names are new to what is kept)
	for (u32 e = 0; e < 2u; e++) {
		put(DECK + 0x44u + 12u * e, e + 1u);
		put(DECK + 0x44u + 12u * e + 4u, e + 1u);
		put(DECK + 0x44u + 12u * e + 8u, 0xffffffffu);
	}
	CHECK(strstr(read_once(), "Double Time\n") != NULL);
	int lookups = side.lookups;
	read_once();
	CHECK(side.lookups == lookups);
}

static void no_name(void) {
	side.no_text = 1;
	SAYS(HEAD "member\t14\t10918\t\nrole\t1\t1\t\nrole\t2\t2\t\nrole\t3\t1\t\nequip\t\nequip\t\nmember\t17\t10918\t\nrole\t2\t2\t\nequip\t\n");
	side.no_text = 0;
	for (int i = 0; i < 60; i++) frame();
	SAYS(HEAD SAZH SAZH_WEARS VANILLE); // (asked again a second later)
}

static void nowhere(void) {
	put(ITEM(0x18) + 0x28u, 0x7000000u); // an item's object where nothing is
	put(OBJECTS + 0x11 * 0x100u + 0x20u, 0x60000000u); // a name's id where nothing is
	put(RECORD(17) + 0xd88u, 0x200u);    // an item past the table's end
	SAYS(HEAD SAZH "equip\t\nequip\t\n" "member\t17\t10918\tVanille\nrole\t2\t2\tRavager\nequip\t\n");
	put(ITEM(0x18) + 0x28u, 0x12345u);   // an odd pointer
	put(OBJECTS + 0x11 * 0x100u + 4u, 0xfffffffcu); // one past the end of the addresses
	put(0x0282b174u, 0x50000000u);       // the whole table gone
	put(0x02826a4cu, 0);                 // and no text to be had
	SAYS(HEAD SAZH "equip\t\nequip\t\n" "member\t17\t10918\tVanille\nrole\t2\t2\tRavager\nequip\t\n");
	put(0x0282b230u, 0x40000000u);       // the progress where nothing is
	SAYS("state\tnone\n");
	put(0x0282b230u, G + 2);
	SAYS("state\tnone\n");
}

static void half(void) {
	put(G + 0x2580u, 0);
	put(G + 0x2584u, 0x7fffffffu); // no play time
	put(G + 0x2578u, 0xffffffffu); // no gil
	put(RECORD(14) + 0xc80u, 0xffffffffu); // no CP
	put(RECORD(14) + 0xc44u, 4000);        // no level
	put(G + 0x3cu + 0x2cu + 8, 14);        // the same member twice
	put(G + 0x3cu + 0x2cu + 12, 1);        // a record that isn't one of the six
	SAYS("state\tgame\nmember\t14\t\tSazh\nrole\t2\t2\tRavager\nrole\t3\t1\tSynergist\n" SAZH_WEARS VANILLE);
}

// the record's memory ends between its roles and its equipment: what lies before is shown, the rest left out
static void half_there(void) {
	u32 end = RECORD(17) + 0xd00u;
	CHECK((end & 0xfffu) == 0);
	mprotect(xrc_mem + end, 0x1000, PROT_NONE);
	SAYS(HEAD SAZH SAZH_WEARS "member\t17\t10918\tVanille\nrole\t2\t2\tRavager\n");
}

static void other_release(void) {
	put(0x00400108u, 0x545c8a58u);
	SAYS("state\trelease\n");
	SAYS("state\trelease\n");
	CHECK(side.calls == 0 && side.updates == 2);
}

static void not_loaded(void) {
	for (u32 i = 0; i < 6; i++) put(G + 0x3cu + 0x2cu + 4 * i, 0xffffffffu);
	SAYS("state\tnone\n");
	put(G + 0x3cu + 0x2cu, 14);
	CHECK(strncmp(read_once(), "state\tgame\n", 11) == 0);
	XCtx c = {0};
	title_hook(&c); // the title menu is up: what is in the memory is no game
	CHECK(side.titles == 1);
	SAYS("state\tnone\n");
	for (int i = 0; i < 40; i++) frame(); // gone again: a Save was loaded
	CHECK(strncmp(read_once(), "state\tgame\n", 11) == 0);
}

#define FIGHT "state\tgame\nbattle\n"
#define SAZH_FIGHTS "unit\t0\t14\t310\t910\t2\tSazh\tRavager\n"
#define VANILLE_FIGHTS "unit\t1\t17\t825\t825\t2\tVanille\tRavager\n"
#define SAZH_FIGHTS_AT(role, word) "unit\t0\t14\t310\t910\t" role "\tSazh\t" word "\n"
#define VANILLE_FIGHTS_AT(role, word) "unit\t1\t17\t825\t825\t" role "\tVanille\t" word "\n"
#define GUEST "unit\t\t\t50\t60\t\t\t\n"
// The deck's lines: the battle (the how manieth since the game began, the leader's handle), the deck's sign, the active entry,
// whether a shift is allowed; then each entry's three roles, their names and its own
#define ENTRIES \
	"paradigm\t1\t1\t\tCommando\tCommando\t\tDouble Time\n" \
	"paradigm\t2\t2\t\tRavager\tRavager\t\tDualcasting\n"
#define DECK_LINES(active, allowed) "deck\t1\t4\t#\t" active "\t" allowed "\n" ENTRIES

// The deck's sign is the hook's own: what a test wants has # in its place, and the last one read is kept
static u32 deck_sign;
static unsigned long long battle_tag;
static const char *without_sign(void) {
	static char out[sizeof answer];
	const char *at = strstr(answer, "deck\t");
	unsigned no, leader, sign;
	if (!at || sscanf(at, "deck\t%u\t%u\t%u", &no, &leader, &sign) != 3) return answer;
	deck_sign = sign;
	battle_tag = (unsigned long long)no << 32 | leader;
	const char *field = at;
	for (int tabs = 0; tabs < 3; field++) tabs += *field == '\t';
	const char *rest = strchr(field, '\t');
	snprintf(out, sizeof out, "%.*s#%s", (int)(field - answer), answer, rest);
	return out;
}
#define SAYS_DECK(want) (read_once(), says(without_sign(), want, __LINE__))

static void fight(void) {
	battle();
	unsigned char *before = malloc(0x28000);
	memcpy(before, xrc_mem + G, 0x28000);
	asker = whiterecomp_battle_ask;
	SAYS_DECK(FIGHT SAZH_FIGHTS VANILLE_FIGHTS GUEST DECK_LINES("1", "1")); // (no enemy and no Eidolon)
	CHECK(side.walks == 1);
	CHECK(memcmp(before, xrc_mem + G, 0x28000) == 0); // (nothing of the game's written)
	int lookups = side.lookups;
	put(UNIT(1) + 0x290u, 0);
	put(DECK + 0x3cu, 0); // (a shift by the controller)
	SAYS_DECK(FIGHT "unit\t0\t14\t0\t910\t1\tSazh\tCommando\n" "unit\t1\t17\t825\t825\t\tVanille\t\n" GUEST // (Vanille hasn't learned it)
	          DECK_LINES("0", "1"));
	CHECK(side.lookups == lookups); // (each name once: the deck had asked for Commando already)
}

static void each_page_its_own(void) {
	battle();
	SAYS(HEAD SAZH SAZH_WEARS VANILLE); // the party page: no unit asked for
	CHECK(side.walks == 0);
	side.ms += 2000;
	asker = whiterecomp_battle_ask;
	int lookups = side.lookups;
	SAYS_DECK(FIGHT SAZH_FIGHTS VANILLE_FIGHTS GUEST DECK_LINES("1", "1"));
	CHECK(side.lookups == lookups + 2); // (the two paradigms' names, and no equipment read for it)
}

static void battle_over(void) {
	battle();
	asker = whiterecomp_battle_ask;
	SAYS_DECK(FIGHT SAZH_FIGHTS VANILLE_FIGHTS GUEST DECK_LINES("1", "1"));
	frame(); // (reads for the last ask, so that none is waiting)
	int calls = side.calls;
	side.battle = 0;
	frame(); // (the HUD goes: what was read of the battle goes with it, asked for or not)
	CHECK(ask()[0] == 0);
	SAYS("state\tgame\n");
	CHECK(side.calls == calls);
	side.battle = 1; // Retry: the next one
	put(UNIT(1) + 0x290u, 910);
	CHECK(ask()[0] != 0 && !strstr(answer, "unit"));
	SAYS_DECK(FIGHT "unit\t0\t14\t910\t910\t2\tSazh\tRavager\n" VANILLE_FIGHTS GUEST
	          "deck\t2\t4\t#\t1\t1\n" ENTRIES); // (the second battle)
}

static void battle_nowhere(void) {
	battle();
	asker = whiterecomp_battle_ask;
	put(DECK + 0x40u, 0); // before the game has paradigms
	SAYS(FIGHT "unit\t0\t14\t310\t910\t\tSazh\t\n" "unit\t1\t17\t825\t825\t\tVanille\t\n" GUEST);
	put(DECK + 0x40u, 9);
	CHECK(!strstr(read_once(), "Ravager"));
	put(DECK + 0x40u, 2);
	put(DECK + 0x3cu, 2); // (an active one past the deck's end)
	CHECK(!strstr(read_once(), "Ravager"));
	put(0x028337b4u, 0x60000000u); // no battle object
	CHECK(!strstr(read_once(), "Ravager"));
	put(UNIT(1) + 0x290u, 0xffffffffu); // HP that can't be
	put(UNIT(3) + 0x6c8u, 0);
	side.units[2] = 0x60000000u; // a unit where nothing is: nothing of it, and the walk goes on
	SAYS(FIGHT "unit\t0\t14\t\t\t\tSazh\t\n" "unit\t1\t17\t\t\t\tVanille\t\n" GUEST);
	side.units[2] = UNIT(2) + 1; // an odd pointer ends the list
	SAYS(FIGHT "unit\t0\t14\t\t\t\tSazh\t\n");
	for (u32 i = 0; i < 299; i++) side.units[i] = UNIT(3); // a list without an end
	int calls = side.calls;
	CHECK(strlen(read_once()) < 2000u && side.calls - calls <= 260);
	int walks = side.walks;
	put(0x027fd20cu, 0); // no battle manager: the game isn't asked for its units
	SAYS("state\tgame\n");
	CHECK(side.walks == walks);
}

// a battle with its deck read, as the App has it when a tap comes
static void fought(void) {
	battle();
	asker = whiterecomp_battle_ask;
	read_once();
	without_sign();
}
// a tap on entry index, age ms old when the game's thread takes it up
static void tap(int index, long long age) {
	whiterecomp_shift_ask(index, deck_sign, battle_tag, side.ms - age);
	frame();
}
#define NOT_CALLED(what) \
	do { \
		int had = side.shifts; \
		what; \
		CHECK(side.shifts == had); \
	} while (0)

static void shift(void) {
	fought();
	frame(); // (reads for the last ask, so that none is waiting)
	unsigned char before[0x1000], deck[0x2000];
	memcpy(before, xrc_mem + MANAGER, sizeof before);
	memcpy(deck, xrc_mem + BATTLE, sizeof deck);
	int walks = side.walks;
	tap(0, 100); // (no ask with it: the queue is taken up at the frame's point all the same)
	CHECK(side.shifts == 1 && side.shifted_to == 0);
	CHECK(memcmp(before, xrc_mem + MANAGER, sizeof before) == 0); // (nothing written by us, +4dc included: a message was posted)
	CHECK(memcmp(deck, xrc_mem + BATTLE, sizeof deck) == 0);
	CHECK(side.walks == walks);
	NOT_CALLED(frame()); // (once; here the game handles it)
	SAYS_DECK(FIGHT SAZH_FIGHTS_AT("1", "Commando") VANILLE_FIGHTS_AT("", "") GUEST DECK_LINES("0", "1")); // (the mark moves then)
	put(DECK + 0x3cu, 1);
	side.refuses = 1;
	tap(0, 0);
	CHECK(side.shifts == 2);
	side.refuses = 0;
	NOT_CALLED(frame()); // (the game said no: not tried again)
	NOT_CALLED(tap(1, 0));  // the active one
	NOT_CALLED(tap(2, 0));  // past the deck's end
	NOT_CALLED(tap(-1, 0));
}

static void shift_late(void) {
	fought();
	NOT_CALLED(tap(0, 501)); // older than half a second: the Dock held the game
	NOT_CALLED(frame());
	tap(0, 500);
	CHECK(side.shifts == 1);
}

static void shift_twice(void) { // two taps before the game's thread gets there: the last one alone
	fought();
	put(DECK + 0x40u, 3);
	read_once();
	without_sign();
	whiterecomp_shift_ask(0, deck_sign, battle_tag, side.ms);
	whiterecomp_shift_ask(2, deck_sign, battle_tag, side.ms);
	frame();
	CHECK(side.shifts == 1 && side.shifted_to == 2);
	NOT_CALLED(frame());
}

static void shift_other_deck(void) {
	fought();
	put(DECK + 0x44u, 0); // a role of an entry is another
	NOT_CALLED(tap(0, 0));
	put(DECK + 0x44u, 1);
	put(DECK + 0x40u, 3); // an entry more
	NOT_CALLED(tap(0, 0));
	put(DECK + 0x40u, 2);
	put(0x028337b4u, 0x60000000u); // no battle object
	NOT_CALLED(tap(0, 0));
	put(0x028337b4u, BATTLE);
	tap(0, 0); // (all as it was: taken)
	CHECK(side.shifts == 1);
}

static void shift_other_battle(void) {
	fought();
	side.battle = 0;
	NOT_CALLED(tap(0, 0)); // over: the manager and the deck stay, the HUD doesn't
	side.battle = 1;
	NOT_CALLED(tap(0, 0)); // the next one, with the same deck and the same leader's handle
	fought();
	put(MANAGER + 0x14cu, 0x00020002u); // Retry, should the HUD stay up through it: the leader's handle tells
	NOT_CALLED(tap(0, 0));
	read_once();
	without_sign();
	tap(0, 0);
	CHECK(side.shifts == 1);
	put(DECK + 0x3cu, 1);
	put(0x027fd208u, MANAGER + 0x100u); // the post would go to another object than the one looked at
	NOT_CALLED(tap(0, 0));
	put(0x027fd208u, MANAGER);
	put(0x027fd20cu, 0); // no battle manager
	NOT_CALLED(tap(0, 0));
}

static void shift_refused(void) {
	static const struct { u32 at, bit; } flags[] = {{0x38, 15}, {0x3c, 8}, {0x3c, 20}, {0x40, 11}}; // flags 0f, 28, 34, 4b
	fought();
	for (int i = 0; i < 4; i++) {
		put(MANAGER + flags[i].at, 1u << flags[i].bit);
		SAYS_DECK(FIGHT SAZH_FIGHTS VANILLE_FIGHTS GUEST DECK_LINES("1", "0"));
		NOT_CALLED(tap(0, 0));
		put(MANAGER + flags[i].at, 0);
		NOT_CALLED(frame()); // (the refused one isn't kept for later)
	}
	for (int i = 0; i < 4; i++) { // every other bit of those three words refuses nothing
		u32 others = 0xffffffffu;
		for (int k = 0; k < 4; k++)
			if (flags[k].at == flags[i].at) others &= ~(1u << flags[k].bit);
		put(MANAGER + flags[i].at, others);
	}
	SAYS_DECK(FIGHT SAZH_FIGHTS VANILLE_FIGHTS GUEST DECK_LINES("1", "1"));
	tap(0, 0);
	CHECK(side.shifts == 1);
}

static void shift_release(void) {
	battle();
	put(0x00400108u, 0x545c8a58u);
	whiterecomp_shift_ask(0, 1, 1ull << 32 | 4, side.ms);
	frame();
	CHECK(side.calls == 0 && side.updates == 1);
}

static void shift_title(void) {
	fought();
	XCtx c = {0};
	title_hook(&c);
	NOT_CALLED(tap(0, 0));
}

static void no_deck(void) { // no paradigms yet, or a deck that can't be right: no lines of it
	battle();
	asker = whiterecomp_battle_ask;
	for (u32 role = 0; role < 6; role++) put(RECORD(14) + 0xc40u + 4 * role, 0), put(RECORD(17) + 0xc40u + 4 * role, 0);
	CHECK(!strstr(read_once(), "deck"));
	put(RECORD(14) + 0xc48u, 2);
	CHECK(strstr(read_once(), "deck\t"));
	put(DECK + 0x40u, 9);
	CHECK(!strstr(read_once(), "deck"));
	put(DECK + 0x40u, 2);
	put(DECK + 0x44u, 6); // a role that is none
	CHECK(!strstr(read_once(), "paradigm"));
}

static void battle_sign(void) { // (the sign alone reads nothing)
	battle();
	for (int i = 0; i < 5; i++) frame();
	CHECK(side.calls == 0);
}

int main(int argc, char **argv) {
	static const struct { const char *name; void (*run)(void); } cases[] = {
		{"good", good}, {"unasked", nothing_asked}, {"names_once", asked_once}, {"names_full", names_full}, {"no_name", no_name}, {"nowhere", nowhere},
		{"half", half}, {"half_there", half_there}, {"release", other_release}, {"no_game", not_loaded},
		{"battle", fight}, {"two_asks", each_page_its_own}, {"battle_over", battle_over}, {"battle_nowhere", battle_nowhere},
		{"sign", battle_sign}, {"shift", shift}, {"shift_late", shift_late}, {"shift_twice", shift_twice},
		{"shift_deck", shift_other_deck}, {"shift_battle", shift_other_battle}, {"shift_refused", shift_refused},
		{"shift_release", shift_release}, {"shift_title", shift_title}, {"no_deck", no_deck}};
	side.ms = 100000;
	for (size_t i = 0; argc == 2 && i < sizeof cases / sizeof cases[0]; i++)
		if (strcmp(argv[1], cases[i].name) == 0) {
			game();
			hooks();
			cases[i].run();
			puts(failed ? "FAILED" : "ok");
			return failed;
		}
	puts("no such case");
	return 2;
}
#endif
