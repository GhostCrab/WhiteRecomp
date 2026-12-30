// SPDX-License-Identifier: GPL-3.0-or-later
// The test of the hook that makes cutscenes smaller (game-hooks/smaller.c), run on a device by smaller-check.sh --hook. Android's encoders and
// decoders are the device's own. The Runtime's side is played by the second half of this file, compiled apart with -DRUNTIME so that
// --wrap redirects the call to the hook: its memory, and a decoder that answers by the names, flags and records of the game's
// (seen with the game's own on the Nova: ticket 81). Its cutscenes are made up: 60 pictures of 1280x736 in full range, black on the
// left, white on the right, a square that grows brighter with each picture and padding of another grey, and a burst of sound in one
// channel after the other. Each case is a run of its own, because the hook's mode ends the process. Prints "ok", or each failed line and
// "FAILED".
#include <android/api-level.h>
#include <fcntl.h>
#include <math.h>
#include <media/NdkMediaCodec.h>
#include <media/NdkMediaExtractor.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/stat.h>
#include <unistd.h>

typedef struct XCtx {
	int marked;
} XCtx;
typedef struct {
	int attached, calls, closed, tracks_closed;
	int no_decoder, unreadable, die_at, hard; // (what the case wants: no library, an original that ends early, a process that is gone, noise)
} Seen;
extern Seen seen;
void xrc_bink_attach(XCtx *c);
const char *whiterecomp_smaller_start(const char *request);
int main(int argc, char **argv);

enum { FRAMES = 60, W = 1280, H = 736, NUM = 10000000, DEN = 333667, RATE = 48000 };
enum { BURST = RATE / 5, STEP = RATE * 3 / 10, BEFORE = RATE / 10 }; // (channel k sounds from BEFORE + k * STEP, for BURST)
enum { CB = 90, CR = 200, PADDING = 77 };
#define SQUARE(f) (20 + 3 * (f))

#ifdef RUNTIME
Seen seen;
static unsigned char arena[96 << 20];
unsigned char *xrc_mem = arena;
uint32_t xrc_bink_base = 0x10000000u;
static uint32_t used = 0x10000; // (nothing of the game's lies below)
uint32_t xrc_heap_alloc(uint32_t n, int zero);
uint32_t xrc_heap_alloc(uint32_t n, int zero) {
	uint32_t at = used;
	if (used + n + 16 > sizeof arena) return 0;
	used += (n + 15) & ~15u;
	if (zero) memset(arena + at, 0, n);
	return at;
}

static const char *const NAMES[] = {"_BinkSetFileOffset@8", "_BinkSetSoundTrack@8", "_BinkOpen@8", "_BinkGetError@0", "_BinkGetFrameBuffersInfo@8",
		"_BinkRegisterFrameBuffers@8", "_BinkOpenTrack@8", "_BinkGetTrackData@8", "_BinkDoFrame@4", "_BinkNextFrame@4", "_BinkCloseTrack@4", "_BinkClose@4"};
enum { SET_OFFSET, SET_TRACKS, OPEN, GET_ERROR, BUFFERS_INFO, REGISTER, OPEN_TRACK, TRACK_DATA, DO_FRAME, NEXT_FRAME, CLOSE_TRACK, CLOSE };
uint32_t xrc_bink_export(const char *name);
uint32_t xrc_bink_export(const char *name) {
	for (uint32_t i = 0; i < sizeof NAMES / sizeof *NAMES; i++)
		if (!strcmp(NAMES[i], name)) return 0x10001000u + i;
	return 0;
}

static uint32_t movie, info, tracks[4];
static uint64_t offset;
static const int channels_of[4] = {2, 1, 1, 2}, first_of[4] = {0, 2, 3, 4};
static uint32_t get(uint32_t at) {
	uint32_t v;
	memcpy(&v, arena + at, 4);
	return v;
}
static void set(uint32_t at, uint32_t v) { memcpy(arena + at, &v, 4); }
static void fill(uint32_t plane, int width, int height, int f, int kind) {
	uint32_t at = get(plane + 4), pitch = get(plane + 8);
	for (int y = 0; y < height; y++) {
		unsigned char *row = arena + at + (uint32_t)y * pitch;
		if (kind) memset(row, kind, (size_t)width);
		else if (y >= 720) memset(row, PADDING, (size_t)width);
		else {
			memset(row, 0, (size_t)width / 2);
			memset(row + width / 2, 255, (size_t)width / 2);
			if (y >= 300 && y < 420) memset(row + 580, SQUARE(f), 120);
			for (int x = 0; seen.hard && x < width; x++) { // (another noise in each picture: nothing takes more bits)
				static uint32_t noise = 1;
				noise ^= noise << 13, noise ^= noise >> 17, noise ^= noise << 5;
				row[x] = (unsigned char)(100 + (noise & 63));
			}
		}
	}
}
static uint32_t sound(int track, uint32_t to) { // (what belongs to the picture in work, all of it, as the game's decoder hands it over)
	int f = (int)get(movie + 12) - 1, from = (int)((long long)f * DEN * RATE / NUM), until = (int)((long long)(f + 1) * DEN * RATE / NUM);
	int16_t *at = (int16_t *)(void *)(arena + to);
	for (int t = from; t < until; t++)
		for (int k = 0; k < channels_of[track]; k++) {
			int since = t - BEFORE - (first_of[track] + k) * STEP;
			*at++ = since >= 0 && since < BURST ? (int16_t)(12000 * sin(since * 2 * M_PI * 80 / RATE)) : 0;
		}
	return (uint32_t)((until - from) * channels_of[track] * 2);
}

uint32_t xrc_call_guest(XCtx *c, uint32_t function, int n, const uint32_t *a);
uint32_t xrc_call_guest(XCtx *c, uint32_t function, int n, const uint32_t *a) {
	(void)n;
	seen.calls++;
	if (c->marked != 42) abort();
	switch (function - 0x10001000u) {
	case SET_OFFSET: offset = a[0] | (uint64_t)a[1] << 32; return 0;
	case OPEN:
		// (the drive is the original's folder: the Runtime's own mapping, by the environment)
		if (strcmp((char *)arena + a[0], "C:\\made up.wmp") || a[1] != 0x8084420u || (offset != 16 && offset != 5000000000ull)) return 0;
		movie = xrc_heap_alloc(0x600, 1);
		set(movie, W), set(movie + 4, H), set(movie + 8, FRAMES), set(movie + 12, 1), set(movie + 20, NUM), set(movie + 24, DEN), set(movie + 56, 4);
		return movie;
	case GET_ERROR: {
		uint32_t at = xrc_heap_alloc(64, 1);
		strcpy((char *)arena + at, "Not a Bink file.");
		return at;
	}
	case BUFFERS_INFO: set(a[1], 2), set(a[1] + 4, W), set(a[1] + 8, H), set(a[1] + 12, W / 2), set(a[1] + 16, H / 2), set(a[1] + 20, ~0u); return 0;
	case REGISTER: info = a[1]; return 0;
	case OPEN_TRACK: {
		uint32_t t = tracks[a[1]] = xrc_heap_alloc(64, 1);
		set(t, RATE), set(t + 4, 16), set(t + 8, (uint32_t)channels_of[a[1]]), set(t + 12, 16384);
		return t;
	}
	case TRACK_DATA:
		for (int t = 0; t < 4; t++)
			if (tracks[t] == a[0]) return sound(t, a[1]);
		abort();
	case DO_FRAME: {
		int f = (int)get(movie + 12) - 1;
		if (seen.die_at && f == seen.die_at && offset != 16) _exit(9); // (the second cutscene, in its middle)
		if (seen.unreadable && f == 30) return set(movie + 0x1c, 1), 0;
		uint32_t shown = (uint32_t)f & 1, b = info + 24 + shown * 48;
		fill(b, W, H, f, 0), fill(b + 12, W / 2, H / 2, f, CR), fill(b + 24, W / 2, H / 2, f, CB);
		set(info + 20, shown);
		return 0;
	}
	case NEXT_FRAME: set(movie + 12, get(movie + 12) + 1); return 0;
	case CLOSE_TRACK: seen.tracks_closed++; return 0;
	case CLOSE: seen.closed++; return 0;
	default: return 0;
	}
}
void xrc_bink_attach(XCtx *c) {
	c->marked = 42;
	seen.attached++;
	if (seen.no_decoder) xrc_bink_base = 0;
}
#else
static int failures;
#define EXPECT(condition) ((condition) ? (void)0 : (void)(failures++, printf("line %d: not so: %s\n", __LINE__, #condition)))
static int finish(void) {
	printf("%s\n", failures ? "FAILED" : "ok");
	return failures != 0;
}

static int status_has(const char *line) {
	static char all[8192] = "\n";
	FILE *f = fopen("status", "r");
	if (!f) return 0;
	size_t n = fread(all + 1, 1, sizeof all - 2, f);
	all[n + 1] = 0;
	fclose(f);
	char wanted[512];
	snprintf(wanted, sizeof wanted, "\n%s\n", line);
	return strstr(all, wanted) != NULL;
}
static int there(const char *path) {
	struct stat s;
	return stat(path, &s) == 0 && s.st_size > 0;
}

// ---- an MP4 looked at with Android's own decoders

typedef struct {
	int frames, samples, bad_colors, bad_squares;
	double loud[6][2]; // (for each channel, from when to when it is louder than a tenth of the burst)
} Looked;
static void look_at_picture(Looked *l, const uint8_t *p, AMediaFormat *format) {
	int stride = W, lines = 720, color = 21;
	AMediaFormat_getInt32(format, AMEDIAFORMAT_KEY_STRIDE, &stride);
	AMediaFormat_getInt32(format, AMEDIAFORMAT_KEY_SLICE_HEIGHT, &lines);
	AMediaFormat_getInt32(format, AMEDIAFORMAT_KEY_COLOR_FORMAT, &color);
	const uint8_t *c = p + stride * lines;
	int cb = color == 19 ? c[100 * stride / 2 + 100] : c[100 * stride + 200], cr = color == 19 ? c[stride / 2 * lines / 2 + 100 * stride / 2 + 100] : c[100 * stride + 201];
	int black = p[100 * stride + 200], white = p[100 * stride + 1100], last = p[719 * stride + 1100], square = p[360 * stride + 640];
	int wanted = 16 + (SQUARE(l->frames) * 219 + 127) / 255;
	// (Y 0 to 16, 255 to 235; Cb 90 to 95, Cr 200 to 191: BT.601's limited range. The last line is the picture's, not the padding)
	if (abs(black - 16) > 2 || abs(white - 235) > 2 || abs(last - 235) > 3 || abs(cb - 95) > 2 || abs(cr - 191) > 2) l->bad_colors++;
	if (abs(square - wanted) > 2) l->bad_squares++;
}
static void look_at_sound(Looked *l, const int16_t *s, int n) {
	for (int i = 0; i < n; i++)
		for (int k = 0; k < 6; k++)
			if (abs(s[i * 6 + k]) > 1200) {
				double at = (double)(l->samples + i) / RATE;
				if (l->loud[k][0] < 0) l->loud[k][0] = at;
				l->loud[k][1] = at;
			}
	l->samples += n;
}
static int decode(const char *path, const char *kind, Looked *l) {
	AMediaExtractor *x = AMediaExtractor_new();
	int fd = open(path, O_RDONLY), found = 0;
	struct stat s;
	if (fd < 0 || fstat(fd, &s) != 0 || AMediaExtractor_setDataSourceFd(x, fd, 0, s.st_size) != AMEDIA_OK) return 0;
	AMediaCodec *codec = NULL;
	for (size_t i = 0; i < AMediaExtractor_getTrackCount(x) && !found; i++) {
		AMediaFormat *f = AMediaExtractor_getTrackFormat(x, i);
		const char *mime = "";
		AMediaFormat_getString(f, AMEDIAFORMAT_KEY_MIME, &mime);
		if (!strncmp(mime, kind, strlen(kind))) {
			int w = 0, h = 0, standard = 0, range = 0;
			found = 1;
			if (kind[0] == 'v') {
				AMediaFormat_getInt32(f, AMEDIAFORMAT_KEY_WIDTH, &w), AMediaFormat_getInt32(f, AMEDIAFORMAT_KEY_HEIGHT, &h);
				AMediaFormat_getInt32(f, AMEDIAFORMAT_KEY_COLOR_STANDARD, &standard), AMediaFormat_getInt32(f, AMEDIAFORMAT_KEY_COLOR_RANGE, &range);
				EXPECT(w == 1280 && h == 720 && standard == 4 && range == 2);
			}
			AMediaExtractor_selectTrack(x, i);
			codec = AMediaCodec_createDecoderByType(mime);
			AMediaCodec_configure(codec, f, NULL, NULL, 0);
			AMediaCodec_start(codec);
		}
		AMediaFormat_delete(f);
	}
	for (int fed = 0, idle = 0; found && idle < 200;) {
		ssize_t at = fed ? -1 : AMediaCodec_dequeueInputBuffer(codec, 0);
		if (at >= 0) {
			size_t room;
			uint8_t *to = AMediaCodec_getInputBuffer(codec, (size_t)at, &room);
			ssize_t n = AMediaExtractor_readSampleData(x, to, room);
			long long when = AMediaExtractor_getSampleTime(x);
			fed = n < 0;
			AMediaCodec_queueInputBuffer(codec, (size_t)at, 0, fed ? 0 : (size_t)n, fed ? 0 : (uint64_t)when, fed ? AMEDIACODEC_BUFFER_FLAG_END_OF_STREAM : 0);
			AMediaExtractor_advance(x);
		}
		AMediaCodecBufferInfo info;
		at = AMediaCodec_dequeueOutputBuffer(codec, &info, 10000);
		idle = at >= 0 ? 0 : idle + 1;
		if (at < 0) continue;
		size_t room;
		uint8_t *p = AMediaCodec_getOutputBuffer(codec, (size_t)at, &room);
		if (info.size > 0 && p) {
			if (kind[0] == 'v') {
				AMediaFormat *f = AMediaCodec_getOutputFormat(codec);
				look_at_picture(l, p + info.offset, f);
				AMediaFormat_delete(f);
				l->frames++;
			} else look_at_sound(l, (const int16_t *)(const void *)(p + info.offset), info.size / 12);
		}
		AMediaCodec_releaseOutputBuffer(codec, (size_t)at, false);
		if (info.flags & AMEDIACODEC_BUFFER_FLAG_END_OF_STREAM) break;
	}
	if (codec) AMediaCodec_stop(codec), AMediaCodec_delete(codec);
	AMediaExtractor_delete(x);
	close(fd);
	return found;
}
static void whole(const char *path) {
	Looked l = {0};
	for (int k = 0; k < 6; k++) l.loud[k][0] = -1;
	EXPECT(decode(path, "video/", &l) && decode(path, "audio/", &l));
	printf("%s: %d pictures (%d of other colors, %d out of turn), %.3f s of sound:", path, l.frames, l.bad_colors, l.bad_squares, (double)l.samples / RATE);
	for (int k = 0; k < 6; k++) printf(" %.3f-%.3f", l.loud[k][0], l.loud[k][1]);
	printf("\n");
	EXPECT(l.frames == FRAMES && l.bad_colors == 0 && l.bad_squares == 0);
	double longer = (double)l.samples / RATE - (double)FRAMES * DEN / NUM;
	EXPECT(longer >= 0 && longer < 0.022); // (as long as the picture, and less than one frame of AAC's more)
	for (int k = 0; k < 6; k++) { // (each channel out of its own speaker, at its own moment)
		double from = (double)(BEFORE + k * STEP) / RATE;
		EXPECT(fabs(l.loud[k][0] - from) < 0.012 && fabs(l.loud[k][1] - from - (double)BURST / RATE) < 0.012);
	}
}

static const char *the_case;
static int the_runtime(void) { // (the game's main as the hook calls it: everything loaded, then the decoder's start, then the game's)
	static XCtx cpu;
	EXPECT(!getenv("XRC_APP_DIR")); // (no ff13.cfg to be found)
	EXPECT(!strcmp(getenv("XRC_CDRIVE"), "folder") && !strcmp(getenv("XRC_GAME_DIR"), "the game"));
	EXPECT(!strcmp(getenv("XRC_EXE"), "the game/white_data/prog/win/bin/ffxiiiimg.exe"));
	if (failures) printf("FAILED\n"), _exit(1);
	xrc_bink_attach(&cpu);
	printf("the game's start was reached\nFAILED\n");
	_exit(1);
}

int main(int argc, char **argv) {
	if (!strcmp(argv[0], "ff13")) return the_runtime();
	setvbuf(stdout, NULL, _IONBF, 0);
	the_case = argc > 1 ? argv[1] : "off";
	if (!strcmp(the_case, "off")) {
		XCtx cpu = {0};
		unlink("request"), unlink("request.taken");
		xrc_bink_attach(&cpu);
		EXPECT(seen.attached == 1 && seen.calls == 0); // (a game: its decoder starts, and nothing else)
		EXPECT(whiterecomp_smaller_start("request") != NULL); // (no request)
		xrc_bink_attach(&cpu);
		EXPECT(seen.attached == 2 && seen.calls == 0);
		return finish();
	}
	if (!strcmp(the_case, "whole")) { // (after make, or after a cut and make)
		EXPECT(status_has("state=done") && status_has("made=2") && status_has("frame=60") && status_has("frames=60"));
		EXPECT(there("request.taken") && !there("request"));
		EXPECT(!there("one.mp4.making") && !there("two.mp4.making"));
		whole("one.mp4"), whole("two.mp4");
		return finish();
	}
	if (!strcmp(the_case, "was-cut")) {
		EXPECT(status_has("state=making") && status_has("made=1") && status_has("at=5000000000") && status_has("to=two.mp4"));
		EXPECT(there("one.mp4") && !there("two.mp4")); // (nothing half made has the name of a whole one)
		return finish();
	}
	if (!strcmp(the_case, "was-unreadable")) {
		EXPECT(status_has("state=failed") && status_has("why=the original can't be read to its end") && status_has("made=0") && status_has("at=16"));
		EXPECT(!there("one.mp4") && !there("one.mp4.making"));
		return finish();
	}
	if (!strcmp(the_case, "was-other")) {
		EXPECT(status_has("state=failed") && status_has("why=not the pinned release's decoder") && status_has("made=0"));
		EXPECT(!there("one.mp4") && !there("one.mp4.making"));
		return finish();
	}
	if (!strcmp(the_case, "was-nowhere")) {
		EXPECT(status_has("state=failed") && status_has("why=the MP4 can't be made there") && status_has("made=0"));
		return finish();
	}
	if (!strcmp(the_case, "was-again")) { // (one.mp4 untouched, two.mp4 anew: kept.mp4 is one.mp4 as it was)
		struct stat one, two, kept;
		EXPECT(status_has("state=done") && status_has("made=1") && status_has("at=5000000000"));
		EXPECT(stat("one.mp4", &one) == 0 && stat("kept.mp4", &kept) == 0 && one.st_size == kept.st_size && one.st_mtime <= kept.st_mtime);
		EXPECT(stat("two.mp4", &two) == 0 && !there("two.mp4.making"));
		whole("two.mp4");
		return finish();
	}
	if (!strcmp(the_case, "again")) {
		const char *said = whiterecomp_smaller_start("request");
		if (said) return printf("%s\nFAILED\n", said), 1;
		sleep(60);
		return 1;
	}
	if (!strcmp(the_case, "was-bounded")) { // (after hard, bounded and odd, all at the same low average)
		struct stat hard, bounded, odd;
		EXPECT(status_has("state=done") && status_has("made=1"));
		EXPECT(stat("hard.mp4", &hard) == 0 && stat("bounded.mp4", &bounded) == 0 && stat("odd.mp4", &odd) == 0); // (whatever the encoder makes of it)
		printf("noise at a low average: %lld bytes, bounded %lld, with a bound that no codec has %lld\n", (long long)hard.st_size, (long long)bounded.st_size, (long long)odd.st_size);
		EXPECT(android_get_device_api_level() < 31 || bounded.st_size > 2 * hard.st_size); // (not so: this encoder passes the bound over)
		return finish();
	}
	if (!strcmp(the_case, "hard") || !strcmp(the_case, "bounded") || !strcmp(the_case, "odd")) {
		seen.hard = 1;
		FILE *r = fopen("request", "w");
		fprintf(r, "game=the game\nfrom=folder/made up.wmp\nstatus=status\nrate=500000\n%smake=16 %s.mp4\n",
				!strcmp(the_case, "bounded") ? "coarsest=28\n" : !strcmp(the_case, "odd") ? "coarsest=999\n" : "", the_case);
		fclose(r);
		const char *said = whiterecomp_smaller_start("request");
		if (said) return printf("%s\nFAILED\n", said), 1;
		sleep(60);
		return 1;
	}
	// make, cut, unreadable, other, nowhere: the hook's own mode, which ends the process
	unlink("one.mp4"), unlink("two.mp4"), unlink("status"), unlink("request.taken");
	seen.die_at = !strcmp(the_case, "cut") ? 40 : 0;
	seen.unreadable = !strcmp(the_case, "unreadable");
	seen.no_decoder = !strcmp(the_case, "other");
	FILE *f = fopen("request", "w");
	fprintf(f, "game=the game\nfrom=folder/made up.wmp\nstatus=status\nrate=3000000\ncoarsest=28\nmake=16 %s\nmake=5000000000 two.mp4\n",
			!strcmp(the_case, "nowhere") ? "no folder/one.mp4" : "one.mp4");
	fclose(f);
	setenv("XRC_APP_DIR", "somewhere", 1);
	const char *why = whiterecomp_smaller_start("request");
	if (why) return printf("%s\nFAILED\n", why), 1;
	EXPECT(whiterecomp_smaller_start("request") != NULL); // (not twice)
	sleep(60);
	printf("it didn't end\nFAILED\n");
	return 1;
}
#endif
