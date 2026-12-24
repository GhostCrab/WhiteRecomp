# 71: "Prepare now", on a Shaders page

**What to build:** Settings gets a Shaders page with a button that compiles everything known before the Player plays, with progress. They can leave and go on later.

**Stories:** 7, 11, 12, 14 to 18, 26, 28, 30, 36, 37

**Blocked by:** 68 (The starter list), 69 (Compiling without playing, tried out)

**Blocks:** 72 (A pack for each driver)

**Status:** ready-for-agent

- [ ] The page says how many combinations are ready out of how many are known, as "known so far". "Prepare now" makes those that are missing, for the driver and the options in use
- [ ] A page of the App's shows the progress and about how long it still takes. No sound, no title, nothing of the game. It is done, stopped or left with one press
- [ ] No Save, option, achievement or play time is touched
- [ ] It works in batches: after each, the cache is saved and noted. Leaving, ending the App, an empty battery or a restart costs one batch at most, and the next time goes on from there
- [ ] It uses all cores, keeps the screen on, and treats the battery as the Build does. If ticket 69 found that it works without a picture, it goes on in the background with a notification
- [ ] When memory runs low, the process is ended and a new one goes on, without a word to the Player
- [ ] A shader that ends the process is found by halving the batch, left out, named on the page and not tried again with the same driver version. All others are made
- [ ] The space is checked before, with a sentence when it isn't enough
- [ ] It can't run beside the game, a Build or an update of the App, and each says so
- [ ] Afterwards, the walk of ticket 68 (`device-checks/shaders-walk.sh`) has nothing popping in and adds nothing to the device's list, also right after the App was started anew
- [x] JVM tests: what is missing, batches cut short, halving, space, battery. The hook has its own test, in seconds; the ledger has its rows (`ShaderPreparationTest` and its neighbours; the hook's test is ticket 69's)
- [ ] A new Build is needed, and Home says so as it does today. With an old one the page says that too
- [ ] The owner gets screenshots of the page and the progress

## Comments

### 2026-12-24: the logic part, unseen on a device

**What was built**

- **Core:** `ShaderNeeds` (what the options need, one set from every source), `ShaderPack` (what was made for the driver and its version, what is left out), `ShaderPreparation` (the run: reading the game's files, batches, halving, memory, battery, space, nothing beside a game), `PrepareStream`, `PrepareStatus`, `GameSource`, `KeptLog`, `GameLibrary.prepares`
- **App:** Settings' tab **Shaders** (`ShadersPane`), `ShaderService` (foreground service with notification and "Stop"), the game's library in a process and task of its own, `:shaders` (`ShaderGameActivity`), which puts itself behind the Launcher once it compiles
- **Beside nothing:** Play asks "Stop and play" (the focus on "Keep preparing"), the Builds page and Android's update say that shaders are being prepared, a move or repair of the game's files waits

**Tests** (seam 1, the core behind its ports): `ShaderPreparationTest` with a made-up device, game files and compiling process; `ShaderNeedsTest`, `KeptLogTest`, `GameSourceTest`

**Unseen, all of seam 2.** In particular: that the covered process goes on compiling and isn't frozen, that `moveTaskToBack` shows the Launcher again, how Android records a crash of that process, the time to read the game's files, the walk afterwards. `home-check.sh` was updated for the new tab and not run

**Release notes**

- **New:** the Shaders tab, its notification. **A new Build is needed** (the hook), and the page says so with an old one
- **Storage:** `files/shaders/` in the App's private folder; `vk_pipelines.bin` is written by the preparing too
- **No new permission or network endpoint.** Pinned release and Toolchain kit unchanged
- **New failures** end the preparing with a sentence and keep what is made; the game plays as before

**Decided without asking**

- **The progress is a part of a page** (`ShaderProgressPart`: a bar, the count, the time left, "Stop") in the Shaders tab, not a page of its own: B leaves it and the preparing goes on. Ticket 73 can put the same part on the Build's page as the step after a Build, and read `ShaderService.status()`
- **A batch is 150 combinations,** growing to a twenty-fifth of what is in the cache
- **A fault of the process halves at once, and a single shader is left out after two;** an end nobody can name after two and three; memory never blames a shader, and three times at one shader ends with a sentence
- **A process that shows no progress for 2 minutes is ended** and counted as a fault
- **What the driver refuses without ending the process is counted and said, not named:** the hook gives a number only
- **Ready means made by the preparing.** What play compiled by itself counts as missing and takes moments
- **A move or repair of the game's files waits for the preparing,** without a sentence of its own

**Open decisions (owner)**

1. **The page's wording,** with the screenshots when there are some
2. **A shader left out is named by its hash,** which tells a Player nothing but lets a log be followed. Or the count alone

**Known gaps**

- A new driver that comes with an update shows as not ready by the pinned release (Turnip) or Android's build (the device's own), not by the driver itself before it has been loaded once
- One cache for both drivers until ticket 72: another driver forgets the first one's
- A library that saves by time and not by batch loses up to that time at a cut
