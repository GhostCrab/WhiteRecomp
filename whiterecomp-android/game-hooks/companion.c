// SPDX-License-Identifier: GPL-3.0-or-later
// The game's side of the Companion on a second screen (ticket 52): linked into the game by the Build
// (device-checks/game_build.sh, or the App's own Build later). The Companion itself is the App's (app/.../CompanionScreen.java).
// This file answers what its switches ask of the game, by GameActivity's native methods: turbo pressed or not, the speed the
// game runs at, a tap on the speed switch and the speed picked for it, and whether a film cutscene plays, during which the
// Companion is dimmed. The work is buttons.c's, which has turbo and the boosters' switches; the film's sign is the Runtime's own.
//
// A film: the Runtime notes the time of every per-frame call into a movie's player (xrc_movie_frame_us, 0 once it is closed).
// A scene that the game's engine plays has no such sign (ticket 53).
//
// dock.c starts this file with the Dock. A game library Built without it lacks the methods, and the App says that a new Build is
// needed. Its test is buttons.c's (device-checks/buttons-check.sh --hook).
#include <jni.h>

// ---- the Runtime's
extern volatile unsigned long long xrc_movie_frame_us; // (hle_d3d9.c: xrc_movie_mark)
unsigned long long xrc_now_us(void);
// ---- the other hooks'
void whiterecomp_hold_turbo(int on); // (buttons.c, as the next two)
int whiterecomp_speed(void);
void whiterecomp_switch_speed(void);
void whiterecomp_use_speed(int hundredths);
int whiterecomp_film(void); // (not static: for the test)
void whiterecomp_companion_start(JNIEnv *env, jclass activity); // (for dock.c)

static void JNICALL turbo(JNIEnv *env, jobject self, jboolean on) {
	(void)env;
	(void)self;
	whiterecomp_hold_turbo(on != JNI_FALSE);
}

static jint JNICALL speed(JNIEnv *env, jobject self) {
	(void)env;
	(void)self;
	return whiterecomp_speed();
}

static void JNICALL switch_speed(JNIEnv *env, jobject self) {
	(void)env;
	(void)self;
	whiterecomp_switch_speed();
}

// A movie's player asks for a frame many times a second; half a second without one, and there is no film
int whiterecomp_film(void) {
	unsigned long long at = __atomic_load_n(&xrc_movie_frame_us, __ATOMIC_ACQUIRE);
	return at != 0 && xrc_now_us() < at + 500000;
}

static jboolean JNICALL film(JNIEnv *env, jobject self) {
	(void)env;
	(void)self;
	return whiterecomp_film() ? JNI_TRUE : JNI_FALSE;
}

static void JNICALL use_speed(JNIEnv *env, jobject self, jint hundredths) {
	(void)env;
	(void)self;
	whiterecomp_use_speed(hundredths);
}

void whiterecomp_companion_start(JNIEnv *env, jclass activity) {
	static const JNINativeMethod methods[] = {
		{"companionTurbo", "(Z)V", (void *)turbo},
		{"companionSpeed", "()I", (void *)speed},
		{"companionSwitchSpeed", "()V", (void *)switch_speed},
		{"companionUseSpeed", "(I)V", (void *)use_speed},
		{"companionFilm", "()Z", (void *)film},
	};
	(*env)->RegisterNatives(env, activity, methods, sizeof methods / sizeof methods[0]);
	if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env); // (an App without them: left pending, the next JNI call would abort)
}
