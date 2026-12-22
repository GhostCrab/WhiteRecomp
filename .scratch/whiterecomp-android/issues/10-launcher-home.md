# 10: The Launcher's Home

**What to build:** The **Launcher**'s first real screen. The App's icon opens Home instead of going straight into the game: a game card with one big button that always shows the next action (Set up, Download, Build, Play), and ways to Settings and Builds. The core decides the button's state from what is on the device. **Play** works from the start, on a device with the game files and a game library, as the Nova has. The other three states show what is missing and lead to a screen saying it comes later, until their tickets fill them. Look and layout follow peanuts-native, in WhiteRecomp's own colours, icon and name (the spec's Launcher UI).

**Stories:** 4, 5, 38, 39

**Blocked by:** nothing (the game files and a library on the Nova come from tickets 04 and 05)

**Status:** resolved

- [x] The core decides Home's state from the storage, the game files, the library and the last Build's record, with JVM tests for each state and for the odd ones: a library without game files, game files without a library
- [x] Home's button starts the game (the options step of ticket 08 still runs first). The game no longer starts by itself when the App opens
- [x] With the game running, the App's icon still goes back to that game, never a second copy
- [x] Every screen works with the controller (D-pad, A, B, L1/R1 for tabs) and by touch: the focused control is always visible, and B goes back. Checked over adb with injected keys (these reach the Launcher's Views, though not the game), with screenshots at the Nova's 1280x960
- [x] Settings has a sidebar on screens 600dp wide and more, and tabs below that. Its sections stay empty until their tickets
- [x] `device-checks/game-start-check.sh` and `loader-check.sh`, which expect the icon to start the game, go through Home's button; their fake-device tests too
- [x] The owner is shown screenshots before the look is settled

## Comments

### 2026-12-22: built (ticket 10)

**What was built**

- **The core:** `Home` decides the button and a sentence from what is on the device. `GameFiles` looks for the game's folder and its program, the file the Runtime itself looks for. `BuildRecord` reads the last Build's record; nothing writes one until ticket 19
- **The Launcher:** one Activity showing one page at a time: `HomePage`, `TabbedPage` (Settings with six empty sections, Builds with Now and History) and `LaterPage`. `Ui` has the shared Views, after peanuts-native's
- **The game under Home:** the Launcher now stays open underneath the game, so a game that ends comes back to Home. A Launcher opened over a running game goes back to it (`GameProcess`), and `GameActivity` ends its process with itself

| Button | When |
|---|---|
| Set up | no `FINAL FANTASY XIII` folder in the App's folder, or shared storage can't be reached |
| Download | the folder is there, the game's program isn't |
| Build | the game is there, no library |
| Play | both are there |

**Tests and their seams**

- **Seam 1:** `HomeTest` (11 tests: each state, a library without game files, game files without a library, empty files, storage away, a Build's record that is current, old, or without its library) and `BuildRecordTest` (3)
- **Seam 2, on the Nova (all passed):**
  - `home-check.sh`, new: pages by controller and by touch, Home's other states, the narrow layout, a page restored after Home changed, Play with A
  - `loader-check.sh`, now through Play, with a library that can't be loaded added. It moves the device's own library aside and puts it back; before, it deleted it. Also run with no game folder on the device
  - `game-start-check.sh --no-push`, now through Play, with a check that opening the App starts no game
  - By hand: opened twice as a game frontend does while the game ran, one Launcher and one game were left in the App's task
- **Fake device:** `game-start-test.sh` goes through Home's button (new `uiautomator` stub), and an App that starts the game by itself fails it. `home-check.sh` and `loader-check.sh` have no fake-device test

**Record** (Retroid Pocket Nova, Android 13)

- Home opens in 0.3 s (296 ms, cold start)
- Android takes 2.2 s to read its screen out (`uiautomator dump`), so all of `home-check.sh` took 97 s; `--pages` or `--states` runs half
- `loader-check.sh` missed the test library's log line once. It was there in 28 starts in a row afterwards and in every later run of the check, so it is taken for a line Android's log dropped

**Review fixes**

- **Both reviewers:** the Launcher crashed when Android made it again on a "comes later" page after the game had become ready. It now comes back on Home, and `home-check.sh` checks it
- **Spec:** `loader-check.sh` could have taken a dropped connection for a missing game folder, and deleted the real one at the end. The device now has to say there or none, and only the one stand-in file and empty folders are ever removed. With no library beforehand, it left its test library behind. The "comes later" page is now also checked by controller. Builds' History said "No Builds on this device yet", which wasn't true on the Nova
- **Standards:** two touchpoint rows (the game's process, the Back key), headers that claimed more than was checked, shared helpers moved to `adb.sh`
- **Left as they are:** the two small switches over Home's actions, and the tab texts in `LauncherActivity`, which later tickets replace

**Release notes**

- **The App's icon opens Home.** The game starts with one press more than before
- **No new permission or network endpoint. The pinned Upstream release and the Toolchain kit are unchanged.** Nothing in storage moves
- **`enableOnBackInvokedCallback` is off**, so Android 16 keeps giving the App the Back key. Not tried on Android 16
- **New failures:** a library that can't be loaded comes back to Home, with the reason only in Android's log until ticket 11. A Build's record that can't be read counts as none. Neither exposes anything

**Open decisions (owner)**

1. **The look:** dark only, black and white with ice blue, the XIII mark on Home's card. Screenshots come next
2. **An out-of-date Build** (after an App update): the button stays Play, with a line saying the Build is from an older release. Or should it say Build?
3. **B on Home** leaves the App, as Android's Back does. Or should it do nothing there?
4. **Settings' sections and their order:** Options, Storage, Steam, Saves, Updates, Help

**Decided without asking**

- **Set up or Download** is told apart by the game's folder: none means nothing was started, an empty one means the files are missing. Tickets 15 and 17 have the consequences
- **A library with no record** (as on the Nova) counts as up to date
- **After a touch, A only shows where the focus is.** The next press acts
- **L1/R1 stop at the first and last tab,** and A picks a tab: moving over the sidebar changes nothing
- **Coming back to Home** puts the focus on the button that led away
- **A controller switched on** doesn't restart the page; a rotation keeps the page and its tab
- **The icons** are Google's Material Icons (Apache-2.0), four of them as peanuts-native has them
- **Not covered:** if Android ends a paused game to free memory, tapping the App's icon may start it again without Play, as before this ticket. Ticket 11 looks at games that Android ended

### 2026-12-22: open decisions settled

**The owner decided** (shown six screenshots from the Nova)

1. **The look stays as built:** dark only, black and white with ice blue, the XIII mark on Home's card. Confirmed
2. **An out-of-date Build keeps Play,** with the line saying that it is older, so an App update never stands between the Player and the game. Confirmed for Home. New work: the Builds page offers the rebuild (ticket 19)
3. **B on Home leaves the App,** as Android's Back does. Confirmed
4. **Settings' sections** are Options, Storage, Steam, Saves, Updates and Help, in that order. Confirmed. Tickets 12, 15, 16, 20, 22 and 23 fill them

**Decided without asking**

- **Home** is in the glossary. Android's own home screen is called that, never Home
- **No ADR:** each of these is easy to change later

### 2026-12-22: retro

- **Device checks ask the device what it has:** `on_device` in `adb.sh`, a step in `scripts/check.sh` that refuses "adb shell test" as a decision, and a rule in `CODING_STANDARDS.md` on leaving a device as it was found. `loader-check.sh` and `home-check.sh --states` passed again on the Nova with it
- **The pre-commit hook skips the fake-device tests** when they already passed on the same files. CI always runs them
- **The fork's own files have LF everywhere** (`.gitattributes`)
- **The spec names the files to start from** in peanuts-native and ff9-recomp-android
- **Ticket 15** moves the choice of the Launcher's page into the core
