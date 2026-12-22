# 14: FPS and frame time in the Dock

**What to build:** The frame statistics hook: a fork-owned C file, linked in with `-Wl,--wrap`, that times each frame the game draws and gives FPS and frame time to the **Dock** through JNI (Java calling C). The function to wrap is the Runtime's `xrc_android_frame`, which `vk_d3d9.c` calls once for each frame it presents.

**Stories:** 56, 59

**Blocked by:** 13 (The Dock, with the device's metrics)

**Status:** ready-for-agent

- [ ] The hook is in `whiterecomp-android/game-hooks/`, compiled by the Build as the Turnip hook is, with its flags in `game_build.sh` and its row in the touchpoints ledger
- [ ] The Dock shows FPS, the average frame time and the worst of the last second
- [ ] Its numbers agree with the Runtime's own 30-second log lines, to within 0.5 fps, in the same stretch of play on the Nova
- [ ] Costs nothing that can be measured: the 30-second windows with and without the hook differ by no more than two runs without it do
- [ ] A game library built without the hook still starts, and the Dock leaves the FPS lines out
- [ ] The hook alone has a test on the device in seconds, as `turnip-hook-check.sh` does for Turnip's, and `on-device-build.sh` fails if the wrapped function is gone from the Runtime
