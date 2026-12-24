# 72: A Shader pack for each driver, to rebuild and purge

**What to build:** Turnip and the device's own driver each have a **Shader pack**, so that changing back costs nothing. The page shows each with its size, how much is ready and when it was made, and can rebuild or purge it.

**Stories:** 4, 19 to 21, 25, 27, 29, 31 to 34

**Blocked by:** 71 ("Prepare now", on a Shaders page)

**Blocks:** 73 (By itself, in setup and at Play)

**Status:** resolved

- [x] Each driver has a folder of its own in the App's private storage, and the game is given the right one before each start. Playing with one never touches the other's **Thor Max: Turnip, the device's driver and back; the game's log names the pack it was given; neither walk or preparing touched the other's files**
- [x] What was collected so far is taken over into the pack of the driver it was made with **Thor Max: a cache file of the device's kind of before stayed in use until Turnip's pack was made, then went (file made up after a real header; the first try, with the real one, moved it into a file pack as the code then did). The device's driver's case: JVM tests**
- [x] A card for each pack: driver and version, size, ready out of known, when, and for which options **Thor Max, screenshots 72-01, 72-04**
- [x] "Rebuild" asks once, then deletes and makes it again. "Purge" asks once, deletes, says how much space that gave and that Play will offer to make it again **Thor Max: both ask with the focus on Cancel; Rebuild made Turnip's anew, Purge took the device's and said 14 MB**
- [x] The lists stay in both cases: the starter list and what the device has learned **JVM tests; on the Thor Max the lists were empty or put aside, so it says little**
- [x] A pack of another driver version, as a new Upstream release may bring, counts as not made. The old one is deleted once the new one is done **JVM tests alone: no second version on a device**
- [x] Anti-aliasing, and each option that ticket 69 found to matter, makes only what is missing, and what was made for the earlier choice stays **JVM tests alone**
- [ ] A new Build of the game, a move of its files and a repair leave the packs as they are **A new Build: seen on both handhelds, the pack was whole after it. A move and a repair: nothing in them reaches `files/shaders`, unseen on a device**
- [ ] The game's start with a pack takes no longer than ticket 69 measured, and the frame rate is the same with it and without **The start: 30 ms with the whole set on the Nova (ticket 74). The frame rate was left out by the owner, 2026-12-24**
- [x] JVM tests: another driver, another version, options there and back, purge, rebuild, taking over **`ShaderPreparationTest`, `ShaderPackTakeOverTest`**
- [x] Tried on the Thor Max: Turnip, the other driver, and back, with the walk each time. The owner gets a screenshot **Turnip, the device's own, Turnip: the walk each time, the device's list grew by 0 each time (at the start of chapter 1, where the starter list covers it, so it shows no more than that)**

## Comments

### 2026-12-24: core, App and a plain page, before any device

**What was built**

- **A pack** is `files/shaders/<driver>/<version>/`: the Runtime's cache and the note of what went into it. What is in a driver's folder, and its size, is the core's `ShaderPack`'s business alone (ticket 69 may put something else there)
- **The game is told its pack in the environment** (`XRC_VK_PCACHE`, set by `GameActivity` before the library starts), not in `ff13.cfg`: an App from before the packs still reads and writes `vk_pipelines.bin` where it was, and an old Build takes the variable as a new one does
- **Taking over** (`ShaderPack.takeOver`, at the Launcher's start, before Play and before a preparing): copy beside its place, rename, delete the old one; the old note goes last (the device's driver's cache; for Turnip see the next entry)
- **Versions:** Turnip is the size and sum of the Bundle's driver file, so a release with the same Turnip keeps the pack; the device's own driver is Android's build. A cache header that says another driver still forgets what was made
- **The page:** a block for each driver that has a pack, the one in use first, with "Prepare now", "Rebuild", "Purge"; below them "Something that isn't ready"
- **The Launcher stays where the Player is:** a compiling process is started only while the Launcher is the top resumed Activity, else it waits

**Tests** (seam 1): `ShaderPreparationTest`, `ShaderPackTakeOverTest`

**Release notes**

- **Storage:** the cache moves from the App's folder on shared storage into the private folder; the packs of an earlier driver version stay until the new one is prepared
- **No new permission or network endpoint.** Pinned release and Toolchain kit unchanged. No new Build needed
- **New failures:** a cache that can't be copied is left where it was and tried again

**Decided without asking**

- The environment instead of the line in `ff13.cfg` that the spec names (above)
- "Rebuild" and "Prepare now" work on the card of the driver that isn't in use too
- "Rebuild" makes what the options need now: what only an earlier anti-aliasing needed is made again when it is picked
- With no list to go by, the pack of an earlier version is not deleted
- After "Purge" the page says "Play will offer to make it again", which is true once ticket 73 is in
- A skip (ticket 73) is best kept outside the drivers' folders, which a purge deletes

**Known gaps**

- A new Android build with the same graphics driver counts as another version
- Where Turnip fails to load, the Runtime takes the device's driver and writes its cache into Turnip's pack
- A very large old cache is copied while Play waits, if it is pressed within seconds of the first start

**Unseen:** everything on a device. `shaders-walk.sh` was updated for the packs and not run

### 2026-12-24: Turnip's pack is the driver's disk cache (ticket 69)

- A Turnip pack is `disk/`, a folder of Mesa's disk cache; the device's own driver keeps the one file. The settings for it are set in the environment with the rest (above), not written into `ff13.cfg`
- Purge and Rebuild rename the folder, then delete it on a thread; a delete that was cut off is gone on with at the next start
- Size is the space on storage, every file rounded up to 4 KB, summed on a thread of its own
- "Ready" counts what a preparing made. What the game compiles in play goes into the same folder and is not counted

**Decided without asking**

- **Taking over:** a Turnip cache file from before the packs can't become a disk cache. It stays where it was, in use, until Turnip's pack is made, then it goes; its note is dropped, so the count claims nothing of it. What the device has learned (the list) stays anyway, and the pack is made from it
- The old cache is looked at once: what an older App writes beside the Runtime's files later is left to it

### 2026-12-24: on the Thor Max

- **A game library from before ticket 69 took `disk=`, said that it compiled 1,370 and wrote nothing,** and the old cache went with that "done". Now such a library counts as one that can't prepare (`GameLibrary.prepares` looks for `MESA_SHADER_CACHE_DISABLE`), and `ShaderPack.finished` deletes nothing while the disk cache holds nothing. "Build again" took a second
- **Turnip:** 1,370 of 1,370 in 38 s (about 17 s of it reading the game's files), 1,615 files, 16 MB. A walk added 12 files to the folder, no file beside the Runtime's
- **The device's own:** 1,356 of 1,370 in 33 s, 14 refused, 14 MB; a walk added 76 KB to its file
- **Away from the App:** Home pressed while it compiled and the process killed (signal 9): the device's home stayed in front, no new process, "waiting"; back in the App it went on to the end
- **Unseen:** the Nova's screen with two blocks (the second card lies below the edge on the Thor Max too, reached by scrolling: not tried by controller), the size's summing and a purge with the whole set's 50,000 files, the choice "Something that isn't ready" on this page, a change of driver from the Dock, a move or repair of the game's files
- **Left on the Thor Max:** the newest App and Build, Turnip in use with its pack at 1,370, no pack of the device's driver (purged), no cache file beside the Runtime's, Saves and options as they were

**Screenshots:** 72-01, 72-02, 72-04, 72-06, 72-08 in the run's folder

### 2026-12-24: the look

**What changed:** each driver has a card of its own, under "The driver in use" and "The other driver": its name and "Ready", "99 % ready" or "Not prepared yet" over the bar, the count, then size, date, anti-aliasing and version in small type, and "Rebuild" and "Purge". The choice "Something that isn't ready" stands below them under "While you play". The gap under the page's first sentence is there again.

**The questions** say how much space a purge frees, when Play offers the pack again (at once, or once that driver is picked), and that what the device has learned stays.

**Every page of the Launcher ends at the edge of Android's bars now** (`Ui.page`): what was scrolled away showed behind the clock and the gesture bar.

**Seen on the Thor Max,** at 1920x1080 and with its screen set to the Nova's 1280x960 at 320 dpi: both cards, one with something left out, not prepared, both questions, after a purge of either. **Unseen:** the Nova itself, a pack of an earlier version, an old cache still in use.

**With ticket 74 merged in:** until the list from the game's files is made, a card with something ready says "Not complete yet" and no share of it, and "Preparing reads your game's files first and finds more." The bar still shows the share of those known by then, so it is nearly full there.

### 2026-12-24: review fixes

- **Settled by the owner (2026-12-24, "screenshots look good"):** the look and wording of the page
- A Turnip cache from before the packs is read beside the pack's disk cache until the pack is made, so what a skipped or part pack holds is used

### 2026-12-24: open decisions settled

- **The owner:** "Rebuild" makes what the options need now; what an earlier anti-aliasing needed is made again when it is picked (confirmed)
