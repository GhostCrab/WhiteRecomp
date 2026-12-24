# 45: The frame rate and its graph over the running game

**What to build:** The first **Metrics display**: a small table over the running game with the frame rate and a graph that has a bar for each frame. The Player switches it on and off ("Minimal") in a group of its own on the options page, in the **Launcher** or in the **Dock** while playing. What it costs is measured, which settles how it is drawn.

**Stories:** 1, 2, 13, 21 to 23, 27, 28, 29, 31 to 35, 36 (the game's part), 37, 38 (frame rate), 39

**Blocked by:** None (can start immediately)

**Blocks:** 46 (Normal and Full)

**Status:** ready-for-agent

- [ ] The options page has the group "Metrics on screen" with off and Minimal. It is off by default, takes effect at once in a running game, and is kept for the next one in a line of the fork's own that the **Runtime** passes over
- [ ] At the top right, on a dark see-through ground, clear of rounded corners and cutouts: the frame rate, and under it the graph over the last frames, 512 at most
- [ ] The frame rate is the Dock's: over the last second by the game's clock, falling when the game stands still. It agrees with the Runtime's own log lines within 0.5 fps in one stretch of play
- [ ] A bar longer than 1.15 times the middle frame time is a warning, from twice on it is bad, each with its color. A pause in the Dock is no frame and leaves the numbers as they were
- [ ] The core decides what is shown, in which order and in which state; the shell only draws it. It is made so that more items, the pill and a second screen can use it
- [ ] The display takes no touches and no focus: the game, its on-screen buttons and the swipe that opens the Dock work under it. The Dock lies over it
- [ ] It is gone on Home, back with the game, and never over another app or the Launcher
- [ ] Off means no window, no thread and nothing read
- [ ] With a game Built before this, the frame rate is there without the graph, and Home says that the **Build** is out of date
- [ ] **The cost,** with the graph moving four times a second in a window of its own, in a scene where the graphics chip is the limit, against the display switched off, by the frames check there is, in both orders. Within what two runs without it differ by, the window stays; else ticket 47 is needed. The figures are in Comments
- [ ] JVM tests for the content and the states; the hook's own test has the frame times with a pause in them; the ledger has its row
- [ ] The owner gets a screenshot, and is asked whether the graph looks smooth enough on the handheld. If not, ticket 47 is built for that alone

## Comments

### 2026-12-23: the logic, with a plain view (the look and the device part still to come)

**Built**
- Core: `MetricsDisplay` (items, levels, choice, states; bars grouped for a narrower graph). `MetricsDisplayTest`, plus one case each in `OptionsTableTest` and `PlayingOptionsTest`: seam 1. The frame rate comes from the same calculation as the Dock's (`DeviceMetrics.rate`).
- The option "Show" in the group "Metrics on screen" (`WHITERECOMP_METRICS=off|minimal`), after Language on the first page. A change reaches the display through `PlayingOptions.Game.showMetrics`; the game isn't told.
- `game-hooks/frames.c`: `frameHistory`, each of the last 512 frames' time. Its test in `dock_hook_test.c` (seam 2, `dock-check.sh --hook`), passed on the Nova with the screen on. With the screen off, its timing checks and the Pause case fail on the Nova: its sleeps run long then.
- `MetricsOverlay` (window and thread) and `MetricsView` (plain look; usable without a game).
- Debug APK only: `MetricsPreviewActivity`, the display over a picture with made-up numbers (its header has the adb commands).

**Release notes:** no new permission, download or endpoint. A new line in `ff13.cfg`. The hooks changed, so a game Built before is "from an older WhiteRecomp". A display that can't be shown is left out and said in the App's log.

**Seen on the Nova (first quick look, no save loaded):** Home said "This Build is from an older WhiteRecomp" after the new App was installed. With the hooks Built anew (`on-device-build.sh --hooks`), the display showed at the top right over the opening movie, "FPS 60" and a graph of 512. A swipe from the right edge that began on it opened the Dock, which lay over it. Off and Minimal picked in the Dock took effect at once, also with the display coming on under an open Dock. The App's own library, record and `ff13.cfg` were put back. In the build folder there, `before.so` is now the library from before this ticket and `obj/libmain.so` the one with it; `app-before-45.so` and `.record` are a copy of the App's own.

**Still to do:** the look; then the cost, the agreement with the log's frame rate, Home and back, rounded corners, the on-screen buttons, a game Built before (without the graph), the screenshot and the owner's word on the graph.

**Open decisions (owner)**
- "Show" is on the first page of Options, after Language, not behind Advanced.
- The frame rate is a whole number, as in the spec's sketches. The Dock has one decimal.
- A gap of more than a second between two frames isn't in the graph (the App was away, on Home), as in peanuts-native. The frame rate still falls while a game stands still.

**Decided without asking**
- The graph is full height at twice the middle frame time, so a frame on time is half as high.
- With more frames than the graph has pixels, neighbours share a bar as high and as bad as the worst of them.
- The display is a panel window of the game's window, which keeps it under the Dock.
- With the display on, numbers and graph are read four times a second on a thread of its own; the numbers change twice a second.

### 2026-12-23: the look

Judged on the Thor Max (1920x1080) in the test App's preview, with made-up numbers over a sky, a dark battle and plain white. Not seen: the real game with it, the Nova (1280x960), the Dock's options page.

**Chosen**, all of it named at the top of `MetricsView`
- The frame rate is the one large number (20 dp, bold), so it reads at a glance. Every other row is 13 dp on 16 dp, label quiet, value bright.
- The graph's fine frames are the App's deep blue, not white, so the band stays calm and a late frame stands out. Bars are 1 dp wide (2 pixels on both handhelds), so about five frames share one at Minimal's width.
- The ground is the App's own background color at 80 %. Over pure white a label has a contrast of 4.8, a value 9.7, a warning 6.5, a bad one 3.8, the calm bars 2.4 (calculated).
- Color isn't the only sign: a late bar is higher, and a number that isn't fine has a small mark before its label, half as high as the text for a warning, as high for a bad one. No item uses that yet; tried with made-up rows.
- Drawing makes no objects of its own: the bars are laid out in `show`, and drawn with one call for each color. The cost isn't measured yet.

**For 46, 48 and 49**
- Every measure goes by `unit`, so a size of 75 to 200 % is a factor on that. Full's eleven rows and the graph come to 222 dp high; at 200 % that is 444 of the Thor Max's 468 and the Nova's 480, 8 dp of margin above it included 452.
- A new item needs nothing in the View. A driver's name goes in as a label with an empty value.

**The preview** showed the first picture for good when started again; it is `singleTop` now.

**Decided without asking**
- The corner's margin (8 dp) and the option's wording stay: on the Launcher's options page "Show: The frame rate over the game, at the top right." reads like its neighbours. Ticket 46 has to widen that line with the levels.

**Open decisions (owner)**
- The look itself, by the screenshots.

**The real App asked Steam for its list twice on the Thor Max, by this work.** It lay open on its Saves page there, which asks each time it comes to the front: once when the screen was woken (19:24), once when a new test App was installed over the open one (19:26). Both only looked; the Saves, the options and the Sync's switch compared as before. Press Home before waking the screen, and before installing or uninstalling the app in front; with that it didn't happen again.
