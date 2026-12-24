# 45: The frame rate and its graph over the running game

**What to build:** The first **Metrics display**: a small table over the running game with the frame rate and a graph that has a bar for each frame. The Player switches it on and off ("Minimal") in a group of its own on the options page, in the **Launcher** or in the **Dock** while playing. What it costs is measured, which settles how it is drawn.

**Stories:** 1, 2, 13, 21 to 23, 27, 28, 29, 31 to 35, 36 (the game's part), 37, 38 (frame rate), 39

**Blocked by:** None (can start immediately)

**Blocks:** 46 (Normal and Full)

**Status:** resolved

- [x] The options page has the group "Metrics on screen" with off and Minimal. It is off by default, takes effect at once in a running game, and is kept for the next one in a line of the fork's own that the **Runtime** passes over
- [x] At the top right, on a dark see-through ground, clear of rounded corners and cutouts: the frame rate, and under it the graph over the last frames, 512 at most (top right seen on both; Android names no rounded corner or cutout on the Nova, so that rule rests on the code; see the open decisions)
- [x] The frame rate is the Dock's: over the last second by the game's clock, falling when the game stands still. It agrees with the Runtime's own log lines within 0.5 fps in one stretch of play
- [x] A bar longer than 1.15 times the middle frame time is a warning, from twice on it is bad, each with its color. A pause in the Dock is no frame and leaves the numbers as they were
- [x] The core decides what is shown, in which order and in which state; the shell only draws it. It is made so that more items, the pill and a second screen can use it
- [x] The display takes no touches and no focus: the game, its on-screen buttons and the swipe that opens the Dock work under it. The Dock lies over it
- [x] It is gone on Home, back with the game, and never over another app or the Launcher
- [x] Off means no window, no thread and nothing read
- [x] With a game Built before this, the frame rate is there without the graph, and Home says that the **Build** is out of date
- [x] **The cost,** with the graph moving four times a second in a window of its own, in a scene where the graphics chip is the limit, against the display switched off, by the frames check there is, in both orders. Within what two runs without it differ by, the window stays; else ticket 47 is needed. The figures are in Comments
- [x] JVM tests for the content and the states; the hook's own test has the frame times with a pause in them; the ledger has its row
- [x] The owner gets a screenshot, and is asked whether the graph looks smooth enough on the handheld. If not, ticket 47 is built for that alone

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

### 2026-12-23: the device part, on the Nova

With the plain view (before the look). Saves loaded, never written.

**The cost.** `frames-check.sh`, standing in the field with the newest save, `XRC_RESOLUTION=4096x3072` so that the graphics chip is the limit (GPU 99 % at 680 MHz, about 45.8 fps under the 60 fps cap; at 3200x2400 it was 92 % and still 59.9 fps). One game library in all runs, only the line `WHITERECOMP_METRICS=minimal` differs (A off, B on). ABBA then BAAB, 60 s a run, judged together:

| | fps | frames over 20 ms a run |
|---|---|---|
| A, off (4 runs: 45.7, 45.9, 45.8, 45.9) | 45.82 | 2234 |
| B, Minimal (4 runs: 45.8, 45.8, 45.9, 45.8) | 45.83 | 2160 |

Difference +0.00 fps, where the runs without it differ by 0.20; -74 slow frames, where they differ by 77. **The window stays; ticket 47 is not needed for Minimal** (ticket 46 measures Full). Through the eight runs the battery went from 30 to 36 °C and the graphics chip from 70 to 76 °C, at 680 MHz throughout, main thread 70 to 72 %, on the charger, fan mode 4, performance mode 1. No run was over 34 ms. Android composed both layers in the display hardware, so the window costs no graphics chip work to put on top: `dumpsys SurfaceFlinger` had the game's layer as DEVICE with the display on (its own layer DEVICE too, `usesClientComposition=false`) and DEVICE with it off. What the figures don't cover: that the display was up is in the App's log for one of the four B runs only (logcat had dropped the others' lines; the script says of each run now whether the window is there, and a short BA pair afterwards had it in B and not in A, both at 46.0 fps), the look's drawing, Full's eleven rows, a composition with more layers, and the Thor Max.

**The frame rate beside the Runtime's log** (at the resolution above, one stretch): the Dock's figure, which is the display's calculation with one decimal, read 14 times over 32 s: 45.9 to 46.2, then 45.3 to 45.4, while the log's 10 s lines said 46.0, 45.9, 45.9, 46.0, then 45.4, 45.4. The display showed "46" through the stretch before.

**Seen**
- The on-screen buttons work under it: R1, half under the display, lit while held on the covered part. A swipe from there opens the Dock (first part).
- A pause of over 8 s in the Dock: its numbers stayed to the last digit; just after closing, the display said 60 with no tall bar.
- Home: the window hidden (`mViewVisibility=0x8`), no "metrics" thread, the handheld's home screen clear. Back: both there again. The graph then had a short run of bad bars, from the first frames after the return.
- Off in the Dock, and off from the start: no window, no "metrics" thread (`/proc/<pid>/task`).
- A game Built before (`before.so`): "FPS 60" alone, no graph. Home says the Build is older (first part).

**Still unticked**
- "At the top right ... clear of rounded corners and cutouts": the top right, the ground, the frame rate and the graph were seen. The Nova names no rounded corner or cutout, so the standing clear of them is in the code alone.
- The owner's screenshot and word on the graph.

**Found beyond the ticket (not built)**
- At the default place the display covers R1 of the on-screen buttons and the top of the minimap. The buttons still work.
- At a steady 60 fps many bars are warnings: with the cap, frames often take over 19.2 ms while the next ones make it up.

**Device check changes:** `frames-check.sh` can differ by lines of `ff13.cfg` (`A_LINES`, `B_LINES`, `CFG_LINES` now counts over its own lines), and prints each run's temperatures, GPU clock, whether the Metrics window is there, and the difference in fps.

**With the look, afterwards:** the merged App was installed on the Nova and Built by the App (Builds, "Build again"), so library and record are current and Home says "Ready to play.". One screenshot in the field (`45-look-nova-in-game.png` in the run's folder). There, at a steady 60 fps, more than half of the graph's bars are the warning color: a bar stands for about five frames and takes the worst of them. Quit from the Dock left the Launcher with no display window and no game process, which settles the last of "never over another app or the Launcher".

### 2026-12-23: the look, again: the graph (with ticket 49's look)

In the game on the Nova more than half of the graph was the warning color at a steady 60 fps: with the cap a frame comes late and the next makes it up, and a shared bar took the worst of about five.

**Now** (`MetricsDisplay.columns`): a shared bar is bad, and full, when one of its frames is bad. It is a warning when one of them is late *for good*: also taken together with the frame before it and with the one after it, it is past 1.15 times the middle. Else it is fine, and as high as its frames on average. Each frame's own state is as it was, and the 1% low isn't touched.

This and not the average of the whole bar: a frame of 25 ms at 60 fps is a lost picture, and in an average of five it disappears (1.1 times). Jitter of up to a quarter that evens out can't pass the pair's limit (at most 1.125).

**Tests** (each seen to fail first): a capped game at 60 and at 45 fps with jitter up to 25 %, no bar a warning at four widths; one hitch of 40 ms and one frame of 25 ms in it, one bar each; a stretch of 45 fps in a game at 60, warnings there and nowhere else.

**Seen on the Thor Max, in the real game:** at a steady 60 fps (title, save list, a loading screen) no bar was a warning. In the field at 47 to 52 fps the graph is calm with a few warnings. Not seen: the Nova, where the fault was.

### 2026-12-23: after the review

Nothing here was seen on a device.

- A failed reading no longer leaves the display standing with its last numbers. It goes empty and tries again, everything read anew (`MetricsFeed`, two tests in `MetricsDisplayTest`, seen to fail first); after 8 failures in a row, two seconds, the window goes until the choice is shown anew. The shell's half of this (`MetricsOverlay`) has no test.
- A window or View that fails no longer ends the game, as far as the code can see to it: the View counts as there only once Android has taken it, a failed change takes the window away, taking it away is guarded (also on the game's way out), and so are filling and drawing it.
- `frames-check.sh`: with `WHITERECOMP_METRICS` in `A_LINES` or `B_LINES`, a run whose Metrics window isn't as its line says ends the check. Not run since.
- `MetricsFeed` and `MetricsGraph` are files of their own.
- On the frame rate beside the Runtime's log: the figure read 14 times was the Dock's, which comes from the same calculation as the display's (`DeviceMetrics.rate`). The display's own number was only seen to say "46" in that stretch, so its agreement within 0.5 fps rests on that shared calculation.

### 2026-12-23: the final App on the Nova (9545b4c)

The graph at a steady 60 fps in the field is calm: three screenshots ten seconds apart, 204 columns of bars each, none amber or red (`06-45-nova-graph-60.png`). Under a whole pill at Full one amber bar was seen once. The cost is in ticket 46.

**Open decisions (owner)** (all that is left; the last item above stays unticked for it)
- Whether the graph looks smooth enough on the handheld, moving four times a second. If not, ticket 47 is reopened.
- Whether either handheld's corners are rounded in a way Android doesn't name: a screenshot can't show it. The display stands 8 dp in from them.

### 2026-12-23: open decisions settled

The owner's answers:
- The graph "could stand to be a little smoother, maybe 3x as many updates". New work, done here: it moves twelve times a second (`MetricsFeed`), with the frames' real times, which the game's hook keeps anyway. Between two readings of the numbers only the graph is made anew, and without a graph nothing is asked for between them. JVM tests, seen to fail first. On the Nova it was drawn 119 times in 10 s. **The cost:** off and Full in turn within one running game, three times 20 s each, in the field at 4096x3072 with the graphics chip at 99 % and 680 MHz. Off 46.0, 45.4, 46.0 fps; Full 46.0, 45.5, 45.9 (the Runtime's 5 s lines): 0.02 fps apart on average, where the off stretches differ by 0.6. The App's own threads take about 1.0 s of one processor core in 20 s (5 %) for all of Full. The owner tried it on 2026-12-23: "the graph is smooth enough now".
- A freeze of more than a second stays out of the graph. Confirmed.
- The look, the place of "Show" and the whole-number frame rate. Confirmed.
- The Metrics display's options are behind "Metrics" on the Dock's first page (commit d3a547a). New work, done.

**2026-12-23:** the owner saw the graph's bars flicker as it moved, on the Thor Max's metrics page; fixed in the code the display shares with it (ticket 57's Comments), not yet seen on a device.

### 2026-12-24: the graph with the second screen's code (the Nova)

The App and a Build of c2b4c4b, at Full in the field: four screenshots in a row, 60 FPS, the graph the same height and without gaps in each. Stills don't show how it moves.
