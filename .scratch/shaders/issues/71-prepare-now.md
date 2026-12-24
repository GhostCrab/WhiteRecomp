# 71: "Prepare now", on a Shaders page

**What to build:** Settings gets a Shaders page with a button that compiles everything known before the Player plays, with progress. They can leave and go on later.

**Stories:** 7, 11, 12, 14 to 18, 26, 28, 30, 36, 37

**Blocked by:** 68 (The starter list), 69 (Compiling without playing, tried out)

**Blocks:** 72 (A pack for each driver)

**Status:** resolved

- [x] The page says how many combinations are ready out of how many are known, as "known so far". "Prepare now" makes those that are missing, for the driver and the options in use (Thor Max: from 0 of 1,370 to 1,370 of 1,370 with no list and no cache of its own)
- [x] A page of the App's shows the progress and about how long it still takes. No sound, no title, nothing of the game. It is done, stopped or left with one press (Thor Max: bar, count and time, Stop, Home; the lower screen showed the device's own home; sound not listened for)
- [x] No Save, option, achievement or play time is touched (Thor Max: `saves-state.sh compare` as it was after six preparings and a Play, and the last game's marks the same)
- [ ] It works in batches: after each, the cache is saved and noted. Leaving, ending the App, an empty battery or a restart costs one batch at most, and the next time goes on from there (Thor Max: a Stop and a killed process went on from what was saved, nothing made twice. Nova: the App ended in the middle with 4 batches saved, showed 750 and went on. With Turnip each batch is noted as it is made; with the device's own driver what came after the last save is lost, 5 s of work at least. **Unticked, waits for the owner: a restart is theirs alone, and an empty battery with it**)
- [x] It uses all cores, keeps the screen on, and treats the battery as the Build does. If ticket 69 found that it works without a picture, it goes on in the background with a notification (Thor Max: on with Home pressed and the screen off. Nova: the notification, and "Paused: the battery is low" with the level made low by `dumpsys`, going on once it was reset. That the screen stays on was not watched)
- [x] When memory runs low, the process is ended and a new one goes on, without a word to the Player (a killed process, signal 9, which is how Android ends one for memory, was gone on from on both; the hook's own `state=memory` is unseen on a device and in JVM tests)
- [x] A shader that ends the process is found by halving the batch, left out, named on the page and not tried again with the same driver version. All others are made (Thor Max, with a made-up fault: the process ended by signal SEGV each time it compiled, until one shader was left out, named, and all others made)
- [x] The space is checked before, with a sentence when it isn't enough (JVM tests alone)
- [ ] It can't run beside the game, a Build or an update of the App, and each says so (Nova, by real presses: Play asks with the focus on "Keep preparing", the Builds page says that shaders are being prepared. **Unticked, waits for the owner: the update's sentence is unseen,** since a test build is offered no update and publishing a release is theirs; JVM tests)
- [x] Afterwards, the walk of ticket 68 (`device-checks/shaders-walk.sh`) has nothing popping in and adds nothing to the device's list, also right after the App was started anew (Nova: the list grew by 0, and the film shows the whole picture from the fade-in; see below for what that 0 proves)
- [x] JVM tests: what is missing, batches cut short, halving, space, battery. The hook has its own test, in seconds; the ledger has its rows (`ShaderPreparationTest` and its neighbours; the hook's test is ticket 69's)
- [x] A new Build is needed, and Home says so as it does today. With an old one the page says that too (Thor Max: Home said it, and "Build again" brought the hook. The page's sentence was seen with a made-up file in the library's place, not with a real old Build)
- [x] The owner gets screenshots of the page and the progress (in the run's folder: 71-01 to 71-05, 71-look-*, 71-nova-01 to 71-nova-15)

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

### 2026-12-24: on the Nova, with 72 in

**The walk of chapter 1** (Turnip, the pack made by "Prepare now" from nothing: 1,370 combinations of the starter list alone, 16 MB; the App started anew; Metrics off; the newest Save, Aerorail Trussway 6-W; once)

| | Ticket 68 without the starter list | Ticket 68 with it | With the pack |
|---|---|---|---|
| The device's list grew by | 256 | 0 | 0 |
| Listed, but not there when first drawn | none listed | 215 (186 in the runs after) | 183 |
| Draws left out, from start to end | 51,025 | 31,076 | 865 |
| Things missing for | 2.4 s | 2.6 s | 0.2 s |

- **What the 0 proves:** the walk met nothing that the lists don't have. It could hardly have been anything else, since the starter list was made where this way had been walked, so it says nothing about how much of the game the pack covers
- **What proves the pack:** the draws left out and the time. The 183 are still begun only as the area loads, but are read from the pack instead of compiled
- **The film** (10 frames a second) shows no broken or half-built picture: black, then a fade-in of the whole scene. The counters' 0.2 s falls into that

**By real presses:** preparing from nothing took 43 s, 23 s of it reading the files. Paused for the battery, Play, the Builds page, the notification, the App ended and opened again, both drivers' cards. Every control of the page is reached with the D-pad, the second card's two buttons and the option below it too

**Found, not mended**

- The notification needs Android's permission, which the App asks for with the first download. On a device that was given the game by cable it was never asked, and there is no notification. It was granted for the try and taken back
- For the look of the cards: no gap between the page's first sentence and the first card's bar; scrolled, the page runs under Android's status bar, and a button at the lower edge touches the gesture bar (the Launcher's pages in general)

**Left on the Nova:** Turnip's pack at 1,370 of 1,370, a pack of the device's own driver at 1,356 (14 refused), the newest App and Build, Turnip in `ff13.cfg` as before, the learned list new and empty

### 2026-12-24: review fixes

- **Settled by the owner (2026-12-24, "screenshots look good"):** both open decisions above, the wording and a left-out shader named by its hash
- A vertex shader that ends the process is found and left out with all its combinations; before a pixel shader is blamed, a vertex shader of it that has compiled in nothing is tried with another pixel shader
- A shader that always ends the process for memory goes behind all others and is left out when nothing else is left and something has been made. Two put behind with no batch between end in "Not enough memory"
- A batch of which less was made than listed is tried once more in halves; what still isn't made counts as left out
- The free space is looked at before each batch (200 MB and the batch's) and after it (100 MB): short of it, the preparing ends with the sentence and the batch isn't noted
- A batch is what is noted at once: with the device's own driver what came after the last save is made again (kept, as before)
- What wasn't in the game's files is looked for again when they change

### 2026-12-24: open decisions settled

- **The owner:** "Something that isn't ready" keeps "Appears when it is" as its default, now that shaders are prepared before play (confirmed; ticket 68 had left it until then)
