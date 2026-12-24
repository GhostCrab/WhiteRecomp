# 46: The levels Normal and Full

**What to build:** The table gets its two larger levels. Normal adds the 1% low, frame time, temperature, power and battery; Full adds the graphics chip, CPU clocks, memory and driver. A number that goes bad changes its color.

**Stories:** 3 to 10, 12, 15, 30, 38

**Blocked by:** 45 (The frame rate and its graph over the running game)

**Blocks:** 47 (In the game's own picture), 48 (The pill), 49 (Your own set, place and size), 50 (A button for it), 57 (The Companion's metrics page)

**Status:** ready-for-agent

- [x] Normal and Full show the items of the spec's table, in the order of its sketches
- [x] The 1% low is the frame rate at the frame time that 99 of 100 frames stay under, over the last 512 frames at most, and is left out until there are enough
- [ ] The graphics chip's load in percent and its clock come from the kernel's files, read by the App itself on both handhelds
- [x] Memory is the game's own and the device's. The driver is the one the game really runs on, by the Runtime's own word
- [x] Power says "Plugged in" with a charger in. An item the device doesn't give is left out, for every item
- [ ] Warning and bad begin at 70 and 80 °C for the chip, 42 and 45 °C for the battery, and 85 % of the memory or Android's own word. Looked at in play on both handhelds: if this game always holds the chip past them, they move, and Comments say to what and why
- [x] Numbers change twice a second, temperature and battery every two seconds. The table's width only grows while a game runs
- [x] What both show, the Dock and the display agree on. The Dock's own lines stay as they are
- [ ] The cost measured again at Full, as in ticket 45. This settles whether ticket 47 is needed; if not, that one is closed with the figures
- [x] JVM tests: each level's items, each missing reading, each limit, the 1% low for a steady game, one hitch and few frames
- [x] The Android constraints have the graphics chip's files. The owner gets screenshots of both levels, over a bright and a dark scene

## Comments

### 2026-12-23: the logic (the look and the device part still to come)

**Built**
- Core: `MetricsDisplay` has the levels Normal and Full, the eleven items and their states. A `Choice` says its `items()` and what `readings()` they need; `MetricsDisplay.Feed` says when what is read and keeps the rates (ticket 48 and 49 change `Choice`, not the feed). `DeviceMetrics` has the new readings (`Gpu`, the game's memory, the driver, Android's low-memory flag) and settles units for the Dock and the display alike. The Dock's lines are as they were.
- Shell: `DeviceReadings` reads what it is asked for and no more, for the Dock and the display. `MetricsOverlay` asks a feed. `MetricsView` needed nothing for the new rows: ticket 45's look draws them.
- The option "Show" has Normal and Full; its sentence now says "The frame rate and the device's numbers over the game, at the top right."
- Debug APK: the preview takes `--es level normal` and `full`, with a warm battery (warning), memory getting full (warning) and a hot processor (bad).
- JVM tests (`MetricsDisplayTest`, seam 1) cover the levels, missing readings, each limit, the 1% low, the rates and the driver's line. Written before the code but first run after it, so none was seen to fail. `:core:test` and the debug Java compile pass. Nothing was seen on a device.

**What the readings cost** (counted in the code, not measured), with Full, on the display's thread:
- Four times a second: the frame times (512 numbers from the hook, sorted once for the graph and once more for the 1% low).
- Twice a second: the last second's frames; 8 CPU clock files; 2 GPU files; `/proc/self/status`; Android's memory info (one call to the system); the battery's last broadcast and its current (two calls).
- Every two seconds: every processor sensor in `/sys/class/thermal` (likely the dearest: some tens of files on these chips), the battery's level (two calls), and the driver from the first 64 KB of `ff13.log` until the Runtime has said it, then never again.
- Minimal reads the frame numbers alone, as before.

**To do on the handhelds (the device part)**
- On both: the App itself reads the graphics chip's load and clock, the sensors, the clocks and the game's memory: the App's log names each row when it first shows ("the Metrics display shows"). Compare with what adb reads at the same moment.
- On both: the driver's row says Turnip, and "The device's own" after that option and a new start.
- On both: the Dock over the display, and both say the same; the states looked at in play (does the chip stay past 70 °C? then the limits move).
- On both: Full fits (15 rows with the graph), a Save loaded for the screenshots over a bright and a dark scene.
- On the Nova: a changed level while playing takes effect at once; on battery, Power has a number, plugged in "Plugged in".
- The cost at Full, as in ticket 45, which settles ticket 47.

**Open decisions (owner)**
- With the device's own driver the driver's row says "The device's own", as the option does. The device doesn't name that driver in a form worth showing.
- The driver's row is its name alone, as in the spec's sketch, at the left with the labels.
- ~~The width only grows while a game runs~~: changed on the Thor, below.

**Decided without asking**
- The 1% low shows from 100 frames on: with fewer it is just the worst one.
- A battery past 42 °C says its temperature beside its level ("43 °C · 81%"), so that the color has a reason (as peanuts-native does).
- Temperatures are judged as shown, rounded. "From 42" counts 42 itself.
- Memory is a warning from 85 % in use and bad when Android calls it low.
- Percent is written as the Dock writes it ("81%", not "81 %").
- The power draw is read twice a second with the numbers; only temperature, battery and driver are slow.
- The frame rate, 1% low and frame time have no warning color: the graph's bars show slow frames.

### 2026-12-23: the device part on the Thor Max (the Nova and the cost still to come)

The real App and game, a save of the owner's loaded (chapter 8, Nautilus Station), 1920x1080, Turnip. The App was Built in itself (only the changed hook, a second).

**Seen**
- Normal and Full with their rows in order, over the title, the save list, a loading screen and the field: `screenshots/03-46-thor-*.png` in the run's folder.
- Against adb at the same moment, three times: GPU 75 to 76 % and 615 MHz against `75 %`, `615000000`; CPU "2.0 · 2.8 · 3.2 GHz" against 2016000, 2803200, 3187200; Temp within the sensors' own jumps (88 and 91 °C on screen, 86 to 94 read); Game "0.8 GB" against `VmRSS` 812188 kB; Memory's total as `MemTotal`. Its used part is Android's `availMem`, 0.5 GB more than `MemTotal` less `MemAvailable`, and the same as the Dock's.
- The Dock opened over it says the same processor temperature (95 °C), CPU clocks, memory (6.2 of 14.9 GB), "Plugged in" and frame time.
- Power: "Plugged in" with the charger; after `dumpsys battery unplug` it showed 1.8 and 3.0 W, then "Plugged in" again after `reset`. The cable was in all the while, so the watts are not the device's draw.
- A level picked in the Dock took effect at once, and Minimal after Full was narrow again.

**Found and fixed**
- The driver's row never came: the Runtime's line it was read from is silenced on Android (`xrc_quiet.h`), and the test's fixture had it. It is now the GPU the Runtime says it took; "Turnip" and, with the option on the device's own, "The device's own" were both seen.

**Temperature: the limits moved**
- 58 readings over 10.8 minutes standing in the field, the hottest of the 26 processor sensors: 86.4 to 96.3 °C, 93.7 on average, all past 80. With 70 and 80 the row was always red.
- Now a warning from 100 °C and bad from 108 °C: past what this scene holds, and at 108 the maker's own trip points begin on the CPU's cores (`trip_point_*_temp`: 108 to 115 there, 95 on the graphics chip's, whose sensors read about 70 to 77 in one look; thermal status 0). The Nova has not been looked at.

**The graphics chip's files and SELinux**
- The App showed load and clock, and SELinux logged each read as refused (`permissive=1`). On a device that enforces the maker's policy there is no GPU row: `docs/android-constraints.md`.

**Unseen:** the Nova (GPU read by the App there, limits, fit, "Power" on battery); a real run on battery; a warning from the battery or the memory outside the preview.

**Open decisions (owner)**
- Temperature warns from 100 °C and is bad from 108 °C (the spec had 70 and 80).
- Settled so for now: the width begins anew when another level is picked, and only grows within one.
- Full at the top right lies over the game's minimap (Minimal partly too). Places come with ticket 49.

### 2026-12-23: the look (with ticket 49's)

Normal and Full stay as they are but for the last row: it is "Driver" with the name as its value. A lone word at the bottom left looked like a label whose number is missing, and says nothing to a Player who doesn't know what Turnip is. Seen in the game on the Thor Max.

**Open decisions (owner)**
- The driver's row says "Driver", unlike the spec's sketch, which has the name alone.
