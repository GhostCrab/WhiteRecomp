// SPDX-License-Identifier: GPL-3.0-or-later
// The buttons hook's test (game-hooks/buttons.c), run on a device by buttons-check.sh --hook. It reads the controller and the
// key events as the Runtime does, linked with the Build's own --wrap flags, so its calls reach the hook. The Runtime's and
// Android's side is played by the three parts of this file before the cases, each compiled into an object of its own
// (-DSTAND_IN, -DSTAND_IN_TOUCH, -DSTAND_IN_PLAYER: --wrap redirects a call only when the function is in another one). The hook reads its line once a process, so each case is a run of its own, named
// by the argument. Prints "ok", or each failed line and "FAILED".
#include <android/input.h>
#include <stdio.h>
#include <string.h>
#include <time.h>

typedef struct {
	int key, scan, action, repeat;
} Key;
extern struct Side { // (what the stand-ins give, and what reached them)
	const char *line;             // WHITERECOMP_BUTTONS
	const char *speed_line;       // XRC_BOOST_SPEED
	short axis[6], touch_axis[6]; // the controllers', and the on-screen buttons'
	unsigned char btn[15], touch_btn[15];
	int menu_open, boosters, speed_picked, releases;
	int dock;                     // (dock.c's answer: the Dock has the controller)
	int metrics;                  // (presses the App was told of, for the Metrics display)
	long long ms;                 // the time on the clock
} side;
extern int xrc_boost_speed;
extern volatile unsigned long long xrc_movie_frame_us;
extern unsigned xrc_boost_press, xrc_osd_hot, xrc_env_gen;
void whiterecomp_pick_speed(int hundredths);
void whiterecomp_hold_turbo(int on);
int whiterecomp_speed(void);
void whiterecomp_switch_speed(void);
void whiterecomp_use_speed(int hundredths);
int whiterecomp_film(void); // (companion.c's)
int xrc_android_player(short axis[6], unsigned char btn[15]);
int xrc_touch_pad(short axis[6], unsigned char btn[15]);
void xrc_input_release_all(void);

#ifdef STAND_IN
struct Side side;
int xrc_boost_speed = 100;
volatile unsigned long long xrc_movie_frame_us; // (hle_d3d9.c's)
unsigned long long xrc_now_us(void) { return (unsigned long long)side.ms * 1000; }
unsigned xrc_boost_press, xrc_osd_hot, xrc_env_gen;
const char *xrc_getenv_str(const char *name) {
	return strcmp(name, "WHITERECOMP_BUTTONS") == 0 ? side.line : strcmp(name, "XRC_BOOST_SPEED") == 0 ? side.speed_line : NULL;
}
int clock_gettime(clockid_t clock, struct timespec *t) { // (in place of the C library's: the test turns the clock itself, so a busy device can't change what it counts)
	(void)clock;
	t->tv_sec = side.ms / 1000;
	t->tv_nsec = side.ms % 1000 * 1000000;
	return 0;
}
int whiterecomp_dock_takes(unsigned char btn[15], long long now_ms) { // (Start is dock.c's to hold back)
	if (!side.dock && btn && now_ms == side.ms) btn[6] = 0;
	return side.dock;
}
void whiterecomp_metrics_pressed(void) { side.metrics++; }
int xrc_menu_is_open(void) { return side.menu_open; }
int xrc_boost_on(void) { return side.boosters; }
void xrc_input_release_all(void) { side.releases++; }
int xrc_boost_speed_value(void) { // (the first time: the speed the game runs at then, as the Runtime's own)
	if (side.speed_picked == 0) side.speed_picked = xrc_boost_speed;
	return side.speed_picked;
}
int32_t AKeyEvent_getKeyCode(const AInputEvent *event) { return ((const Key *)event)->key; }
int32_t AKeyEvent_getScanCode(const AInputEvent *event) { return ((const Key *)event)->scan; }
int32_t AKeyEvent_getRepeatCount(const AInputEvent *event) { return ((const Key *)event)->repeat; }
int32_t AKeyEvent_getAction(const AInputEvent *event) { return ((const Key *)event)->action; }
#elif defined(STAND_IN_TOUCH) // (apart from its caller below, as xrc_touch.c is from xrc_android.c)
int xrc_touch_pad(short axis[6], unsigned char btn[15]) {
	if (axis) memcpy(axis, side.touch_axis, sizeof side.touch_axis);
	if (btn) memcpy(btn, side.touch_btn, sizeof side.touch_btn);
	return 1;
}
#elif defined(STAND_IN_PLAYER)
int xrc_android_player(short axis[6], unsigned char btn[15]) { // (merged as the Runtime does, a stick by its first axis alone)
	int any = xrc_touch_pad(axis, btn);
	for (int i = 0; axis && i < 6; i++) if (side.axis[i] > axis[i]) axis[i] = side.axis[i];
	for (int i = 0; btn && i < 15; i++) btn[i] |= side.btn[i];
	return any;
}
#else
static int failures;
#define EXPECT(condition) ((condition) ? (void)0 : (void)(failures++, printf("line %d: not so: %s\n", __LINE__, #condition)))
static short axis[6];
static unsigned char btn[15];
static void look(void) { EXPECT(xrc_android_player(axis, btn) == 1); }
static int32_t key(int code, int scan, int action) {
	Key event = {code, scan, action, 0};
	return AKeyEvent_getKeyCode((const AInputEvent *)&event);
}
enum { DOWN = AKEY_EVENT_ACTION_DOWN, UP = AKEY_EVENT_ACTION_UP, C = AKEYCODE_BUTTON_C };

static void press_once(void) { // (the button C, looked at several times as the game does)
	key(C, 306, DOWN); look(); look(); xrc_android_player(axis, NULL);
	key(C, 306, UP); look();
}

int main(int argc, char **argv) {
	const char *name = argc > 1 ? argv[1] : "";
	side.btn[2] = side.btn[14] = 1; // X and D-pad right are held in every case, and the stick
	side.axis[0] = 12345;
	side.speed_picked = 100;
	side.boosters = 1;
	side.ms = 5000;

	if (strcmp(name, "none") == 0) { // without a line, nothing changes: the on-screen buttons stay among the controllers'
		side.touch_btn[0] = 1;
		side.axis[4] = 20000;
		look();
		EXPECT(btn[0] && btn[2] && btn[14] && !btn[1] && axis[0] == 12345 && axis[4] == 20000);
		EXPECT(key(C, 306, DOWN) == C);
		xrc_touch_pad(NULL, btn);
		EXPECT(btn[0] == 1);
		side.btn[6] = 1;
		look();
		EXPECT(btn[0] && !btn[6]); // (dock.c comes first)
		side.dock = 1;
		look();
		EXPECT(!btn[0] && !btn[2] && !btn[14] && axis[0] == 0 && axis[4] == 0); // (the Dock is open: nothing is pressed)
	} else if (strcmp(name, "dock") == 0) { // the same with a line: turbo and the boosters' switches rest too
		side.line = "a=x,x=a,turbo_a=k98,speed=lb,gil=k101,start=ls";
		side.dock = 1;
		side.btn[9] = side.touch_btn[1] = 1;
		side.axis[5] = 32767;
		key(C, 306, DOWN);
		key(AKEYCODE_BUTTON_Z, 309, DOWN);
		look();
		for (int i = 0; i < 15; i++) EXPECT(!btn[i]);
		for (int i = 0; i < 6; i++) EXPECT(axis[i] == 0);
		EXPECT(xrc_boost_speed == 100 && xrc_boost_press == 0);
		side.dock = 0;
		side.btn[6] = side.btn[7] = 1;
		look();
		EXPECT(btn[0] && btn[1] && btn[6] && axis[0] == 12345); // (Start on L3: only the button Start itself is dock.c's)
	} else if (strcmp(name, "swap") == 0) {
		side.line = "a=x,x=a,lt=right,right=lt,rs=none,b=k98,y=s194";
		look();
		EXPECT(btn[0] && !btn[2] && !btn[1] && axis[0] == 12345);
		EXPECT(axis[4] == 32767 && !btn[14]); // (a button pulls a trigger all the way)
		side.axis[4] = 20000; side.btn[8] = 1;
		look();
		EXPECT(btn[14] && !btn[8]); // (a trigger past half way is a button; R3 does nothing)
		side.axis[4] = 9000;
		look();
		EXPECT(!btn[14]);
		// the ones outside the 16, by key code and by the kernel's number
		EXPECT(key(C, 306, DOWN) == AKEYCODE_BUTTON_MODE); // (taken, and nothing to the game)
		look();
		EXPECT(btn[1] && !btn[3]);
		EXPECT(key(AKEYCODE_UNKNOWN, 194, DOWN) == AKEYCODE_BUTTON_MODE);
		key(C, 306, UP);
		look();
		EXPECT(!btn[1] && btn[3]);
		EXPECT(key(AKEYCODE_UNKNOWN, 195, UP) == AKEYCODE_UNKNOWN); // (another key: Y stays)
		EXPECT(key(AKEYCODE_VOLUME_UP, 194, UP) == AKEYCODE_VOLUME_UP);
		look();
		EXPECT(btn[3]);
		xrc_input_release_all(); // (the focus lost: nothing stays held, and the Runtime lets go of its own)
		look();
		EXPECT(!btn[3] && side.releases == 1);
		Key repeat = {AKEYCODE_UNKNOWN, 194, DOWN, 1};
		EXPECT(AKeyEvent_getKeyCode((const AInputEvent *)&repeat) == AKEYCODE_BUTTON_MODE); // (still held, by its repeats: no new press)
		look();
		EXPECT(!btn[3]);
	} else if (strcmp(name, "touch") == 0) { // the on-screen buttons keep their own meaning
		side.line = "a=x,x=a";
		side.btn[2] = 0;
		side.touch_btn[2] = 1;
		side.touch_axis[1] = -20000;
		side.touch_axis[5] = 32767;
		look();
		EXPECT(btn[2] && !btn[0]);
		EXPECT(axis[0] == 0 && axis[1] == -20000 && axis[5] == 32767); // (the stick pushed furthest, both ways)
		side.btn[2] = 1;
		look();
		EXPECT(btn[2] && btn[0]);
	} else if (strcmp(name, "turbo") == 0) { // 10 presses a second while it is held, and none after
		side.line = "turbo_a=k98";
		key(C, 306, DOWN);
		int presses = 0, was = 0;
		look();
		EXPECT(btn[0]); // (at once)
		for (int i = 0; i < 120; i++, side.ms += i % 3 ? 17 : 16) { // (2 s of the game's 60 looks a second)
			look();
			presses += btn[0] && !was;
			was = btn[0];
		}
		EXPECT(presses == 20);
		if (presses != 20) printf("%d presses\n", presses);
		key(C, 306, UP);
		look();
		EXPECT(!btn[0]);
		side.btn[0] = 1; // (A itself still accepts)
		look();
		EXPECT(btn[0]);
	} else if (strcmp(name, "turbo_outside") == 0) { // held by the Companion: with no line in ff13.cfg, with one, and not while the Dock is open
		side.btn[2] = 0;
		for (int with_a_line = 0; with_a_line < 2; with_a_line++) {
			if (with_a_line) {
				side.line = "turbo_a=k98";
				xrc_env_gen++;
			}
			side.ms += 1000;
			whiterecomp_hold_turbo(1);
			int presses = 0, was = 0;
			for (int i = 0; i < 120; i++, side.ms += i % 3 ? 17 : 16) {
				look();
				presses += btn[0] && !was;
				was = btn[0];
				xrc_android_player(axis, NULL); // (a look at the sticks alone changes nothing)
			}
			EXPECT(presses == 20);
			side.ms += 1000; // (a fresh press is down at once)
			side.dock = 1;
			look();
			EXPECT(!btn[0]);
			side.dock = 0;
			look();
			EXPECT(btn[0]);
			whiterecomp_hold_turbo(0);
			look();
			EXPECT(!btn[0]);
		}
		key(C, 306, DOWN); // (turbo's own button works as before, also beside it)
		look();
		EXPECT(btn[0]);
		whiterecomp_hold_turbo(1);
		whiterecomp_hold_turbo(0);
		look();
		EXPECT(btn[0]);
	} else if (strcmp(name, "speed_outside") == 0) { // the Companion's switch, with Boosters off and no button for it
		side.boosters = 0;
		look();
		EXPECT(whiterecomp_speed() == 100);
		whiterecomp_switch_speed();
		EXPECT(whiterecomp_speed() == 200 && xrc_boost_speed == 200); // (none picked: 2x)
		EXPECT(xrc_boost_press == 0); // (no booster goes on)
		whiterecomp_switch_speed();
		EXPECT(whiterecomp_speed() == 100);
		whiterecomp_pick_speed(400); // (the Dock's options)
		EXPECT(whiterecomp_speed() == 400);
		whiterecomp_switch_speed();
		EXPECT(whiterecomp_speed() == 100);
		whiterecomp_switch_speed();
		EXPECT(whiterecomp_speed() == 400 && xrc_boost_press == 0);
	} else if (strcmp(name, "speed_outside_early") == 0) { // tapped before the game has started at normal speed: it isn't undone
		side.line = "speed=k98";
		side.speed_line = "4";
		side.boosters = 0;
		xrc_boost_speed = 400;
		side.speed_picked = 0;
		look();
		whiterecomp_switch_speed();
		EXPECT(whiterecomp_speed() == 100);
		whiterecomp_switch_speed();
		EXPECT(whiterecomp_speed() == 400);
		side.boosters = 1;
		look();
		EXPECT(whiterecomp_speed() == 400);
	} else if (strcmp(name, "speed_use") == 0) { // picked on the Companion: taken at once only while a faster speed is on
		side.boosters = 0;
		look();
		whiterecomp_use_speed(400);
		EXPECT(whiterecomp_speed() == 100);
		whiterecomp_switch_speed();
		EXPECT(whiterecomp_speed() == 400);
		whiterecomp_use_speed(150);
		EXPECT(whiterecomp_speed() == 150);
		whiterecomp_switch_speed();
		EXPECT(whiterecomp_speed() == 100);
	} else if (strcmp(name, "film") == 0) { // a movie's player was asked for a frame within the last half second
		side.ms = 10000;
		EXPECT(!whiterecomp_film());
		xrc_movie_frame_us = 10000000;
		EXPECT(whiterecomp_film());
		side.ms += 499;
		EXPECT(whiterecomp_film());
		side.ms += 1;
		EXPECT(!whiterecomp_film());
		xrc_movie_frame_us = 0; // (closed)
		EXPECT(!whiterecomp_film());
	} else if (strcmp(name, "speed") == 0) {
		side.line = "speed=k98";
		press_once();
		EXPECT(xrc_boost_speed == 200 && xrc_osd_hot == 1); // (none picked: 2x)
		press_once();
		EXPECT(xrc_boost_speed == 100);
		side.speed_picked = 400;
		press_once();
		EXPECT(xrc_boost_speed == 400);
		side.menu_open = 1;
		press_once();
		EXPECT(xrc_boost_speed == 400);
		side.menu_open = side.boosters = 0;
		press_once();
		EXPECT(xrc_boost_speed == 400);
	} else if (strcmp(name, "start") == 0) { // with 4x picked, normal speed until the button is pressed
		side.line = "speed=k98";
		side.speed_line = "4";
		side.speed_picked = 0;
		look(); // (the game hasn't read its options yet)
		xrc_boost_speed = 400;
		look();
		EXPECT(xrc_boost_speed == 100);
		press_once();
		EXPECT(xrc_boost_speed == 400);
		look();
		EXPECT(xrc_boost_speed == 400); // (taken back once only)
	} else if (strcmp(name, "changed") == 0) { // the line and the speed changed in the Dock, while the game runs
		look();
		EXPECT(btn[2] && !btn[0]);
		side.line = "a=x,x=a";
		look();
		EXPECT(btn[2] && !btn[0]); // (the Runtime says when to look again)
		xrc_env_gen++;
		look();
		EXPECT(btn[0] && !btn[2]);
		whiterecomp_pick_speed(400); // (no button for it: at once)
		EXPECT(xrc_boost_speed == 400);
		whiterecomp_pick_speed(100);
		EXPECT(xrc_boost_speed == 100);
		side.line = "speed=k98";
		xrc_env_gen++;
		look();
		EXPECT(btn[2] && !btn[0]);
		whiterecomp_pick_speed(300); // (with one, once it is pressed)
		EXPECT(xrc_boost_speed == 100);
		press_once();
		EXPECT(xrc_boost_speed == 300);
		whiterecomp_pick_speed(150); // (on: at once)
		EXPECT(xrc_boost_speed == 150);
		key(C, 306, DOWN);
		look();
		EXPECT(xrc_boost_speed == 100);
		side.line = ""; // (all back to the usual buttons, with one of them held)
		xrc_env_gen++;
		look();
		EXPECT(btn[2] && !btn[0] && key(C, 306, DOWN) == C);
		EXPECT(xrc_boost_speed == 150); // (and the speed picked counts without its button)
	} else if (strcmp(name, "picked_early") == 0) { // before the game took its options' speed back
		side.line = "speed=k98";
		side.speed_line = "4";
		look();
		xrc_boost_speed = 400;
		whiterecomp_pick_speed(200);
		EXPECT(xrc_boost_speed == 100);
		press_once();
		EXPECT(xrc_boost_speed == 200);
	} else if (strcmp(name, "always") == 0) { // without a button for it, the speed picked stays
		side.line = "turbo_a=k98";
		side.speed_line = "4";
		xrc_boost_speed = 400;
		look();
		EXPECT(xrc_boost_speed == 400);
	} else if (strcmp(name, "boosters") == 0) { // (ovr_game.c: 2 stats, 4 gil, 8 one-hit, 16 CP, 32 its multiplier, 64 drops)
		side.line = "stats=a,gil=b,one_hit=y,cp=lb,cpx=k98,drops=rt,a=none";
		look();
		EXPECT(xrc_boost_press == 0);
		static const int buttons[] = {0, 1, 3, 9};
		for (int i = 0; i < 4; i++) {
			side.btn[buttons[i]] = 1;
			look(); look();
			EXPECT(xrc_boost_press == 2u << i);
			xrc_boost_press = 0;
			look();
			EXPECT(xrc_boost_press == 0); // (once a press)
		}
		EXPECT(!btn[0]);
		press_once();
		EXPECT(xrc_boost_press == 32);
		side.axis[5] = 32767;
		look();
		EXPECT(xrc_boost_press == (32 | 64));
	} else if (strcmp(name, "metrics") == 0) { // the App is told of each press once; a booster off or on is no matter
		side.line = "metrics=k98";
		side.boosters = 0;
		look();
		EXPECT(side.metrics == 0);
		press_once();
		EXPECT(side.metrics == 1);
		key(C, 306, DOWN);
		for (int i = 0; i < 200; i++, side.ms += 16) look(); // (held for three seconds)
		EXPECT(side.metrics == 2);
		EXPECT(!btn[0] && btn[2] && btn[14]); // (nothing of it for the game)
		key(C, 306, UP);
		look();
		side.menu_open = 1;
		press_once();
		EXPECT(side.metrics == 2);
		side.menu_open = 0;
		side.dock = 1;
		press_once();
		EXPECT(side.metrics == 2);
		key(C, 306, DOWN);
		look();
		side.dock = 0;
		look(); look(); // (still held as the Dock closes)
		EXPECT(side.metrics == 2);
		key(C, 306, UP);
		look();
		press_once();
		EXPECT(side.metrics == 3);
		side.line = "y=none,metrics=y"; // (on a usual button, which the game then doesn't get)
		xrc_env_gen++;
		side.btn[3] = 1;
		look();
		EXPECT(side.metrics == 4 && !btn[3]);
		side.dock = 1;
		look();
		side.dock = 0;
		look(); // (a usual one held through the Dock)
		EXPECT(side.metrics == 4 && !btn[3]);
		side.btn[3] = 0;
		look();
		side.btn[3] = 1;
		look();
		EXPECT(side.metrics == 5);
	} else if (strcmp(name, "unknown") == 0) { // a name this hook doesn't have, as an older one finds "metrics": passed over
		side.line = "later=k98";
		look();
		EXPECT(key(C, 306, DOWN) == C && btn[2] && btn[14]);
		side.line = "y=none,later=y";
		xrc_env_gen++;
		side.btn[3] = 1;
		look();
		EXPECT(!btn[3] && btn[2] && side.metrics == 0 && xrc_boost_press == 0);
	} else {
		EXPECT(!"a case of this test");
	}
	puts(failures == 0 ? "ok" : "FAILED");
	return failures != 0;
}
#endif
