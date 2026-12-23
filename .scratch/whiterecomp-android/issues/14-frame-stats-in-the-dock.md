# 14: FPS and frame time in the Dock

**What to build:** The frame statistics hook: a fork-owned C file, linked in with `-Wl,--wrap`, that times each frame the game draws and gives FPS and frame time to the **Dock** through JNI (Java calling C). The function to wrap is the Runtime's `xrc_android_frame`, which `vk_d3d9.c` calls once for each frame it presents. The Dock's hook (`whiterecomp-android/game-hooks/dock.c`, ticket 13) wraps it already, for Pause, and a function can be wrapped once: the timing goes into that wrap, after the hold, so that a pause doesn't count as one long frame. The numbers go to the Dock the way its other calls go, as a native method of `GameActivity` that the hook registers.

**Stories:** 56, 59

**Blocked by:** 13 (The Dock, with the device's metrics). The owner wants 25 (The App's options while playing) first

**Status:** ready-for-agent

- [ ] The hook is in `whiterecomp-android/game-hooks/`, compiled by the Build as the others are, and has its row in the touchpoints ledger
- [ ] Above the other numbers (the owner's choice, ticket 13), the Dock shows FPS, in lines of the core's `DeviceMetrics`, the average frame time and the worst of the last second
- [ ] Its numbers agree with the Runtime's own 30-second log lines, to within 0.5 fps, in the same stretch of play on the Nova
- [ ] Costs nothing that can be measured: the 30-second windows with and without the hook differ by no more than two runs without it do. Measured by `device-checks/frames-check.sh`, in both orders: in ticket 13 the run with the Dock always came second and had about a tenth more frames over 20 ms, which may be the hook or the warmer device
- [ ] A game library built without the hook still starts, and the Dock leaves the FPS lines out
- [ ] The hook alone has a test on the device in seconds, as `turnip-hook-check.sh` does for Turnip's, and `on-device-build.sh` fails if the wrapped function is gone from the Runtime
