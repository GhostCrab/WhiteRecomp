// SPDX-License-Identifier: GPL-3.0-or-later
// A stand-in game library for loader-check.sh: it exports the same startup entry as Upstream's libmain.so, so the stub
// loader (app/src/main/jni/game_loader.c) starts it exactly as it would start the game. It logs one line that names
// the process it runs in (proving the ":game" process) and then ends in the way -DENDING picks:
//   QUIT     closes the game Activity, as the Runtime does (the default)
//   CRASH    writes to a bad address, 1 s later and on a thread of its own, as the game's own code runs
//   ERROR    ends the process with exit code 2 and no word to Android, as the Runtime does without memory
//   STAY     runs on, until something else ends it
#include <android/log.h>
#include <android/native_activity.h>
#include <fcntl.h>
#include <jni.h>
#include <pthread.h>
#include <unistd.h>

#define QUIT 0
#define CRASH 1
#define ERROR 2
#define STAY 3
#ifndef ENDING
#define ENDING QUIT
#endif

#if ENDING == CRASH || ENDING == ERROR
static void *end(void *unused) {
	(void)unused;
	sleep(1); // (the game Activity is in front by then)
#if ENDING == CRASH
	*(volatile int *)8 = 1;
#else
	_exit(2);
#endif
	return NULL;
}
#endif

JNIEXPORT void ANativeActivity_onCreate(ANativeActivity *activity, void *saved_state, size_t saved_state_size) {
	(void)saved_state;
	(void)saved_state_size;
	char process[128] = "?";
	int fd = open("/proc/self/cmdline", O_RDONLY);
	if (fd >= 0) {
		ssize_t n = read(fd, process, sizeof process - 1);
		process[n > 0 ? n : 0] = 0;
		close(fd);
	}
	for (int i = 0; i < 3; i++) { // (Android's log dropped the line in 1 of 18 starts on the Nova, though the library ran)
		__android_log_print(ANDROID_LOG_INFO, "WhiteRecomp", "test game library: startup entry ran in process %s", process);
		usleep(20000);
	}
#if ENDING == QUIT
	ANativeActivity_finish(activity);
#elif ENDING == STAY
	(void)activity;
#else
	(void)activity;
	pthread_t thread;
	pthread_create(&thread, NULL, end, NULL);
#endif
}
