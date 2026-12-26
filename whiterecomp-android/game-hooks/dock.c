// SPDX-License-Identifier: GPL-3.0-or-later
// The game's side of the Dock (ticket 13): linked into the game by the Build (device-checks/game_build.sh, or the App's own
// Build later). The Dock itself is the App's (app/.../DockDrawer.java), a window over the game's. This file opens it, keeps the
// controller from the game meanwhile, and does what the Dock is asked: hold the game, quit. It also tells the App of a press for
// the Metrics display, for buttons.c. Its options are options.c's, its frame numbers frames.c's and the Companion's switches
// companion.c's, all of which this file starts.
//
// The stub loader (app/src/main/jni/game_loader.c) calls whiterecomp_dock_start before the game starts. From then on:
//   - Every way into the Runtime's menu goes through xrc_menu_show: Start + Select (or XRC_MENU_COMBO's pair) from
//     xrc_android.c, the on-screen options button from xrc_touch.c. -Wl,--wrap sends those calls here, and they open the Dock
//     instead. A keyboard's F1 opens it inside xrc_menu.c, so xrc_menu_key is wrapped too. The menu can't be opened any more: the
//     App's options replace it (the owner's choice, ticket 25), and nobody but the App writes ff13.cfg while the game runs
//   - AInputQueue_getEvent, with which the NativeActivity glue takes each key and touch, is wrapped too: a finger that goes
//     down at the screen's right edge is the Dock's, and opens it by moving inwards. No window waits at the edge for it,
//     which Android would have to draw with every frame
//   - A button held as the Dock closes would press something in the game: Android goes on repeating its press, and a
//     D-pad or trigger that is an axis shows in the next event. So the game gets no repeats of a controller's, which the
//     Runtime would take for new presses, and no axes until those have been let go once
//   - buttons.c, through which the game reads its controller, asks here first (whiterecomp_dock_takes): while the Dock is open
//     nothing is pressed for the game, and Start or Select alone reach it 150 ms late. The first of the two to go
//     down would otherwise do its own work in the game before the second one opens the Dock: Start skipped the opening movie
// Holding the game: the main thread waits where it hands over a frame (xrc_android_frame), and the sound's mixer where it asks
// how much is still to be played (host_audio_queued_ms), with AAudio given silence and nothing taken meanwhile, so the sound
// goes on where it stopped. The game's clocks stand still too (xrc_bench_time). When the
// window goes (Home), the Runtime needs a frame to let go of it, and ends the game after 3 s without: the hold is lifted for
// that, and for the first frames on the next window, or the screen would stay black.
//
// A game library Built without this file has no whiterecomp_dock_start: no Dock, and the menu opens as Upstream has it.
// Checked on a device by device-checks/dock-check.sh. The Runtime's touchpoints: docs/upstream-touchpoints.md, "Dock".
#include <aaudio/AAudio.h>
#include <android/configuration.h>
#include <android/input.h>
#include <android/native_activity.h>
#include <android/native_window.h>
#include <jni.h>
#include <pthread.h>
#include <stdatomic.h>
#include <stdio.h>
#include <string.h>
#include <time.h>

// ---- the Runtime's
typedef struct HostAudio HostAudio;
void *xrc_android_window(void);
void xrc_exit_now(int code);
void __real_xrc_exit_now(int code);
void __wrap_xrc_exit_now(int code);
void __real_xrc_menu_show(int on);
void __wrap_xrc_menu_show(int on);
int __real_xrc_menu_key(int scancode, int down, int repeat);
int __wrap_xrc_menu_key(int scancode, int down, int repeat);
void __real_xrc_android_frame(void);
void __wrap_xrc_android_frame(void);
unsigned __real_host_audio_queued_ms(HostAudio *out);
unsigned __wrap_host_audio_queued_ms(HostAudio *out);
int __real_xrc_vk_window_lost(int timeout_ms);
int __wrap_xrc_vk_window_lost(int timeout_ms);
unsigned long long __real_xrc_bench_time(unsigned long long real);
unsigned long long __wrap_xrc_bench_time(unsigned long long real);
int __real_xrc_bench_on(void);
int __wrap_xrc_bench_on(void);
void __real_xrc_vk_window_new(void);
void __wrap_xrc_vk_window_new(void);
// ---- Android's
int32_t __real_AInputQueue_getEvent(AInputQueue *queue, AInputEvent **event);
int32_t __wrap_AInputQueue_getEvent(AInputQueue *queue, AInputEvent **event);
void __real_AAudioStreamBuilder_setDataCallback(AAudioStreamBuilder *builder, AAudioStream_dataCallback callback, void *data);
void __wrap_AAudioStreamBuilder_setDataCallback(AAudioStreamBuilder *builder, AAudioStream_dataCallback callback, void *data);

enum { BUTTONS = 15, SELECT = 4, START = 6 }; // (the Runtime's numbering, SDL's)
int whiterecomp_dock_takes(unsigned char btn[BUTTONS], long long now_ms); // (for buttons.c, as the next)
void whiterecomp_metrics_pressed(void);
int whiterecomp_options_start(JNIEnv *env, jclass activity); // (options.c's, as the next)
void whiterecomp_options_frame(void);
long long whiterecomp_played_100ns(void); // (for frames.c, whose the next two are)
void whiterecomp_frames_start(JNIEnv *env, jclass activity);
void whiterecomp_companion_start(JNIEnv *env, jclass activity); // (companion.c's)
void whiterecomp_state_start(JNIEnv *env, jclass activity); // (game_state.c's)
void whiterecomp_frames_frame(void);

static JavaVM *vm; // (NULL: no Dock)
static atomic_int dock_open; // (from the moment it is asked for until the App says that it is closed)
static atomic_int axes_held; // (the D-pad or a trigger, at the last event of a controller that has them as axes)
static atomic_int axes_wait; // (they were held as the Dock closed)

// ---- the controller as the game reads it

enum { WAIT_MS = 150, SHOWN_MS = 60 }; // (for the second button; and a press that was let go before that: a few of the game's looks)

static int shown_late(int down, long long now, atomic_llong *since, atomic_llong *until) {
	long long from = atomic_load(since);
	if (down) {
		if (from == 0) atomic_store(since, from = now);
		return now - from >= WAIT_MS;
	}
	if (from != 0) {
		if (now - from < WAIT_MS) atomic_store(until, now + SHOWN_MS);
		atomic_store(since, 0);
	}
	return now < atomic_load(until);
}

// 1: the Dock has the controller, and the game gets nothing. Else btn (may be NULL), as the controller has it, is made what the game gets
int whiterecomp_dock_takes(unsigned char btn[BUTTONS], long long now_ms) {
	static atomic_llong since[2], until[2]; // (Start's and Select's)
	if (atomic_load(&dock_open)) {
		for (int i = 0; i < 2; i++) {
			atomic_store(&since[i], 0);
			atomic_store(&until[i], 0);
		}
		return 1;
	}
	if (btn != NULL && vm != NULL) {
		btn[START] = (unsigned char)shown_late(btn[START], now_ms, &since[0], &until[0]);
		btn[SELECT] = (unsigned char)shown_late(btn[SELECT], now_ms, &since[1], &until[1]);
	}
	return 0;
}

// ---- the App's side: GameActivity
static jobject activity;
static jmethodID open_dock; // openDock(boolean byTouch, boolean axesHeld)
static jmethodID step_metrics; // stepMetrics(); NULL in an App that has none
static int edge, swipe; // (px: how near the edge a finger has to go down, and how far it has to move)

// A call into GameActivity from whichever of the game's threads is here. NULL: no way to; else called() follows the call
static JNIEnv *calling(int *attached) {
	JNIEnv *env = NULL;
	*attached = 0;
	if ((*vm)->GetEnv(vm, (void **)&env, JNI_VERSION_1_6) == JNI_OK) return env;
	if ((*vm)->AttachCurrentThread(vm, &env, NULL) != JNI_OK) return NULL;
	*attached = 1;
	return env;
}
static int called(JNIEnv *env, int attached) { // 0: the call threw
	int threw = (*env)->ExceptionCheck(env);
	if (threw) {
		(*env)->ExceptionDescribe(env);
		(*env)->ExceptionClear(env);
	}
	if (attached) (*vm)->DetachCurrentThread(vm);
	return !threw;
}

static void ask_for_dock(int by_touch) {
	int attached;
	if (atomic_exchange(&dock_open, 1)) return; // (asked for already)
	JNIEnv *env = calling(&attached);
	if (env == NULL) {
		atomic_store(&dock_open, 0);
		return;
	}
	(*env)->CallVoidMethod(env, activity, open_dock, (jboolean)(by_touch != 0), (jboolean)(atomic_load(&axes_held) != 0));
	if (!called(env, attached)) atomic_store(&dock_open, 0);
}

void whiterecomp_metrics_pressed(void) {
	int attached;
	if (vm == NULL || step_metrics == NULL) return;
	JNIEnv *env = calling(&attached);
	if (env == NULL) return;
	(*env)->CallVoidMethod(env, activity, step_metrics);
	called(env, attached);
}

// ---- the ways into the Runtime's menu

void __wrap_xrc_menu_show(int on) {
	if (on && vm != NULL) ask_for_dock(0);
	else __real_xrc_menu_show(on);
}

int __wrap_xrc_menu_key(int scancode, int down, int repeat) {
	enum { F1 = 58 }; // (SDL's number)
	if (vm == NULL || scancode != F1) return __real_xrc_menu_key(scancode, down, repeat);
	if (down && !repeat) ask_for_dock(0);
	return 1; // (taken: the game gets no F1 from the Runtime's menu either)
}

// ---- keys and touches, before the game sees them

// A finger from the right edge. The first finger's whole touch is the Dock's (1), also when it never moves far enough. One that comes
// down beside others opens it too, but Android has them all in one event, so the game gets those until the Dock is there
static int from_edge(const AInputEvent *event) {
	static int finger = -1, whole, asked; // (the finger followed, by Android's number for it; whether it came first)
	static float from_x, from_y;
	int action = AMotionEvent_getAction(event), what = action & AMOTION_EVENT_ACTION_MASK;
	if (what == AMOTION_EVENT_ACTION_DOWN) finger = -1;
	if (finger < 0 && (what == AMOTION_EVENT_ACTION_DOWN || what == AMOTION_EVENT_ACTION_POINTER_DOWN)) {
		size_t which = (size_t)((action & AMOTION_EVENT_ACTION_POINTER_INDEX_MASK) >> AMOTION_EVENT_ACTION_POINTER_INDEX_SHIFT);
		ANativeWindow *window = xrc_android_window();
		from_x = AMotionEvent_getX(event, which);
		from_y = AMotionEvent_getY(event, which);
		if (window == NULL || from_x < (float)(ANativeWindow_getWidth(window) - edge)) return 0;
		finger = AMotionEvent_getPointerId(event, which);
		whole = what == AMOTION_EVENT_ACTION_DOWN;
		asked = 0;
		return whole;
	}
	if (finger < 0) return 0;
	for (size_t i = 0; what == AMOTION_EVENT_ACTION_MOVE && !asked && i < AMotionEvent_getPointerCount(event); i++) {
		if (AMotionEvent_getPointerId(event, i) != finger) continue;
		float inwards = from_x - AMotionEvent_getX(event, i), along = AMotionEvent_getY(event, i) - from_y;
		if (inwards < (float)swipe || inwards <= along || inwards <= -along) continue;
		asked = 1;
		ask_for_dock(1);
	}
	int mine = whole;
	if (what == AMOTION_EVENT_ACTION_UP || what == AMOTION_EVENT_ACTION_CANCEL) finger = -1;
	return mine;
}

static int pushed(const AInputEvent *event, int32_t axis) {
	float value = AMotionEvent_getAxisValue(event, axis, 0);
	return value > 0.3f || value < -0.3f;
}
static int pulled(const AInputEvent *event, int32_t axis) { // (a trigger: one that nobody touches is at 0, or at -1)
	return AMotionEvent_getAxisValue(event, axis, 0) > 0.3f;
}

// The game's sticks and triggers wait until what was held as the Dock closed has been let go
static int still_held(const AInputEvent *event) {
	int held = pushed(event, AMOTION_EVENT_AXIS_HAT_X) || pushed(event, AMOTION_EVENT_AXIS_HAT_Y)
			|| pulled(event, AMOTION_EVENT_AXIS_LTRIGGER) || pulled(event, AMOTION_EVENT_AXIS_RTRIGGER)
			|| pulled(event, AMOTION_EVENT_AXIS_BRAKE) || pulled(event, AMOTION_EVENT_AXIS_GAS);
	atomic_store(&axes_held, held);
	if (!held) atomic_store(&axes_wait, 0);
	return atomic_load(&axes_wait);
}

// A controller's, by its key too: some handhelds report their own buttons as a keyboard's
static int is_button(int32_t key, int32_t source) {
	if (key == AKEYCODE_VOLUME_UP || key == AKEYCODE_VOLUME_DOWN) return 0; // (on a controller too: held, they go on turning the volume)
	return (source & AINPUT_SOURCE_GAMEPAD) == AINPUT_SOURCE_GAMEPAD || (source & AINPUT_SOURCE_JOYSTICK) == AINPUT_SOURCE_JOYSTICK
			|| (key >= AKEYCODE_BUTTON_A && key <= AKEYCODE_BUTTON_MODE) || (key >= AKEYCODE_BUTTON_1 && key <= AKEYCODE_BUTTON_16)
			|| (key >= AKEYCODE_DPAD_UP && key <= AKEYCODE_DPAD_RIGHT) || key == AKEYCODE_BACK || key == AKEYCODE_MENU;
}

static int not_the_games(const AInputEvent *event) {
	int32_t source = AInputEvent_getSource(event);
	if (AInputEvent_getType(event) == AINPUT_EVENT_TYPE_KEY)
		return AKeyEvent_getAction(event) == AKEY_EVENT_ACTION_DOWN && AKeyEvent_getRepeatCount(event) > 0 && is_button(AKeyEvent_getKeyCode(event), source);
	if ((source & AINPUT_SOURCE_JOYSTICK) == AINPUT_SOURCE_JOYSTICK) return still_held(event);
	return (source & AINPUT_SOURCE_TOUCHSCREEN) == AINPUT_SOURCE_TOUCHSCREEN && from_edge(event);
}

int32_t __wrap_AInputQueue_getEvent(AInputQueue *queue, AInputEvent **event) {
	for (;;) {
		int32_t got = __real_AInputQueue_getEvent(queue, event);
		if (got < 0 || vm == NULL || !not_the_games(*event)) return got;
		AInputQueue_finishEvent(queue, *event, 1);
	}
}

// ---- the game held

static pthread_mutex_t hold_lock = PTHREAD_MUTEX_INITIALIZER;
static pthread_cond_t hold_change = PTHREAD_COND_INITIALIZER;
static atomic_int hold;  // (the Player's Pause)
static int window_going; // (under hold_lock, as the next)
static int free_frames;  // (this many go on all the same)
enum { FRAMES_FOR_A_WINDOW = 3 }; // (one makes the picture's surface, one is shown, and one to spare)

// The game's clocks leave out the time it is held. The movies' player goes by them: with the held time in them, a
// movie's sound broke off for half a second after a pause. The Runtime has the game's performance counter in xrc_bench_time's
// hands, in 100 ns; its other two clocks (timeGetTime, GetTickCount) read that counter when xrc_bench_on says that a benchmark
// steps it, and nothing else in the game asks that (a test tool of the Runtime's does). So it says so from the start: a change on the way would be a jump
static atomic_llong left_out, held_since; // (held_since: 0 while the clocks run)

static long long now_100ns(void) {
	struct timespec t;
	clock_gettime(CLOCK_MONOTONIC, &t);
	return (long long)t.tv_sec * 10000000 + t.tv_nsec / 100;
}

long long whiterecomp_played_100ns(void) { // (the same clock, from another start, which can be back for a moment as a hold ends)
	long long since = atomic_load(&held_since), out = atomic_load(&left_out); // (in this order: see changed)
	return (since != 0 ? since : now_100ns()) - out;
}

unsigned long long __wrap_xrc_bench_time(unsigned long long real) {
	static atomic_llong last;
	long long since = atomic_load(&held_since), out = atomic_load(&left_out); // (in this order: see changed)
	if (since != 0) out += now_100ns() - since;
	long long time = (long long)__real_xrc_bench_time(real) - out, before = atomic_load(&last);
	while (time > before && !atomic_compare_exchange_weak(&last, &before, time)) {}
	return (unsigned long long)(time > before ? time : before); // (never back, not even by the moment between two readings)
}

static int stands_still(void) { return atomic_load(&hold) && !window_going && free_frames == 0; } // (under hold_lock)

// After every change of those three, under hold_lock. The clocks go by the hold itself, not by where the main thread waits: after
// Home it can be waiting for the mixer's thread to let go of the game's lock instead
static void changed(void) {
	long long since = atomic_load(&held_since);
	if (stands_still() && since == 0) atomic_store(&held_since, now_100ns());
	if (!stands_still() && since != 0) { // (in this order, the reverse of the reading: a clock read in between leaves the pause out twice, for a
		// moment, and stays where it was. The other way round it would jump ahead by the whole pause)
		atomic_fetch_add(&left_out, now_100ns() - since);
		atomic_store(&held_since, 0);
	}
	pthread_cond_broadcast(&hold_change);
}

int __wrap_xrc_bench_on(void) { return vm != NULL || __real_xrc_bench_on(); }

static void wait_while_held(int frame) {
	if (!atomic_load(&hold)) return;
	pthread_mutex_lock(&hold_lock);
	while (stands_still()) pthread_cond_wait(&hold_change, &hold_lock);
	if (frame && free_frames > 0) {
		free_frames--;
		changed();
	}
	pthread_mutex_unlock(&hold_lock);
}

static void set_hold(int on) {
	pthread_mutex_lock(&hold_lock);
	atomic_store(&hold, on);
	free_frames = 0;
	changed();
	pthread_mutex_unlock(&hold_lock);
}

void __wrap_xrc_android_frame(void) {
	wait_while_held(1);
	whiterecomp_frames_frame(); // (after the hold, whose time its clock leaves out)
	whiterecomp_options_frame();
	__real_xrc_android_frame();
}

unsigned __wrap_host_audio_queued_ms(HostAudio *out) {
	wait_while_held(0);
	return __real_host_audio_queued_ms(out);
}

static void set_window_going(int on) {
	pthread_mutex_lock(&hold_lock);
	window_going = on;
	changed();
	pthread_mutex_unlock(&hold_lock);
}

int __wrap_xrc_vk_window_lost(int timeout_ms) {
	set_window_going(1);
	int let_go = __real_xrc_vk_window_lost(timeout_ms);
	set_window_going(0);
	return let_go;
}

void __wrap_xrc_vk_window_new(void) {
	__real_xrc_vk_window_new();
	pthread_mutex_lock(&hold_lock);
	if (atomic_load(&hold)) free_frames = FRAMES_FOR_A_WINDOW;
	changed();
	pthread_mutex_unlock(&hold_lock);
}

// The Runtime gives every stream the same callback, each with data of its own
static _Atomic(AAudioStream_dataCallback) take_sound;

static aaudio_data_callback_result_t give_sound(AAudioStream *stream, void *data, void *audio, int32_t frames) {
	if (!atomic_load(&hold)) return atomic_load(&take_sound)(stream, data, audio, frames);
	memset(audio, 0, (size_t)frames * (size_t)AAudioStream_getChannelCount(stream) * sizeof(int16_t)); // (the Runtime's streams are 16-bit)
	return AAUDIO_CALLBACK_RESULT_CONTINUE;
}

void __wrap_AAudioStreamBuilder_setDataCallback(AAudioStreamBuilder *builder, AAudioStream_dataCallback callback, void *data) {
	atomic_store(&take_sound, callback);
	__real_AAudioStreamBuilder_setDataCallback(builder, give_sound, data);
}

// ---- what the Dock asks for: GameActivity's native methods, on Android's main thread

static void JNICALL take_input(JNIEnv *env, jobject self, jboolean held) {
	(void)env;
	(void)self;
	atomic_store(&axes_held, held);
	atomic_store(&axes_wait, held);
	atomic_store(&dock_open, 0);
}

static void JNICALL hold_game(JNIEnv *env, jobject self, jboolean on) {
	(void)env;
	(void)self;
	// (stderr is the Runtime's log, ff13.log)
	fprintf(stderr, "whiterecomp: dock: the game %s\n", on ? "is held" : "goes on");
	set_hold(on);
}

// A fatal error of the graphics ends the game through here since v0.0.44, with 3 and the Activity closed first. The App takes a closed
// Activity for a game that was left, and 3 for a crash that came after that, so it would say nothing (the core's LastGame). A crash that
// the Runtime catches ends with 3 by another way, with the Activity open. So this one says what it is: any other number is an error
enum { CAUGHT_CRASH = 3, FATAL_ERROR = 4 };
void __wrap_xrc_exit_now(int code) { __real_xrc_exit_now(code == CAUGHT_CRASH ? FATAL_ERROR : code); }

static void *end_game(void *unused) {
	(void)unused;
	xrc_exit_now(0); // (as the menu's QUIT GAME: the sound stops, the Activity closes, the process ends)
	return NULL;
}

static void JNICALL quit_game(JNIEnv *env, jobject self) {
	(void)env;
	(void)self;
	pthread_t thread;
	fprintf(stderr, "whiterecomp: dock: the game ends\n");
	set_hold(0); // (what runs at the end may wait for the game's threads)
	if (pthread_create(&thread, NULL, end_game, NULL) == 0) pthread_detach(thread); // (it takes a while, which Android's main thread mustn't)
	else end_game(NULL);
}

// The Companion's "Options" (app/.../CompanionScreen.java): the Dock is asked for as by a finger, so the buttons are kept from
// the game from this moment on
static void JNICALL ask_from_app(JNIEnv *env, jobject self) {
	(void)env;
	(void)self;
	if (vm != NULL) ask_for_dock(1);
}

// Called by the stub loader, by this name: keep both in step
__attribute__((visibility("default"))) void whiterecomp_dock_start(ANativeActivity *from);
void whiterecomp_dock_start(ANativeActivity *from) {
	static const JNINativeMethod methods[] = {
		{"takeInput", "(Z)V", (void *)take_input},
		{"hold", "(Z)V", (void *)hold_game},
		{"quit", "()V", (void *)quit_game},
	};
	JNIEnv *env = from->env;
	jclass game_activity = (*env)->GetObjectClass(env, from->clazz);
	open_dock = (*env)->GetMethodID(env, game_activity, "openDock", "(ZZ)V");
	int ok = open_dock != NULL && (*env)->RegisterNatives(env, game_activity, methods, sizeof methods / sizeof methods[0]) == JNI_OK;
	if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env); // (left pending, the next JNI call would abort)
	ok = ok && whiterecomp_options_start(env, game_activity);
	if (ok) {
		step_metrics = (*env)->GetMethodID(env, game_activity, "stepMetrics", "()V");
		if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env);
	}
	if (ok) whiterecomp_frames_start(env, game_activity); // (an App that doesn't know it has the Dock all the same)
	if (ok) whiterecomp_companion_start(env, game_activity); // (likewise)
	if (ok) whiterecomp_state_start(env, game_activity); // (likewise)
	if (ok) { // (likewise)
		static const JNINativeMethod ask[] = {{"askForDock", "()V", (void *)ask_from_app}};
		(*env)->RegisterNatives(env, game_activity, ask, 1);
		if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env);
	}
	(*env)->DeleteLocalRef(env, game_activity);
	if (!ok) return; // (an App without the Dock, or without its options: the menu opens as before)
	int32_t density = ACONFIGURATION_DENSITY_MEDIUM;
	AConfiguration *configuration = AConfiguration_new();
	AConfiguration_fromAssetManager(configuration, from->assetManager);
	int32_t dpi = AConfiguration_getDensity(configuration);
	AConfiguration_delete(configuration);
	if (dpi > 0 && dpi < ACONFIGURATION_DENSITY_ANY) density = dpi;
	edge = 16 * density / ACONFIGURATION_DENSITY_MEDIUM;
	swipe = 32 * density / ACONFIGURATION_DENSITY_MEDIUM;
	activity = from->clazz; // (NativeActivity's own global reference, which lives as long as it does)
	vm = from->vm;
}
