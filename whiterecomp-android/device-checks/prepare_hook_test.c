// SPDX-License-Identifier: GPL-3.0-or-later
// The preparing hook's test (game-hooks/prepare.c), run on a device by prepare-check.sh --hook. The Runtime's side (its graphics'
// start, its backend, its guest memory, the Saves' sync) and the driver's are played by the second half of this file, compiled
// apart with -DRUNTIME so that --wrap redirects the calls to the hook. A draw translates both shaders into modules of the driver's, and
// a pixel shader translated for the first time "begins" the combinations of the list it completes: here one for each, made on a thread a
// moment later, as the builders do, and beside the first one of the Runtime's own passes, which isn't counted. A shader whose first byte
// is 0xff makes the driver refuse. Each case is a run of its own,
// because the hook's mode ends the process. Prints "ok", or each failed line and "FAILED".
#include <dlfcn.h>
#include <pthread.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>
#include <sys/stat.h>
#define VK_NO_PROTOTYPES
#include <vulkan/vulkan.h>

enum { OBJ_HOST = 88, OBJ_MEM = 76, DEV_VSO = 944, DEV_PSO = 952 };
extern uint32_t arena_used;
typedef struct {
	void (*draw)(int method, const uint32_t *a);
	void (*clear)(const uint32_t *a);
	void (*present)(void);
	void (*locked)(void *o, uint32_t face, uint32_t level, uint32_t off, uint32_t size);
	void (*release)(void *o);
} Backend;

typedef struct {
	int real_inits, syncs, presents, releases, exits;
	int draws, translated_vs, translated_ps, pipelines;
	int other_release; // (the game is to be another than the pinned one)
	int bad_freq;
} Seen;
extern Seen seen;
extern const Backend backend;
const Backend *d3_be_init(void);
void host_steam_cloud_sync(const char *game_dir, const char *save_dir);
void whiterecomp_prepare_start(const char *files);
int whiterecomp_release_here(void); // (game_state.c's, stood in for here)
extern const Backend *d3_be;
PFN_vkVoidFunction VKAPI_CALL vkGetInstanceProcAddr(VkInstance i, const char *name); // (the driver's, which the Runtime's side defines)

#ifdef RUNTIME
Seen seen;
unsigned char dev[46240];
const Backend *d3_be;
int d3_ocache;
unsigned char arena[1 << 22];
unsigned char *xrc_mem = arena;
uint32_t arena_used = 16;
uint32_t xrc_heap_alloc(uint32_t n, int zero) {
	uint32_t at = arena_used;
	arena_used += (n + 15) & ~15u;
	if (arena_used > sizeof arena) return 0;
	if (zero) memset(arena + at, 0, n);
	return at;
}
int xrc_heap_free(uint32_t p) { (void)p; return 1; }

int whiterecomp_release_here(void) { return !seen.other_release; }

// ---- the driver
static uintptr_t modules_made = 100;
static VkResult VKAPI_CALL create_module(VkDevice d, const VkShaderModuleCreateInfo *i, const VkAllocationCallbacks *a, VkShaderModule *m) {
	(void)d, (void)i, (void)a;
	*m = (VkShaderModule)++modules_made;
	return VK_SUCCESS;
}
static void VKAPI_CALL destroy_module(VkDevice d, VkShaderModule m, const VkAllocationCallbacks *a) { (void)d, (void)m, (void)a; }
static void VKAPI_CALL destroy_pipeline(VkDevice d, VkPipeline p, const VkAllocationCallbacks *a) { (void)d, (void)p, (void)a; }
static VkResult VKAPI_CALL create_pipelines(VkDevice d, VkPipelineCache c, uint32_t n, const VkGraphicsPipelineCreateInfo *i,
		const VkAllocationCallbacks *a, VkPipeline *p) {
	(void)d, (void)c, (void)n, (void)a;
	*p = (VkPipeline)1;
	return i->flags ? VK_ERROR_UNKNOWN : VK_SUCCESS;
}
static VkResult VKAPI_CALL create_cache(VkDevice d, const VkPipelineCacheCreateInfo *i, const VkAllocationCallbacks *a, VkPipelineCache *c) {
	(void)d, (void)i, (void)a;
	*c = (VkPipelineCache)2;
	return VK_SUCCESS;
}
static VkResult VKAPI_CALL cache_data(VkDevice d, VkPipelineCache c, size_t *n, void *data) {
	(void)d, (void)c;
	if (data) memcpy(data, "the cache", 9);
	*n = 9;
	return VK_SUCCESS;
}
static PFN_vkVoidFunction VKAPI_CALL gdpa(VkDevice d, const char *name) {
	(void)d;
	if (!strcmp(name, "vkCreateGraphicsPipelines")) return (PFN_vkVoidFunction)create_pipelines;
	if (!strcmp(name, "vkCreateShaderModule")) return (PFN_vkVoidFunction)create_module;
	if (!strcmp(name, "vkDestroyShaderModule")) return (PFN_vkVoidFunction)destroy_module;
	if (!strcmp(name, "vkDestroyPipeline")) return (PFN_vkVoidFunction)destroy_pipeline;
	if (!strcmp(name, "vkCreatePipelineCache")) return (PFN_vkVoidFunction)create_cache;
	if (!strcmp(name, "vkGetPipelineCacheData")) return (PFN_vkVoidFunction)cache_data;
	return NULL;
}
__attribute__((visibility("default"))) PFN_vkVoidFunction VKAPI_CALL vkGetInstanceProcAddr(VkInstance i, const char *name);
PFN_vkVoidFunction VKAPI_CALL vkGetInstanceProcAddr(VkInstance i, const char *name) {
	(void)i;
	return !strcmp(name, "vkGetDeviceProcAddr") ? (PFN_vkVoidFunction)gdpa : NULL;
}

static PFN_vkCreateGraphicsPipelines made_by;
static PFN_vkCreateShaderModule module_by;

// ---- the backend
static pthread_t builders[64];
static int nbuilders;
static struct {
	VkShaderModule module;
	int refused;
} jobs[64];
static VkShaderModule module_now(void) {
	VkShaderModuleCreateInfo info = {.sType = VK_STRUCTURE_TYPE_SHADER_MODULE_CREATE_INFO};
	VkShaderModule m;
	module_by(0, &info, NULL, &m);
	return m;
}
static void *builder(void *arg) {
	int at = (int)(intptr_t)arg;
	VkPipelineShaderStageCreateInfo stage = {.sType = VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO, .module = jobs[at].module};
	VkGraphicsPipelineCreateInfo info = {.flags = jobs[at].refused ? 1u : 0u, .stageCount = 1, .pStages = &stage};
	VkPipeline p;
	usleep(50000);
	made_by(0, 0, 1, &info, NULL, &p);
	if (at == 0) { // (a pass of the Runtime's own: its module wasn't made as a shader was handed over)
		stage.module = (VkShaderModule)7;
		info.flags = 0;
		made_by(0, 0, 1, &info, NULL, &p);
	}
	return NULL;
}
static void draw(int method, const uint32_t *a) {
	uint32_t freq[2];
	unsigned char *vs, *ps;
	void *host;
	(void)a;
	memcpy(freq, dev + 416, sizeof freq);
	if (method != 1 || !(freq[0] & 0x40000000u) || (freq[1] & 0x3fffffffu) <= 1) seen.bad_freq++;
	memcpy(&vs, dev + DEV_VSO, sizeof vs);
	memcpy(&ps, dev + DEV_PSO, sizeof ps);
	seen.draws++;
	memcpy(&host, vs + OBJ_HOST, sizeof host);
	if (!host) {
		host = vs;
		memcpy(vs + OBJ_HOST, &host, sizeof host);
		seen.translated_vs++;
	}
	memcpy(&host, ps + OBJ_HOST, sizeof host);
	if (!host) {
		uint32_t mem;
		host = ps;
		memcpy(ps + OBJ_HOST, &host, sizeof host);
		seen.translated_ps++;
		memcpy(&mem, ps + OBJ_MEM, sizeof mem);
		jobs[nbuilders].module = module_now();
		jobs[nbuilders].refused = arena[mem] == 0xff;
		pthread_create(&builders[nbuilders], NULL, builder, (void *)(intptr_t)nbuilders);
		nbuilders++;
		seen.pipelines++;
	}
}
static void present(void) { seen.presents++; }
static void release(void *o) {
	(void)o;
	seen.releases++;
}
const Backend backend = {draw, NULL, present, NULL, release};

const Backend *d3_be_init(void) {
	void *gipa_of = dlsym(RTLD_DEFAULT, "vkGetInstanceProcAddr");
	PFN_vkGetInstanceProcAddr gipa = (PFN_vkGetInstanceProcAddr)gipa_of;
	PFN_vkGetDeviceProcAddr device_of = (PFN_vkGetDeviceProcAddr)gipa(0, "vkGetDeviceProcAddr");
	PFN_vkCreatePipelineCache cache_maker;
	VkPipelineCache cache;
	seen.real_inits++;
	made_by = (PFN_vkCreateGraphicsPipelines)device_of(0, "vkCreateGraphicsPipelines");
	module_by = (PFN_vkCreateShaderModule)device_of(0, "vkCreateShaderModule");
	cache_maker = (PFN_vkCreatePipelineCache)device_of(0, "vkCreatePipelineCache");
	VkPipelineCacheCreateInfo ci = {.sType = VK_STRUCTURE_TYPE_PIPELINE_CACHE_CREATE_INFO};
	cache_maker(0, &ci, NULL, &cache);
	return &backend;
}
void host_steam_cloud_sync(const char *game_dir, const char *save_dir) {
	(void)game_dir, (void)save_dir;
	seen.syncs++;
}
void xrc_exit_now(int code);
extern int check_after_exit(void);
void xrc_exit_now(int code) {
	(void)code;
	seen.exits++;
	exit(check_after_exit());
}
#else
static int failures;
#define EXPECT(condition) ((condition) ? (void)0 : (void)(failures++, printf("line %d: not so: %s\n", __LINE__, #condition)))
static const char *the_case;

static void put_file(const char *path, const void *data, size_t n) {
	FILE *f = fopen(path, "wb");
	fwrite(data, 1, n, f);
	fclose(f);
}
static void record(FILE *f, uint32_t type, const void *data, uint32_t n) {
	fwrite(&type, 4, 1, f);
	fwrite(&n, 4, 1, f);
	if (n) fwrite(data, 1, n, f);
}
static int status_has(const char *line) {
	char all[4096] = "\n";
	FILE *f = fopen("status", "r");
	if (!f) return 0;
	size_t n = fread(all + 1, 1, sizeof all - 2, f);
	all[n + 1] = 0;
	fclose(f);
	char wanted[256];
	snprintf(wanted, sizeof wanted, "\n%s\n", line);
	return strstr(all, wanted) != NULL;
}
static void write_stream(int cut_short) {
	static const unsigned char vertex[8] = {0, 3, 0xfe, 0xff}, pixel[8] = {0, 3, 0xff, 0xff}, refused[8] = {0xff, 3, 0xff, 0xff};
	FILE *f = fopen("stream", "wb");
	fwrite("WRSHDR01", 1, 8, f);
	record(f, 1, vertex, 8);
	record(f, 1, vertex, 8); // (two: the second gets a pixel shader of its own only at the batch's end, or with the second pixel shader)
	record(f, 2, pixel, 8);
	record(f, 3, NULL, 0);
	record(f, 2, pixel, 8);
	record(f, 2, refused, 8);
	if (!cut_short) record(f, 4, NULL, 0);
	fclose(f);
}

int check_after_exit(void) {
	struct stat s;
	EXPECT(seen.exits == 1 && seen.real_inits == 1 && seen.bad_freq == 0);
	EXPECT(seen.syncs == 0); // (no Save)
	EXPECT(!getenv("XRC_VK_DRIVER") || !strcmp(getenv("XRC_VK_DRIVER"), "turnip"));
	if (!strcmp(the_case, "release")) {
		EXPECT(status_has("state=failed") && status_has("why=shaders: not the pinned release of the game"));
		EXPECT(seen.draws == 0 && seen.translated_vs == 0 && arena_used == 16); // (nothing written, nothing called)
		printf("%s\n", failures ? "FAILED" : "ok");
		return failures != 0;
	}
	if (!strcmp(the_case, "cut")) {
		EXPECT(status_has("state=failed"));
		EXPECT(status_has("why=the stream ended early"));
		EXPECT(status_has("batches=1") && status_has("saved=1")); // (the first batch is there, on storage)
		EXPECT(stat("cache", &s) == 0 && s.st_size == 9);
	} else {
		EXPECT(status_has("state=done"));
		EXPECT(status_has("vertex=2") && status_has("pixel=3") && status_has("batches=2") && status_has("saved=2"));
		EXPECT(seen.translated_vs == 2 && seen.translated_ps == 3);
		EXPECT(seen.releases == 3); // (the pixel shaders alone)
		EXPECT(status_has("made=2") && status_has("failed=1"));
		EXPECT(stat("cache", &s) == 0 && s.st_size == 9);
	}
	EXPECT(stat("shader-prepare.txt", &s) != 0 && stat("shader-prepare.taken", &s) == 0);
	EXPECT(seen.presents > 0);
	printf("%s\n", failures ? "FAILED" : "ok");
	return failures != 0;
}

int main(int argc, char **argv) {
	the_case = argc > 1 ? argv[1] : "off";
	unlink("status"), unlink("cache"), unlink("shader-prepare.txt");
	if (!strcmp(the_case, "off")) {
		whiterecomp_prepare_start(".");
		EXPECT(d3_be_init() == &backend && seen.real_inits == 1);
		host_steam_cloud_sync("a", "b");
		EXPECT(seen.syncs == 1); // (a normal game: the Saves' sync goes on)
		EXPECT(dlsym(RTLD_DEFAULT, "vkGetInstanceProcAddr") == (void *)vkGetInstanceProcAddr);
		EXPECT(!getenv("XRC_VK_PLIST"));
		printf("%s\n", failures ? "FAILED" : "ok");
		return failures != 0;
	}
	write_stream(!strcmp(the_case, "cut"));
	seen.other_release = !strcmp(the_case, "release");
	static const char request[] = "shaders=stream\nlist=list\ncache=cache\nstatus=status\nenv.XRC_VK_DRIVER=turnip\nsave=0\nkeep=0\n";
	put_file("shader-prepare.txt", request, sizeof request - 1);
	whiterecomp_prepare_start(".");
	EXPECT(!strcmp(getenv("XRC_VK_PLIST"), "list") && !strcmp(getenv("XRC_VK_PCACHE"), "cache"));
	EXPECT(!strcmp(getenv("XRC_VK_PLIST_SEED"), "") && !strcmp(getenv("XRC_CPU_BG"), "ffffffff") && !strcmp(getenv("XRC_VK_WARMUP"), "0"));
	host_steam_cloud_sync("a", "b");
	d3_be_init(); // (in the mode it never returns)
	printf("it returned\nFAILED\n");
	return 1;
}
#endif
