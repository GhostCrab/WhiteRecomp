// SPDX-License-Identifier: GPL-3.0-or-later
// The game's side of the Companion on a second screen (ticket 52): linked into the game by the Build
// (device-checks/game_build.sh, or the App's own Build later). The Companion itself is the App's (app/.../CompanionScreen.java).
// This file answers what its switches ask of the game, by GameActivity's native methods: turbo pressed or not, the speed the
// game runs at, and a tap on the speed switch. The work is buttons.c's, which has turbo and the boosters' switches.
//
// dock.c starts this file with the Dock. A game library Built without it lacks the methods, and the App says that a new Build is
// needed. Its test is buttons.c's (device-checks/buttons-check.sh --hook).
#include <jni.h>

// ---- the other hooks'
void whiterecomp_hold_turbo(int on); // (buttons.c, as the next two)
int whiterecomp_speed(void);
void whiterecomp_switch_speed(void);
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

void whiterecomp_companion_start(JNIEnv *env, jclass activity) {
	static const JNINativeMethod methods[] = {
		{"companionTurbo", "(Z)V", (void *)turbo},
		{"companionSpeed", "()I", (void *)speed},
		{"companionSwitchSpeed", "()V", (void *)switch_speed},
	};
	(*env)->RegisterNatives(env, activity, methods, sizeof methods / sizeof methods[0]);
	if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env); // (an App without them: left pending, the next JNI call would abort)
}
