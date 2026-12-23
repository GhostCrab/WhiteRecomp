# 19: The Build service and the builds page

**What to build:** The game **Built** by the App itself: BuildPlanner and BuildRunner in the core, run by a foreground service in the `:build` process, with the Builds page (Now and History). It replaces the debug App's `KitCheckService` and does in Java what `game_build.sh` does, whose header lists every difference from Upstream.

**Stories:** 28, 29, 30, 31, 32, 33, 34, 35, 36, 37

**Blocked by:** 18 (Prepare), 09 (its item on an enforcing device: the App can run the Toolchain kit where Android's rules are enforced)

**Status:** ready-for-human

- [x] BuildPlanner gives the same units, flags and link as `game_build.sh`, and the check of Upstream's flags covers it too. Units, parallel jobs, staleness and the battery pause have JVM tests
- [x] Builds in `files/build` (the core's `Prepare.FOLDER`), where ticket 18 unpacks the Bundle and the kit. Whatever it deletes of them after a Build, it clears from `prepared.txt` first, so that the next Build fetches it again; the Bundle's Turnip folder stays (ADR 0004)
- [x] A rebuild for a newer pinned release runs Prepare first (`PrepareService`), and never while a Build runs
- [x] Progress, time left and the log, on the page and in the notification; cancel; resume after a cancel, a crash and a reboot. A wake lock is held while it runs
- [x] Pauses when the battery is low with no charger plugged in, and goes on by itself. Heat never pauses it
- [x] A failed unit's compiler output is shown and can be shared
- [x] Advanced: the optimization level and link-time optimization. As rows on Settings' Options tab they carry the core's `Option.needsRebuild`, which adds "Takes a new Build." to a row (ticket 12); no option has it yet, and these two don't live in `ff13.cfg`
- [x] A successful Build writes its record beside the library (the core's `BuildRecord`, ticket 10, which Home already reads), after the library is in place
- [x] A game Built with an older Upstream release, kit or options is marked out of date, with an offer to rebuild on the Builds page. Home keeps saying Play, with its line about the older release (the owner's decision, ticket 10); the line also has to cover an older kit or other options
- [x] A new game library clears what Home says about the last game: a sentence like "this device can't load it" was about the old one (the marks in `files/last-game.txt`, ticket 11)
- [x] On the Nova, or the Thor Max, which has more free memory (the owner, 2026-12-22): a clean Build of the whole game takes about as long as `in-app-build.sh --full` (5.4 minutes), and the game starts from it

## Comments

### 2026-12-23: built (ticket 19)

Built overnight, side by side with tickets 20 to 23, ahead of ticket 09's proof on a device that enforces Android's rules. **That proof is still missing, and it formally blocks this ticket:** whether to accept that is open decision 1, and the reason for `ready-for-human`.

**What was built**

- **The App Builds the game by itself.** Setup's Build step has a Build button, and the Builds page's Now tab the same. It shows how far the Build is, the time left, the log as it grows, and Cancel. The game Built this way starts, loads the newest save and runs at 60 fps on the Nova, the Dock included
- **The core's `build` package:** `BuildPlanner` and `BuildPlan` (units, flags, link, what is compiled already), `BuildRunner` (carries them out), `GameBuild` (the library in its place, then its record, the history, a Build that goes on), `BuildHistory`, `GameHooks` (the App's own C files). `BuildOptions` stands beside `BuildRecord`
- **`BuildService`** in the `:build` process, on `WorkService`. The Launcher asks Android whether it runs, and reads the rest from `files/builds`
- **The History tab:** the last 20 Builds with result, time per step, options and log, each to read and to share
- **Out of date:** another Upstream release, kit, options, or other C files of the App's. Home adds a sentence and keeps Play; the Builds page offers the new Build. While one runs, Home says that instead
- **Advanced options:** the optimization level (1, 2, 3) and link-time optimization, under "The Build". They stand in `files/build-options.txt`, and the Dock doesn't show them
- **Gone:** `KitCheckService`, the debug APK's stand-in, and `in-app-build-test.sh`, which tested the script against a fake of it. `in-app-build.sh` drives the App's own Build now
- **`game_build.sh`** stays for Builds over adb. It got `LTO=1` and `--print-units`

**Tests and their seams**

- **Seam 1:** `BuildPlannerTest` (11: units, flags and link compared with `game_build.sh` itself, at three sets of options; jobs; what is compiled again), `BuildRunnerTest` (20: progress, time left, stop, killed compilers, errors, full storage, the battery), `GameBuildTest` (12), `BuildOptionsTest` (4), more in `BuildRecordTest`, `HomeTest`, `LastGameTest` and `GameRunTest`
- **The check of Upstream's flags** covers link-time optimization too (82 flags), and through `BuildPlannerTest` the App's Build
- **Seam 2:** `in-app-build.sh`, rewritten: all passed on the Nova, with `--full` and without (two files, 10 s). The rest by hand, below. **`home-check.sh` follows the change and hasn't been run since**

**Record** (Retroid Pocket Nova, Android 13, on its charger, 8 jobs, PGO on)

| | Compile | Link | Total |
|---|---|---|---|
| Level 2, no LTO, clean (305 files) | 285.6 s | 0.4 s | **4 min 46 s** (ticket 06: 5.4 min) |
| The same again by `in-app-build.sh --full`, on a device still hot from the row below | | | 4 min 58 s, the compilers' memory 1.9 GB at most |
| Level 3 with LTO, in three goes | 167 s | 365 s | 8 min 52 s |
| The Thor Max (Android 13, on its charger), level 2, no LTO, clean, with its screen off | 313 s | 1 s | 5 min 14 s |

- **On the Thor Max** the game Built there started from the SD card and played its opening movie; the save was untouched. With the sign-in and the download of tickets 16 and 17, the whole way from Steam to the game was done on that device, by the App alone
- The library is 69,540,544 bytes, and 77,674,464 with level 3 and LTO. The linker took 1.2 GB for that. That game starts and loads a save too; its speed wasn't measured
- Prepare from nothing: 11.8 s. `files/build` is 0.93 GB afterwards, 0.12 GB of it objects
- **The process killed** at 73 files: the compilers ended with it, and opening the App went on from 73 by itself
- **The battery set to 10 % and unplugged:** the running compilers finished, then it said Paused, no compiler ran, and the wake lock was gone. Plugged in again, it went on within 5 seconds
- **Cancel** from the page: no compiler left, 98 files kept, and Continue went on from there
- **An error put into a page:** the Build failed after 11 s with the compiler's own words in the log, and Android's share sheet took it. The page was put back

**Not proved**

- **A device that enforces Android's rules** (ticket 09). Both handhelds only log what they would refuse. In the Build's log there was nothing but the refusals already known to be harmless
- **A restart of the device,** by hand: the Nova isn't restarted from afar, as adb may not come back. A killed process was tried, and the core never takes a half-written file for whole
- **A newer pinned release,** on a device: there is none. The order (Prepare, then the Build) and "never both at once" are in `BuildService` and `PrepareService`, seen only from nothing prepared
- **The Launcher starting a Build after Prepare with the App out of sight:** Android may refuse, and then it begins when the App is opened
- **A compiler Android killed for its memory,** on a device; the core's tests cover it
- **Android 15's 6 hours,** as for the other services
- **What the two options do for the frame rate**

**Release notes**

- **No new permission and no new endpoint.** The notification needs the permission that the download asks for
- **Storage:** the objects in `files/build` (0.12 GB, 0.93 GB with what Prepare unpacked), `files/builds` (20 small records and logs), `files/build-options.txt`, and `files/game/build-record.txt`. All in the App's private folder; no migration
- **The APK carries `game-hooks/*.c`** as `assets/game-hooks/`: the fork's own files, which `scripts/check-release-apk.sh` compares byte for byte. That script's test lost its two cases with the debug APK's service, since there is none any more
- **New failures, all closed:** too little room, an error, a killed compiler or linker leave the game that was there as it is, and say why
- **The pinned Upstream release and kit are unchanged**

**Open decisions (owner)**

1. **Is the Build accepted without the proof on an enforcing device?** Built: everything, as if it were. Other choices: hold v1 until ticket 09 has it, for example on a borrowed phone. With nothing on such a device: install the App, Builds, Build, about 6 minutes on a chip like these. No game files are needed
2. **What stays after a Build.** Built: everything (0.93 GB), so that an App update that changes only its own C files Builds in seconds, without a connection. Other choice: delete all but the Turnip folder and download 111 MB again for each Build. To change it: `GameBuild.putInPlace`, with the record in `Prepare` cleared first
3. **The Build waits for a press,** unlike Prepare, which begins by itself. Other choice: it begins by itself after Prepare in setup. To change it: `LauncherActivity.setupPage`
4. **A Build that was cut short goes on by itself** when the App is opened, also when the Player only wants to play. Other choice: ask first. To change it: `BuildService.continueUnfinished`
5. **Low battery means 15 % or less,** Android's own level. To change it: `BuildService.LOW_BATTERY`
6. **The game can be played while a new Build runs.** It will stutter, and Android may stop a compiler for the memory, which then runs again. Other choices: pause the Build, or ask. To change it: `LauncherActivity.next`
7. **No notification says that the Build is done or failed;** only its progress is shown, as with the download. To change it: `BuildService.build`
8. **Changed C files of the App's count as out of date** ("This Build is from an older WhiteRecomp."), so an App update can offer a new Build though Upstream's release is the same. To change it: `BuildRecord.outOfDate`
9. **A Build is offered before the game's files are there** (the Builds page only), so it can be done during the download. To change it: `BuildPane.showIdle`
10. **The wording** of the step, the page and the two options, and that level 0 isn't offered: its game is far too slow

**Decided without asking**

- **The longest files are compiled first,** so that none runs alone at the end. The link's order is Upstream's
- **An object gets its name only once it is whole and on the storage itself,** so no power cut can leave half of one that counts
- **The flag stamp names the kit too:** a new kit compiles everything again
- **The link for link-time optimization may use as many cores as the Build has jobs** (`--thinlto-jobs`). The linker itself stays on one thread (ticket 04)
- **At most three times the App takes a Build up again by itself** while it is open, in case one ends the process each time. Then the page has a Continue button
- **The marks of the last game stay, with a line that the library is another:** deleting them would let Android start a game by itself that it had closed
- **The log is shared as text,** its last 200,000 characters. It names the App, the device and the files, nothing about the Player
- **`.gitignore`** names the Gradle folders one by one now, since the core has a package called `build`
- **No review by the review skill:** no second reviewer was started for this ticket

### 2026-12-23: review fixes

The findings of the review of `v1-integration` that belong here.

- **A Build that ends during play no longer hides that game's crash.** It wrote "new library" into the marks of the game that was running, and Home then said nothing of how that game ended. The mark is now only for a game that had ended (`GameBuild.forgetLastGame`). Play pressed at that very moment no longer makes the Build fail either
- **Cancel near the end** could crash the `:build` process: the Build was looked at twice, and gone the second time
- **The wake lock** could be taken again by the work's thread after the service had ended (`WorkService.keepAwake`), for every service
- **A Build's log is shared as a file** through `LogShare`, with the account and the tokens taken out as in the Help tab's (`LogReport.ofBuild`). It went out as raw text, its last 200,000 characters
- **One newest log and one log's end:** `LogReport.lastBuildLog` is gone for `BuildHistory.newestLog`, and `LogFile` reads the end of every log
- **`in-app-build.sh` puts the App's own objects aside** and works on a copy, or with `--full` on none; they come back in the EXIT trap. It deleted them before
- **Tests (seam 1):** `aGameThatRunsAsTheBuildEndsIsToldOfWhenItEnds`, `nothingPrivateIsInABuildsLogEither`

**On the Nova:** `in-app-build.sh` passed (2 of 305 files, 10 s); all 315 objects had their old times again. The History tab's "Share the log" opened Android's share sheet with that Build's log in the file

**Not proved:** a Build that ends during play and a crash after it, on a device; `in-app-build.sh --full` with the objects put aside; "Share the log" on the page of a Build that failed, which is the same button

**Open decisions (owner)**

11. **One Build's log goes as a file, with private things taken out.** Other: only the Help tab shares logs. Where: `BuildLog.shareButton`

### 2026-12-23: open decisions settled

The owner answered them all in one interview: `.scratch/whiterecomp-android/decisions-2026-12-23.md`. What isn't named there stays as built and is confirmed. What changes comes with the next spec's tickets.
