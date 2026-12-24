# 71: "Prepare now", on a Shaders page

**What to build:** Settings gets a Shaders page with a button that compiles everything known before the Player plays, with progress. They can leave and go on later.

**Stories:** 7, 11, 12, 14 to 18, 26, 28, 30, 36, 37

**Blocked by:** 68 (The starter list), 69 (Compiling without playing, tried out)

**Blocks:** 72 (A pack for each driver)

**Status:** ready-for-agent

- [x] The page says how many combinations are ready out of how many are known, as "known so far". "Prepare now" makes those that are missing, for the driver and the options in use (Thor Max: from 0 of 1,370 to 1,370 of 1,370 with no list and no cache of its own)
- [x] A page of the App's shows the progress and about how long it still takes. No sound, no title, nothing of the game. It is done, stopped or left with one press (Thor Max: bar, count and time, Stop, Home; the lower screen showed the device's own home; sound not listened for)
- [x] No Save, option, achievement or play time is touched (Thor Max: `saves-state.sh compare` as it was after six preparings and a Play, and the last game's marks the same)
- [ ] It works in batches: after each, the cache is saved and noted. Leaving, ending the App, an empty battery or a restart costs one batch at most, and the next time goes on from there **Thor Max: a Stop and a killed process went on from what was saved, nothing made twice. A cut now costs what came after the last save (5 s at least), not one batch; an ended App, an empty battery and a restart are unseen**
- [ ] It uses all cores, keeps the screen on, and treats the battery as the Build does. If ticket 69 found that it works without a picture, it goes on in the background with a notification **Thor Max: it went on with Home pressed and with the screen off. The notification and a low battery are unseen**
- [ ] When memory runs low, the process is ended and a new one goes on, without a word to the Player **JVM tests; a killed process (signal 9) was gone on from on the Thor Max. state=memory is unseen there**
- [x] A shader that ends the process is found by halving the batch, left out, named on the page and not tried again with the same driver version. All others are made (Thor Max, with a made-up fault: the process ended by signal SEGV each time it compiled, until one shader was left out, named, and all others made)
- [x] The space is checked before, with a sentence when it isn't enough (JVM tests alone)
- [ ] It can't run beside the game, a Build or an update of the App, and each says so **Unseen on a device**
- [ ] Afterwards, the walk of ticket 68 (`device-checks/shaders-walk.sh`) has nothing popping in and adds nothing to the device's list, also right after the App was started anew **To do on the Nova. On the Thor Max one Play to the field with the newest Save added nothing to the own list**
- [x] JVM tests: what is missing, batches cut short, halving, space, battery. The hook has its own test, in seconds; the ledger has its rows (`ShaderPreparationTest` and its neighbours; the hook's test is ticket 69's)
- [ ] A new Build is needed, and Home says so as it does today. With an old one the page says that too **Thor Max: Home said it, and "Build again" brought the hook. The page's sentence was seen with a made-up file in the library's place, not with a real old Build**
- [x] The owner gets screenshots of the page and the progress (in the run's folder: 71-look-01 to 71-look-10, and 71-look-nova-* in the Nova's screen size)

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

### 2026-12-24: on the Thor Max

**Seen** (Turnip, 1,370 combinations, the starter list alone): reading the game's files took 23 s and 17 s (9.5 s with less to find), compiling 20 s. The compile process is covered by the Launcher a moment after its start and goes on with the screen off. Android records a fault in it as reason 1 (it ended itself), status 3 (the Runtime's crash handler), and a kill by signal 9 as reason 2, status 9. Each restart takes about 0.5 s, and the Launcher comes forward each time.

**Fixed there:** Android dropped notifications sent many times a second (now one a second at most); the bar stayed at "Starting..." until the first batch was compiled; a Stop that waits for the last save says "Stopping..."; "Everything known so far is ready" stood under a count of what was left out.

**The left-out test was a made-up fault:** which shader was left out means nothing. Its pack was wiped afterwards.

**Left on the Thor Max:** the newest App and a Build it made, the pack at 1,370 of 1,370, the device's own list new and empty (the one before was wiped, as the owner allows)

### 2026-12-24: the look

**What changed:** the page and its progress have one shape, so that nothing jumps when a preparing begins: a word at the left, one at the right, a bar with an edge, the count below. The heading is "Preparing shaders" while it runs, as the Build's page has "Building the game". What is left out is a row that the D-pad reaches.

**Seen on the Thor Max,** by controller, in its own 1920x1080 and with its screen set to the Nova's 1280x960 at 320 dpi (put back afterwards): not prepared, reading, compiling, stopping, partly, ready, left out, an old Build, not enough space. Everything fits without scrolling. **Made up for the picture:** the left-out shaders (written into `pack.txt`), the old Build (a small file in the library's place), the sentence about the space (a build of the App that began with it). **Unseen:** the pause for the battery, the page without a game, the device's own driver, and the Nova itself.

**Decided without asking**

- **"Reading the game's files first..."**, since the bar runs once for the reading and then begins again for the compiling
- **Three left-out shaders are named at most,** then "and 2 more"
- **A sentence about what went wrong stands in place of the line that says what shaders are for**
- **The count stays "combinations",** the glossary's word; "known so far" stands beside it whenever nothing runs

**For ticket 73:** `ShaderProgressPart.show` brings its own heading and can follow other things on a page. `ShaderProgressPart.Meter` is the bar alone
