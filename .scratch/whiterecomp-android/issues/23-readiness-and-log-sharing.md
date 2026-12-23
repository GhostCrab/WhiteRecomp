# 23: The readiness check and log sharing

**What to build:** A page that says whether this device can run the game, before the **Player** spends hours on a download, and a button that shares the logs.

**Stories:** 34, 75, 76, 77

**Blocked by:** 10 (The Launcher's Home)

**Status:** resolved

- [x] Readiness in the core: supported, best effort, or unable to run, from Vulkan (1.1 needed), the driver, RAM and free space; JVM tests for each
- [x] A device that can't run the game is told so at setup's start
- [x] Sharing sends one file with the App's version, the readiness report, the last Build's log and `ff13.log`, through Android's share sheet
- [x] After a crash, the log shared is the crashed game's: the Runtime starts `ff13.log` over at each start, so it has to be kept before the next one (ticket 11). Home shows only its last 60 lines, and the crash report's first lines (the signal, the address) are often above them
- [x] Nothing private goes in: no Steam account, token or save. A test checks it
- [x] Shown on the Nova

## Comments

### 2026-12-23: built (ticket 23)

**What was built**

- **The core:** `Readiness` (the answer, and a line each for the processor, Vulkan, the graphics driver, memory and free space), `LogReport` (the shared file), `LogText` (how much of a log is read, and what is taken out of it) and `BadGame` (the log of the last game that ended badly, in `files/last-bad-game.txt`)
- **The Launcher:** Settings' Help tab (`HelpPane`), a "This device" section in setup's Welcome step, `DeviceFacts` (the readings), `LogShare` and `SharedLog` (the file and Android's share sheet)
- **The last Build's log** is the newest `files/builds/<when it began>.log`, where ticket 19 keeps one per Build, read from its worktree while it was being built. Without one the file says "(none)"
- **Both logs are shared:** the crashed game's, and the last game's `ff13.log`. While they are the same one, it is there once

**Tests and their seams**

- **Seam 1:** `ReadinessTest` (each level, and each thing it is decided from), `BadGameTest`, `LogTextTest`, `LogReportTest` (`nothingPrivateIsInIt` puts an account's name, one of them an email address, a token and a SteamID into every log; `theGitHubTokenIsNotInIt` does it with the token of ticket 22)
- **Seam 2:** `game-end-check.sh` has a fourth part: after a crash and then a game that was quit, the logs are shared from the Help tab, and the file is judged

**On the Nova**

- `game-end-check.sh`: all passed. The game crashed on purpose, a second one was played and quit, and the shared file had the first one's whole crash report. A made-up account name and a SteamID in `ff13.log` were taken out. The share sheet opened and was closed; nothing was sent
- The Help tab says "This device is supported.": Snapdragon 8 Gen 2 (QCS8550), Vulkan 1.3, Adreno (TM) 740, 7.5 GB
- Setup's Welcome step says so too. What a device that can't run the game is told was looked at with a build changed to report Vulkan 1.0, which wasn't kept

**Found on the way**

- **The first test of the shared file took the graphics driver's version for an email address:** Qualcomm's is `V@0676.53`
- **Git Bash's `grep -i` aborted** on the shared file, and the check took that for "not in it". It compares without it now
- **The game that was quit from the Dock crashed on its way out** (`FORTIFY: pthread_mutex_lock called on a destroyed mutex`, 5 seconds after its start, during the opening movie). Home rightly calls it a quit (ticket 11), so it isn't kept as a bad ending, but the shared `ff13.log` ends in a crash report. Nothing was done about it

**Not proved**

- **The Thor Max:** its processor's name wasn't read. If Android calls it something other than an "8550", it would say "best effort"
- **A device that isn't supported, or can't run the game,** and another maker's graphics: none is at hand
- **The shared file on a device that is signed in to Steam:** the Nova isn't, so the check used a made-up name
- **A receiving app reading the file:** the share sheet showed its name, and the file was read over adb. Nothing was sent
- **The limit for memory (4 GB)** is what Upstream's README asks of an iPhone. Nobody has measured the game on a device with less

**Release notes**

- **No new permission, network endpoint or library.** The pinned Upstream release and the Toolchain kit are unchanged
- **A content provider** in the manifest: Android's way to hand a file to another app. It is closed to all but the app the Player picks, and has one file. `scripts/check-release-apk.sh` passes: it adds no exported component and no new kind of file
- **Storage:** `files/last-bad-game.txt`, up to 1.1 MB, and the shared file in the App's cache
- **New failures:** a log that can't be kept never stops a game. A shared file that can't be written says so on the page

**Open decisions (owner)**

1. **Does a device that can't run the game get stopped at setup's start?** Built: it is told so, and the button says "Set up anyway". Other choices: no button. In `SetupPage.welcome`
2. **What makes a device unable to run it?** Built: only a missing Vulkan 1.1. Under 4 GB of memory, another chip or another maker's graphics are best effort. In the core's `Readiness.look`
3. **Too little free space** is named on its own line, and doesn't change "This device is supported.". Other choice: a sentence of its own above. In the core's `Readiness`
4. **"Supported" goes by a list of chips:** 8 Gen 2, 8 Gen 3, 8 Elite, 8 Gen 5, 8 Elite Gen 5. The slower 8s chips are best effort. In the core's `Readiness.SUPPORTED_CHIP`
5. **Sharing is on Settings' Help tab alone.** Other choice: a button on Home as well, under the log of a game that crashed. `LogShare.share` does it from any page
6. **What stays in the file:** the device's model, folder names (a folder the Player picked and named among them), and the names and dates of save files, which the Runtime writes in its log. Other choice: take those out too, in the core's `LogText`
7. **The wording** of the Help tab and of "This device" in setup

**Decided without asking**

- **The answer at setup's start comes for every device,** the supported ones included
- **The log of a bad ending is kept until the next bad ending,** however many games end well in between
- **A very long log** is shared with its first 64 KB and its last 1 MB
- **The Vulkan version is the one the device declares,** and the graphics driver's name comes from OpenGL: a Vulkan driver that crashes would have taken the Launcher along
- **The saves' sync** (ticket 20) keeps records and copies of saves in the App's private folder. Sharing never reads them: it reads the three logs by name and nothing else
- **What looks like an account is taken out too** (email addresses, sign-in and GitHub tokens, SteamIDs), since the App no longer knows the name of one that has signed out
- **`home-check.sh`** wasn't run: it is for a release, or when asked

### 2026-12-23: review fixes

The findings of the review of `v1-integration` that belong here.

- **The device is looked at off the thread that draws,** on the Help tab and at setup's start. With a part of the game there, every file in its folder was measured while the page stood still. The page is there at once with "Looking at this device…"; at setup's start the rest of the page, with its button, follows the answer
- **The kept log of a bad ending** was read whole, up to 1 MB, at every look of the Launcher, twice a second. Only its first line is now, which says whose it is
- **Every log that is shared goes through the one filter,** a Build's from the Builds page too (ticket 19)
- **Tests (seam 1):** `lookedAtAgainTheSameGameIsNotKeptAnew` also counts the reads; `nothingPrivateIsInABuildsLogEither`

**On the Nova:** the Help tab filled in, and "Share the logs" opened Android's share sheet with the file, the last Build's log in it

**Not proved:** setup's start on a device with the new order: the focus of a controller going to the button once that is there

**Open decisions (owner)**

8. **The wording** "Looking at this device…", for the moment before the answer

### 2026-12-23: open decisions settled

The owner answered them all in one interview: `.scratch/whiterecomp-android/decisions-2026-12-23.md`. What isn't named there stays as built and is confirmed. What changes comes with the next spec's tickets.
