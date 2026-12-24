// SPDX-License-Identifier: GPL-3.0-or-later
// How fast the game draws (ticket 14), for the Dock and the Metrics display (ticket 45): linked into the game by the Build (device-checks/game_build.sh, or the
// App's own Build later). Each frame the Runtime hands over goes through dock.c's wrap of xrc_android_frame, which calls this file
// after the hold. The time is the game's own clock, which stands still while the Dock holds the game, so a pause is no long frame.
//
// The game's main thread only writes down when each frame came, all the time: nothing is counted until the Dock asks, on a thread
// of the App's, through GameActivity's frameTimes and frameHistory. The first gives the last second's numbers, the second each of the
// last 512 frames' time, for the graph. What they say is the core's (DeviceMetrics.java, MetricsDisplay.java, MetricsGraph.java). In a library Built
// before this file, or an App that doesn't know it, the Dock has no such lines.
// Checked on a device by device-checks/dock-check.sh. The Runtime's touchpoint: docs/upstream-touchpoints.md, "Dock: FPS".
#include <jni.h>
#include <stdatomic.h>

long long whiterecomp_played_100ns(void);                // (dock.c's: the game's clock)
void whiterecomp_frames_start(JNIEnv *env, jclass activity); // (for dock.c, as the next)
void whiterecomp_frames_frame(void);

enum { KEPT = 1024, COUNTED = 512, SECOND = 10000000, MICROSECOND = 10 }; // (half of those kept: the game goes on writing meanwhile)
static atomic_llong came[KEPT]; // (when, in 100 ns)
static atomic_ulong drawn;      // (how many so far)
static atomic_int started;

// Once a frame, on the game's main thread
void whiterecomp_frames_frame(void) {
	static long long last;
	if (!atomic_load_explicit(&started, memory_order_relaxed)) return;
	long long now = whiterecomp_played_100ns();
	unsigned long frame = atomic_load_explicit(&drawn, memory_order_relaxed);
	if (now > last) last = now; // (the clock can be back for a moment as a pause ends)
	atomic_store_explicit(&came[frame % KEPT], last, memory_order_relaxed);
	atomic_store_explicit(&drawn, frame + 1, memory_order_release);
}

// GameActivity's native method: how many frames came in the last second, how long they took together, the longest of them, and how
// long ago the last one came, in microseconds; null before the first
static jlongArray JNICALL frame_times(JNIEnv *env, jobject self) {
	(void)self;
	unsigned long frames = atomic_load_explicit(&drawn, memory_order_acquire);
	if (frames == 0) return NULL;
	long long now = whiterecomp_played_100ns(), end = atomic_load_explicit(&came[(frames - 1) % KEPT], memory_order_relaxed);
	if (now < end) now = end; // (as above: else a second further back would be counted)
	jlong numbers[4] = {0, 0, 0, (now - end) / MICROSECOND};
	long long total = 0, longest = 0;
	for (unsigned long back = 2; back <= frames && back <= COUNTED + 1 && now - end < SECOND; back++) {
		long long before = atomic_load_explicit(&came[(frames - back) % KEPT], memory_order_relaxed);
		numbers[0]++;
		total += end - before;
		if (end - before > longest) longest = end - before;
		end = before;
	}
	numbers[1] = total / MICROSECOND;
	numbers[2] = longest / MICROSECOND;
	jlongArray result = (*env)->NewLongArray(env, 4);
	if (result != NULL) (*env)->SetLongArrayRegion(env, result, 0, 4, numbers);
	return result;
}

// GameActivity's native method: how long each of the last frames took, the oldest first, in microseconds, 512 at most; null before
// the second frame
static jlongArray JNICALL frame_history(JNIEnv *env, jobject self) {
	(void)self;
	unsigned long frames = atomic_load_explicit(&drawn, memory_order_acquire);
	if (frames < 2) return NULL;
	jsize count = (jsize)(frames - 1 < COUNTED ? frames - 1 : COUNTED);
	jlong took[COUNTED];
	long long end = atomic_load_explicit(&came[(frames - 1) % KEPT], memory_order_relaxed);
	for (jsize back = 0; back < count; back++) {
		long long before = atomic_load_explicit(&came[(frames - 2 - (unsigned long)back) % KEPT], memory_order_relaxed);
		took[count - 1 - back] = (end - before) / MICROSECOND;
		end = before;
	}
	jlongArray result = (*env)->NewLongArray(env, count);
	if (result != NULL) (*env)->SetLongArrayRegion(env, result, 0, count, took);
	return result;
}

static int registers(JNIEnv *env, jclass activity, const JNINativeMethod *method) {
	int ok = (*env)->RegisterNatives(env, activity, method, 1) == JNI_OK;
	if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env);
	return ok;
}

void whiterecomp_frames_start(JNIEnv *env, jclass activity) {
	// (each by itself: an App that knows of the first alone still has that one)
	static const JNINativeMethod times = {"frameTimes", "()[J", (void *)frame_times};
	static const JNINativeMethod history = {"frameHistory", "()[J", (void *)frame_history};
	atomic_store(&started, registers(env, activity, &times));
	registers(env, activity, &history);
}
