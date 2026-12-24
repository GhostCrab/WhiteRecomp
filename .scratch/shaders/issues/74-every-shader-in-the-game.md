# 74: Every shader in the game

**What to build:** The App makes the complete list from the Player's own game files, and the preparing covers the whole game. Nothing pops in for a shader's sake, in any chapter.

**Stories:** 1 to 3, 5, 24, 36, 39

**Blocked by:** 70 (Finding every combination in the game's files), 73 (By itself, in setup and at Play)

**Status:** resolved

**Before anything is built:** the answers of tickets 69 and 70 are read. If the whole set is too large for the Nova, or the files don't give all of it, the owner has decided on the way: only then does this begin.

- [x] The complete list is made on the device before the first preparing, with progress, and again only when the game's files or a Mod's models have changed. The starter list and what the device has learned are added **Nova: made by the App as the step after "Build again", with the reading's progress, and not again at the three later preparings (one "list from the game's files" line in the log). Made again after changed files: JVM tests alone. Comments, "On the Nova"**
- [x] The page says "all" once the list is complete, and the numbers are those of the whole game **(the owner, 2026-12-24: it keeps "known so far", since the files don't give every effect. The numbers are the whole game's)**
- [ ] A Mod that brings other models has its shaders prepared as well, if there are such Mods by then
- [ ] A Player who had a pack before gets only what is missing, at the next Play **JVM tests; on the Nova an unfinished pack got only the rest. A pack of an older App against the longer list: unseen**
- [ ] **The proof, on both handhelds:** pack and learned list put aside, everything prepared, and then the walks: chapter 1, and one each with copies of the Saves of chapters 7 and 8, with battles, menus and a cutscene of the game's own engine. The device's list grows by nothing. If it does, each new one is explained, and the rule of ticket 70 is mended or the starter list gets it **Nova: chapter 1 (below). Chapters 7 and 8 and the Thor Max: left out by the owner (2026-12-24)**
- [ ] The same walks unprepared are noted beside them, so that the difference is seen **Left out by the owner (2026-12-24); for chapter 1 the figures of tickets 69 and 71 stand: 2.6 s unprepared**
- [ ] Time, size, the game's start, memory in play and frame rate, with both drivers and on both handhelds, are in Comments. On the Nova the game has as much room left as it needs, by ticket 69's figures **Nova with Turnip: below. Frame rate: left out by the owner (2026-12-24). The device's own driver with this set: ticket 69's figures for 37,752**
- [x] **The pack grows piece by piece** (the owner, 2026-12-24): cut off at any point of the whole set, by leaving, by ending the App or by a kill, what is made so far is kept and used, the game plays with the incomplete pack, and the next time goes on from there. Tried once on a handheld at about a third and at about two thirds: how much was kept, that nothing is made twice, and that the game starts with it. Saving doesn't rewrite the whole pack so often that it costs much of the time, and Comments say how much it wrote in all **Nova: cut at 37 % by Stop and at 67 % by ending the App, Comments "On the Nova"**
- [ ] Setup says beforehand how long the step will take and how much space **Built: setup's first page and the Shaders page (while something is missing) say about 10 minutes and 500 MB, by the Nova's figures below. Unseen on a device**
- [x] JVM tests: the list made on the device from made-up files, made again and not made again **`GameCombinationsTest`, and the reading step in `ShaderPreparationTest`**
- [ ] The owner plays on into a chapter nobody has been to, and says whether anything popped in. The shared log has the number that came new **The owner played a new place on the Thor Max before anything was prepared there (58 new combinations, above): no word yet on a prepared one**

**From the owner (2026-12-24, during the run):**

- The App compiles everything it can identify from the game itself, on a fresh install, as if nothing had been played. So the list from the files has to stand by itself: what it covers is said without the starter list and without what the device has learned, and those two are only added
- Nothing is put first or split by chapter: the whole list is one
- No collecting during play beyond what the Runtime does (ticket 78, not wanted)

**Care:** The rules for test Saves: copies, under numbers nobody uses, the automatic Sync off.

## Comments

### 2026-12-24: the first part, the list made by the App (unseen on a device)

**What was built**

- **`GameCombinations`** (core) keeps the list of the game's files in `files/shaders/list/`: the models' and the effects' combinations without any option's variants, which are added as it is loaded (`ModelCombinations.variants`), so another choice of the options reads nothing again. It is made again when the game's files, a Mod's models (a place for them alone: none exist) or the rule (`ModelCombinations.RULE`) have changed. Changed files are told by the sum of the `sys` lists and the sizes of the program, the archives and the zone files, without reading an archive
- **The preparing makes it** in its "Reading the game's files" step and keeps every shader it reads for the compiling: **one reading of the files, not two.** 80 MB of code lie in `code.tmp` while it runs. After a cut, the list is there and the files are read once more, for the code of what is missing. A cut during the reading begins the reading again
- **`ShaderNeeds`** gets it as a source behind the starter list and what the device has learned: known ones first, then models, then effects. `ShaderNeeds.forDriver` is the place for a limit for the device's own driver; none is set
- **Tens of thousands:** `ShaderPack` holds a 64-bit mark of each made combination and not the record, the preparing counts instead of going through the whole list after every batch, and the list for the compile process is written as a stream. A `made.bin` cut short in the writing loses that record alone
- **The page** shows "Prepare now" and "Not complete yet" while the list has to be made
- **The starter list** has 1,788 combinations (1,725 before): the two handhelds' lists as they were before this run, and the owner's play (below). The Nova's brought none, the Thor's 19, the owner's 44

**On the owner's copy** (the PC, `gameShaders --keep`): the list is made in 10.8 s and is 12.6 MB; asking whether it is current takes 35 ms; loading it takes under 0.1 s

| Options | Combinations from the files | With the starter list (a fresh install) |
|---|---|---|
| Off or FXAA (the default) | 46,358 | 46,647 |
| MSAA 2x, 4x or 8x | 96,558 | 96,865 |
| Off or FXAA, interlaced 3D | 92,716 | not counted |

**Heap:** a whole preparing over the real files, with a made-up compile process, ran in a 128 MB heap with both sets, cut and gone on with, with nothing handed over twice (a harness outside the repo). The MSAA set needs more than 96 MB; the default set ran in 80. Before the marks, asking what is missing of 96,844 ran out of the 128 MB

**The first check of the files' list by play outside the recorded lists** (the owner, on the Thor Max, a place nobody had recorded): 58 combinations beyond the starter list of then. The files' list has all 28 draws of models and 12 of the 27 effects, and none of the 3 of the program's own

**Release notes**

- **Storage:** `files/shaders/list/` (13 MB) in the private folder; preparing takes 150 MB more while it reads. The whole set's packs are the sizes of ticket 69
- **No new permission or network endpoint.** Pinned release and Toolchain kit unchanged. No new Build needed
- **New failures:** a file of the game's that can't be read: what could be read is compiled, the preparing ends with the sentence about the game's files, and the list is made again the next time

**Decided without asking**

- The list isn't given to the Runtime in play: it would begin every listed combination as its shaders are loaded
- The list is kept without the options' variants
- The space for the reading (150 MB) is asked before it, the pack's after it
- A list of files that have changed since is still counted until the next preparing makes it again

**Open decisions (owner)**

1. **What the page says.** It keeps "known so far". While the list isn't made it adds "Preparing reads your game's files first and finds more." and shows "Not complete yet". "All" would claim too much: the files give every recorded draw of the models, 130 of 217 effects and none of the program's screen passes. An honest sentence that could be added: "Every model of the game is in; of its effects, most that are known."

**Open, for the rest of this ticket**

- **All on a device:** the reading's time and memory, the compiling of the whole set, the walks
- **The walks can't go by "the device's list grows by nothing":** the Runtime writes down what is on neither list it was given, prepared or not. What grows has to be compared with the files' list (`gameShaders --check`)
- **Joined with ticket 73** (in the merge): `ShaderTurn` takes a list that is still to be made for something to prepare, knows a state by `GameCombinations.stamp` too, and counts the files' list among what the App brings. JVM test; how long that question takes at Play on a handheld is unseen. With a file of the game's that can't be read the list is never made, so every Play offers the preparing until it is skipped
- **MSAA takes twice as many.** The list holds each scene draw with one sample as well as with several, as ticket 70's rule does; whether the game draws the former under MSAA isn't known

### 2026-12-24: on the Nova, the whole set made by the App from nothing

Turnip, anti-aliasing FXAA 4x. Packs, the device's own list and the App's note of them deleted first; "Build again" in the App (no file compiled, the hooks being unchanged), then its own step for the shaders. App of this branch with ticket 73's follow-ups.

| What | Figure | What it shows |
|---|---|---|
| Making the list from the game's files | 16.9 s | the App's own log; the same 46,647 combinations as on the PC |
| Preparing | 46,645 of 46,645, 0 refused, 0 left out; 2 absent (the Runtime's own shaders) | the Shaders page and `pack.txt` |
| Time compiling | about 9 minutes over three processes (150 s to 37 %, 222 s on to 67 %, 178 s for the rest), and 16 to 19 s of reading before each | log times. Rates 115, 62 and 87 a second: the middle stretch was slow, why isn't known |
| Pack on storage | 444 MB in 50,733 files; the list 12 MB, the note of what is made 13 MB | `du` on the device |
| Most memory | the compile process 1.32 GB; the App 283 MB, its Java heap 212 MB with garbage (the limit is 256 MB); at least 3.5 GB of the device's stayed available | `/proc` every 5 s and `dumpsys meminfo`. **The heap is nearer the limit than the PC's 128 MB test suggests;** with MSAA's twice as many it is unseen on a device |
| The game's start with the whole pack | graphics ready 30 ms (30 ms at 37 %) | `ff13.log` |
| In the field with the whole pack | the game 618 MB (PSS), 4.19 GB available (659 MB and 4.19 GB at 37 %) | newest Save, once each |
| Play's look, nothing missing | 47 to 53 ms in a new process, on the screen's thread; 0.7 s once after the library or the lists changed | the App's log. 73's 8 to 9 ms isn't reached. 90 to 120 ms before the starter list stopped being read for this |
| Play's look, something missing | 0.5 to 0.7 s on the screen's thread, then the preparing page | the same. **A hitch once before that page** |
| Play's look, skipped | 21 ms | the same |

**The interruption** (the owner's wish)

- **At 37 %, "Stop" and away:** 17,266 kept (the process had compiled 17,281; the batch in hand isn't noted). Play then offered the preparing, "Skip and play" went to the field, and the pack stayed at 17,266
- **At 67 %, the App ended** (`am force-stop`): 31,104 kept, 117 compiled after the last note. Play (the skip holding) went straight to the field
- **Nothing made twice:** the last process compiled 15,541, exactly 46,645 less 31,104. What was compiled and not yet noted is handed over again, and Turnip finds it in its disk cache
- **Each time the files were read again** (16 to 19 s), for the shaders' code

**The walk of chapter 1** (`shaders-walk.sh` with the counters, the pack kept, the device's list put aside): the list grew by 0, 148 listed combinations were not there when drawn, 289 draws left out, things missing for about 0.2 s. The starter list was in place and covers this way, so **growth by 0 could hardly have been otherwise** and says nothing about the files' list. The 0.2 s compare with 2.6 s unprepared (tickets 69, 71)

**Left on the Nova:** the whole pack, the newest App and its own Build, the device's list empty, Saves and options as before (`saves-state.sh compare`). Notifications were allowed when Android asked during this try

**Changed for it:** the state that Play compares takes the starter list by its size and no longer reads it

### 2026-12-24: MSAA 4x on the Nova, and the figures checked against each other

Anti-aliasing switched to MSAA 4x in the App's own options, then Play. **It did not come near the limit and it ran to the end:** 96,863 combinations (50,218 more than the default), in 100 s (16 s reading, 82 s compiling: most of the variants share their compiled shaders), the pack from 444 to 508 MB. The App's Java heap, sampled every second: at most 129 MB allocated and 228 MB in size, of 256 MB. The compile process reached 2.8 GB. The game then started by itself. Back to FXAA 4x by the options: nothing to make, Play started the game at once, the page said "Ready". The extra variants stay in the pack

| What | Figure |
|---|---|
| Play's look after a change that leaves nothing missing | 709 ms, on the screen's thread |
| Play's look after a change that needs shaders (MSAA; interlaced) | 1.1 s, on the screen's thread |

**What the hook says it made against what is noted:** in the two processes that ran to their end, exactly as many (15,541 and 50,218). In the two that were cut, more was made than noted (the batch in hand). So nothing was noted as made that the Runtime left out; whether it would be seen if the hook's count held pipelines of the Runtime's own as well isn't known. MSAA 8x wasn't tried

### 2026-12-24: review fixes

- See ticket 71's entry for how a shader is blamed and a short batch counted, ticket 73's for Play's look, ticket 70's for the interlaced ones
- A preparing on a pack made before this looks once for the shaders that weren't in the files (22 s on the Nova), as they are now noted with the files they belong to

### 2026-12-24: open decisions settled

- **The owner:** the page keeps "known so far", with no further sentence (confirmed). 74 was built with some effects missing from the files' list, since the whole set fits the Nova. No long walks and no frame rate tests in this run
- **What the owner has seen:** a game on the Thor Max in a place nobody had recorded, with 1,370 combinations prepared: "running really well". 58 were new there; the whole set prepared now holds all 28 of them that are models
- **Waits for the owner:** playing on with the whole pack, and whether anything still pops in. The shared log says how many combinations came new
- **Not covered:** effects the files don't give (15 of the 27 in that place, now in the starter list), and the frame rate with the whole pack, which nobody has measured
