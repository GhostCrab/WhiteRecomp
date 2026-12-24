// SPDX-License-Identifier: GPL-3.0-or-later
// Compiling the game's shaders without playing it (ticket 69): linked into the game by the Build (device-checks/game_build.sh, or
// the App's own Build later) and started by the stub loader (app/src/main/jni/game_loader.c) before the game. With a request file
// in the App's private folder, the game starts as far as its graphics, never gets further, and compiles what it is given: nothing
// of the game is drawn, heard or read from a Save. Without that file this changes nothing but the line that says how long the
// graphics took to start.
//
// The request is files/shader-prepare.txt, lines of KEY=value, taken (renamed to shader-prepare.taken) as the game starts, so that
// the next Play is a normal one:
//   shaders=PATH  the shaders, a file or a pipe (below)
//   list=PATH     the combinations to compile, a list as the Runtime keeps it (vk_pipelist.bin's format; XRC_VK_PLIST)
//   cache=PATH    the driver's cache: read at the start when it is this driver's, written again at the end of each batch
//   status=PATH   what was done so far, written again at most once a second and at the end of each batch
//   cores=HEX     which cores the builders may use (default: all of them; "default": the Runtime's own choice)
//   env.NAME=VALUE  a setting of the game's, as if ff13.cfg had it (the driver, XRC_VK_DRIVER)
//
// The stream is "WRSHDR01", then records of a u32 type, a u32 length and that many bytes:
//   1 a vertex shader (its bytecode as the game hands it to Direct3D), kept until the process ends
//   2 a pixel shader, let go at the end of its batch
//   3 the end of a batch (no bytes): all that is listed for the shaders so far is compiled, the cache is saved, the status says so
//   4 the end (no bytes): as 3, and the status ends with state=done. A stream that ends without it is state=failed
// The vertex shaders come first: a listed combination is compiled once both its shaders are there.
//
// How it works: the Runtime begins every listed combination whose two shaders the game has loaded. So each shader is handed to it
// as the game would draw with it, through the backend it draws by (d3_be), with instancing set so that it translates the shaders
// and then leaves the draw alone, with no combination of its own. The Vulkan calls it makes are seen by wrapping dlsym, which is
// how it looks the driver up: that is where the compiled ones are counted and the cache is found.
// When the window goes (Home), a frame is handed over while this waits, as the game would, or the Runtime would end the game.
// The Runtime's touchpoints: docs/upstream-touchpoints.md, "Preparing shaders". The layouts below are the Runtime's own records,
// checked against its headers by device-checks/prepare-check.sh.
#define VK_NO_PROTOTYPES
#include <dlfcn.h>
#include <errno.h>
#include <fcntl.h>
#include <pthread.h>
#include <stdatomic.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>
#include <unistd.h>
#include <vulkan/vulkan.h>

// ---- the Runtime's (hle_d3d9.h: kept in step by prepare-check.sh)
typedef struct {
	void (*draw)(int method, const uint32_t *a);
	void (*clear)(const uint32_t *a);
	void (*present)(void);
	void (*locked)(void *o, uint32_t face, uint32_t level, uint32_t off, uint32_t size);
	void (*release)(void *o);
} Backend; // (the first five of D3Backend's)

enum { OBJ_KIND = 0, OBJ_GUEST = 4, OBJ_MEM = 76, OBJ_SIZE = 44, OBJ_HOST = 88, OBJ_BYTES = 936 };
enum { DEV_FREQ = 416, DEV_DECL = 484, DEV_VS = 488, DEV_PS = 492, DEV_DECLO = 936, DEV_VSO = 944, DEV_PSO = 952, DEV_BYTES = 46240 };
enum { KIND_DECL = 10, KIND_VS = 11, KIND_PS = 12, GUEST_OBJECT = 16 };

extern unsigned char dev[];
extern const Backend *d3_be;
extern int d3_ocache;
extern unsigned char *xrc_mem;
uint32_t xrc_heap_alloc(uint32_t n, int zero);
int xrc_heap_free(uint32_t p);
void xrc_exit_now(int code);
void __real_host_steam_cloud_sync(const char *game_dir, const char *save_dir);
void __wrap_host_steam_cloud_sync(const char *game_dir, const char *save_dir);
const Backend *__real_d3_be_init(void);
const Backend *__wrap_d3_be_init(void);
void *__real_dlsym(void *handle, const char *name);
void *__wrap_dlsym(void *handle, const char *name);

__attribute__((visibility("default"))) void whiterecomp_prepare_start(const char *files); // (for the stub loader, game_loader.c, by this name)

// ---- the request

enum { VALUE = 1024 };
static struct {
	int on;
	char shaders[VALUE], list[VALUE], cache[VALUE], status[VALUE];
	long long taken_ms;
} request;

static long long now_us(void) {
	struct timespec t;
	clock_gettime(CLOCK_MONOTONIC, &t);
	return (long long)t.tv_sec * 1000000 + t.tv_nsec / 1000;
}

static void take_line(char *line) {
	char *eq = strchr(line, '=');
	if (line[0] == '#' || !eq) return;
	*eq = 0;
	const char *value = eq + 1;
	if (!strncmp(line, "env.", 4)) setenv(line + 4, value, 1);
	else if (!strcmp(line, "shaders")) snprintf(request.shaders, VALUE, "%s", value);
	else if (!strcmp(line, "list")) snprintf(request.list, VALUE, "%s", value);
	else if (!strcmp(line, "cache")) snprintf(request.cache, VALUE, "%s", value);
	else if (!strcmp(line, "status")) snprintf(request.status, VALUE, "%s", value);
	else if (!strcmp(line, "cores")) {
		if (!strcmp(value, "default")) unsetenv("XRC_CPU_BG");
		else setenv("XRC_CPU_BG", value, 1);
	}
}

void whiterecomp_prepare_start(const char *files) {
	char path[VALUE], taken[VALUE];
	if (!files) return;
	snprintf(path, sizeof path, "%s/shader-prepare.txt", files);
	snprintf(taken, sizeof taken, "%s/shader-prepare.taken", files);
	unlink(taken);
	if (rename(path, taken) != 0) return;
	setenv("XRC_CPU_BG", "ffffffff", 1); // (all cores; "cores=" may say otherwise)
	FILE *f = fopen(taken, "r");
	if (!f) return;
	char line[VALUE * 2];
	while (fgets(line, sizeof line, f)) {
		line[strcspn(line, "\r\n")] = 0;
		take_line(line);
	}
	fclose(f);
	if (!request.shaders[0] || !request.list[0] || !request.cache[0] || !request.status[0]) {
		fprintf(stderr, "whiterecomp: shaders: the request lacks a path: ignored\n");
		return;
	}
	// (the Runtime takes these from the environment: a setting there already wins over ff13.cfg's)
	setenv("XRC_VK_PLIST", request.list, 1);
	setenv("XRC_VK_PLIST_SEED", "", 1);
	setenv("XRC_VK_PCACHE", request.cache, 1);
	request.taken_ms = now_us() / 1000;
	request.on = 1;
}

// ---- no Save

// The Runtime brings the Saves' folders in step as the game starts (the shared folder, Steam's, Download): nothing of that while
// it only compiles
void __wrap_host_steam_cloud_sync(const char *game_dir, const char *save_dir) {
	if (!request.on) __real_host_steam_cloud_sync(game_dir, save_dir);
}

// ---- the driver, seen

static struct {
	PFN_vkGetInstanceProcAddr gipa;
	PFN_vkGetDeviceProcAddr gdpa;
	PFN_vkCreateGraphicsPipelines create;
	PFN_vkCreatePipelineCache create_cache;
	PFN_vkGetPipelineCacheData cache_data;
	VkDevice device;
	VkPipelineCache cache;
} vk;
static atomic_int in_flight;
static atomic_ullong made, failed, last_done_us, work_us; // (work_us: the builders' time inside the driver, together)

static VkResult VKAPI_CALL seen_create(VkDevice device, VkPipelineCache cache, uint32_t n, const VkGraphicsPipelineCreateInfo *info,
		const VkAllocationCallbacks *alloc, VkPipeline *pipelines) {
	atomic_fetch_add(&in_flight, 1);
	long long from = now_us();
	VkResult result = vk.create(device, cache, n, info, alloc, pipelines);
	long long to = now_us();
	atomic_fetch_add(&work_us, (unsigned long long)(to - from));
	atomic_fetch_add(result < 0 ? &failed : &made, n);
	atomic_store(&last_done_us, (unsigned long long)to);
	atomic_fetch_sub(&in_flight, 1);
	return result;
}

static VkResult VKAPI_CALL seen_create_cache(VkDevice device, const VkPipelineCacheCreateInfo *info, const VkAllocationCallbacks *alloc,
		VkPipelineCache *cache) {
	VkResult result = vk.create_cache(device, info, alloc, cache);
	if (result >= 0) {
		vk.device = device;
		vk.cache = *cache;
		vk.cache_data = (PFN_vkGetPipelineCacheData)vk.gdpa(device, "vkGetPipelineCacheData");
	}
	return result;
}

static PFN_vkVoidFunction VKAPI_CALL seen_gdpa(VkDevice device, const char *name) {
	PFN_vkVoidFunction real = vk.gdpa(device, name);
	if (!real) return real;
	if (!strcmp(name, "vkCreateGraphicsPipelines")) {
		vk.create = (PFN_vkCreateGraphicsPipelines)real;
		return (PFN_vkVoidFunction)seen_create;
	}
	if (!strcmp(name, "vkCreatePipelineCache")) {
		vk.create_cache = (PFN_vkCreatePipelineCache)real;
		return (PFN_vkVoidFunction)seen_create_cache;
	}
	return real;
}

static PFN_vkVoidFunction VKAPI_CALL seen_gipa(VkInstance instance, const char *name) {
	PFN_vkVoidFunction real = vk.gipa(instance, name);
	if (real && !strcmp(name, "vkGetDeviceProcAddr")) {
		vk.gdpa = (PFN_vkGetDeviceProcAddr)real;
		return (PFN_vkVoidFunction)seen_gdpa;
	}
	return real;
}

void *__wrap_dlsym(void *handle, const char *name) {
	void *real = __real_dlsym(handle, name);
	if (!request.on || !real || !name || strcmp(name, "vkGetInstanceProcAddr")) return real;
	vk.gipa = (PFN_vkGetInstanceProcAddr)real;
	return (void *)seen_gipa;
}

// ---- the status

static struct {
	const char *state, *why;
	unsigned long long vertex, pixel, batches, cache_bytes;
	long long start_ms, graphics_ms, translate_us, save_us, written_us;
} status = {.state = "starting", .why = ""};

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
	fprintf(f, "state=%s\nwhy=%s\nvertex=%llu\npixel=%llu\nbatches=%llu\nmade=%llu\nfailed=%llu\n", status.state, status.why,
			status.vertex, status.pixel, status.batches, (unsigned long long)atomic_load(&made), (unsigned long long)atomic_load(&failed));
	fprintf(f, "start_ms=%lld\ngraphics_ms=%lld\nrun_ms=%lld\ntranslate_ms=%lld\nwork_ms=%llu\nsave_ms=%lld\ncache_bytes=%llu\nrss_kb=%ld\npeak_kb=%ld\n",
			status.start_ms, status.graphics_ms, t / 1000 - request.taken_ms, status.translate_us / 1000,
			(unsigned long long)atomic_load(&work_us) / 1000, status.save_us / 1000, status.cache_bytes, memory_kb("VmRSS:"),
			memory_kb("VmHWM:"));
	if (fclose(f) == 0) rename(tmp, request.status);
}

// ---- the game kept going, as far as it must

static void pump(const Backend *be) {
	static long long last;
	long long t = now_us();
	if (t - last < 100000) return;
	last = t;
	be->present(); // (a frame: the window's loss and return are handled there, and the Runtime's own saver)
}

// ---- the shaders handed over

typedef struct {
	uint8_t *object; // (an Obj of the Runtime's, OBJ_BYTES)
	uint32_t guest, code;
} Handed;

static void put32(uint8_t *at, uint32_t value) { memcpy(at, &value, 4); }
static void put_pointer(uint8_t *at, const void *value) { memcpy(at, &value, sizeof value); }

// An object as the Runtime's HLE makes one for a shader or a declaration: its guest block and, for a shader, its code there
static int hand_make(Handed *h, int kind, const uint8_t *code, uint32_t size) {
	h->object = calloc(1, OBJ_BYTES);
	h->guest = xrc_heap_alloc(GUEST_OBJECT, 1);
	h->code = size ? xrc_heap_alloc(size, 0) : 0;
	if (!h->object || !h->guest || (size && !h->code)) return 0;
	uint32_t own_block = h->code; // (ours, from the Runtime's allocator: the one write to the game's memory here)
	if (size) memcpy(xrc_mem + own_block, code, size);
	put32(h->object + OBJ_KIND, (uint32_t)kind);
	put32(h->object + OBJ_GUEST, h->guest);
	put32(h->object + OBJ_MEM, h->code);
	put32(h->object + OBJ_SIZE, size);
	return 1;
}

static void hand_free(Handed *h) {
	if (h->code) xrc_heap_free(h->code);
	if (h->guest) xrc_heap_free(h->guest);
	free(h->object);
	memset(h, 0, sizeof *h);
}

static int translated(const Handed *h) {
	void *host;
	memcpy(&host, h->object + OBJ_HOST, sizeof host);
	return host != NULL;
}

// A draw with these two: the Runtime translates both, begins the listed combinations they complete, and leaves the draw
// because its second stream steps every second instance
static void hand_over(const Backend *be, const Handed *vs, const Handed *ps, const Handed *decl) {
	uint32_t freq[2] = {0x40000001u, 0x80000002u};
	static const uint32_t call[6] = {4, 0, 0, 3, 0, 1}; // (DrawIndexedPrimitive: a triangle list, one triangle)
	long long from = now_us();
	memcpy(dev + DEV_FREQ, freq, sizeof freq);
	put32(dev + DEV_DECL, decl->guest);
	put32(dev + DEV_VS, vs->guest);
	put32(dev + DEV_PS, ps->guest);
	put_pointer(dev + DEV_DECLO, decl->object);
	put_pointer(dev + DEV_VSO, vs->object);
	put_pointer(dev + DEV_PSO, ps->object);
	d3_ocache = 1; // (the draw reads the objects above and doesn't look them up)
	be->draw(1, call);
	status.translate_us += now_us() - from;
}

// Waits until the builders have been idle for a moment: each pipeline begun is made before the next is taken
static void wait_idle(const Backend *be) {
	long long quiet = now_us();
	for (;;) {
		long long t = now_us(), last = (long long)atomic_load(&last_done_us);
		if (atomic_load(&in_flight) == 0 && t - quiet > 300000 && t - last > 300000) return;
		usleep(5000);
		pump(be);
		write_status(0);
	}
}

static int save_cache(void) {
	static unsigned long long saved_made;
	unsigned long long n = atomic_load(&made);
	if (!vk.cache_data || !vk.cache) return 0;
	if (n == saved_made && status.cache_bytes) return 1;
	long long from = now_us();
	size_t size = 0;
	if (vk.cache_data(vk.device, vk.cache, &size, NULL) != VK_SUCCESS || !size) return 0;
	void *data = malloc(size);
	if (!data) return 0;
	int ok = vk.cache_data(vk.device, vk.cache, &size, data) >= 0;
	char tmp[VALUE + 16];
	snprintf(tmp, sizeof tmp, "%s.prepare.tmp", request.cache);
	FILE *f = ok ? fopen(tmp, "wb") : NULL;
	ok = f && fwrite(data, 1, size, f) == size;
	if (f) ok = fclose(f) == 0 && ok;
	ok = ok && rename(tmp, request.cache) == 0;
	if (!ok && f) unlink(tmp);
	free(data);
	if (ok) {
		status.cache_bytes = size;
		saved_made = n;
	}
	status.save_us += now_us() - from;
	return ok;
}

// ---- the stream

static int stream_read(const Backend *be, int fd, void *to, size_t n) {
	size_t got = 0;
	while (got < n) {
		ssize_t r = read(fd, (char *)to + got, n - got);
		if (r > 0) got += (size_t)r;
		else if (r == 0) return 0;
		else if (errno == EAGAIN || errno == EINTR) {
			usleep(2000);
			pump(be);
			write_status(0);
		} else return 0;
	}
	return 1;
}

enum { RECORD_VS = 1, RECORD_PS = 2, RECORD_BATCH = 3, RECORD_END = 4, MOST_BYTES = 1 << 20, MOST_VERTEX = 1024 };

static const char *run(const Backend *be) {
	static Handed vertex[MOST_VERTEX];
	static Handed *pixel;
	size_t nvertex = 0, npixel = 0, cap = 0, untranslated = 0;
	static uint8_t code[MOST_BYTES];
	Handed decl = {0};
	if (!hand_make(&decl, KIND_DECL, NULL, 0)) return "no memory";
	int fd = open(request.shaders, O_RDONLY | O_NONBLOCK | O_CLOEXEC);
	if (fd < 0) return "the shaders can't be opened";
	// (a pipe without a writer reads as ended: waited for one, a little)
	char magic[8];
	long long from = now_us();
	while (!stream_read(be, fd, magic, sizeof magic)) {
		if (now_us() - from > 30000000) return "nothing to read";
		usleep(20000);
		pump(be);
	}
	if (memcmp(magic, "WRSHDR01", 8)) return "not a stream of shaders";
	status.state = "compiling";
	write_status(1);
	for (;;) {
		uint32_t head[2];
		if (!stream_read(be, fd, head, sizeof head)) return "the stream ended early";
		uint32_t type = head[0], size = head[1];
		if (size > MOST_BYTES || (size & 3)) return "a record of a size it can't be";
		if (size && !stream_read(be, fd, code, size)) return "the stream ended early";
		if (type == RECORD_VS) {
			if (nvertex == MOST_VERTEX) return "too many vertex shaders";
			if (!hand_make(&vertex[nvertex], KIND_VS, code, size)) return "no memory";
			nvertex++;
			status.vertex = nvertex;
		} else if (type == RECORD_PS) {
			if (!nvertex) return "a pixel shader before any vertex shader";
			if (npixel == cap) {
				Handed *grown = realloc(pixel, (cap = cap ? cap * 2 : 1024) * sizeof *pixel);
				if (!grown) return "no memory";
				pixel = grown;
			}
			if (!hand_make(&pixel[npixel], KIND_PS, code, size)) return "no memory";
			// (the vertex shaders not yet translated take a pixel shader each, so that all are there for the ones to come)
			hand_over(be, &vertex[untranslated < nvertex ? untranslated : 0], &pixel[npixel], &decl);
			if (untranslated < nvertex) untranslated++;
			npixel++;
			status.pixel++;
		} else if (type == RECORD_BATCH || type == RECORD_END) {
			for (size_t i = 0; npixel && i < nvertex; i++)
				if (!translated(&vertex[i])) hand_over(be, &vertex[i], &pixel[0], &decl);
			untranslated = nvertex;
			wait_idle(be);
			if (!save_cache()) return "the cache can't be saved";
			for (size_t i = 0; i < npixel; i++) {
				be->release(pixel[i].object);
				hand_free(&pixel[i]);
			}
			npixel = 0;
			status.batches++;
			write_status(1);
			if (type == RECORD_END) return NULL;
		} else return "a record of no known kind";
		pump(be);
		write_status(0);
	}
}

const Backend *__wrap_d3_be_init(void) {
	long long from = now_us();
	const Backend *be = __real_d3_be_init();
	long long took = (now_us() - from) / 1000;
	fprintf(stderr, "whiterecomp: shaders: graphics ready in %lld ms, the process at %ld kB\n", took, memory_kb("VmRSS:"));
	if (!request.on) return be;
	status.graphics_ms = took;
	status.start_ms = now_us() / 1000 - request.taken_ms;
	const char *why = "no Vulkan device";
	if (be) {
		d3_be = be; // (the Runtime sets it on return; the draws need it now)
		why = run(be);
	}
	status.state = why ? "failed" : "done";
	status.why = why ? why : "";
	write_status(1);
	fprintf(stderr, "whiterecomp: shaders: %s%s%s: %llu compiled, %llu failed\n", status.state, why ? ": " : "", status.why,
			(unsigned long long)atomic_load(&made), (unsigned long long)atomic_load(&failed));
	xrc_exit_now(0);
	return be;
}
