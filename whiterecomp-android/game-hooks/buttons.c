// SPDX-License-Identifier: GPL-3.0-or-later
// Which button does what (ticket 24): linked into the game by the Build (device-checks/game_build.sh, or the App's own
// Build later). It reads WHITERECOMP_BUTTONS from ff13.cfg, which the App's Buttons page writes (the core's ButtonMap.java
// says what is in it, and has the operations by the same names): the game's own 16 inputs, turbo, and the boosters'
// switches, each with the button that does it. Without that line every call goes to the Runtime unchanged.
//
// The game reads one merged controller through xrc_android_player (xrc_android.c), and -Wl,--wrap sends its calls here,
// where the 16 inputs are put together again from the buttons they are given. Four more things reach the hook:
//   - AKeyEvent_getKeyCode, through which the Runtime looks at every key event: a button outside the usual 16 (the Nova's
//     C and Z) is held or let go there. The Runtime then gets the Guide button instead, which it takes and the game never
//     looks at: so neither they nor Android (Guide would go to the home screen, a keyboard's key would type) do anything else
//   - xrc_input_release_all, which the Runtime calls when the game loses the focus: a button held then may never be let go
//   - xrc_touch_pad, with which xrc_android_player adds the on-screen buttons: those keep their own meaning, so they are
//     left out there and added after the mapping
//   - the boosters: a switch does what its row in the game's menu does (xrc_boost_press, xrc_boost_speed)
// The Dock comes first (dock.c), also without that line: while it is open, the game gets a controller with nothing pressed.
// The Runtime's own menu, and Start + Select which opens the Dock, take the buttons as they are on the controller.
// Checked on a device by device-checks/buttons-check.sh. The Runtime's touchpoints: docs/upstream-touchpoints.md, "Buttons".
#include <android/input.h>
#include <pthread.h>
#include <stdatomic.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>

// ---- the Runtime's
const char *xrc_getenv_str(const char *name); // (xrc_env.c: a value of ff13.cfg's)
int xrc_menu_is_open(void);
int xrc_boost_on(void);
int xrc_boost_speed_value(void);  // (the speed picked, in hundredths: the options', or the menu's slider)
extern int xrc_boost_speed;       // (the speed the game runs at)
extern unsigned xrc_boost_press;  // (a bit for each booster to go on by one: taken by the game once a frame)
extern unsigned xrc_osd_hot;      // (1: the next change is shown at the top left for 3 s)

// The Runtime's numbering: axes 0 to 3 the sticks, 4 and 5 the triggers; buttons as SDL has them (5 is Guide)
enum { AXES = 6, BUTTONS = 15, FULL = 32767, HALF = 16383 };
int whiterecomp_dock_takes(unsigned char btn[BUTTONS], long long now_ms); // (dock.c's, not the Runtime's)
int __real_xrc_android_player(short axis[AXES], unsigned char btn[BUTTONS]);
int __wrap_xrc_android_player(short axis[AXES], unsigned char btn[BUTTONS]);
int __real_xrc_touch_pad(short axis[AXES], unsigned char btn[BUTTONS]);
int __wrap_xrc_touch_pad(short axis[AXES], unsigned char btn[BUTTONS]);
void __real_xrc_input_release_all(void);
void __wrap_xrc_input_release_all(void);
int32_t __real_AKeyEvent_getKeyCode(const AInputEvent *event);
int32_t __wrap_AKeyEvent_getKeyCode(const AInputEvent *event);

// ---- the operations
enum { USUAL = 16, TURBO_A = USUAL, SPEED, OTHER_BOOSTERS, OPERATIONS = OTHER_BOOSTERS + 6 };
static const struct {
	const char *name;
	int button;       // (the usual 14 that are buttons to the Runtime: which)
	int axis;         // (the triggers: which axis; 0 for all others)
	unsigned booster; // (the boosters but the speed: their bit in xrc_boost_press, as ovr_game.c's bst_update takes them)
} operations[OPERATIONS] = {
	{"a", 0, 0, 0}, {"b", 1, 0, 0}, {"x", 2, 0, 0}, {"y", 3, 0, 0}, {"lb", 9, 0, 0}, {"rb", 10, 0, 0}, {"back", 4, 0, 0},
	{"start", 6, 0, 0}, {"ls", 7, 0, 0}, {"rs", 8, 0, 0}, {"up", 11, 0, 0}, {"down", 12, 0, 0}, {"left", 13, 0, 0},
	{"right", 14, 0, 0}, {"lt", 0, 4, 0}, {"rt", 0, 5, 0},
	{"turbo_a", 0, 0, 0}, {"speed", 0, 0, 0},
	{"stats", 0, 0, 2}, {"gil", 0, 0, 4}, {"one_hit", 0, 0, 8}, {"cp", 0, 0, 16}, {"cpx", 0, 0, 32}, {"drops", 0, 0, 64},
};

// Each operation's button: a usual one by its place in the list above, or one outside them
enum { NONE = -1, OUTSIDE = -2 };
static struct {
	int usual;          // (NONE, OUTSIDE, or 0 to 15)
	int key, scan;      // (OUTSIDE: Android's key code, or the kernel's number for a key that has none)
	atomic_int held;    // (OUTSIDE)
	atomic_int was;     // (a booster's switch: held at the last look)
} given[OPERATIONS];
static int mapped; // (whether ff13.cfg changes anything)
static atomic_int slow_start; // (1: the speed picked in the options is still to be taken back, until its button is pressed)
static pthread_once_t read_once = PTHREAD_ONCE_INIT;

static int operation_of(const char *name, size_t length, int count) {
	for (int i = 0; i < count; i++)
		if (strlen(operations[i].name) == length && memcmp(operations[i].name, name, length) == 0) return i;
	return -1;
}

static void read_line(void) {
	const char *text = xrc_getenv_str("WHITERECOMP_BUTTONS");
	for (int i = 0; i < OPERATIONS; i++) given[i].usual = i < USUAL ? i : NONE;
	for (const char *pair = text ? text : ""; *pair;) {
		size_t length = strcspn(pair, ",");
		const char *is = memchr(pair, '=', length);
		int operation = is ? operation_of(pair, (size_t)(is - pair), OPERATIONS) : -1;
		if (operation >= 0) {
			const char *button = is + 1;
			size_t left = length - (size_t)(button - pair);
			int usual = operation_of(button, left, USUAL), number = left > 1 ? atoi(button + 1) : 0;
			if (usual >= 0) {
				given[operation].usual = usual;
			} else if (left == 4 && memcmp(button, "none", 4) == 0) {
				given[operation].usual = NONE;
			} else if (number > 0 && (*button == 'k' || *button == 's')) {
				given[operation].usual = OUTSIDE;
				given[operation].key = *button == 'k' ? number : 0;
				given[operation].scan = *button == 's' ? number : 0;
			}
			mapped = 1;
		}
		pair += length;
		if (*pair == ',') pair++;
	}
	const char *speed = xrc_getenv_str("XRC_BOOST_SPEED");
	atomic_store(&slow_start, given[SPEED].usual != NONE && speed && atof(speed) >= 1.125); // (as the game rounds it: 1.25 or more)
	// (stderr is the Runtime's log, ff13.log)
	if (mapped) fprintf(stderr, "whiterecomp: buttons: %s\n", text);
}

static int is_mapped(void) {
	pthread_once(&read_once, read_line);
	return mapped;
}

// ---- the buttons outside the usual ones

int32_t __wrap_AKeyEvent_getKeyCode(const AInputEvent *event) {
	int32_t key = __real_AKeyEvent_getKeyCode(event);
	if (!is_mapped()) return key;
	int32_t scan = key == AKEYCODE_UNKNOWN ? AKeyEvent_getScanCode(event) : 0;
	for (int i = 0; i < OPERATIONS; i++) {
		if (given[i].usual != OUTSIDE || given[i].key != key || given[i].scan != scan) continue;
		int32_t action = AKeyEvent_getAction(event);
		// (a repeat is no press: the button may have been held since before the game had the focus, or through the Dock)
		if (action == AKEY_EVENT_ACTION_DOWN && AKeyEvent_getRepeatCount(event) == 0) atomic_store(&given[i].held, 1);
		if (action == AKEY_EVENT_ACTION_UP) atomic_store(&given[i].held, 0);
		return AKEYCODE_BUTTON_MODE;
	}
	return key;
}

void __wrap_xrc_input_release_all(void) {
	for (int i = 0; i < OPERATIONS; i++) atomic_store(&given[i].held, 0);
	__real_xrc_input_release_all();
}

// ---- turbo: 10 presses a second, half the time down

static long long now_ms(void) {
	struct timespec t;
	clock_gettime(CLOCK_MONOTONIC, &t);
	return (long long)t.tv_sec * 1000 + t.tv_nsec / 1000000;
}

static int turbo_down(int held) {
	static atomic_llong since; // (0: let go)
	if (!held) {
		atomic_store(&since, 0);
		return 0;
	}
	long long now = now_ms(), start = 0;
	if (atomic_compare_exchange_strong(&since, &start, now)) start = now;
	return (now - start) / 50 % 2 == 0;
}

// ---- the boosters' switches

// With a button for the game speed, the game starts at normal speed (the owner's choice). The game takes the speed picked in
// the options over a moment after its start, which this waits for; asking the Runtime for it first makes that the speed
// which the menu's slider shows and the button brings
static void start_at_normal_speed(void) {
	if (!atomic_load(&slow_start) || !xrc_boost_on() || __atomic_load_n(&xrc_boost_speed, __ATOMIC_ACQUIRE) == 100) return;
	if (!atomic_exchange(&slow_start, 0)) return;
	xrc_boost_speed_value();
	__atomic_store_n(&xrc_boost_speed, 100, __ATOMIC_RELEASE);
}

static void switch_booster(int operation) {
	if (operation == SPEED) {
		// (with no speed picked, 2x: a button that did nothing would look broken)
		int picked = xrc_boost_speed_value(), fast = picked > 100 ? picked : 200;
		int next = __atomic_load_n(&xrc_boost_speed, __ATOMIC_ACQUIRE) == 100 ? fast : 100;
		__atomic_store_n(&xrc_osd_hot, 1u, __ATOMIC_RELEASE);
		__atomic_store_n(&xrc_boost_speed, next, __ATOMIC_RELEASE);
	} else {
		__atomic_store_n(&xrc_osd_hot, 1u, __ATOMIC_RELEASE);
		__atomic_fetch_or(&xrc_boost_press, operations[operation].booster, __ATOMIC_SEQ_CST);
	}
	fprintf(stderr, "whiterecomp: buttons: %s pressed\n", operations[operation].name);
}

// ---- the controller as the game reads it

// The on-screen buttons aren't among the controllers' here: added below, whatever the buttons are given
int __wrap_xrc_touch_pad(short axis[AXES], unsigned char btn[BUTTONS]) {
	int shown = __real_xrc_touch_pad(axis, btn);
	if (is_mapped()) {
		if (axis) memset(axis, 0, AXES * sizeof *axis);
		if (btn) memset(btn, 0, BUTTONS);
	}
	return shown;
}

int __wrap_xrc_android_player(short axis[AXES], unsigned char btn[BUTTONS]) {
	if (!is_mapped() || (!axis && !btn)) {
		int any = __real_xrc_android_player(axis, btn);
		if (whiterecomp_dock_takes(btn, now_ms())) {
			if (axis) memset(axis, 0, AXES * sizeof *axis);
			if (btn) memset(btn, 0, BUTTONS);
		}
		return any;
	}
	short pad_axis[AXES], touch_axis[AXES];
	unsigned char pad_btn[BUTTONS], touch_btn[BUTTONS];
	int any = __real_xrc_android_player(pad_axis, pad_btn);
	__real_xrc_touch_pad(touch_axis, touch_btn);
	int dock = whiterecomp_dock_takes(pad_btn, now_ms());
	if (dock) {
		memset(pad_axis, 0, sizeof pad_axis);
		memset(pad_btn, 0, sizeof pad_btn);
		memset(touch_axis, 0, sizeof touch_axis);
		memset(touch_btn, 0, sizeof touch_btn);
	}

	start_at_normal_speed();
	int pressed[OPERATIONS]; // (0 to FULL: how far each operation's button is)
	for (int i = 0; i < OPERATIONS; i++) {
		int usual = given[i].usual;
		if (usual == NONE) pressed[i] = 0;
		else if (usual == OUTSIDE) pressed[i] = dock ? 0 : atomic_load(&given[i].held) * FULL;
		else if (operations[usual].axis) pressed[i] = pad_axis[operations[usual].axis];
		else pressed[i] = pad_btn[operations[usual].button] ? FULL : 0;
	}
	for (int i = 0; i < USUAL; i++) {
		if (operations[i].axis) pad_axis[operations[i].axis] = (short)pressed[i];
		else pad_btn[operations[i].button] = pressed[i] > HALF;
	}
	pad_btn[0] |= turbo_down(pressed[TURBO_A] > HALF);
	for (int i = SPEED; i < OPERATIONS; i++) {
		int down = pressed[i] > HALF, was = atomic_exchange(&given[i].was, down);
		if (down && !was && xrc_boost_on() && !xrc_menu_is_open()) switch_booster(i);
	}

	if (axis) {
		// (as the Runtime merges: a stick is the one pushed furthest, both ways from the same one)
		for (int i = 0; i < 4; i += 2) {
			int x = touch_axis[i], y = touch_axis[i + 1], px = pad_axis[i], py = pad_axis[i + 1];
			int touch = (long long)x * x + (long long)y * y > (long long)px * px + (long long)py * py;
			axis[i] = touch ? touch_axis[i] : pad_axis[i];
			axis[i + 1] = touch ? touch_axis[i + 1] : pad_axis[i + 1];
		}
		for (int i = 4; i < AXES; i++) axis[i] = touch_axis[i] > pad_axis[i] ? touch_axis[i] : pad_axis[i];
	}
	if (btn) for (int i = 0; i < BUTTONS; i++) btn[i] = pad_btn[i] | touch_btn[i];
	return any;
}
