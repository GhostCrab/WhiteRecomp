// SPDX-License-Identifier: GPL-3.0-or-later
// The Turnip hook's test (game-hooks/turnip_assets.c), run on a device by turnip-hook-check.sh. It calls the AssetManager
// functions as the Runtime does, linked with the Build's own --wrap flags, so its calls reach the hook. Android's side is
// played by the second half of this file (compiled apart with -DANDROID_STAND_IN: --wrap redirects a call only when the
// function is in another object), which records what gets through to it.
// The Bundle's folder is WHITERECOMP_TURNIP_DIR, which the script fills with turnip_file (TURNIP_FILE_SIZE bytes, each
// the low byte of its offset times 7) and empty_file. Prints "ok", or each failed line and "FAILED".
#include <android/asset_manager.h>
#include <stdio.h>
#include <string.h>

typedef struct {
	int opens, lengths, reads, closes; // (how many calls of each reached Android)
	AAssetManager *manager;
	const char *name;
	int mode;
	AAsset *asset;
	void *buffer;
	size_t count;
} Android_Calls;
extern Android_Calls android;
#define ANDROID_ASSET ((AAsset *)0x1230)
#define ANDROID_LENGTH 0x123456789LL
#define ANDROID_READ 77

#ifdef ANDROID_STAND_IN
Android_Calls android;
AAsset *AAssetManager_open(AAssetManager *manager, const char *name, int mode) {
	android.opens++;
	android.manager = manager;
	android.name = name;
	android.mode = mode;
	return ANDROID_ASSET;
}
off64_t AAsset_getLength64(AAsset *asset) {
	android.lengths++;
	android.asset = asset;
	return ANDROID_LENGTH;
}
int AAsset_read(AAsset *asset, void *buffer, size_t count) {
	android.reads++;
	android.asset = asset;
	android.buffer = buffer;
	android.count = count;
	return ANDROID_READ;
}
void AAsset_close(AAsset *asset) {
	android.closes++;
	android.asset = asset;
}
#else
#define MANAGER ((AAssetManager *)0x4560)
static int failures;
#define EXPECT(condition) ((condition) ? (void)0 : (void)(failures++, printf("line %d: not so: %s\n", __LINE__, #condition)))

static AAsset *open_asset(const char *name) { return AAssetManager_open(MANAGER, name, AASSET_MODE_STREAMING); }

// reads an asset to its end in the Runtime's 64 KB steps: its size, or -1 when a byte isn't turnip_file's
static long long read_all(AAsset *asset) {
	static unsigned char buffer[1 << 16];
	long long total = 0;
	int n;
	while ((n = AAsset_read(asset, buffer, sizeof buffer)) > 0)
		for (int i = 0; i < n; i++, total++)
			if (buffer[i] != (unsigned char)(total * 7)) return -1;
	return n == 0 ? total : -1;
}

int main(void) {
	char buffer[16];

	// a turnip/ file comes from the Bundle's folder, whole, and Android never hears of it
	AAsset *file = open_asset("turnip/turnip_file");
	EXPECT(file != NULL);
	if (file == NULL) return puts("FAILED"), 1;
	EXPECT(AAsset_getLength64(file) == TURNIP_FILE_SIZE);
	EXPECT(read_all(file) == TURNIP_FILE_SIZE);
	EXPECT(AAsset_read(file, buffer, sizeof buffer) == 0); // (the end stays the end)

	// two open at once keep their own places
	AAsset *second = open_asset("turnip/turnip_file");
	EXPECT(second != NULL && second != file);
	EXPECT(read_all(second) == TURNIP_FILE_SIZE);
	AAsset_close(second);
	AAsset_close(file);

	AAsset *empty = open_asset("turnip/empty_file");
	EXPECT(empty != NULL && AAsset_getLength64(empty) == 0 && read_all(empty) == 0);
	AAsset_close(empty);

	// a closed file's place is free again: the Runtime opens each file up to twice, at every start
	for (int i = 0; i < 100; i++) {
		AAsset *again = open_asset("turnip/turnip_file");
		EXPECT(again != NULL);
		if (again == NULL) break;
		AAsset_close(again);
	}

	// a file the Bundle lacks is no asset, and Android isn't asked for it either
	EXPECT(open_asset("turnip/no_such_file") == NULL);
	EXPECT(android.opens == 0 && android.lengths == 0 && android.reads == 0 && android.closes == 0);

	// any other name goes to Android as it is, and so does everything done with the asset it gives
	const char *const others[] = {"WhiteRecomp.cfg", "turnip", "game/turnip/turnip_file"};
	for (int i = 0; i < 3; i++) {
		AAsset *asset = AAssetManager_open(MANAGER, others[i], AASSET_MODE_BUFFER);
		EXPECT(asset == ANDROID_ASSET && android.opens == i + 1);
		EXPECT(android.manager == MANAGER && strcmp(android.name, others[i]) == 0 && android.mode == AASSET_MODE_BUFFER);
	}
	EXPECT(AAsset_getLength64(ANDROID_ASSET) == ANDROID_LENGTH && android.lengths == 1 && android.asset == ANDROID_ASSET);
	EXPECT(AAsset_read(ANDROID_ASSET, buffer, sizeof buffer) == ANDROID_READ && android.reads == 1);
	EXPECT(android.asset == ANDROID_ASSET && android.buffer == buffer && android.count == sizeof buffer);
	android.asset = NULL;
	AAsset_close(ANDROID_ASSET);
	EXPECT(android.closes == 1 && android.asset == ANDROID_ASSET);

	puts(failures == 0 ? "ok" : "FAILED");
	return failures != 0;
}
#endif
