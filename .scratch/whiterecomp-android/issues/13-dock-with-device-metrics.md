# 13: The Dock, with the device's metrics

**What to build:** The **Dock**: a drawer that slides in over the running game, with battery level and temperature, SoC temperature, CPU clocks, RAM and power draw, and three actions: pause, the Runtime's options menu, and quit. It opens with a swipe from the screen's edge or a button chord on the controller.

**Stories:** 55, 57, 58, 59, 60

**Blocked by:** nothing (it lives in the game's Activity; ticket 10 isn't needed)

**Status:** resolved

- [x] How the Dock gets its input is settled first, with a small trial on the Nova. NativeActivity takes the game window's input for itself, so Views in that window aren't expected to receive any. The likely way: the Dock in a window of its own over the game's, with a thin strip at the edge for the swipe, and the chord caught in a fork-owned hook (ADR 0002)
- [x] The metrics refresh every 500 ms while the Dock is open. Closed, it does no polling, and the game's frame rate over two minutes is the same with and without the Dock built in
- [x] Battery numbers come from Android's BatteryManager. The SoC temperature line is left out where it can't be read (`docs/android-constraints.md`)
- [x] Options menu: opens the Runtime's own (`xrc_menu_show` in `xrc_menu.c`, not static, so a fork-owned C file can call it)
- [x] Quit asks once more before it ends the game, since the game doesn't save by itself (the Runtime's own QUIT GAME row also asks twice), and Home comes back
- [x] Pause: the Runtime has none, and its menu doesn't stop the game. A hook that holds the game (a wrap of `xrc_android_frame` is the first thing to try) is proved on the Nova: picture and sound stop and go on cleanly. If neither works, the owner decides what the action does
- [x] Fits 1280x960 and is usable with the controller alone. While it is open, the game gets no button presses, and a button held as it opens or closes presses nothing in the game or the Dock when it is let go (ticket 24 had both bugs: the core's `ButtonPress` and `game-hooks/buttons.c` show how, the hook's wrap of `xrc_input_release_all` too)
- [x] The core turns raw readings into the lines shown, with JVM tests (units, missing readings)
- [x] Each hook has its row in `docs/upstream-touchpoints.md`
- [x] (Start + Select) The owner picks the chord. It must not be one the Runtime uses: Start + Select opens its menu, or LB + RB with `XRC_MENU_COMBO`, unless the next item frees it
- [x] Start + Select (and the on-screen options button) no longer open the Runtime's menu, which stays reachable from the Dock's own action (the owner's decision, 2026-12-22, ticket 12: the App now has its own options). Every way in goes through `xrc_menu_show`, called from `xrc_android.c` and `xrc_touch.c`, so a wrap of it in the Build (ADR 0002) can ignore those calls and let the Dock's own through. That menu is still the only place to change an option or a booster while playing, and has Photo Mode and the return to Orphan's Cradle. `game-end-check.sh` and `options-check.sh` open it with the on-screen button: they change with this

## Comments

### 2026-12-22: built (ticket 13)

**What was built**

- **The Dock** (`DockDrawer`): a drawer at the right, over the running game. Start + Select opens it, so does the on-screen options button, and a swipe from the right edge
- **Its numbers:** battery level and temperature, power, processor temperature, CPU clocks, memory. Read every 500 ms while it is open; closed, there is no window, no thread and nothing read
- **Its actions:** Pause (then Resume), Options (the Runtime's own menu, which opens from here alone now), and Quit game, which asks first
- **The core's `Dock`** (what each button and touch does) and **`DeviceMetrics`** (the lines, whatever units and signs a device uses)
- **The hook** (`game-hooks/dock.c`), linked in by the Build: it opens the Dock, keeps the buttons from the game, and holds the game

**How the Dock gets its input, settled on the Nova:** a window of its own over the game's, as the ticket expected. Android gives it every key and touch while it is there.

**Two approaches the ticket named were set aside untried**

- **A thin strip at the edge for the swipe.** It would lie over the game all the time, for Android to draw with every frame. The hook sees each touch before the game does, and takes those that start at the edge
- **A hook of its own for the chord.** The Runtime notices Start + Select already and calls `xrc_menu_show`, which the ticket wraps anyway

**Pause works,** by holding the game's main thread in `xrc_android_frame`, as the ticket suggested, and three things more, each found on the Nova or in the Runtime's code:

- **The sound:** the mixer waits too, and Android's output gets silence. Otherwise the music would have played on unheard
- **The clocks:** all three of the game's stand still. With them running, a movie's sound broke off for about 0.7 s after a pause
- **Home:** the Runtime ends the game when it doesn't let go of its window within 3 s, which a held game can't. The hold is lifted for the moment it takes

**Found on the way**

- **Start alone skipped the opening movie** as the first half of the chord. Start and Select now reach the game 150 ms late, and not at all when they come together
- **The Nova's D-pad is an axis,** not four buttons. `play.sh`'s `pad:UP` and the like pressed nothing: fixed, with `pad_dpad` in `adb.sh`

**Tests and their seams**

- **Seam 1:** `DockTest` (25) and `DeviceMetricsTest` (8)
- **Seam 2, on the Nova:** `dock-check.sh`, new, in three parts: the hook alone (`dock_hook_test.c`), by controller in the real game, and by touch. It judges the sound by the record Android keeps of its own output's loudness
- `scripts/check.sh` compiles the hook with its test

**Frame rate with and without the Dock built in** (the Nova, Turnip, 1280x960, the test save standing in the field, two minutes each, four 30 s windows of the Runtime's log)

| | First pair | Second pair, with the final hook |
|---|---|---|
| Without | 59.9 fps in all four, 267 to 285 frames over 20 ms | 59.8 fps in all four, 320 to 330 |
| With | 59.9 fps in all four, 260 to 330 | 59.8 fps in all four, 339 to 389 |

The same frame rate, the same work for the main thread (81 to 83 %) and the GPU (55 to 57 %), no frame over 34 ms. The frames just over 20 ms were about a tenth more with the Dock in both pairs, less than the two runs without it differ. The run with it always came second, on a warmer device: whether it is the hook or the order isn't known. Ticket 14 measures it with the order swapped

**Device checks passed on the Nova:** `dock-check.sh` (all three parts), `buttons-check.sh --hook` and `--game`, `options-check.sh --game` and `--touch`, `game-end-check.sh`, `loader-check.sh`, `game-start-check.sh --no-push`

**Review fixes**

- **Spec:** some handhelds report their own buttons as a keyboard's, and one of those held as the Dock closes would have pressed something in the game, an extra button too; the swipe also works with a second finger now, while the first is on the on-screen stick; two wrong statements in the ledger
- **Standards:** checks that could pass for the wrong reason (an older log line, a thread list that couldn't be read, a black picture that stands still); `GameActivity`'s native methods are the core's `Dock.Game` themselves; the game's clock could have gone back a moment as a pause began
- **Left as it is:** pressing the *on-screen* Select and Start one after the other lets the first one through to the game, when buttons are reassigned. The options button beside them opens the Dock without that

**Release notes**

- **A new Build is needed.** A game Built before has no Dock, and Start + Select opens the Runtime's menu there, as until now
- **No new permission, network endpoint or storage change. The pinned Upstream release and the Toolchain kit are unchanged**
- **New failures:** a reading the device doesn't give has no line. If the Dock can't open, the game keeps its buttons. None exposes anything

**Open decisions (owner)**

1. **The chord.** Built with Start + Select. The game's own hint at its start says "SELECT + START -> MENU", which stays true enough. Pressed alone, both now reach the game 150 ms late, so that the first of the pair does nothing there
2. **Pause lasts only while the Dock is open.** Closing it by any way lets the game go on, so nobody is left with a picture that stands still for no visible reason. Or should it stay paused with the Dock closed?
3. **The on-screen options button opens the Dock.** The ticket only took the Runtime's menu from it, which would have left a dead button
4. **The wording and order:** Battery, Power, Processor, CPU clocks, Memory; Pause, Options, Quit game. "Options" opens the Runtime's menu, while the App's own Options are under Settings
5. **Power says "Plugged in"** with a charger: the battery's current then doesn't tell what the device draws

**Decided without asking**

- **Quit's question has Cancel chosen,** so pressing A twice by mistake doesn't lose anything
- **Leaving the Dock:** B, Start, Select, Android's Back, a touch beside it, or a flick to the right
- **Opened with a finger, no button has the focus,** and the first press of a controller only shows it, as in the Launcher
- **Touches that start within 16 dp of the right edge** are the Dock's, also when nothing comes of them
- **A keyboard's F1 still opens the Runtime's menu**
- **The game's `GetTickCount` counts from the game's start** and no longer from the calendar's, as its other two clocks do already. It comes with holding the clocks

**Moved to ticket 09** (only play or a hand shows them): the chord with real thumbs, Pause in a battle and in a cutscene by ear, and the Power line with the charger out

### 2026-12-22: open decisions settled

The owner tried the Dock on the Nova first: it worked as described, the performance was fine and the numbers were good.

**The owner decided**

1. **Start + Select opens the Dock,** with the 150 ms that either button alone waits for it. Confirmed
2. **Closing the Dock lets a paused game go on.** Confirmed
3. **The on-screen options button opens the Dock.** Confirmed
4. **The numbers and their order stay,** and FPS goes above them. Confirmed; the second half is new work: ticket 14
5. **Options is to open the App's own options, not the Runtime's menu.** New work: ticket 25, which has the owner's four answers about it, and comes before ticket 14. Until then it opens the Runtime's menu, as built

**Decided without asking**

- **A ticket of its own for it:** the App would write its options while the game runs, which it never does today
- **No ADR:** each of these is easy to change later

**Seen by the owner on the way:** the controller's rumble, an open item of ticket 09

### 2026-12-22: retro

- **Checks at fixed places run on the Nova alone** (`nova_only` in `adb.sh`), now that the Thor Max is free to use too. `scripts/check.sh` fails on one that lacks it, and on a check that takes a device's silence for "nothing found"
- **`frames-check.sh`:** two game libraries in turn, A B B A, so that a warmer device can't pass for a slower game
- **`on-device-build.sh --hooks`:** a changed hook in the App in 10 seconds. **`play.sh load` and `dock`:** to the field, and Start + Select
- **The check of the sound is in `adb.sh`,** for ticket 25's volume options
- **`scripts/runtime-grep.sh`** searches the Runtime without other systems' files and with short names
- **The hook for a `cd` that carries over** puts the command in parentheses itself, where it refused it before
- **Save Data 03 is the owner's now:** they played on from the old test save and saved over it. The tools load the newest save and write none
- **Far less testing per ticket** (the owner): about five minutes of trying the change on a device, then the commit hook and CI. The device check scripts run for a release, a new Upstream release, or when the owner asks (`docs/agents/ticket-workflow.md`)
