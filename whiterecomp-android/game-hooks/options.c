// SPDX-License-Identifier: GPL-3.0-or-later
// The options changed while the game runs (ticket 25): linked into the game by the Build (device-checks/game_build.sh, or the
// App's own Build later). The Dock's options page (the App's core, PlayingOptions.java) saves a change in ff13.cfg by itself and
// gives it to this file by its key and value, as the file has them. Which options the running game takes is the core's to know.
//
// Most need no more than what the Runtime's own menu does for them (change in xrc_menu.c): xrc_setenv, after which the
// game's code looks at its options again (XRC_ENV_CHANGED, xrc_env.h). These need more:
//   - the minimap's shape and the HUD's layout: a function each, which that menu calls too
//   - the on-screen buttons: the Runtime looks at XRC_TOUCH as it starts alone (xrc_touch_init), so that is done again here
//   - the game speed: buttons.c's, which has a button for it
//   - the other boosters: the game (ovr_game.c) keeps their states to itself, takes presses that switch each on to its next
//     one, once a frame, and then writes all of them into the note at the top left (xrc_osd_show). So a note is read here,
//     through -Wl,--wrap, and each booster is pressed, a frame at a time, until it has the state picked
//   - Boosters itself: the game asks once whether they are on (xrc_boost_on) and never looks at a press if not. So it hears yes at
//     first, whatever ff13.cfg says, and everybody after that hears what the option says now
//
// dock.c starts this file with the Dock, and a library Built without it leaves the Dock with the Runtime's menu. Checked on a
// device by device-checks/dock-check.sh. The Runtime's touchpoints: docs/upstream-touchpoints.md, "Dock: the options".
#include <jni.h>
#include <stdatomic.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

// ---- the Runtime's
const char *xrc_getenv_str(const char *name);
int xrc_setenv(const char *name, const char *value, int overwrite);
extern unsigned xrc_env_gen; // (goes up with every value changed)
void xrc_minimap_apply(void);
void xrc_uw_hud_apply(void);
void xrc_touch_cancel(void);
void xrc_touch_show(int on);
void xrc_touch_init(void);
int xrc_airship_can_return(void);
void xrc_airship_return(void);
extern unsigned xrc_boost_press; // (a bit for each booster to go on by one: taken by the game once a frame)
int __real_xrc_boost_on(void);
int __wrap_xrc_boost_on(void);
void __real_xrc_osd_show(const char *const *lines, int count, int ms);
void __wrap_xrc_osd_show(const char *const *lines, int count, int ms);
// ---- the other hooks'
void whiterecomp_pick_speed(int hundredths);                // (buttons.c)
int whiterecomp_options_start(JNIEnv *env, jclass activity); // (for dock.c, as the next)
void whiterecomp_options_frame(void);

static atomic_int started; // (0: an App without the options page, and all is as Upstream has it)

// ---- the boosters

enum { BOOSTERS = 6, STATES = 4, UNKNOWN = -1 };
static const struct {
	const char *key;
	unsigned press;              // (its bit, as ovr_game.c's bst_update takes them)
	const char *states[STATES];  // (as ff13.cfg has them, in the order the presses go through)
	const char *note, *said[STATES]; // (its line in the note, and what that says of each)
} boosters[BOOSTERS] = {
	{"XRC_BOOST_STATS", 2, {"0", "1"}, "MAX STATS ", {"OFF", "ON"}},
	{"XRC_BOOST_GIL", 4, {"0", "1"}, "MAX GIL ", {"OFF", "ON"}},
	{"XRC_BOOST_ONE_HIT", 8, {"0", "1"}, "ONE-HIT KILLS ", {"OFF", "ON"}},
	{"XRC_BOOST_CP", 16, {"0", "1"}, "MAX CP ", {"OFF", "ON"}},
	{"XRC_BOOST_CPX", 32, {"1", "2", "4", "8"}, "CP MULTIPLIER ", {"1X", "2X", "4X", "8X"}},
	{"XRC_BOOST_DROPS", 64, {"default", "common", "rare"}, "ITEM DROPS ", {"DEFAULT", "100% COMMON", "100% RARE"}},
};
static atomic_int heard;            // (the game has written its note once: it took the boosters' presses for its own by then)
static atomic_int now[BOOSTERS];    // (each one's state by the last note)
static atomic_int wanted[BOOSTERS]; // (the state picked, until the game has it: else UNKNOWN)
static atomic_int presses[BOOSTERS], rest[BOOSTERS]; // (how many it took so far; frames to wait for the note after one)
enum { PRESSES_AT_MOST = 6, REST = 30 }; // (more never helps: the game itself keeps some off, in a mod's hard mode)

static int place_of(const char *text, const char *const *in) {
	for (int i = 0; i < STATES && in[i]; i++) if (strcmp(text, in[i]) == 0) return i;
	return UNKNOWN;
}

void __wrap_xrc_osd_show(const char *const *lines, int count, int ms) {
	if (atomic_load(&started) && count > 0 && strcmp(lines[0], "BOOSTERS") == 0) {
		for (int line = 1; line < count; line++) {
			const char *text = lines[line] + (*lines[line] == '+' || *lines[line] == '-');
			for (int i = 0; i < BOOSTERS; i++) {
				size_t length = strlen(boosters[i].note);
				if (strncmp(text, boosters[i].note, length) != 0) continue;
				atomic_store(&now[i], place_of(text + length, boosters[i].said));
				atomic_store(&rest[i], 0);
			}
		}
		atomic_store(&heard, 1);
	}
	__real_xrc_osd_show(lines, count, ms);
}

int __wrap_xrc_boost_on(void) {
	static atomic_uint seen;
	static atomic_int on = UNKNOWN;
	if (!atomic_load(&started)) return __real_xrc_boost_on();
	if (!atomic_load(&heard)) return 1;
	unsigned changes = __atomic_load_n(&xrc_env_gen, __ATOMIC_ACQUIRE);
	if (atomic_load(&on) == UNKNOWN || atomic_load(&seen) != changes) {
		const char *text = xrc_getenv_str("XRC_BOOST");
		atomic_store(&on, text != NULL && text[0] == '1');
		atomic_store(&seen, changes);
	}
	return atomic_load(&on);
}

// Once a frame, on the game's main thread (dock.c)
void whiterecomp_options_frame(void) {
	if (!atomic_load(&started)) return;
	for (int i = 0; i < BOOSTERS; i++) {
		int want = atomic_load(&wanted[i]), has = atomic_load(&now[i]);
		if (want == UNKNOWN || has == UNKNOWN) continue;
		if (want == has) {
			atomic_compare_exchange_strong(&wanted[i], &want, UNKNOWN);
		} else if (!(__atomic_load_n(&xrc_boost_press, __ATOMIC_SEQ_CST) & boosters[i].press)) { // (else the last is still to be taken)
			if (atomic_load(&rest[i]) > 0) {
				atomic_fetch_sub(&rest[i], 1);
			} else if (atomic_fetch_add(&presses[i], 1) < PRESSES_AT_MOST) {
				atomic_store(&rest[i], REST);
				__atomic_fetch_or(&xrc_boost_press, boosters[i].press, __ATOMIC_SEQ_CST);
			} else {
				fprintf(stderr, "whiterecomp: options: the game keeps %s as it is\n", boosters[i].key);
				atomic_store(&wanted[i], UNKNOWN);
			}
		}
	}
}

// ---- what the App asks for: GameActivity's native methods, on Android's main thread

static void set_option(const char *key, const char *value) {
	// (stderr is the Runtime's log, ff13.log)
	fprintf(stderr, "whiterecomp: options: %s=%s\n", key, value);
	xrc_setenv(key, value, 1);
	if (strcmp(key, "XRC_MINIMAP_CIRCLE") == 0) xrc_minimap_apply();
	if (strcmp(key, "XRC_UW_HUD") == 0) xrc_uw_hud_apply();
	if (strcmp(key, "XRC_BOOST_SPEED") == 0) whiterecomp_pick_speed((int)(atof(value) * 100 + 0.5));
	if (strcmp(key, "XRC_BOOST") == 0 && value[0] != '1') whiterecomp_pick_speed(100); // (its button may have it on, which does nothing any more)
	if (strcmp(key, "XRC_TOUCH") == 0) {
		xrc_touch_cancel(); // (what a finger holds)
		if (atoi(value) == 0) xrc_touch_show(0);
		xrc_touch_init(); // (shown again, but for a 0: on Auto until a controller's next press)
	}
	for (int i = 0; i < BOOSTERS; i++) {
		int state = strcmp(key, boosters[i].key) == 0 ? place_of(value, boosters[i].states) : UNKNOWN;
		if (state == UNKNOWN) continue;
		atomic_store(&presses[i], 0);
		atomic_store(&wanted[i], state);
	}
}

static const char *option(const char *key) { // (NULL: unknown)
	for (int i = 0; i < BOOSTERS; i++) {
		if (strcmp(key, boosters[i].key) != 0) continue;
		int state = atomic_load(&wanted[i]);
		if (state == UNKNOWN) state = atomic_load(&now[i]);
		return state == UNKNOWN ? NULL : boosters[i].states[state];
	}
	return xrc_getenv_str(key);
}

static void JNICALL set_option_of(JNIEnv *env, jobject self, jstring key, jstring value) {
	(void)self;
	const char *k = (*env)->GetStringUTFChars(env, key, NULL), *v = (*env)->GetStringUTFChars(env, value, NULL);
	if (k != NULL && v != NULL) set_option(k, v);
	if (v != NULL) (*env)->ReleaseStringUTFChars(env, value, v);
	if (k != NULL) (*env)->ReleaseStringUTFChars(env, key, k);
}

static jstring JNICALL option_of(JNIEnv *env, jobject self, jstring key) {
	(void)self;
	const char *k = (*env)->GetStringUTFChars(env, key, NULL);
	if (k == NULL) return NULL;
	const char *value = option(k);
	(*env)->ReleaseStringUTFChars(env, key, k);
	return value == NULL ? NULL : (*env)->NewStringUTF(env, value);
}

static jboolean JNICALL can_return(JNIEnv *env, jobject self) {
	(void)env;
	(void)self;
	return xrc_airship_can_return() ? JNI_TRUE : JNI_FALSE;
}

static void JNICALL return_now(JNIEnv *env, jobject self) {
	(void)env;
	(void)self;
	fprintf(stderr, "whiterecomp: options: back to Orphan's Cradle\n");
	xrc_airship_return(); // (the game does it once the field is idle)
}

// 1: the App has the page
int whiterecomp_options_start(JNIEnv *env, jclass activity) {
	static const JNINativeMethod methods[] = {
		{"setOption", "(Ljava/lang/String;Ljava/lang/String;)V", (void *)set_option_of},
		{"option", "(Ljava/lang/String;)Ljava/lang/String;", (void *)option_of},
		{"canReturnToCradle", "()Z", (void *)can_return},
		{"returnToCradle", "()V", (void *)return_now},
	};
	for (int i = 0; i < BOOSTERS; i++) {
		atomic_store(&now[i], UNKNOWN);
		atomic_store(&wanted[i], UNKNOWN);
	}
	int ok = (*env)->RegisterNatives(env, activity, methods, sizeof methods / sizeof methods[0]) == JNI_OK;
	if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env);
	atomic_store(&started, ok);
	return ok;
}
