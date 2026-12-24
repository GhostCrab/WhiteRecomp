# 72: A Shader pack for each driver, to rebuild and purge

**What to build:** Turnip and the device's own driver each have a **Shader pack**, so that changing back costs nothing. The page shows each with its size, how much is ready and when it was made, and can rebuild or purge it.

**Stories:** 4, 19 to 21, 25, 27, 29, 31 to 34

**Blocked by:** 71 ("Prepare now", on a Shaders page)

**Blocks:** 73 (By itself, in setup and at Play)

**Status:** ready-for-agent

- [ ] Each driver has a folder of its own in the App's private storage, and the game is given the right one before each start. Playing with one never touches the other's
- [ ] What was collected so far is taken over into the pack of the driver it was made with
- [ ] A card for each pack: driver and version, size, ready out of known, when, and for which options
- [ ] "Rebuild" asks once, then deletes and makes it again. "Purge" asks once, deletes, says how much space that gave and that Play will offer to make it again
- [ ] The lists stay in both cases: the starter list and what the device has learned
- [ ] A pack of another driver version, as a new Upstream release may bring, counts as not made. The old one is deleted once the new one is done
- [ ] Anti-aliasing, and each option that ticket 69 found to matter, makes only what is missing, and what was made for the earlier choice stays
- [ ] A new Build of the game, a move of its files and a repair leave the packs as they are
- [ ] The game's start with a pack takes no longer than ticket 69 measured, and the frame rate is the same with it and without
- [ ] JVM tests: another driver, another version, options there and back, purge, rebuild, taking over
- [ ] Tried on the Thor Max: Turnip, the other driver, and back, with the walk each time. The owner gets a screenshot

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
