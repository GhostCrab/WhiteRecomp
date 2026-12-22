// SPDX-License-Identifier: GPL-3.0-or-later
// The Turnip hook (ADR 0004): linked into the game by the Build (device-checks/game_build.sh, or the App's own Build
// later). With XRC_VK_DRIVER=turnip, the Runtime (xrc_android.c, xrc_android_vulkan_lib) copies Mesa's Turnip driver and
// libadrenotools out of its APK's assets/turnip/ through Android's AssetManager and loads Vulkan through them. The
// App's APK carries nothing from the Bundle (ADR 0001), but the Bundle is on the device: these functions stand in for
// the Runtime's AssetManager calls (-Wl,--wrap, which sends a call of AAsset_read to __wrap_AAsset_read and one of
// __real_AAsset_read to Android's own). A request for turnip/<file> is answered from the Bundle's Turnip folder,
// WHITERECOMP_TURNIP_DIR (its path on the device, compiled in). Every other request, and every asset Android opened,
// goes to Android unchanged.
//
// They cover exactly the calls the Runtime reads Turnip's files with (its tn_copy): open, getLength64, read, close. Any
// other function given an asset opened here would crash. device-checks/on-device-build.sh fails when the Bundle's C
// starts using a new one; that AAsset_getLength, which it uses on another file, stays off Turnip's is checked by hand on
// an Upstream upgrade (the touchpoints ledger, below). A file that can't be opened is "no such asset" to the Runtime, which then keeps the phone's
// own driver; the reason goes to stderr, which the Runtime sends to ff13.log. Checked on a device by
// device-checks/turnip-hook-check.sh. The Runtime's touchpoints: docs/upstream-touchpoints.md, "Turnip driver".
#include <android/asset_manager.h>
#include <errno.h>
#include <fcntl.h>
#include <stdatomic.h>
#include <stdio.h>
#include <string.h>
#include <sys/stat.h>
#include <unistd.h>

#ifndef WHITERECOMP_TURNIP_DIR
#error "WHITERECOMP_TURNIP_DIR: the Bundle's cross/android_arm64/turnip folder on the device"
#endif
#define TURNIP_PREFIX "turnip/"

AAsset *__real_AAssetManager_open(AAssetManager *manager, const char *name, int mode);
off64_t __real_AAsset_getLength64(AAsset *asset);
int __real_AAsset_read(AAsset *asset, void *buffer, size_t count);
void __real_AAsset_close(AAsset *asset);

// The open Bundle files. The Runtime holds each as an AAsset *, which is the address of its slot here: no asset of
// Android's can have that address. It reads one file at a time; the other slots are to spare.
typedef struct {
	atomic_flag used;
	int fd;
} Bundle_File;
static Bundle_File bundle_files[4] = {{ATOMIC_FLAG_INIT, -1}, {ATOMIC_FLAG_INIT, -1}, {ATOMIC_FLAG_INIT, -1}, {ATOMIC_FLAG_INIT, -1}};
#define N_BUNDLE_FILES (sizeof bundle_files / sizeof bundle_files[0])

// The slot an asset stands for; NULL for one of Android's
static Bundle_File *bundle_file(const AAsset *asset) {
	for (size_t i = 0; i < N_BUNDLE_FILES; i++)
		if ((const void *)asset == (const void *)&bundle_files[i]) return &bundle_files[i];
	return NULL;
}

AAsset *__wrap_AAssetManager_open(AAssetManager *manager, const char *name, int mode) {
	if (name == NULL || strncmp(name, TURNIP_PREFIX, strlen(TURNIP_PREFIX)) != 0) return __real_AAssetManager_open(manager, name, mode);
	char path[1024];
	int length = snprintf(path, sizeof path, "%s/%s", WHITERECOMP_TURNIP_DIR, name + strlen(TURNIP_PREFIX));
	int fd = -1;
	if (length < 0 || (size_t)length >= sizeof path) errno = ENAMETOOLONG;
	else fd = open(path, O_RDONLY | O_CLOEXEC);
	if (fd < 0) {
		fprintf(stderr, "whiterecomp: Turnip: %s can't be opened in the Bundle (%s: %s)\n", name, path, strerror(errno));
		return NULL;
	}
	for (size_t i = 0; i < N_BUNDLE_FILES; i++) {
		if (atomic_flag_test_and_set(&bundle_files[i].used)) continue;
		bundle_files[i].fd = fd;
		fprintf(stderr, "whiterecomp: Turnip: %s served from the Bundle (%s)\n", name, path);
		return (AAsset *)&bundle_files[i];
	}
	close(fd);
	fprintf(stderr, "whiterecomp: Turnip: %s not opened: %zu of the Bundle's files are open already\n", name, N_BUNDLE_FILES);
	return NULL;
}

off64_t __wrap_AAsset_getLength64(AAsset *asset) {
	Bundle_File *file = bundle_file(asset);
	struct stat st;
	if (file == NULL) return __real_AAsset_getLength64(asset);
	return fstat(file->fd, &st) == 0 ? st.st_size : -1;
}

// As Android's: the bytes read, 0 at the end, below 0 on an error
int __wrap_AAsset_read(AAsset *asset, void *buffer, size_t count) {
	Bundle_File *file = bundle_file(asset);
	ssize_t n;
	if (file == NULL) return __real_AAsset_read(asset, buffer, count);
	do n = read(file->fd, buffer, count);
	while (n < 0 && errno == EINTR);
	return (int)n;
}

void __wrap_AAsset_close(AAsset *asset) {
	Bundle_File *file = bundle_file(asset);
	if (file == NULL) {
		__real_AAsset_close(asset);
		return;
	}
	close(file->fd);
	file->fd = -1;
	atomic_flag_clear(&file->used);
}
