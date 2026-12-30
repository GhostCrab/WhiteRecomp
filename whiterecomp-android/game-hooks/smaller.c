// SPDX-License-Identifier: GPL-3.0-or-later
// Making the game's cutscenes smaller without playing it (ticket 81): linked into the game by the Build (the App's own, or
// device-checks/game_build.sh) and started by the App in a process of its own, with no Activity, no window and no sound output. The
// game's own library, translated, is the only decoder of its cutscenes on the device; its pictures and sound go to Android's own
// encoders, and out comes an MP4 as the Runtime plays it. The game's start is never reached: no Save and no option is read or
// written. Without a call of whiterecomp_smaller_start this changes nothing.
//
// whiterecomp_smaller_start(REQUEST) takes the request (renamed to REQUEST.taken, so that nothing starts twice) and returns at once: NULL,
// or why it can't begin. The work has a thread of its own, and the process ends with it. The request is lines of KEY=value:
//   game=FOLDER     the game's folder (its program and its decoder's library are read there)
//   from=FILE       the original (.wmp), which holds one cutscene or several
//   make=PLACE FILE the cutscene at that place of it (the first is at 16), and the MP4 to make. One line for each, made in this order
//   status=FILE     how far it is, written again at most once a second and at each cutscene's beginning and end
//   log=FILE        what the Runtime and this say meanwhile (without it: nothing kept)
//   video=TYPE      video/avc (without it) or video/hevc
//   rate=N          the picture's bits in a second, on average (default 5000000)
//   coarsest=N      how coarse a picture may get at most, by the codec's own measure (its quantizer, 0 to 51): a scene that needs more than
//                   the average to stay under it gets more. Android has a word for that since Android 12, and an encoder may pass it over: then the
//                   average alone counts. Where Android has none, or the encoder refuses it, the average is half as high again
//   quality=N       in place of that: the encoder's own measure of quality, 0 to 100, where it has one
//   sound=N         the sound's bits in a second (default 384000)
//   key=SECONDS     from one picture that stands alone to the next (default 2)
//   between=N       pictures between two others that lean on both (B frames; default 0)
//
// The status: state= (starting, making, done or failed), why=, made= (how many of the request's cutscenes are there), at= and to= (the
// place of the one in work and its MP4), frame= and frames= (of it), then figures in milliseconds and kB.
//
// Cut off at any moment: an MP4 has its name only once it is whole and on storage. Before that it is FILE.making, which the next run writes
// anew, so what a cut costs is the cutscene in work. A process that is gone while the status says "making" was cut off, or its decoder
// came to an end on the cutscene that at= names. What has to be made still is the App's to know: the request names no more than that.
//
// How it works: the Runtime loads the game and its decoder's library, and runs that library's own start (xrc_bink_attach) before the game's.
// There this takes over, on the game's thread with its CPU. The decoder is called by the names its library exports, with
// memory from the Runtime's allocator: it reads the original itself, from the place it is given, decodes a picture into the buffers it
// was given (full range, 1280x736), and hands over the sound of each of its four tracks. The picture loses its 16 lines of padding and is
// brought to limited range. The colors stay BT.601's, as the Runtime expects of an MP4. The tracks become 5.1.
// The Runtime's touchpoints: docs/upstream-touchpoints.md, "Making cutscenes smaller"
#include <android/api-level.h>
#include <errno.h>
#include <fcntl.h>
#include <media/NdkMediaCodec.h>
#include <media/NdkMediaFormat.h>
#include <media/NdkMediaMuxer.h>
#include <pthread.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/stat.h>
#include <time.h>
#include <unistd.h>

// ---- the Runtime's

typedef struct XCtx XCtx; // (the game's CPU: handed on, never looked into)
extern unsigned char *xrc_mem;
extern uint32_t xrc_bink_base; // (0: the decoder's library isn't there, or isn't the one that was translated)
uint32_t xrc_bink_export(const char *name);
uint32_t xrc_call_guest(XCtx *c, uint32_t function, int n, const uint32_t *args);
uint32_t xrc_heap_alloc(uint32_t n, int zero);
int main(int argc, char **argv); // (the game's: it loads everything and would then start the game)
void __real_xrc_bink_attach(XCtx *c);
void __wrap_xrc_bink_attach(XCtx *c);

__attribute__((visibility("default"))) const char *whiterecomp_smaller_start(const char *request_file); // (for the App, by this name)

// ---- the request

enum { VALUE = 1024, MOST = 64 };
static struct {
	int on, n, rate, coarsest, quality, sound, key, between;
	char game[VALUE], from[VALUE], status[VALUE], log[VALUE], video[64];
	struct {
		unsigned long long place;
		char to[VALUE];
	} make[MOST];
} request = {.rate = 5000000, .quality = -1, .sound = 384000, .key = 2, .video = "video/avc"};

static long long now_us(void) {
	struct timespec t;
	clock_gettime(CLOCK_MONOTONIC, &t);
	return (long long)t.tv_sec * 1000000 + t.tv_nsec / 1000;
}

static int take_line(char *line) {
	char *value = strchr(line, '=');
	if (line[0] == '#' || !value) return 1;
	*value++ = 0;
	if (!strcmp(line, "game")) snprintf(request.game, VALUE, "%s", value);
	else if (!strcmp(line, "from")) snprintf(request.from, VALUE, "%s", value);
	else if (!strcmp(line, "status")) snprintf(request.status, VALUE, "%s", value);
	else if (!strcmp(line, "log")) snprintf(request.log, VALUE, "%s", value);
	else if (!strcmp(line, "video")) snprintf(request.video, sizeof request.video, "%s", value);
	else if (!strcmp(line, "rate")) request.rate = atoi(value);
	else if (!strcmp(line, "coarsest")) request.coarsest = atoi(value);
	else if (!strcmp(line, "quality")) request.quality = atoi(value);
	else if (!strcmp(line, "sound")) request.sound = atoi(value);
	else if (!strcmp(line, "key")) request.key = atoi(value);
	else if (!strcmp(line, "between")) request.between = atoi(value);
	else if (!strcmp(line, "make")) {
		char *to;
		unsigned long long place = strtoull(value, &to, 10);
		if (request.n == MOST || to == value || *to != ' ' || !to[1]) return 0;
		request.make[request.n].place = place;
		snprintf(request.make[request.n++].to, VALUE, "%s", to + 1);
	}
	return 1;
}

// ---- the status

static struct {
	const char *state;
	char why[256];
	int made;
	unsigned frame, frames;
	long long start_us, begun_us, decode_us, picture_us, sound_us, wait_us, written_us;
} status = {.state = "starting"};

static long memory_kb(const char *line) {
	char buf[256];
	long kb = 0;
	FILE *f = fopen("/proc/self/status", "r");
	if (!f) return 0;
	while (fgets(buf, sizeof buf, f))
		if (!strncmp(buf, line, strlen(line))) sscanf(buf + strlen(line), "%ld", &kb);
	fclose(f);
	return kb;
}

static void write_status(int now) {
	long long t = now_us();
	if (!now && t - status.written_us < 1000000) return;
	status.written_us = t;
	char tmp[VALUE + 8];
	snprintf(tmp, sizeof tmp, "%s.tmp", request.status);
	FILE *f = fopen(tmp, "w");
	if (!f) return;
	int at = status.made < request.n ? status.made : request.n - 1;
	fprintf(f, "state=%s\nwhy=%s\nmade=%d\nat=%llu\nto=%s\nframe=%u\nframes=%u\n", status.state, status.why, status.made, request.make[at].place,
			request.make[at].to, status.frame, status.frames);
	// (of the whole run: until the decoder was there, then in the decoder, for the picture's range, for the sound, and waiting for the encoder)
	fprintf(f, "start_ms=%lld\nrun_ms=%lld\ndecode_ms=%lld\npicture_ms=%lld\nsound_ms=%lld\nwait_ms=%lld\nrss_kb=%ld\npeak_kb=%ld\n",
			(status.begun_us - status.start_us) / 1000, (t - status.start_us) / 1000, status.decode_us / 1000, status.picture_us / 1000,
			status.sound_us / 1000, status.wait_us / 1000, memory_kb("VmRSS:"), memory_kb("VmHWM:"));
	if (fclose(f) == 0) rename(tmp, request.status);
}

static int failed(const char *why) {
	if (!status.why[0]) snprintf(status.why, sizeof status.why, "%s", why); // (the first reason is the one that counts)
	return 0;
}

// ---- the encoders and the MP4

typedef struct Packet {
	struct Packet *next;
	AMediaCodecBufferInfo info;
	uint8_t bytes[];
} Packet;
typedef struct {
	AMediaCodec *codec;
	ssize_t track; // (-1: the encoder hasn't said yet what it makes)
	int ended;
	unsigned long long packets;
	Packet *first, **last; // (what came before the other encoder's word: an MP4 begins once both tracks are known)
} Encoder;
typedef struct {
	Encoder video, audio;
	AMediaMuxer *muxer;
	int writing, stride, lines;
} Out;

static int encoder_open(Encoder *e, const char *type, AMediaFormat *format) {
	e->track = -1;
	e->last = &e->first;
	e->codec = AMediaCodec_createEncoderByType(type);
	if (!e->codec) return failed("this device has no such encoder");
	media_status_t s = AMediaCodec_configure(e->codec, format, NULL, NULL, AMEDIACODEC_CONFIGURE_FLAG_ENCODE);
	if (s == AMEDIA_OK) s = AMediaCodec_start(e->codec);
	if (s == AMEDIA_OK) return 1;
	fprintf(stderr, "whiterecomp: smaller: %s refuses %s (%d)\n", type, AMediaFormat_toString(format), (int)s);
	return failed("the encoder refuses these settings");
}
static void encoder_close(Encoder *e) {
	if (e->codec) {
		AMediaCodec_stop(e->codec);
		AMediaCodec_delete(e->codec);
	}
	while (e->first) {
		Packet *p = e->first;
		e->first = p->next;
		free(p);
	}
	memset(e, 0, sizeof *e);
}

static int write_kept(Out *o, Encoder *e) {
	while (e->first) {
		Packet *p = e->first;
		if (AMediaMuxer_writeSampleData(o->muxer, (size_t)e->track, p->bytes, &p->info) != AMEDIA_OK) return failed("the MP4 can't be written");
		e->first = p->next;
		free(p);
	}
	e->last = &e->first;
	return 1;
}

// What an encoder has ready goes into the MP4, waiting up to wait microseconds for the first
static int drain(Out *o, Encoder *e, long long wait) {
	while (!e->ended) {
		AMediaCodecBufferInfo info;
		ssize_t at = AMediaCodec_dequeueOutputBuffer(e->codec, &info, wait);
		wait = 0;
		if (at == AMEDIACODEC_INFO_TRY_AGAIN_LATER) return 1;
		if (at == AMEDIACODEC_INFO_OUTPUT_BUFFERS_CHANGED) continue;
		if (at == AMEDIACODEC_INFO_OUTPUT_FORMAT_CHANGED) {
			AMediaFormat *format = AMediaCodec_getOutputFormat(e->codec);
			fprintf(stderr, "whiterecomp: smaller: the encoder makes %s\n", AMediaFormat_toString(format));
			if (e->track < 0) e->track = AMediaMuxer_addTrack(o->muxer, format);
			AMediaFormat_delete(format);
			if (e->track < 0) return failed("the MP4 takes no such track");
			if (o->video.track >= 0 && o->audio.track >= 0) {
				if (AMediaMuxer_start(o->muxer) != AMEDIA_OK) return failed("the MP4 can't be begun");
				o->writing = 1;
				if (!write_kept(o, &o->video) || !write_kept(o, &o->audio)) return 0;
			}
			continue;
		}
		if (at < 0) return failed("the encoder stopped");
		size_t size;
		uint8_t *bytes = AMediaCodec_getOutputBuffer(e->codec, (size_t)at, &size);
		int ok = 1;
		if (info.flags & AMEDIACODEC_BUFFER_FLAG_END_OF_STREAM) e->ended = 1;
		// (the decoder's settings came with the format already)
		if (info.size > 0 && bytes && !(info.flags & AMEDIACODEC_BUFFER_FLAG_CODEC_CONFIG)) {
			e->packets++;
			if (o->writing) ok = AMediaMuxer_writeSampleData(o->muxer, (size_t)e->track, bytes, &info) == AMEDIA_OK;
			else {
				Packet *p = malloc(sizeof *p + (size_t)info.size);
				ok = p != NULL;
				if (p) {
					p->next = NULL;
					p->info = info;
					p->info.offset = 0;
					memcpy(p->bytes, bytes + info.offset, (size_t)info.size);
					*e->last = p;
					e->last = &p->next;
				}
			}
		}
		AMediaCodec_releaseOutputBuffer(e->codec, (size_t)at, false);
		if (!ok) return failed("the MP4 can't be written");
	}
	return 1;
}

// A free input buffer of an encoder, both kept going meanwhile
static ssize_t input(Out *o, Encoder *e) {
	long long from = now_us();
	for (;;) {
		ssize_t at = AMediaCodec_dequeueInputBuffer(e->codec, 0);
		if (at >= 0) return at;
		if (at != AMEDIACODEC_INFO_TRY_AGAIN_LATER) return failed("the encoder takes no more"), -1;
		if (now_us() - from > 20000000) return failed("the encoder takes nothing for 20 s"), -1;
		if (!drain(o, &o->audio, 0) || !drain(o, e, 2000)) return -1;
		write_status(0);
	}
}

static int video_open(Encoder *e, unsigned w, unsigned h, unsigned num, unsigned den, int bounded) {
	AMediaFormat *f = AMediaFormat_new();
	int hevc = !strcmp(request.video, "video/hevc");
	AMediaFormat_setString(f, AMEDIAFORMAT_KEY_MIME, request.video);
	AMediaFormat_setInt32(f, AMEDIAFORMAT_KEY_WIDTH, (int)w);
	AMediaFormat_setInt32(f, AMEDIAFORMAT_KEY_HEIGHT, (int)h);
	AMediaFormat_setInt32(f, AMEDIAFORMAT_KEY_COLOR_FORMAT, 21); // (COLOR_FormatYUV420SemiPlanar: Y, then Cb and Cr in turn)
	AMediaFormat_setFloat(f, AMEDIAFORMAT_KEY_FRAME_RATE, (float)num / (float)den);
	AMediaFormat_setInt32(f, AMEDIAFORMAT_KEY_I_FRAME_INTERVAL, request.key);
	AMediaFormat_setInt32(f, AMEDIAFORMAT_KEY_PROFILE, hevc ? 1 : 8); // (HEVCProfileMain, AVCProfileHigh: 8 bits)
	if (request.quality >= 0) {
		AMediaFormat_setInt32(f, AMEDIAFORMAT_KEY_BITRATE_MODE, 0); // (BITRATE_MODE_CQ)
		AMediaFormat_setInt32(f, "quality", request.quality);
	} else AMediaFormat_setInt32(f, AMEDIAFORMAT_KEY_BITRATE_MODE, 1); // (BITRATE_MODE_VBR)
	if (bounded) AMediaFormat_setInt32(f, "video-qp-max", request.coarsest);
	AMediaFormat_setInt32(f, AMEDIAFORMAT_KEY_BIT_RATE, request.coarsest && !bounded ? request.rate / 2 * 3 : request.rate);
	AMediaFormat_setInt32(f, "max-bframes", request.between);
	AMediaFormat_setInt32(f, AMEDIAFORMAT_KEY_PRIORITY, 1); // (not in real time)
	AMediaFormat_setInt32(f, AMEDIAFORMAT_KEY_OPERATING_RATE, 480); // (as fast as it goes: far above what the decoder gives)
	AMediaFormat_setInt32(f, AMEDIAFORMAT_KEY_COLOR_STANDARD, 4); // (COLOR_STANDARD_BT601_NTSC, as Upstream's MP4s are marked)
	AMediaFormat_setInt32(f, AMEDIAFORMAT_KEY_COLOR_TRANSFER, 3); // (COLOR_TRANSFER_SDR_VIDEO)
	AMediaFormat_setInt32(f, AMEDIAFORMAT_KEY_COLOR_RANGE, 2); // (COLOR_RANGE_LIMITED)
	int ok = encoder_open(e, request.video, f);
	AMediaFormat_delete(f);
	return ok;
}

static int out_open(Out *o, const char *to, unsigned w, unsigned h, unsigned num, unsigned den) {
	int fd = open(to, O_RDWR | O_CREAT | O_TRUNC | O_CLOEXEC, 0660);
	if (fd < 0) return failed("the MP4 can't be made there");
	o->muxer = AMediaMuxer_new(fd, AMEDIAMUXER_OUTPUT_FORMAT_MPEG_4);
	close(fd); // (the muxer has its own)
	if (!o->muxer) return failed("Android makes no MP4 here");
	int bounded = request.coarsest > 0 && android_get_device_api_level() >= 31, ok = video_open(&o->video, w, h, num, den, bounded);
	if (!ok && bounded) { // (an encoder that wants none: once more without it, and nothing has failed yet)
		encoder_close(&o->video);
		status.why[0] = 0;
		ok = video_open(&o->video, w, h, num, den, 0);
	}
	if (!ok) return 0;
	AMediaFormat *in = AMediaCodec_getInputFormat(o->video.codec);
	if (!in || !AMediaFormat_getInt32(in, AMEDIAFORMAT_KEY_STRIDE, &o->stride) || o->stride < (int)w) o->stride = (int)w;
	if (!in || !AMediaFormat_getInt32(in, AMEDIAFORMAT_KEY_SLICE_HEIGHT, &o->lines) || o->lines < (int)h) o->lines = (int)h;
	if (in) fprintf(stderr, "whiterecomp: smaller: the encoder takes %s\n", AMediaFormat_toString(in)), AMediaFormat_delete(in);
	AMediaFormat *f = AMediaFormat_new();
	AMediaFormat_setString(f, AMEDIAFORMAT_KEY_MIME, "audio/mp4a-latm");
	AMediaFormat_setInt32(f, AMEDIAFORMAT_KEY_SAMPLE_RATE, 48000);
	AMediaFormat_setInt32(f, AMEDIAFORMAT_KEY_CHANNEL_COUNT, 6);
	AMediaFormat_setInt32(f, AMEDIAFORMAT_KEY_CHANNEL_MASK, 0x3f); // (front left and right, center, bass, back left and right)
	AMediaFormat_setInt32(f, AMEDIAFORMAT_KEY_AAC_PROFILE, 2); // (AACObjectLC)
	AMediaFormat_setInt32(f, AMEDIAFORMAT_KEY_BIT_RATE, request.sound);
	ok = encoder_open(&o->audio, "audio/mp4a-latm", f);
	AMediaFormat_delete(f);
	return ok;
}
static void out_close(Out *o) {
	encoder_close(&o->video);
	encoder_close(&o->audio);
	if (o->muxer) AMediaMuxer_delete(o->muxer);
	o->muxer = NULL;
}

// ---- the decoder

enum { TRACKS = 4, CHANNELS = 6, AUDIO_FRAMES = 1024 };
enum { BUFFERS = 0, Y_WIDTH = 4, Y_HEIGHT = 8, C_WIDTH = 12, C_HEIGHT = 16, SHOWN = 20, FIRST_BUFFER = 24, BUFFER_BYTES = 48, PLANE_BYTES = 12 };
enum { READ_ERROR = 28 }; // (in the movie's own record, whose first words are its width, height and number of pictures)
enum { MOST_BUFFERS = 4, INFO_BYTES = FIRST_BUFFER + 8 * BUFFER_BYTES };
// The decoder's own flags for opening: at the place set before, the sound tracks chosen before, picture buffers of ours, no thread for
// reading, no picture left out
enum { OPEN_FLAGS = 0x20 | 0x4000 | 0x400 | 0x8000000 | 0x80000 };

// The hook's own blocks of the game's memory, from the Runtime's allocator: what the decoder is given to read and to fill. One of each for the
// whole run, used again by the next cutscene. ours() is the only way to them, and it answers for nothing else: what isn't wholly inside
// one of them has no address here
enum { PATH, INFO, PLANES, SOUND = PLANES + MOST_BUFFERS * 3, BLOCKS = SOUND + 4 };
static struct {
	uint32_t at, bytes;
} blocks[BLOCKS];
static uint8_t *ours(uint32_t own_block, uint32_t bytes) {
	for (int i = 0; i < BLOCKS; i++)
		if (blocks[i].at && own_block >= blocks[i].at && bytes <= blocks[i].bytes && own_block - blocks[i].at <= blocks[i].bytes - bytes)
			return xrc_mem + own_block;
	return NULL;
}
static uint32_t block(int i, uint32_t bytes) { // (on a multiple of 64, for the decoder's vector instructions; 0: no memory)
	if (blocks[i].bytes >= bytes) return blocks[i].at;
	uint32_t p = xrc_heap_alloc(bytes + 64, 1); // (a smaller one from before is let go with the process: all cutscenes have one size)
	blocks[i].at = p ? (p + 63) & ~63u : 0, blocks[i].bytes = p ? bytes : 0;
	return blocks[i].at;
}
static uint32_t own_word(uint32_t at) {
	uint32_t v = 0;
	const uint8_t *from = ours(at, 4);
	if (from) memcpy(&v, from, 4);
	return v;
}
static void set_own_word(uint32_t at, uint32_t v) {
	uint8_t *to = ours(at, 4);
	if (to) memcpy(to, &v, 4);
}

// The decoder's own records are read as game_state.c's take() reads the game's: through a pipe, so that an address with nothing behind it is
// an error, and not the end of the process
static int take(uint32_t addr, void *out, uint32_t n) {
	static int pipe_end[2] = {-1, -1};
	if (addr < 0x10000u || addr > 0xfff00000u - n) return 0;
	if (pipe_end[0] < 0 && pipe(pipe_end) != 0) return 0;
	ssize_t in = write(pipe_end[1], xrc_mem + addr, n);
	if (in <= 0) return 0;
	return read(pipe_end[0], out, (size_t)in) == in && in == (ssize_t)n;
}
static uint32_t word(uint32_t at) { // (0 where it can't be read, which none of those looked at may be, but for the read error)
	uint32_t v = 0;
	return take(at, &v, 4) ? v : 0;
}

typedef struct {
	XCtx *c;
	uint32_t movie, info, track[TRACKS], sound[TRACKS], sound_bytes[TRACKS];
	unsigned w, h, frames, num, den;
	int16_t *kept[TRACKS]; // (each track's sound that waits for the others')
	size_t have[TRACKS], room[TRACKS];
	unsigned long long fed; // (moments of sound given to the encoder)
	size_t early[TRACKS]; // (samples of each track's beginning still to be left out: ENCODER_DELAY)
} Source;
static const int CHANNELS_OF[TRACKS] = {2, 1, 1, 2}; // (front left and right; center; bass; back left and right)
// Where Android's AAC encoder wants them: the center first and the bass last, AAC's own order, whatever the channel mask says (seen on
// Android 13: in the usual order each came out of another speaker)
static const int FIRST_CHANNEL[TRACKS] = {1, 0, 5, 3};
// What it puts before the first moment of sound (seen: 2,048 moments, 43 ms). Nothing in the MP4 tells a player to leave that out, so as
// much of the beginning is left out here, and the sound stands where it belongs
enum { ENCODER_DELAY = 2048 };

static uint32_t call(XCtx *c, const char *name, int n, uint32_t a, uint32_t b) {
	uint32_t args[2] = {a, b}, function = xrc_bink_export(name);
	return function ? xrc_call_guest(c, function, n, args) : 0;
}

static int source_open(Source *s, XCtx *c, const char *name, unsigned long long place) {
	static const char *const NEEDED[] = {"_BinkSetFileOffset@8", "_BinkSetSoundTrack@8", "_BinkOpen@8", "_BinkGetFrameBuffersInfo@8",
			"_BinkRegisterFrameBuffers@8", "_BinkOpenTrack@8", "_BinkGetTrackData@8", "_BinkDoFrame@4", "_BinkNextFrame@4", "_BinkCloseTrack@4",
			"_BinkClose@4"};
	for (size_t i = 0; i < sizeof NEEDED / sizeof *NEEDED; i++)
		if (!xrc_bink_export(NEEDED[i])) return failed("the game's decoder lacks a call");
	s->c = c;
	uint32_t path = block(PATH, VALUE);
	s->info = block(INFO, INFO_BYTES);
	if (!path || !s->info) return failed("no memory");
	snprintf((char *)ours(path, VALUE), VALUE, "C:\\%s", name);
	memset(ours(s->info, INFO_BYTES), 0, INFO_BYTES);
	call(c, "_BinkSetSoundTrack@8", 2, 0, 0); // (none is played: each is fetched below)
	call(c, "_BinkSetFileOffset@8", 2, (uint32_t)place, (uint32_t)(place >> 32));
	s->movie = call(c, "_BinkOpen@8", 2, path, OPEN_FLAGS);
	if (!s->movie) {
		uint32_t why = call(c, "_BinkGetError@0", 0, 0, 0);
		char error[128] = "?", said[200];
		for (size_t i = 0; why && i + 1 < sizeof error && take(why + (uint32_t)i, &error[i], 1) && error[i]; i++) error[i + 1] = 0;
		error[strcspn(error, "\r\n")] = 0;
		snprintf(said, sizeof said, "the decoder can't open it: %s", error);
		return failed(said);
	}
	s->w = word(s->movie), s->h = word(s->movie + 4), s->frames = word(s->movie + 8);
	s->num = word(s->movie + 20), s->den = word(s->movie + 24);
	// (all 106 are 1280x736 with 16 lines of padding below, at 29.97 in a second, with these four tracks)
	if (s->w != 1280 || (s->h != 736 && s->h != 720) || !s->frames || !s->num || !s->den) return failed("not a cutscene as the game's are");
	s->h = 720;
	call(c, "_BinkGetFrameBuffersInfo@8", 2, s->movie, s->info);
	uint32_t n = own_word(s->info + BUFFERS), yw = own_word(s->info + Y_WIDTH), yh = own_word(s->info + Y_HEIGHT), cw = own_word(s->info + C_WIDTH),
			 ch = own_word(s->info + C_HEIGHT);
	if (!n || n > MOST_BUFFERS || yw < s->w || yh < s->h || cw < s->w / 2 || ch < s->h / 2 || yw > 4096 || yh > 4096) return failed("picture buffers of another kind");
	for (uint32_t i = 0; i < n; i++)
		for (uint32_t p = 0; p < 3; p++) { // (Y, Cr, Cb; the fourth would be how clear each point is)
			uint32_t plane = s->info + FIRST_BUFFER + i * BUFFER_BYTES + p * PLANE_BYTES, pitch = ((p ? cw : yw) + 15) & ~15u;
			uint32_t at = block(PLANES + (int)(i * 3 + p), pitch * (p ? ch : yh));
			if (!at) return failed("no memory");
			set_own_word(plane + 4, at), set_own_word(plane + 8, pitch);
		}
	call(c, "_BinkRegisterFrameBuffers@8", 2, s->movie, s->info);
	for (int t = 0; t < TRACKS; t++) {
		s->track[t] = call(c, "_BinkOpenTrack@8", 2, s->movie, (uint32_t)t);
		if (!s->track[t]) return failed("a sound track is missing");
		if (word(s->track[t]) != 48000 || word(s->track[t] + 4) != 16 || word(s->track[t] + 8) != (uint32_t)CHANNELS_OF[t]) return failed("sound of another kind");
		s->sound_bytes[t] = word(s->track[t] + 12);
		s->sound[t] = block(SOUND + t, s->sound_bytes[t]);
		s->early[t] = (size_t)(ENCODER_DELAY * CHANNELS_OF[t]);
		if (!s->sound[t]) return failed("no memory");
	}
	return 1;
}
static void source_close(Source *s) {
	for (int t = 0; t < TRACKS; t++) {
		if (s->track[t]) call(s->c, "_BinkCloseTrack@4", 1, s->track[t], 0);
		free(s->kept[t]);
	}
	if (s->movie) call(s->c, "_BinkClose@4", 1, s->movie, 0);
}

// Full range to limited, rounded: Y 0..255 to 16..235, Cb and Cr around 128 to 16..240. In 16 bits throughout, eight points at a time
static inline uint8_t by_255(uint16_t v) { // (v / 255, rounded, for all that comes here)
	v = (uint16_t)(v + 128);
	return (uint8_t)((uint16_t)(v + (v >> 8)) >> 8);
}
static int picture(const Source *s, uint8_t *to, int stride, int lines) {
	uint32_t shown = own_word(s->info + SHOWN);
	uint32_t b = s->info + FIRST_BUFFER + shown * BUFFER_BYTES;
	uint32_t yp = own_word(b + 8), rp = own_word(b + PLANE_BYTES + 8), bp = own_word(b + 2 * PLANE_BYTES + 8);
	const uint8_t *y = ours(own_word(b + 4), yp * s->h), *cr = ours(own_word(b + PLANE_BYTES + 4), rp * (s->h / 2)),
				  *cb = ours(own_word(b + 2 * PLANE_BYTES + 4), bp * (s->h / 2));
	if (shown >= own_word(s->info + BUFFERS) || !y || !cr || !cb) return failed("the decoder gave no picture");
	for (unsigned l = 0; l < s->h; l++, y += yp) {
		uint8_t *row = to + (size_t)l * (size_t)stride;
		for (unsigned x = 0; x < s->w; x++) row[x] = (uint8_t)(16 + by_255((uint16_t)(y[x] * 219)));
	}
	to += (size_t)stride * (size_t)lines;
	for (unsigned l = 0; l < s->h / 2; l++, cb += bp, cr += rp) {
		uint8_t *row = to + (size_t)l * (size_t)stride;
		for (unsigned x = 0; x < s->w / 2; x++) {
			row[2 * x] = by_255((uint16_t)(cb[x] * 224 + 3968)); // (3968: 128 * 31, what keeps 128 where it is)
			row[2 * x + 1] = by_255((uint16_t)(cr[x] * 224 + 3968));
		}
	}
	return 1;
}

static int fetch_sound(Source *s) {
	for (int t = 0; t < TRACKS; t++) {
		uint32_t bytes = call(s->c, "_BinkGetTrackData@8", 2, s->track[t], s->sound[t]);
		const uint8_t *from = ours(s->sound[t], bytes);
		if (bytes > s->sound_bytes[t] || !from) return failed("more sound than its track says");
		size_t n = bytes / 2, skip = s->early[t] < n ? s->early[t] : n;
		s->early[t] -= skip, n -= skip;
		if (s->have[t] + n > s->room[t]) {
			size_t room = (s->have[t] + n) * 2;
			int16_t *grown = realloc(s->kept[t], room * 2);
			if (!grown) return failed("no memory");
			s->kept[t] = grown;
			s->room[t] = room;
		}
		memcpy(s->kept[t] + s->have[t], from + skip * 2, n * 2);
		s->have[t] += n;
	}
	return 1;
}

// The sound that all tracks have goes to the encoder, whole frames of AAC's up to the moment `until`; at the end, silence fills what is missing
static int give_sound(Source *s, Out *o, unsigned long long until, int end) {
	while (s->fed < until) {
		size_t n = AUDIO_FRAMES;
		for (int t = 0; t < TRACKS && !end; t++)
			if (s->have[t] / (size_t)CHANNELS_OF[t] < n) return 1;
		ssize_t at = input(o, &o->audio);
		if (at < 0) return 0;
		size_t room;
		int16_t *to = (int16_t *)AMediaCodec_getInputBuffer(o->audio.codec, (size_t)at, &room);
		if (!to || room < n * CHANNELS * 2) return failed("the sound's encoder takes too little at once");
		memset(to, 0, n * CHANNELS * 2);
		for (int t = 0; t < TRACKS; t++) {
			size_t channels = (size_t)CHANNELS_OF[t], have = s->have[t] / channels, m = have < n ? have : n;
			for (size_t i = 0; i < m; i++)
				for (size_t k = 0; k < channels; k++) to[i * CHANNELS + (size_t)FIRST_CHANNEL[t] + k] = s->kept[t][i * channels + k];
			s->have[t] -= m * channels;
			memmove(s->kept[t], s->kept[t] + m * channels, s->have[t] * 2);
		}
		if (AMediaCodec_queueInputBuffer(o->audio.codec, (size_t)at, 0, n * CHANNELS * 2, s->fed * 1000000 / 48000, 0) != AMEDIA_OK)
			return failed("the sound's encoder takes no more");
		s->fed += n;
	}
	return 1;
}

static int end_input(Out *o, Encoder *e) {
	ssize_t at = input(o, e);
	return at >= 0 && AMediaCodec_queueInputBuffer(e->codec, (size_t)at, 0, 0, 0, AMEDIACODEC_BUFFER_FLAG_END_OF_STREAM) == AMEDIA_OK;
}

static int convert(Source *s, Out *o) {
	// (the sound is as long as the picture, up to a whole frame of AAC's: the encoder drops one that isn't full)
	unsigned long long moments = (unsigned long long)s->frames * s->den * 48000 / s->num;
	moments = (moments + AUDIO_FRAMES - 1) / AUDIO_FRAMES * AUDIO_FRAMES;
	for (unsigned f = 0; f < s->frames; f++) {
		long long t0 = now_us();
		call(s->c, "_BinkDoFrame@4", 1, s->movie, 0);
		if (word(s->movie + READ_ERROR)) return failed("the original can't be read to its end");
		long long t1 = now_us();
		if (!fetch_sound(s) || !give_sound(s, o, moments, 0)) return 0;
		long long t2 = now_us();
		ssize_t at = input(o, &o->video);
		if (at < 0) return 0;
		long long t3 = now_us();
		size_t room, needed = (size_t)o->stride * ((size_t)o->lines + s->h / 2);
		uint8_t *to = AMediaCodec_getInputBuffer(o->video.codec, (size_t)at, &room);
		if (!to || room < needed) return failed("the encoder takes too little at once");
		if (!picture(s, to, o->stride, o->lines)) return 0;
		if (AMediaCodec_queueInputBuffer(o->video.codec, (size_t)at, 0, needed, (uint64_t)f * s->den * 1000000 / s->num, 0) != AMEDIA_OK)
			return failed("the encoder takes no more");
		long long t4 = now_us();
		if (!drain(o, &o->video, 0) || !drain(o, &o->audio, 0)) return 0;
		if (f + 1 < s->frames) call(s->c, "_BinkNextFrame@4", 1, s->movie, 0);
		status.decode_us += t1 - t0, status.sound_us += t2 - t1, status.wait_us += t3 - t2, status.picture_us += t4 - t3;
		status.frame = f + 1;
		write_status(0);
	}
	if (!give_sound(s, o, moments, 1) || !end_input(o, &o->video) || !end_input(o, &o->audio)) return failed("the encoders can't be ended");
	for (long long from = now_us(); !o->video.ended || !o->audio.ended;) {
		if (!drain(o, &o->video, 5000) || !drain(o, &o->audio, 5000)) return 0;
		if (now_us() - from > 20000000) return failed("the encoders don't end");
	}
	if (o->video.packets != s->frames) {
		char why[100];
		snprintf(why, sizeof why, "the encoder made %llu pictures of %u", o->video.packets, s->frames);
		return failed(why);
	}
	return o->writing || failed("nothing was made");
}

static int make(XCtx *c, const char *name, unsigned long long place, const char *to) {
	char making[VALUE + 16];
	snprintf(making, sizeof making, "%s.making", to);
	Source s = {0};
	Out o = {0};
	int ok = source_open(&s, c, name, place);
	status.frame = 0, status.frames = s.frames;
	write_status(1);
	ok = ok && out_open(&o, making, s.w, s.h, s.num, s.den) && convert(&s, &o);
	if (ok && AMediaMuxer_stop(o.muxer) != AMEDIA_OK) ok = failed("the MP4 can't be finished");
	out_close(&o);
	source_close(&s);
	// (on storage before it has its name: whatever has that name is whole, also after a battery that died)
	int fd = ok ? open(making, O_RDWR | O_CLOEXEC) : -1;
	if (ok && (fd < 0 || fsync(fd) != 0)) ok = failed("the MP4 can't be kept");
	if (fd >= 0) close(fd);
	if (ok && rename(making, to) != 0) ok = failed("the MP4 can't get its name");
	if (!ok) unlink(making);
	return ok;
}

// ---- the start

void __wrap_xrc_bink_attach(XCtx *c) {
	__real_xrc_bink_attach(c);
	if (!request.on) return;
	status.begun_us = now_us();
	const char *name = strrchr(request.from, '/') + 1;
	int ok = xrc_bink_base != 0 || failed("not the pinned release's decoder"); // (before anything of it is called)
	if (ok) status.state = "making";
	while (ok && status.made < request.n) {
		ok = make(c, name, request.make[status.made].place, request.make[status.made].to);
		if (ok) status.made++;
	}
	status.state = ok ? "done" : "failed";
	write_status(1);
	fprintf(stderr, "whiterecomp: smaller: %s%s%s: %d of %d made\n", status.state, ok ? "" : ": ", status.why, status.made, request.n);
	_exit(0); // (none of the game's own ways out: there is no game, and no Activity to finish)
}

static void *run(void *nothing) {
	char program[] = "ff13", *argv[] = {program, NULL};
	(void)nothing;
	main(1, argv);
	// (only when the game couldn't be loaded: the log says why)
	status.state = "failed";
	failed("the game can't be loaded");
	write_status(1);
	_exit(0);
	return NULL;
}

const char *whiterecomp_smaller_start(const char *request_file) {
	char taken[VALUE], line[VALUE * 2], folder[VALUE], program[VALUE + 64];
	if (request.on) return "it runs already";
	snprintf(taken, sizeof taken, "%s.taken", request_file);
	if (rename(request_file, taken) != 0) return "there is no request";
	FILE *f = fopen(taken, "r");
	if (!f) return "the request can't be read";
	int ok = 1;
	while (fgets(line, sizeof line, f)) {
		line[strcspn(line, "\r\n")] = 0;
		ok = take_line(line) && ok;
	}
	fclose(f);
	const char *slash = strrchr(request.from, '/');
	if (!ok || !slash || !slash[1] || !request.game[0] || !request.status[0] || !request.n) return "the request lacks something";
	status.start_us = now_us();
	if (request.log[0]) {
		int fd = open(request.log, O_WRONLY | O_CREAT | O_TRUNC | O_CLOEXEC, 0660);
		if (fd >= 0) {
			dup2(fd, 1), dup2(fd, 2);
			close(fd);
			setvbuf(stderr, NULL, _IONBF, 0);
		}
	}
	// (XRC_APP_DIR stays unset, so the Runtime finds no ff13.cfg. The decoder opens files by the game's own way, for which the original's
	// folder is drive C)
	snprintf(folder, sizeof folder, "%.*s", (int)(slash - request.from), request.from);
	snprintf(program, sizeof program, "%s/white_data/prog/win/bin/ffxiiiimg.exe", request.game);
	unsetenv("XRC_APP_DIR");
	setenv("XRC_CDRIVE", folder, 1);
	setenv("XRC_GAME_DIR", request.game, 1);
	setenv("XRC_EXE", program, 1);
	setenv("XRC_NO_STEAM", "1", 1);
	setenv("XRC_MOVIES", "bink", 1);
	request.on = 1;
	write_status(1);
	pthread_t thread;
	pthread_attr_t big;
	pthread_attr_init(&big);
	pthread_attr_setstacksize(&big, 64u << 20); // (as the Runtime gives the game's thread)
	pthread_attr_setdetachstate(&big, PTHREAD_CREATE_DETACHED);
	int error = pthread_create(&thread, &big, run, NULL);
	pthread_attr_destroy(&big);
	return error ? "no thread" : NULL;
}
