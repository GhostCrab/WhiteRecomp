# 69: Compiling without playing, tried out

**What to build:** A trial that answers whether every shader can be prepared ahead at all: can a hook of ours give the Runtime shaders to compile without the game being played, how long does it take, how large does it get, and what does it do to the memory?

**Stories:** 38

**Blocked by:** None (can start immediately)

**Blocks:** 71 (Prepare now, on a Shaders page)

**Status:** ready-for-agent

**From ticket 68, as a first figure:** on the Nova with Turnip and an empty cache, the four small cores made about 80 combinations a second as an area loaded beside the running game (205 in 2.6 s). At that rate the starter list's 1,725 take some 22 seconds, and 40,000 some 8 minutes. `device-checks/shaders-walk.sh` does that measurement again, and `device-checks/runtime-copy.sh` puts any changed file of the Runtime into the game in seconds.

- [ ] The game's library starts in a mode of ours as far as its graphics, a hook gives it shaders from the Player's files, and its own list and builders compile the combinations. Or what stands in the way, and what else there is
- [ ] Nothing of the game is heard or seen, its own start isn't reached, and no Save and no option is read or written
- [ ] Whether it works with no picture on the screen, so that it could run in the background
- [ ] On both handhelds, with Turnip and with the device's own driver: time for a combination with the four small cores and with all of them, and bytes for a combination in the cache
- [ ] What a cache of 1,000, 10,000 and 40,000 combinations does to the game's start, to its memory in play and to the frame rate, on the Nova first. For the large ones, made-up variants of known combinations will do
- [ ] Whether a compiled combination is found again by the game: a walk through chapter 1 after the trial adds nothing new and has nothing popping in
- [ ] Which options need other combinations than the default: each graphics option that could, tried once, by the device's list
- [ ] What happens when the driver can't take one: the process ends, or an error comes back
- [ ] The figures are in Comments, with what they mean for 40,000 and for the Nova. **If the whole set won't fit there, the owner gets the numbers and the two ways on of the spec before ticket 74 is begun**
- [ ] The trial's code is on a branch of its own, named here, unless it is good enough to go on with in ticket 71. The handhelds have the App, the game library, the lists and the caches of before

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
