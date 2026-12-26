// SPDX-License-Identifier: GPL-3.0-or-later
// The test of the Dock's hooks (game-hooks/dock.c, options.c, frames.c), run on a device by dock-check.sh --hook. It takes the keys and touches as the
// NativeActivity glue does, hands over frames and asks for the sound as the Runtime does, and is GameActivity to the hook,
// linked with the Build's own --wrap flags, so its calls reach the hook. The Runtime's, Android's and Java's side is played by the
// part of this file before the cases, compiled into an object of its own (-DSTAND_IN: --wrap redirects a call only when
// the function is in another one). Each case is a run of its own, named by the argument. Prints "ok", or each failed line
// and "FAILED".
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
#include <unistd.h>

typedef struct HostAudio HostAudio;
typedef struct { // (what a test's event says; a hat, a trigger or a place on the screen in axis)
	int type, source, action, repeat, key;
	int fingers;     // (0: one, at axis X and Y, by the number 0)
	float axis[48];
	float second[2]; // (the second finger's place, by the number 5)
} Event;
extern struct Side { // (what the stand-ins give, and what reached them)
	Event *events[8];         // the input queue, NULL after the last
	int next_event, finished; // (finished: how many the hook kept for itself)
	atomic_int frames, mixes, sounds, menus, windows_lost;
	int exits, exit_code;
	int asked, by_touch, axes_held; // openDock's calls
	int stepped;              // (stepMetrics' calls)
	int no_dock;              // (an App without openDock)
	JNINativeMethod natives[16];
	int no_options;           // (an App without the options page: its class lacks their methods)
	int no_frames;            // (an App that doesn't know of the frames' numbers)
	jlong frame_times[4];     // (what the App gets of them)
	int no_history;           // (an App that knows of those alone, not of each frame's)
	jlong history[512];       // (each frame's time, as the App gets it)
	int history_count;
	int menu_keys;            // (keys that reached the Runtime's menu)
	const char *keys[8], *values[8]; // (xrc_setenv's)
	int sets, minimaps, huds, touches, touch_cancels, shows, speed, returns;
	AAudioStream_dataCallback callback;
	void *callback_data;
} side;
void whiterecomp_dock_start(ANativeActivity *from);
void whiterecomp_metrics_pressed(void);
int whiterecomp_dock_takes(unsigned char btn[15], long long now_ms);
void xrc_menu_show(int on);
int xrc_menu_key(int scancode, int down, int repeat);
int xrc_boost_on(void);
void xrc_osd_show(const char *const *lines, int count, int ms);
int xrc_setenv(const char *name, const char *value, int overwrite);
extern unsigned xrc_boost_press, xrc_env_gen;
void xrc_android_frame(void);
unsigned host_audio_queued_ms(HostAudio *out);
int xrc_vk_window_lost(int timeout_ms);
void xrc_vk_window_new(void);
unsigned long long xrc_bench_time(unsigned long long real);
int xrc_bench_on(void);
aaudio_data_callback_result_t the_runtimes_callback(AAudioStream *stream, void *data, void *audio, int32_t frames);
extern JNIEnv *const java;
extern ANativeActivity app;

void xrc_exit_now(int code);

#ifdef STAND_IN
struct Side side;
// ---- the Runtime
void *xrc_android_window(void) { return &side; }
unsigned xrc_boost_press, xrc_env_gen;
int xrc_menu_key(int scancode, int down, int repeat) { (void)scancode; (void)down; (void)repeat; side.menu_keys++; return 0; }
int xrc_boost_on(void) { return -7; } // (the Runtime's own, which must not be asked any more)
void xrc_osd_show(const char *const *lines, int count, int ms) { (void)lines; (void)count; (void)ms; side.shows++; }
const char *xrc_getenv_str(const char *name) {
	for (int i = 0; i < side.sets; i++) if (strcmp(side.keys[i], name) == 0) return side.values[i];
	return NULL;
}
int xrc_setenv(const char *name, const char *value, int overwrite) {
	(void)overwrite;
	int i = 0;
	while (i < side.sets && strcmp(side.keys[i], name) != 0) i++;
	if (i == side.sets) side.keys[side.sets++] = strdup(name);
	side.values[i] = strdup(value);
	xrc_env_gen++;
	return 0;
}
void xrc_minimap_apply(void) { side.minimaps++; }
void xrc_uw_hud_apply(void) { side.huds++; }
void xrc_touch_cancel(void) { side.touch_cancels++; }
void xrc_touch_show(int on) { side.touches += on ? 100 : 1; }
void xrc_touch_init(void) { side.touches += 10; }
int xrc_airship_can_return(void) { return side.returns == 0; }
void xrc_airship_return(void) { side.returns++; }
void whiterecomp_pick_speed(int hundredths) { side.speed = hundredths; } // (buttons.c's)
void whiterecomp_companion_start(JNIEnv *env, jclass activity) { (void)env; (void)activity; } // (companion.c's)
void whiterecomp_state_start(JNIEnv *env, jclass activity) { (void)env; (void)activity; } // (game_state.c's)
void xrc_menu_show(int on) { side.menus += on ? 1 : 100; }
void xrc_exit_now(int code) { side.exits++; side.exit_code = code; }
void xrc_android_frame(void) { side.frames++; }
unsigned host_audio_queued_ms(HostAudio *out) {
	(void)out;
	side.mixes++;
	return 57;
}
int xrc_vk_window_lost(int timeout_ms) { // (as the Runtime: a frame has to come by, or the time is up)
	int before = side.frames;
	for (int waited = 0; waited < timeout_ms; waited += 5) {
		if (side.frames > before) {
			side.windows_lost++;
			return 1;
		}
		usleep(5000);
	}
	return 0;
}
void xrc_vk_window_new(void) {}
unsigned long long xrc_bench_time(unsigned long long real) { return real; }
int xrc_bench_on(void) { return 0; }
aaudio_data_callback_result_t the_runtimes_callback(AAudioStream *stream, void *data, void *audio, int32_t frames) {
	(void)stream;
	(void)frames;
	side.sounds++;
	*(short *)audio = *(short *)data;
	return AAUDIO_CALLBACK_RESULT_CONTINUE;
}
// ---- Android
int32_t ANativeWindow_getWidth(ANativeWindow *window) { return window == (ANativeWindow *)&side ? 1280 : -1; }
AConfiguration *AConfiguration_new(void) { return (AConfiguration *)&side; }
void AConfiguration_fromAssetManager(AConfiguration *out, AAssetManager *manager) { (void)out; (void)manager; }
int32_t AConfiguration_getDensity(AConfiguration *config) { (void)config; return 320; } // (the Nova's)
void AConfiguration_delete(AConfiguration *config) { (void)config; }
void AAudioStreamBuilder_setDataCallback(AAudioStreamBuilder *builder, AAudioStream_dataCallback callback, void *data) {
	(void)builder;
	side.callback = callback;
	side.callback_data = data;
}
int32_t AAudioStream_getChannelCount(AAudioStream *stream) { (void)stream; return 2; }
int32_t AInputQueue_getEvent(AInputQueue *queue, AInputEvent **event) {
	(void)queue;
	Event *next = side.events[side.next_event];
	if (next == NULL) return -1;
	side.next_event++;
	*event = (AInputEvent *)next;
	return 0;
}
void AInputQueue_finishEvent(AInputQueue *queue, AInputEvent *event, int handled) { (void)queue; (void)event; side.finished += handled; }
int32_t AInputEvent_getType(const AInputEvent *event) { return ((const Event *)event)->type; }
int32_t AInputEvent_getSource(const AInputEvent *event) { return ((const Event *)event)->source; }
int32_t AKeyEvent_getAction(const AInputEvent *event) { return ((const Event *)event)->action; }
int32_t AKeyEvent_getRepeatCount(const AInputEvent *event) { return ((const Event *)event)->repeat; }
int32_t AMotionEvent_getAction(const AInputEvent *event) { return ((const Event *)event)->action; }
int32_t AKeyEvent_getKeyCode(const AInputEvent *event) { return ((const Event *)event)->key; }
size_t AMotionEvent_getPointerCount(const AInputEvent *event) { return ((const Event *)event)->fingers ? 2 : 1; }
int32_t AMotionEvent_getPointerId(const AInputEvent *event, size_t finger) { (void)event; return finger ? 5 : 0; }
float AMotionEvent_getX(const AInputEvent *event, size_t finger) { return finger ? ((const Event *)event)->second[0] : ((const Event *)event)->axis[AMOTION_EVENT_AXIS_X]; }
float AMotionEvent_getY(const AInputEvent *event, size_t finger) { return finger ? ((const Event *)event)->second[1] : ((const Event *)event)->axis[AMOTION_EVENT_AXIS_Y]; }
float AMotionEvent_getAxisValue(const AInputEvent *event, int32_t axis, size_t finger) { (void)finger; return ((const Event *)event)->axis[axis]; }
// ---- Java
static jclass object_class(JNIEnv *env, jobject object) { (void)env; return object; }
static jmethodID method(JNIEnv *env, jclass class, const char *name, const char *signature) {
	(void)env;
	(void)class;
	if (strcmp(name, "stepMetrics") == 0 && strcmp(signature, "()V") == 0) return side.no_frames ? NULL : (jmethodID)&side.stepped;
	return !side.no_dock && strcmp(name, "openDock") == 0 && strcmp(signature, "(ZZ)V") == 0 ? (jmethodID)&side : NULL;
}
static jint register_natives(JNIEnv *env, jclass class, const JNINativeMethod *methods, jint count) {
	(void)env;
	(void)class;
	if (side.no_options && strcmp(methods[0].name, "setOption") == 0) return JNI_ERR;
	if (side.no_frames && strcmp(methods[0].name, "frameTimes") == 0) return JNI_ERR;
	if ((side.no_frames || side.no_history) && strcmp(methods[0].name, "frameHistory") == 0) return JNI_ERR;
	int have = 0;
	while (side.natives[have].name) have++;
	memcpy(side.natives + have, methods, (size_t)count * sizeof *methods);
	return JNI_OK;
}
static const char *characters(JNIEnv *env, jstring text, jboolean *copy) { (void)env; (void)copy; return (const char *)text; }
static void release(JNIEnv *env, jstring text, const char *chars) { (void)env; (void)text; (void)chars; }
static jstring new_string(JNIEnv *env, const char *text) { (void)env; return (jstring)text; }
static jlongArray new_longs(JNIEnv *env, jsize count) {
	(void)env;
	if (count == 4) return (jlongArray)side.frame_times; // (the history of four frames isn't asked for)
	side.history_count = count;
	return (jlongArray)side.history;
}
static void set_longs(JNIEnv *env, jlongArray array, jsize from, jsize count, const jlong *values) {
	(void)env;
	memcpy((jlong *)array + from, values, (size_t)count * sizeof *values);
}
static void call(JNIEnv *env, jobject object, jmethodID id, ...) {
	(void)env;
	(void)object;
	if (id == (jmethodID)&side.stepped) {
		side.stepped++;
		return;
	}
	va_list arguments;
	va_start(arguments, id);
	side.by_touch = va_arg(arguments, int);
	side.axes_held = va_arg(arguments, int);
	va_end(arguments);
	side.asked++;
}
static jboolean exception(JNIEnv *env) { (void)env; return JNI_FALSE; }
static void delete_ref(JNIEnv *env, jobject object) { (void)env; (void)object; }
static const struct JNINativeInterface functions = {.GetObjectClass = object_class, .GetMethodID = method, .RegisterNatives = register_natives,
	.CallVoidMethod = call, .ExceptionCheck = exception, .DeleteLocalRef = delete_ref,
	.GetStringUTFChars = characters, .ReleaseStringUTFChars = release, .NewStringUTF = new_string,
	.NewLongArray = new_longs, .SetLongArrayRegion = set_longs};
static JNIEnv env_of_java = &functions;
JNIEnv *const java = &env_of_java;
static jint get_env(JavaVM *vm, void **env, jint version) { (void)vm; (void)version; *env = java; return JNI_OK; }
static const struct JNIInvokeInterface machine = {.GetEnv = get_env};
static JavaVM vm_of_java = &machine;
ANativeActivity app = {.vm = &vm_of_java, .env = &env_of_java, .clazz = (jobject)&side};
#else
#define A_STREAM ((AAudioStream *)&side) // (the hook only passes it on)
static int failures;
#define EXPECT(condition) ((condition) ? (void)0 : (void)(failures++, printf("line %d: not so: %s\n", __LINE__, #condition)))
enum { DOWN = AKEY_EVENT_ACTION_DOWN, UP = AKEY_EVENT_ACTION_UP, FINGER = AINPUT_SOURCE_TOUCHSCREEN, PAD = AINPUT_SOURCE_GAMEPAD | AINPUT_SOURCE_KEYBOARD };

static void *native(const char *name) {
	for (int i = 0; i < 16 && side.natives[i].name; i++) if (strcmp(side.natives[i].name, name) == 0) return side.natives[i].fnPtr;
	EXPECT(!"a native method of that name");
	return NULL;
}
static void dock_closed(int axes_held) { ((void (*)(JNIEnv *, jobject, jboolean))native("takeInput"))(java, app.clazz, (jboolean)axes_held); }
static void hold(int on) { ((void (*)(JNIEnv *, jobject, jboolean))native("hold"))(java, app.clazz, (jboolean)on); }

static void set(const char *key, const char *value) {
	((void (*)(JNIEnv *, jobject, jstring, jstring))native("setOption"))(java, app.clazz, (jstring)key, (jstring)value);
}
static int is(const char *key, const char *value) { // (what the game says it has; NULL: unknown)
	const char *has = (const char *)((jstring (*)(JNIEnv *, jobject, jstring))native("option"))(java, app.clazz, (jstring)key);
	return has == NULL || value == NULL ? has == value : strcmp(has, value) == 0;
}
static struct { int stats, cpx, drops, stubborn; } its = {0, 1, 0, 0};
static void game_note(void) { // (the boosters' note, as ovr_game.c's bst_osd writes it)
	char stats[32], cpx[32], drops[32];
	snprintf(stats, sizeof stats, "%cMAX STATS %s", its.stats ? '+' : '-', its.stats ? "ON" : "OFF");
	snprintf(cpx, sizeof cpx, "%cCP MULTIPLIER %dX", its.cpx > 1 ? '+' : '-', its.cpx);
	snprintf(drops, sizeof drops, "%cITEM DROPS %s", its.drops ? '+' : '-', its.drops == 1 ? "100% COMMON" : its.drops == 2 ? "100% RARE" : "DEFAULT");
	const char *lines[8] = {"BOOSTERS", "-SPEED 1.00X", stats, "-MAX GIL OFF", "-ONE-HIT KILLS OFF", "-MAX CP OFF", cpx, drops};
	xrc_osd_show(lines, 8, 0);
}
static int game_frames(int count) { // (each takes the presses first, as bst_update does; how many there were)
	int taken = 0;
	for (int i = 0; i < count; i++) {
		unsigned press = __atomic_exchange_n(&xrc_boost_press, 0u, __ATOMIC_SEQ_CST);
		if (press & 2 && !its.stubborn) its.stats = !its.stats;
		if (press & 32) its.cpx = its.cpx >= 8 ? 1 : its.cpx * 2;
		if (press & 64) its.drops = (its.drops + 1) % 3;
		if (press) { taken++; game_note(); }
		xrc_android_frame();
	}
	return taken;
}

static int reaches(Event event) { // (whether the game gets it)
	AInputEvent *got = NULL;
	side.events[0] = &event;
	side.events[1] = NULL;
	side.next_event = 0;
	return AInputQueue_getEvent(NULL, &got) >= 0 && got == (AInputEvent *)&event;
}
static int touch(int action, float x, float y) {
	return reaches((Event){.type = AINPUT_EVENT_TYPE_MOTION, .source = FINGER, .action = action, .axis = {[AMOTION_EVENT_AXIS_X] = x, [AMOTION_EVENT_AXIS_Y] = y}});
}
static int second_finger(int action, float x, float y) { // (the first is on the on-screen stick)
	return reaches((Event){.type = AINPUT_EVENT_TYPE_MOTION, .source = FINGER, .action = action, .fingers = 2,
		.axis = {[AMOTION_EVENT_AXIS_X] = 250, [AMOTION_EVENT_AXIS_Y] = 700}, .second = {x, y}});
}
static int key_of(int code, int source, int action, int repeat) {
	return reaches((Event){.type = AINPUT_EVENT_TYPE_KEY, .source = source, .action = action, .repeat = repeat, .key = code});
}
static int key(int source, int action, int repeat) { return key_of(AKEYCODE_BUTTON_A, source, action, repeat); }
static int stick(float x, int axis, float value) {
	Event event = {.type = AINPUT_EVENT_TYPE_MOTION, .source = AINPUT_SOURCE_JOYSTICK, .action = AMOTION_EVENT_ACTION_MOVE};
	event.axis[AMOTION_EVENT_AXIS_X] = x;
	event.axis[axis] = value;
	return reaches(event);
}

static atomic_int stop;
static void *game(void *unused) { // (the main thread and the mixer, each going round)
	while (!stop) {
		if (unused) xrc_android_frame();
		else host_audio_queued_ms(NULL);
		usleep(1000);
	}
	return NULL;
}
static int frames_go_on(void) {
	int before = side.frames;
	usleep(60000);
	return side.frames > before;
}
static long long real_ms(void) {
	struct timespec t;
	clock_gettime(CLOCK_MONOTONIC, &t);
	return (long long)t.tv_sec * 1000 + t.tv_nsec / 1000000;
}
static long long counter_ms(void) { // (the game's performance counter, as the Runtime reads it: 100 ns, from some moment on)
	struct timespec t;
	clock_gettime(CLOCK_MONOTONIC, &t);
	return (long long)xrc_bench_time((unsigned long long)t.tv_sec * 10000000ull + (unsigned long long)t.tv_nsec / 100) / 10000;
}
static const jlong *frame_times(void) { // (count, total, longest, since the last, in microseconds; NULL: none)
	return (const jlong *)((jlongArray (*)(JNIEnv *, jobject))native("frameTimes"))(java, app.clazz);
}
static int history(void) { // (how many frames' times the App gets, in side.history; -1: none)
	side.history_count = -1;
	void *got = ((jlongArray (*)(JNIEnv *, jobject))native("frameHistory"))(java, app.clazz);
	return got == NULL ? -1 : side.history_count;
}
static jlong longest_of(int count) {
	jlong longest = 0;
	for (int i = 0; i < count; i++) if (side.history[i] > longest) longest = side.history[i];
	return longest;
}
static void draw(int count, int ms) {
	for (int i = 0; i < count; i++) {
		usleep((useconds_t)ms * 1000);
		xrc_android_frame();
	}
}
static jlong since_last[2]; // (early and late in a pause)
static void *a_pause(void *unused) {
	(void)unused;
	usleep(50000);
	since_last[0] = frame_times()[3];
	usleep(300000);
	since_last[1] = frame_times()[3];
	hold(0);
	return NULL;
}
static int sound_goes_on(void) {
	int before = side.mixes;
	usleep(60000);
	return side.mixes > before;
}

int main(int argc, char **argv) {
	const char *name = argc > 1 ? argv[1] : "";
	unsigned char btn[15] = {0};
	if (strcmp(name, "without") == 0) { // before it starts, and with an App that has no Dock: all as Upstream has it
		for (int i = 0; i < 3; i++) {
			xrc_menu_show(1);
			EXPECT(side.menus == i + 1 && side.asked == 0 && xrc_bench_on() == 0);
			EXPECT(xrc_menu_key(58, 1, 0) == 0 && side.menu_keys == i + 1 && xrc_boost_on() == -7);
			EXPECT(touch(AMOTION_EVENT_ACTION_DOWN, 1279, 300) && touch(AMOTION_EVENT_ACTION_MOVE, 900, 300) && key(PAD, DOWN, 1));
			btn[6] = 1;
			EXPECT(!whiterecomp_dock_takes(btn, 1000) && btn[6]);
			side.no_dock = i == 0; // (and then one with the Dock, but without its options)
			side.no_options = 1;
			whiterecomp_dock_start(&app);
		}
		puts(failures == 0 ? "ok" : "FAILED");
		return failures != 0;
	}
	side.no_frames = strcmp(name, "old_app") == 0;
	whiterecomp_dock_start(&app);

	if (strcmp(name, "menu") == 0) { // the ways into the menu open the Dock, and none the menu
		xrc_menu_show(1);
		EXPECT(side.asked == 1 && !side.by_touch && side.menus == 0);
		xrc_menu_show(1); // (asked again before it is there)
		EXPECT(side.asked == 1);
		dock_closed(0);
		xrc_menu_show(0); // (closing it is the Runtime's own)
		EXPECT(side.menus == 100 && side.asked == 1);
		whiterecomp_metrics_pressed(); // (buttons.c's call: on to the App)
		EXPECT(side.stepped == 1 && side.asked == 1);
		EXPECT(xrc_menu_key(58, 1, 0) == 1 && side.asked == 2); // (a keyboard's F1)
		EXPECT(xrc_menu_key(58, 1, 1) == 1 && xrc_menu_key(58, 0, 0) == 1 && side.asked == 2 && side.menu_keys == 0);
		dock_closed(0);
		EXPECT(xrc_menu_key(59, 1, 0) == 0 && side.menu_keys == 1 && side.asked == 2); // (any other is the Runtime's)
	} else if (strcmp(name, "options") == 0) {
		EXPECT(is("XRC_FOV", NULL));
		set("XRC_FOV", "115");
		EXPECT(is("XRC_FOV", "115") && side.minimaps + side.huds + side.touches + side.speed == 0);
		set("XRC_MINIMAP_CIRCLE", "1");
		set("XRC_UW_HUD", "1");
		EXPECT(side.minimaps == 1 && side.huds == 1);
		set("XRC_BOOST_SPEED", "1.25");
		EXPECT(side.speed == 125);
		set("XRC_TOUCH", "2"); // (read again, which shows them)
		EXPECT(side.touches == 10 && side.touch_cancels == 1);
		set("XRC_TOUCH", "0"); // (hidden first: once they are off, the Runtime's hiding does nothing)
		EXPECT(side.touches == 21 && side.touch_cancels == 2);
		jboolean (*may)(JNIEnv *, jobject) = native("canReturnToCradle");
		EXPECT(may(java, app.clazz));
		((void (*)(JNIEnv *, jobject))native("returnToCradle"))(java, app.clazz);
		EXPECT(side.returns == 1 && !may(java, app.clazz));
	} else if (strcmp(name, "boosters") == 0) {
		EXPECT(is("XRC_BOOST_STATS", NULL)); // (before the game's first note nobody knows)
		set("XRC_BOOST_STATS", "1");
		EXPECT(is("XRC_BOOST_STATS", "1") && game_frames(5) == 0); // (and nothing is pressed yet)
		game_note();
		EXPECT(is("XRC_BOOST_CPX", "1") && is("XRC_BOOST_DROPS", "default") && side.shows == 1);
		EXPECT(game_frames(100) == 1 && its.stats == 1);
		its.stats = 0; // (its button)
		game_note();
		EXPECT(is("XRC_BOOST_STATS", "0") && game_frames(100) == 0);
		set("XRC_BOOST_CPX", "8");
		set("XRC_BOOST_DROPS", "rare");
		EXPECT(is("XRC_BOOST_CPX", "8") && is("XRC_BOOST_DROPS", "rare"));
		game_frames(100);
		EXPECT(its.cpx == 8 && its.drops == 2);
		set("XRC_BOOST_CPX", "4"); // (all the way round)
		game_frames(100);
		EXPECT(its.cpx == 4);
		// (while the game is held: there and back again is nothing)
		set("XRC_BOOST_STATS", "1");
		set("XRC_BOOST_STATS", "0");
		EXPECT(is("XRC_BOOST_STATS", "0") && game_frames(100) == 0 && its.stats == 0);
		const char *other[2] = {"POSE: ALL LET GO", "+MAX STATS ON"}; // (another note says nothing about them)
		xrc_osd_show(other, 2, 2000);
		EXPECT(is("XRC_BOOST_STATS", "0"));
		its.stubborn = 1;
		set("XRC_BOOST_STATS", "1");
		int tried = game_frames(1000);
		EXPECT(tried > 0 && tried < 10 && is("XRC_BOOST_STATS", "0"));
		EXPECT(game_frames(1000) == 0);
	} else if (strcmp(name, "boosters_on") == 0) {
		xrc_setenv("XRC_BOOST", "0", 1);
		EXPECT(xrc_boost_on() == 1); // (the game, as it starts)
		game_note();
		EXPECT(xrc_boost_on() == 0);
		set("XRC_BOOST", "1");
		EXPECT(xrc_boost_on() == 1 && side.speed == 0);
		set("XRC_BOOST", "0"); // (and the speed is normal again, whatever its button did)
		EXPECT(xrc_boost_on() == 0 && side.speed == 100);
	} else if (strcmp(name, "swipe") == 0) { // from the right edge, 32 px wide here, 64 px inwards
		EXPECT(!touch(AMOTION_EVENT_ACTION_DOWN, 1250, 300));
		EXPECT(!touch(AMOTION_EVENT_ACTION_MOVE, 1200, 300));
		EXPECT(side.asked == 0);
		EXPECT(!touch(AMOTION_EVENT_ACTION_MOVE, 1180, 310));
		EXPECT(side.asked == 1 && side.by_touch && side.finished == 3);
		EXPECT(!touch(AMOTION_EVENT_ACTION_MOVE, 900, 310) && !touch(AMOTION_EVENT_ACTION_UP, 900, 310));
		EXPECT(side.asked == 1);
		dock_closed(0);
		// (the game's: one that starts further in, and the next after one at the edge)
		EXPECT(touch(AMOTION_EVENT_ACTION_DOWN, 1247, 300) && touch(AMOTION_EVENT_ACTION_MOVE, 900, 300) && touch(AMOTION_EVENT_ACTION_UP, 900, 300));
		// (nothing: along the edge)
		EXPECT(!touch(AMOTION_EVENT_ACTION_DOWN, 1279, 300) && !touch(AMOTION_EVENT_ACTION_MOVE, 1200, 700) && !touch(AMOTION_EVENT_ACTION_CANCEL, 1200, 700));
		EXPECT(touch(AMOTION_EVENT_ACTION_DOWN, 250, 700));
		EXPECT(side.asked == 1);
		// (a second finger, with the first on the stick: the game keeps getting both)
		int second_down = AMOTION_EVENT_ACTION_POINTER_DOWN | 1 << AMOTION_EVENT_ACTION_POINTER_INDEX_SHIFT;
		EXPECT(second_finger(second_down, 1270, 300) && second_finger(AMOTION_EVENT_ACTION_MOVE, 1230, 300));
		EXPECT(side.asked == 1);
		EXPECT(second_finger(AMOTION_EVENT_ACTION_MOVE, 1190, 300));
		EXPECT(side.asked == 2);
		dock_closed(0);
		EXPECT(touch(AMOTION_EVENT_ACTION_UP, 250, 700) && touch(AMOTION_EVENT_ACTION_DOWN, 250, 700));
		EXPECT(second_finger(second_down, 900, 300) && second_finger(AMOTION_EVENT_ACTION_MOVE, 600, 300));
		EXPECT(side.asked == 2);
	} else if (strcmp(name, "held") == 0) { // what is held as it closes presses nothing in the game
		EXPECT(key(PAD, DOWN, 0) && !key(PAD, DOWN, 1) && key(PAD, UP, 0));
		EXPECT(!key(AINPUT_SOURCE_KEYBOARD, DOWN, 1)); // (a controller's button that comes as a keyboard's)
		EXPECT(key_of(AKEYCODE_VOLUME_UP, PAD, DOWN, 3) && key_of(AKEYCODE_VOLUME_UP, AINPUT_SOURCE_KEYBOARD, DOWN, 3)); // (held, it goes on)
		EXPECT(stick(0.5f, AMOTION_EVENT_AXIS_HAT_Y, 1));
		xrc_menu_show(1);
		EXPECT(side.axes_held);
		dock_closed(1);
		EXPECT(!stick(0.5f, AMOTION_EVENT_AXIS_HAT_Y, 1) && !stick(0.9f, AMOTION_EVENT_AXIS_HAT_Y, 1));
		EXPECT(stick(0.9f, AMOTION_EVENT_AXIS_HAT_Y, 0));
		EXPECT(stick(0.9f, AMOTION_EVENT_AXIS_HAT_Y, 1));
		EXPECT(stick(0, AMOTION_EVENT_AXIS_LTRIGGER, -1)); // (a trigger at rest, on a controller where that is -1)
		xrc_menu_show(1);
		EXPECT(!side.axes_held);
		dock_closed(0);
		EXPECT(stick(0, AMOTION_EVENT_AXIS_GAS, 1));
	} else if (strcmp(name, "controller") == 0) { // the game's controller, as buttons.c asks for it
		btn[0] = 1;
		EXPECT(!whiterecomp_dock_takes(btn, 1000) && btn[0]);
		EXPECT(!whiterecomp_dock_takes(NULL, 1000));
		btn[6] = 1; // Start, held: late, and then for as long as it is
		EXPECT(!whiterecomp_dock_takes(btn, 2000) && !btn[6]);
		btn[6] = 1;
		whiterecomp_dock_takes(btn, 2149);
		EXPECT(!btn[6]);
		btn[6] = 1;
		whiterecomp_dock_takes(btn, 2150);
		EXPECT(btn[6]);
		btn[6] = 0;
		whiterecomp_dock_takes(btn, 2300);
		EXPECT(!btn[6]);
		btn[4] = 1; // Select, let go at once: it still comes, for a few looks
		whiterecomp_dock_takes(btn, 3000);
		EXPECT(!btn[4]);
		btn[4] = 0;
		whiterecomp_dock_takes(btn, 3050);
		EXPECT(btn[4]);
		btn[4] = 0;
		whiterecomp_dock_takes(btn, 3120);
		EXPECT(!btn[4]);
		btn[4] = 1; // both: the Dock, and the game never hears of the first
		whiterecomp_dock_takes(btn, 4000);
		xrc_menu_show(1);
		EXPECT(whiterecomp_dock_takes(btn, 4020));
		dock_closed(0);
		btn[4] = 0;
		EXPECT(!whiterecomp_dock_takes(btn, 4040) && !btn[4] && btn[0]);
	} else if (strcmp(name, "frames") == 0) { // the last second's: how many, how long, and no pause among them
		EXPECT(frame_times() == NULL && history() == -1); // (before the first)
		xrc_android_frame();
		EXPECT(history() == -1); // (one frame has no time yet)
		const jlong *times = frame_times();
		EXPECT(times[0] == 0 && times[1] == 0 && times[2] == 0 && times[3] < 30000);
		draw(1, 60);
		draw(20, 10);
		frame_times();
		EXPECT(times[0] == 21 && times[1] >= 260000 && times[1] < 600000 && times[2] >= 60000 && times[2] < 200000 && times[3] < 30000);
		EXPECT(history() == 21 && side.history[0] >= 60000 && side.history[0] < 200000 && side.history[20] >= 10000 && side.history[20] < 60000); // (the oldest first)
		usleep(50000);
		frame_times();
		EXPECT(times[0] == 21 && times[3] >= 50000 && times[3] < 200000); // (the one that hasn't come is told apart)
		draw(100, 10); // (the first ones, the long one with them, are more than a second old)
		frame_times();
		EXPECT(times[0] >= 60 && times[0] <= 100 && times[1] >= 950000 && times[1] < 1060000 && times[2] < 60000);
		pthread_t other;
		hold(1);
		pthread_create(&other, NULL, a_pause, NULL);
		xrc_android_frame(); // (waits for the pause to end)
		pthread_join(other, NULL);
		EXPECT(since_last[1] == since_last[0]); // (held, the numbers stay as they were)
		draw(1, 10);
		frame_times();
		EXPECT(times[2] < 60000);
		int since = history();
		EXPECT(since > 100 && longest_of(since) < 200000 && side.history[since - 1] < 60000 && side.history[since - 2] < 100000); // (the pause is no frame)
		draw(1500, 0); // (more than are kept)
		EXPECT(history() == 512 && longest_of(512) < 1000000);
		frame_times();
		EXPECT(times[0] == 512 && times[1] > 0 && times[1] < 1000000);
	} else if (strcmp(name, "old_app") == 0) { // one that doesn't know the frames' numbers has the Dock all the same
		whiterecomp_metrics_pressed(); // (nor the button for the Metrics display)
		EXPECT(side.stepped == 0);
		draw(3, 1);
		EXPECT(side.frames == 3);
		xrc_menu_show(1);
		EXPECT(side.asked == 1 && side.menus == 0);
	} else if (strcmp(name, "hold") == 0) { // the picture and the sound stand still, and go on
		pthread_t main_thread, mixer;
		pthread_create(&main_thread, NULL, game, &side);
		pthread_create(&mixer, NULL, game, NULL);
		short data = 1234, audio[8] = {1, 1, 1, 1, 1, 1, 1, 1};
		AAudioStreamBuilder_setDataCallback((AAudioStreamBuilder *)&side, the_runtimes_callback, &data);
		side.callback(A_STREAM, side.callback_data, audio, 4);
		EXPECT(side.sounds == 1 && audio[0] == 1234);
		EXPECT(frames_go_on() && sound_goes_on());
		EXPECT(counter_ms() - real_ms() == 0 && xrc_bench_on() == 1);
		hold(1);
		usleep(20000);
		long long stopped = counter_ms(), stopped_at = real_ms();
		EXPECT(!frames_go_on() && !sound_goes_on());
		EXPECT(counter_ms() == stopped);
		side.callback(A_STREAM, side.callback_data, audio, 4);
		EXPECT(side.sounds == 1 && audio[0] == 0 && audio[7] == 0); // (silence, and nothing taken from the Runtime)
		// Home: the Runtime gets the frame it needs, twice, and stands still again after each
		for (int i = 1; i <= 2; i++) {
			EXPECT(xrc_vk_window_lost(1000) == 1 && side.windows_lost == i);
			usleep(20000);
			EXPECT(!frames_go_on());
			int before = side.frames;
			xrc_vk_window_new();
			usleep(60000);
			EXPECT(side.frames == before + 3);
			EXPECT(!frames_go_on() && !sound_goes_on());
		}
		long long before = counter_ms(), whole = real_ms() - stopped_at; // (with what the windows' frames took)
		hold(0);
		EXPECT(frames_go_on() && sound_goes_on());
		EXPECT(before - stopped < 100); // (the clocks ran for those frames alone)
		EXPECT(whole > 300 && counter_ms() - before >= 100 && counter_ms() - before < 200); // (from where it stopped)
		side.callback(A_STREAM, side.callback_data, audio, 4);
		EXPECT(side.sounds == 2);
		// (a window that comes while nothing is held gives a later hold no frames)
		xrc_vk_window_new();
		hold(1);
		usleep(20000);
		EXPECT(!frames_go_on());
		// quitting: nothing waits any more, and the Runtime ends the game
		((void (*)(JNIEnv *, jobject))native("quit"))(java, app.clazz);
		EXPECT(frames_go_on() && sound_goes_on());
		EXPECT(side.exits == 1 && side.exit_code == 0);
		// (the Runtime's own ends: an error stays one, and a fatal one isn't taken for a crash after quitting)
		xrc_exit_now(1);
		EXPECT(side.exit_code == 1);
		xrc_exit_now(3);
		EXPECT(side.exits == 3 && side.exit_code == 4);
		stop = 1;
		pthread_join(main_thread, NULL);
		pthread_join(mixer, NULL);
	} else {
		EXPECT(!"a case of this test");
	}
	puts(failures == 0 ? "ok" : "FAILED");
	return failures != 0;
}
#endif
