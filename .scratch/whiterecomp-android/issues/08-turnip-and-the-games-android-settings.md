# 08: Turnip in the Build, and the game's Android settings

**What to build:** The device-built game in the **App** runs on Mesa's Turnip driver by default (ADR 0004), and the App takes on the Android settings ticket 05's settled decisions asked for. The **Runtime** loads Turnip only from APK assets, which the App's APK doesn't carry. So the **Build** links a fork-owned C file that wraps the Runtime's AssetManager calls with `-Wl,--wrap`. It serves the Runtime's requests for `turnip/...` from the **Bundle**'s Turnip files already unpacked on the device, and passes every other request through. The App writes `XRC_VK_DRIVER=turnip` into `ff13.cfg`. The owner considers Turnip a requirement for decent performance: this ticket comes before 06.

**Blocked by:** 05 (Device-built game starts in the App)

**Status:** ready-for-agent

- [ ] The Build compiles a fork-owned C file (under `whiterecomp-android/`, SPDX first line) into `libmain.so` and links with `-Wl,--wrap` on each AssetManager call the Runtime makes for Turnip's files. A `turnip/...` request is served from the device's Bundle (`cross/android_arm64/turnip`); every other request reaches the real AssetManager unchanged. The deviation goes in `game_build.sh`'s header, and the flags check still passes
- [ ] With `XRC_VK_DRIVER=turnip`, `ff13.log` on the Nova shows Turnip loaded as the Vulkan driver, and the game reaches the title screen and plays (the owner checks by hand)
- [ ] Frame rate and frame times on Turnip are recorded beside ticket 05's on the phone's driver (58.7-59.9 fps per 30 s window in play), in the same place in the game
- [ ] With `XRC_VK_DRIVER=system`, the game runs on the phone's driver again (the way back the owner asked for, until the App's options have the switch)
- [ ] The manifest marks the App as a game (`android:isGame`, the game app category)
- [ ] The manifest declares VIBRATE, and the controller's rumble is observed (the Runtime's vibration log lines, and the owner feels it)
- [ ] Tapping the App's icon while the game runs returns to the running game, never a second copy of it
- [ ] A save written by the App's game is copied out to the **Shared save folder** (the Runtime's log), with no storage permission declared. If Android refuses, the refusal is recorded for the owner (ticket 05, open decisions settled)
- [ ] `docs/upstream-touchpoints.md`: the Turnip hook and the AssetManager calls it wraps, beside the "Turnip driver" row
- [ ] `game-start-check.sh` judges the Turnip run (the driver line), so the check can be rerun
