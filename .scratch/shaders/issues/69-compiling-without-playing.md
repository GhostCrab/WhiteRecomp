# 69: Compiling without playing, tried out

**What to build:** A trial that answers whether every shader can be prepared ahead at all: can a hook of ours give the Runtime shaders to compile without the game being played, how long does it take, how large does it get, and what does it do to the memory?

**Stories:** 38

**Blocked by:** None (can start immediately)

**Blocks:** 71 (Prepare now, on a Shaders page)

**Status:** resolved

**From ticket 68, as a first figure:** on the Nova with Turnip and an empty cache, the four small cores made about 80 combinations a second as an area loaded beside the running game (205 in 2.6 s). At that rate the starter list's 1,725 take some 22 seconds, and 40,000 some 8 minutes. `device-checks/shaders-walk.sh` does that measurement again, and `device-checks/runtime-copy.sh` puts any changed file of the Runtime into the game in seconds.

- [x] The game's library starts in a mode of ours as far as its graphics, a hook gives it shaders from the Player's files, and its own list and builders compile the combinations. Or what stands in the way, and what else there is **(Nova: `prepare.c`, the figures below; `prepare-check.sh --hook`)**
- [x] Nothing of the game is heard or seen, its own start isn't reached, and no Save and no option is read or written **(`inotifyd` on the game's and the shared save folder through a run: no event; the mode never returns from the graphics' start, before the game's first frame; `ff13.cfg` is read as at every start, nothing written to it. Sound was not listened to)**
- [x] Whether it works with no picture on the screen, so that it could run in the background **(Home and the screen off, below: it goes on, about 6 and 14 times slower)**
- [ ] On both handhelds, with Turnip and with the device's own driver: time for a combination with the four small cores and with all of them, and bytes for a combination in the cache **(both handhelds with all cores, in Comments; the four small cores on the Thor Max were not measured, as preparing uses all)**
- [ ] What a cache of 1,000, 10,000 and 40,000 combinations does to the game's start, to its memory in play and to the frame rate, on the Nova first. For the large ones, made-up variants of known combinations will do **(start and memory are (3) and (5) below; the frame rate was left out by the owner, 2026-12-24)**
- [x] Whether a compiled combination is found again by the game: a walk through chapter 1 after the trial adds nothing new and has nothing popping in **(the walk: the list grew by 0; 0.2 s of broken picture as with a cache in memory, against 2.6 s unprepared, so a few draws are still left out; (5) below)**
- [x] Which options need other combinations than the default: each graphics option that could, tried once, by the device's list **(each tried once on the Nova, (6) below; anti-aliasing from the recorded lists)**
- [x] What happens when the driver can't take one: the process ends, or an error comes back **(an error comes back, the combination is left out and counted: the device's own driver, (7) below)**
- [x] The figures are in Comments, with what they mean for 40,000 and for the Nova. **If the whole set won't fit there, the owner gets the numbers and the two ways on of the spec before ticket 74 is begun** **(below; the whole set fits, so ticket 74 goes ahead)**
- [x] The trial's code is on a branch of its own, named here, unless it is good enough to go on with in ticket 71. The handhelds have the App, the game library, the lists and the caches of before **(the hook is what ticket 71 is built on, merged into `shaders-integration`; the Nova has the App and a Build of the run, its shader lists and caches as far as the owner's permission to wipe them)**

### 2026-12-24: the way is found

**Compiling without playing works** (Nova). `game-hooks/prepare.c` (commit a8c4362): with `files/shader-prepare.txt` in the App's private folder the game starts as far as its graphics (`d3_be_init`), takes shaders from a stream, compiles what a list names, saves the cache and ends. The request's lines and the stream's records are in the file's header.

**The figures** (planned in this order, each taken once): (1) 1,603 combinations, both drivers, all cores and the four background ones; (2) a cache of 10,000 and 40,000, both drivers: time, size, the save; (3) a normal Play with each cache: graphics start and memory; (4) Home while preparing; (5) the walk after preparing; (6) options that need other combinations; (7) the Thor Max.

**(1) Retroid Pocket Nova, the starter list (1,725 records; 1,603 distinct pipelines), an empty cache**

| Driver | Builders | Run | Rate | Cache | Refused |
|---|---|---|---|---|---|
| Turnip 26.3.2 | 8 (all cores) | 15.5 s | 103 /s | 29.6 MB (18.5 KB each) | 0 |
| Turnip | 4 (cores 3-6) | 22.2 s | 72 /s | as above | 0 |
| The device's own | 8 | 15.6 s | 103 /s | 15.5 MB (9.7 KB each) | 14 |
| The device's own | 4 | 20.8 s | 76 /s | as above | 14 |

- Translating the 788 shaders takes 0.1 s, the graphics are up 0.15 s after the game's start, the process is at 0.45 to 0.53 GB
- **A shader that a driver can't take** comes back as an error from the driver (the device's own refused 14 of 1,603 here): the Runtime leaves that combination out, the run goes on, and the status counts it
- **No Save is read or written:** the Runtime brings the Saves' folders in step at every start of the game, before the graphics, so the mode leaves that out. Watched with `inotifyd` on the game's save folder and the shared one through a run: no event at all, and `saves-state.sh compare` says as before

**(2) Large sets, Nova.** "Variants" are real pairs of the game's shaders with settings borrowed from recorded ones; "the real set" is 37,752 combinations made from the files (ticket 70's first full list of models, with the starter list).

| Set | Driver | Run (8 cores) | Cache | Refused | Process at most |
|---|---|---|---|---|---|
| 10,000 variants (9,122 distinct) | Turnip | 124 to 133 s (69 to 74 /s) | 300 MB (33 KB each) | 0 | 1.9 to 2.1 GB |
| 10,000 variants | The device's own | 97 s | 141 MB | 2,091 | 2.8 GB |
| The real set | Turnip | 423 s for 26,756 (63 /s), then 61 s for 7,458 more | 850 MB at 34,214 (25 KB each) | 0 | 4.2 GB |

- Saving: 0.1 to 1 s for 30 to 300 MB, about 2 s at 725 MB
- **It can't be one process.** Android killed the game process, and the App's with it (`LOW_MEMORY`), at about 27,000 of the real set and of 40,000 variants. The process keeps every compiled shader. Destroying each pipeline and beginning the hook's cache anew from the written bytes lowered the growth but did not stop it (about 0.1 MB for each). So the hook now ends with `state=memory` while there is still memory, and another process goes on
- Scaled to the whole set of ticket 70's end (46,358 and the starter list, some 47,000): 1.2 GB for Turnip, about 11 to 12 minutes, plus the restarts. 11 GB of storage were free

**(3) A normal Play with each cache** (Nova, Turnip, the newest Save loaded and walked, once each)

| Cache | Graphics ready | Game process in the field | Free on the device |
|---|---|---|---|
| 30 MB (1,603) | 58 ms | 0.83 GB | 4.3 GB |
| 300 MB (9,122) | 313 ms | 1.27 GB | 3.9 GB |
| 850 MB (34,214) | 850 ms | 2.4 to 2.9 GB, 3.2 at most | 2.2 to 2.8 GB |

**Estimate for the whole set:** about 1.2 s later at the start, a game process of some 3.5 GB, some 1.5 GB free. It started and played with 34,000. Frame rate not measured here (end of the run).

**(4) Without a picture** (10,000 variants, Turnip): it goes on with Home pressed and with the screen off, at about 11 and 5 a second against 70 in front, and in front again at full speed. **A kill while the cache is written** (first write, at 155 MB) left no cache and the half-written `.prepare.tmp`, which the next start removes; a later write leaves the earlier cache as it was, since the new one is renamed over it

**(5) Where the memory went, and the way that fits** (Nova, Turnip)

- A process with the 850 MB cache at the title: 1.04 GB of the driver's own allocations and 0.59 GB of GPU memory, against 47 and 20 MB with the 30 MB cache. The Runtime's buffer for the file was freed and given back: the cost is the driver unpacking every entry as the cache is made. A hook on the Runtime's side couldn't change it
- **Turnip has Mesa's disk cache, off by default in Android's builds.** `MESA_SHADER_CACHE_DIR`, `MESA_SHADER_CACHE_DISABLE=false`, `MESA_SHADER_CACHE_MAX_SIZE=4G` (1 GB without it). A pipeline made with a cache that lacks it is looked up there. 1,603 combinations from it: 0.43 s of work against 126 s of compiling
- **The hook's `disk=`** compiles into that alone: no cache of the game's, the pixel shaders' modules destroyed at each batch's end, what was freed given back

| The real set (37,752 listed, 37,632 compiled, 0 refused) | |
|---|---|
| Preparing | one process, 540 s, 2.7 GB at most (it grows about 55 KB for each) |
| On storage | 429 MB in 50,239 files (the whole set of some 47,000: about 540 MB) |
| A normal Play with it | graphics ready 37 ms; 0.72 GB in the field; 4.3 GB free (30 MB cache: 58 ms, 0.83 GB, 4.3 GB) |

**Pop-in, the walk up to the area's appearing** (`shaders-walk.sh --load`, newest Save, chapter 1, once each; the device's list grew by 0 in all)

| Prepared as | Listed but not there when drawn | Draws left out | Things missing for |
|---|---|---|---|
| the disk cache, the real set | 115 | 253 | 0.2 s |
| a pipeline cache in memory, the starter list's | 44 | 68 | 0.2 s |
| nothing | 186 | 30,126 | 2.6 s |

Not seen: the first game after a restart of the handheld, when the files are not in memory yet. Play needs `XRC_VK_PCACHE=-` with it, or the Runtime saves and loads its own cache again

**(6) The device's own driver, the real set** (Nova, Adreno driver, one process)

- 37,468 compiled, **164 refused** (0.4%), 494 s, 1.55 GB at most; the pipeline cache is 333 MB (8.9 KB each)
- A normal Play with it: graphics ready 249 ms (39 ms with 1,603), game 1.13 to 1.19 GB in the field (0.78), 3.6 GB free (3.97). **It isn't tight: no limit is needed.** The driver has no disk cache: its strings show only EGL's blob cache, nothing for Vulkan, so its pack stays the pipeline cache file. Pop-in with it: unseen

**(7) The pack as files** (Nova, Turnip, the real set's disk cache)

- 50,245 files, 342 MB of bytes, **440 MB on storage** (4 KB blocks); all deleted in **0.74 s** (in memory at the time)
- **The first game after a restart**, stood in for by dropping the files' pages (`posix_fadvise`, checked with `mincore`: 0 of 104,808 pages in memory; the file system's names stayed cached): graphics ready 32 ms, 327 draws left out, things missing for 0.4 s (0.2 s with the files in memory). A restart itself is unseen
- **A broken file** (a quarter of the files cut to 100 bytes or overwritten): no failure, each is compiled again when asked for, 39 s of work in place of 0.4 for the 1,603. **It is not written anew**, so it costs that every time until Rebuild. Mesa writes beside and renames, and no `.tmp` was left in the finished pack; what a kill in the middle of a write leaves is unseen
- **A broken index** (overwritten, or cut to 10 bytes): all 1,603 found again, the index back at its size. It only counts the size
- **Eviction** begins past `MESA_SHADER_CACHE_MAX_SIZE`, 4 GB as set, over seven times the whole pack. A driver update adds a new set beside the old one in the same folder: the App's folder for each driver version keeps them apart

**(8) Options that need other combinations** (Nova, the walk up to the area's appearing with the starter list; the device's list grew by)

- **Interlaced 3D: 29.** Shadows off, shadows 4096, half-size effects, 960x720, FXAA off, anisotropic 16x: 0
- **MSAA needs its own** (353 of the recorded ones; the rule over the files gives 77,934 combinations against 37,046). The try with `-MSAA=2` and `=4` in `XRC_GAME_ARGS` drew nothing multisampled (all recorded with one sample), so the walk says nothing about it; why is not known

**Decided without asking**

- The pack of Turnip is the driver's own disk cache (`disk=`), that of the device's own driver the pipeline cache file
- The hook saves at batches' ends once ten times the last save's time has passed (5 s at least), and ends with `state=memory` below `keep=` (2,000 MB free)
- It destroys each pipeline once compiled and a batch's pixel shader modules, and hands what was freed back to Android
- `scripts/check.sh` allows one more direct access, narrowly: the hook copying a shader into a block it got from the Runtime's allocator (`own_block`)
- The shader lists' SHA-1 comparison of the last item's "of before" was not done: the owner lifted the protection of the shader files (2026-12-24). The learned list was not touched except by the walks, which put it back

**Left open:** the Thor Max's figures (both drivers' rates, the whole set once with Turnip), and the frame rate at the end of the run.

### 2026-12-24: review fixes, and the Thor Max's figures

- **The hook looks for the pinned release** (as `game_state.c` does) before it writes or calls anything, else the preparing ends with a sentence; the App offers none for a game library Built from another release of the Bundle. `check.sh` allows the direct write in `prepare.c` alone, and CODING_STANDARDS.md names the exception. `made=` and `failed=` count the pipelines of the game's shaders only. `prepare-check.sh --hook` passes on the Thor Max, with a case for another release
- **Thor Max, Turnip, the whole set from a purged pack** (all cores, FXAA 4x): 46,525 of 46,525, 0 refused, 0 left out, 2 absent (the Runtime's own), 645 s in one process, about 18 s of it reading the shaders (about 74 a second). 444 MB, 50,711 files. Hottest zone 85 to 96 C (68 C before). The clock limit of cpu3 read 2.71 of 2.80 GHz from the first sample (22 s) to the last, cpu7's 3.19 of 3.19; cpu0's can't be read. Whether that limit is heat isn't known
- **Thor Max, the device's own driver,** the first 78 s of compiling: 12,985 made (about 165 a second), a cache file of 55.5 MB (4.3 KB each), 164 refused, as on the Nova
- Still unticked: the four background cores on the Thor Max, and the frame rate (left out by the owner)
