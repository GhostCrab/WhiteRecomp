# 08: Turnip in the Build, and the game's Android settings

**What to build:** The device-built game in the **App** runs on Mesa's Turnip driver by default (ADR 0004), and the App takes on the Android settings ticket 05's settled decisions asked for. The **Runtime** loads Turnip only from APK assets, which the App's APK doesn't carry. So the **Build** links a fork-owned C file that wraps the Runtime's AssetManager calls with `-Wl,--wrap`. It serves the Runtime's requests for `turnip/...` from the **Bundle**'s Turnip files already unpacked on the device, and passes every other request through. The App writes `XRC_VK_DRIVER=turnip` into `ff13.cfg`. The owner considers Turnip a requirement for decent performance: this ticket comes before 06.

**Blocked by:** 05 (Device-built game starts in the App)

**Status:** resolved (the owner's hands-on checks are still open: see Comments)

- [x] The Build compiles a fork-owned C file (under `whiterecomp-android/`, SPDX first line) into `libmain.so` and links with `-Wl,--wrap` on each AssetManager call the Runtime makes for Turnip's files. A `turnip/...` request is served from the device's Bundle (`cross/android_arm64/turnip`); every other request reaches the real AssetManager unchanged. The deviation goes in `game_build.sh`'s header, and the flags check still passes
- [ ] (driven over adb; the owner's own play is open) With `XRC_VK_DRIVER=turnip`, `ff13.log` on the Nova shows Turnip loaded as the Vulkan driver, and the game reaches the title screen and plays (the owner checks by hand)
- [x] Frame rate and frame times on Turnip are recorded beside ticket 05's on the phone's driver (58.7-59.9 fps per 30 s window in play), in the same place in the game
- [x] With `XRC_VK_DRIVER=system`, the game runs on the phone's driver again (the way back the owner asked for, until the App's options have the switch)
- [x] The manifest marks the App as a game (`android:isGame`, the game app category)
- [ ] (seen in the log; the owner feeling it is open) The manifest declares VIBRATE, and the controller's rumble is observed (the Runtime's vibration log lines, and the owner feels it)
- [x] Tapping the App's icon while the game runs returns to the running game, never a second copy of it
- [x] A save written by the App's game is copied out to the **Shared save folder** (the Runtime's log), with no storage permission declared. If Android refuses, the refusal is recorded for the owner (ticket 05, open decisions settled)
- [x] `docs/upstream-touchpoints.md`: the Turnip hook and the AssetManager calls it wraps, beside the "Turnip driver" row
- [x] `game-start-check.sh` judges the Turnip run (the driver line), so the check can be rerun

## Comments

### 2026-12-22: built (ticket 08)

**Still open: the owner's hands-on checks.** The owner was away from the Nova and asked to go on as if these pass until they can try them. Nothing below claims they were done.

- [ ] Play on Turnip with the real controller for a while: the picture looks right, the controls work, nothing stutters (only touch input over adb was tried on Turnip, for about 5 minutes in play)
- [ ] Feel the rumble in a battle (the log shows it sent to the controller's own motors, and not refused)
- [ ] Press Home and tap the App's icon on the home screen: the same game comes back where it was (checked over adb with the icon's intent)
- [ ] Delete "Save Data 03" (chapter 1, 3:08:23, saved 2026-12-22) if unwanted: the save made for this ticket, in the game and as `ff13-02.dat` in `WhiteRecomp Saves`

To start it: `device-checks/game-start-check.sh --no-push`, or the App's icon. Afterwards, `device-checks/game-start-check.sh --judge` judges the log. Ticket 07 lists these checks too, so the go/no-go waits for them.

**What was built**

- **The Turnip hook:** `whiterecomp-android/game-hooks/turnip_assets.c`, compiled by the Build (`game_build.sh`, unit kind `hook`) and linked with `-Wl,--wrap` on `AAssetManager_open`, `AAsset_getLength64`, `AAsset_read` and `AAsset_close`, the four calls the Runtime reads Turnip's files with. The Bundle's Turnip folder is compiled into it. It logs each file it serves, and why when it can't
- **The App:**
  - The core's `OptionsTable` adds `XRC_VK_DRIVER=turnip` to `ff13.cfg` when the file names no driver, and leaves every other line alone. The Launcher calls it before it starts the game
  - The manifest: `isGame`, the game category, VIBRATE, and `GameActivity` as `singleTask`
- **`game-start-check.sh`:** the manifest checks, the driver checks (by the driver `ff13.cfg` names), `DRIVER=system`, the App opened again while the game runs, and in the record the driver, rumble, saves copied out and the frame rate over all windows
- **`turnip-hook-check.sh`** and `turnip_hook_test.c`; `on-device-build.sh` checks that the Bundle's C makes no AssetManager call the hook doesn't know
- **Docs:** `docs/upstream-touchpoints.md` (Turnip driver, Turnip hook, Controller rumble, Shared save folder, the log lines), `docs/android-constraints.md`, `whiterecomp-android/README.md`

**Tests and their seams**

- **Seam 1:** `OptionsTableTest` (6 tests)
- **Seam 2:** `game-start-check.sh` and `on-device-build.sh` on the Nova. The new checks failed against ticket 05's App first: no game mark, no VIBRATE, no driver in `ff13.cfg`, and the game's process replaced when the App was opened by an intent other than its icon's
- **Added beyond the ticket's list:**
  - `turnip-hook-check.sh`: the hook alone on the device, in 3 seconds. It failed on two deliberate breaks (every name taken for Turnip's; slots never freed). `scripts/check.sh` runs its compile and link (`--compile-only`)
  - more cases in the two fake-device tests: each wrong manifest, the wrong driver, a second copy, a replaced process, a Home that was ignored, an unknown AssetManager call

**Record** (Retroid Pocket Nova, Android 13)

- **The Build:** 1 of 300 units compiled (the hook), then linked, 5.0 s. Library SHA-256 `ffa87a01...ff27ff55`, 69,525,304 bytes, `-O2`; the 79 Upstream flags still match
- **Turnip:** "Turnip Adreno (TM) 740, driver 26.3.2", Vulkan 1.4 (the phone's own driver: 1.3). The game's process can read the Bundle in `/data/local/tmp`. Over adb touches: title screen, a saved game loaded, walking, a cutscene, a battle won, a save. The screenshots show no fault
- **Without the Bundle's Turnip folder** (renamed for one run): the hook logs the missing file, and the game runs on the phone's driver
- **`XRC_VK_DRIVER=system`:** the game runs on "Adreno (TM) 740", the phone's own
- **Frame rate**, the same save, standing in the same spot (The Hanging Edge, by the save station), 30 s windows:

| | Turnip (6 windows) | The phone's driver (5 windows) |
|---|---|---|
| Frame rate | 59.8-59.9 fps | 59.5 fps |
| Worst frame | 25.3-26.9 ms | 24.6-26.2 ms |
| 99% of frames under | 24 ms | 23-24 ms |
| Frames over 20 ms, a window | 305-342 | 125-179 |
| Main thread busy | 82% | 85-86% |
| GPU busy (20 s), clock | 57%, 550 MHz | 58%, 550 MHz |

  Ticket 05's figures in play were 58.7-59.9 fps. The game is capped at 60 fps, and here the main thread is the busy part, not the GPU, so this spot can't show what either driver does under load. Turnip's frames were less even (about twice as many over 20 ms). On Turnip the opening movie looped for 23 minutes at 59.4-60.0 fps after the first window
- **Rumble:** "controller 1 (2022:3002, external) vibration: its own motors" after a battle, and no refusal
- **The Shared save folder:** a new save was copied out, "ff13-02.dat (300600 bytes) copied to the shared save folder: ok", with no storage permission. The owner's two saves there are unchanged (same SHA-256). Replacing a file that another app wrote there wasn't tried
- **The icon:** the same process and one game Activity after Home, by the icon's intent and by a plain one

**Review fixes**

- **Standards:** `ff13.cfg` is replaced in one step (`ATOMIC_MOVE`; the plain move deletes the old file first). The driver checks read the GPU the Runtime chose, not any it listed. The reopen check first proves that Home left the game. The fakes for `am`, `dumpsys`, `input` and `pidof` hold state, so each of those failures can show. VIBRATE and the game marks have rows in `docs/android-constraints.md`
- **Spec:** the AssetManager check now covers the Runtime's subfolders, the overrides and the glue, and any function with `AAsset` in its name. The comments no longer claim more than it proves (which file a call is for is checked by hand on an upgrade)

**Release notes**

- **New permission: VIBRATE.** Android grants it without asking
- **The App is marked as a game**, so a device may list it with its games or apply its game mode
- **The game draws with Mesa's Turnip by default** on Adreno GPUs. `XRC_VK_DRIVER=system` in `ff13.cfg` goes back, and stays
- **Storage:** the Runtime keeps a copy of the four Turnip files (16.6 MB) in the App's private `files/turnip`. `ff13.cfg` gains a line
- **No new network endpoints; the pinned Upstream release and Toolchain kit are unchanged.** Nothing of the Bundle is in the APK
- **New failures:** a missing or unreadable Turnip file, a GPU Turnip can't drive, or an `ff13.cfg` that can't be written all leave the game on the phone's driver, with the reason logged. None exposes anything

**Open decisions**

1. **Turnip as the default, now that it is measured (owner).** The owner chose it for performance (ticket 05). At this one spot it is no faster, and less even. Keep it as decided, or measure a heavier place or a higher resolution first?

**Decided without asking**

- **The Bundle's path is compiled into the hook**, so the App must keep the Bundle's Turnip folder (16.6 MB) after the Build, even if it deletes the rest. In the spec
- **A `turnip/` file the Bundle lacks is not looked for in the APK:** the App's never has one, and the reason in the log stays clear
- **`AAsset_getLength` isn't wrapped:** the Runtime uses it on `WhiteRecomp.cfg` only
- **The App writes the driver line itself** (the first part of the spec's OptionsTable), not the check script, so a Player's App does what was tested. Only a missing line is added: `system` stays
- **An `ff13.cfg` that can't be written** doesn't stop the game
- **`singleTask`**, as in Upstream's APK, for "never a second copy"
- **One save was made in an empty slot** on the Nova to test copying out. The owner's saves were first copied to `whiterecomp-saves-backup-2026-12-22` in their PC's user folder
- **The fake-device tests run side by side**, and the flags case edits a copy of the scripts, never the real one
- **The Nova is left** with the new App, the new library and Turnip in `ff13.cfg`, the game closed

### 2026-12-22: open decisions settled

**The owner decided**

1. **Turnip stays the default for now** (open decision 1), though it was no faster at the one spot measured. Confirmed: the App already writes it. Comparing the two drivers in a heavier scene may come later; it is not a ticket, and nothing waits for it.

**Decided without asking**

- **The hands-on checks** stay open at the top of these Comments and in ticket 07. The owner asked to go on as if they pass.
- **The glossary and ADR 0004:** no change. The route and the default are as the ADR records them.
