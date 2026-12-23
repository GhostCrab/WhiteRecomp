# 13: The Dock, with the device's metrics

**What to build:** The **Dock**: a drawer that slides in over the running game, with battery level and temperature, SoC temperature, CPU clocks, RAM and power draw, and three actions: pause, the Runtime's options menu, and quit. It opens with a swipe from the screen's edge or a button chord on the controller.

**Stories:** 55, 57, 58, 59, 60

**Blocked by:** nothing (it lives in the game's Activity; ticket 10 isn't needed)

**Status:** ready-for-agent

- [ ] How the Dock gets its input is settled first, with a small trial on the Nova. NativeActivity takes the game window's input for itself, so Views in that window aren't expected to receive any. The likely way: the Dock in a window of its own over the game's, with a thin strip at the edge for the swipe, and the chord caught in a fork-owned hook (ADR 0002)
- [ ] The metrics refresh every 500 ms while the Dock is open. Closed, it does no polling, and the game's frame rate over two minutes is the same with and without the Dock built in
- [ ] Battery numbers come from Android's BatteryManager. The SoC temperature line is left out where it can't be read (`docs/android-constraints.md`)
- [ ] Options menu: opens the Runtime's own (`xrc_menu_show` in `xrc_menu.c`, not static, so a fork-owned C file can call it)
- [ ] Quit asks once more before it ends the game, since the game doesn't save by itself (the Runtime's own QUIT GAME row also asks twice), and Home comes back
- [ ] Pause: the Runtime has none, and its menu doesn't stop the game. A hook that holds the game (a wrap of `xrc_android_frame` is the first thing to try) is proved on the Nova: picture and sound stop and go on cleanly. If neither works, the owner decides what the action does
- [ ] Fits 1280x960 and is usable with the controller alone. While it is open, the game gets no button presses, and a button held as it opens or closes presses nothing in the game or the Dock when it is let go (ticket 24 had both bugs: the core's `ButtonPress` and `game-hooks/buttons.c` show how, the hook's wrap of `xrc_input_release_all` too)
- [ ] The core turns raw readings into the lines shown, with JVM tests (units, missing readings)
- [ ] Each hook has its row in `docs/upstream-touchpoints.md`
- [ ] The owner picks the chord. It must not be one the Runtime uses: Start + Select opens its menu, or LB + RB with `XRC_MENU_COMBO`, unless the next item frees it
- [ ] Start + Select (and the on-screen options button) no longer open the Runtime's menu, which stays reachable from the Dock's own action (the owner's decision, 2026-12-22, ticket 12: the App now has its own options). Every way in goes through `xrc_menu_show`, called from `xrc_android.c` and `xrc_touch.c`, so a wrap of it in the Build (ADR 0002) can ignore those calls and let the Dock's own through. That menu is still the only place to change an option or a booster while playing, and has Photo Mode and the return to Orphan's Cradle. `game-end-check.sh` and `options-check.sh` open it with the on-screen button: they change with this
