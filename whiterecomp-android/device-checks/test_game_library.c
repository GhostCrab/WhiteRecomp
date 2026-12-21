// SPDX-License-Identifier: GPL-3.0-or-later
// A stand-in game library for loader-check.sh: it exports the same startup entry as Upstream's libmain.so, so the stub
// loader (app/src/main/jni/game_loader.c) starts it exactly as it would start the game. It logs one line that names
// the process it runs in (proving the ":game" process) and then closes the game Activity.
#include <android/log.h>
#include <android/native_activity.h>
#include <fcntl.h>
#include <jni.h>
#include <unistd.h>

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
	__android_log_print(ANDROID_LOG_INFO, "WhiteRecomp", "test game library: startup entry ran in process %s", process);
	ANativeActivity_finish(activity);
}
