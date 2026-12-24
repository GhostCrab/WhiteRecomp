# 48: The pill

**What to build:** The second style: one short line, with levels of its own. It warns by itself when something gets critical.

**Stories:** 11, 14

**Blocked by:** 46 (The levels Normal and Full)

**Blocks:** 49 (Your own set, place and size)

**Status:** ready-for-agent

- [ ] The options page has Style: table or pill. The table stays the default
- [x] Minimal is the frame rate; Normal and the temperature; Full and the graph, 1% low, battery, power and the device's memory, in the order of the spec's sketch
- [x] When temperature, battery or memory reaches a warning, it appears in the line at every level, in its color, and goes again once it is over. It doesn't flicker at the limit
- [x] Power is left out while a charger is in
- [ ] The line never gets wider than three quarters of the screen, on the Nova's either; its width only grows while a game runs, a warning's coming and going aside
- [x] JVM tests: each level's items, each warning at a level that leaves it out, coming and going
- [ ] The owner gets a screenshot of each level

## Comments

### 2026-12-23: the logic, with a plain view (the look and the device part still to come)

The four ticks are by the JVM tests alone (`MetricsDisplayTest`, seam 1; each new one seen to fail first). `:core:test` and the debug Java compile pass. Nothing was seen on a device.

**Built**
- Core (`MetricsDisplay`): `Style` (table, pill) in `Choice`; `Choice(level)` is the table. A level has its own items for the pill. `entries` takes what was shown last, so that a pill's warning holds; `Feed` passes it. `Entry` has a `unit` ("FPS", the pill's alone).
- **For 49:** `Style.items()` is what that style has a form for, in its order. The pill has none for frame time, GPU, CPU clocks and driver.
- **The width rule** (`fitting`): whatever draws the pill gives each item's width, the gap and the room (`PILL_WIDEST`, three quarters of the screen). Items give way from the line's end (memory, power, battery, temperature, 1% low, graph), all that is fine first, then warnings, then what is bad. The frame rate stays. Ticket 47 gets the same by drawing with `MetricsView`.
- A warning goes once the chip is under 67 °C (from 70; bad holds down to 77), the battery under 41 °C (from 42; bad down to 44), the memory under 83 % (from 85 %).
- The option "Style" in "Metrics on screen", after "Show" (`WHITERECOMP_METRICS_STYLE=table|pill`), table by default.
- `MetricsView` draws the pill plainly: a rounded line, the mark before an item that isn't fine. The table's drawing is as before.
- Debug APK: the preview takes `--es style pill`, and `--ez calm true` for numbers without a warning.

**To do on a handheld (the device part)**
- The preview's pill at Minimal, Normal and Full, with `calm` and without, on the Nova and the Thor Max: a screenshot of each level.
- The line at its longest (Full with all three warnings) is at most three quarters of the Nova's width, and nothing is cut off.
- A level or style changed in turn: the table looks as before, and the window takes the new size both ways.
- "Style" on the Launcher's options page and the Dock's, taking effect at once in a running game, and kept.
- In the game: the App's log names the pill's items ("the Metrics display shows"), and the Dock agrees with them.

**Open decisions (owner)**
- "Style" is on the first page of Options beside "Show", with the sentence "A table of rows, or one short line."
- The pill's numbers have no word before them but "1% low", as in the spec's sketch: a chip's "68 °C" and a battery's "81%" are told apart by their units alone until the look gives them a sign.
- With a charger in, the pill's line is shorter by the power's place.

**Decided without asking**
- A pill's warning stays until it is clearly under its limit (the figures above). The table's colors are as before, without that.
- Android's own word that memory is low has no such hold: without it the number is a warning as long as 83 % are in use.
- In a line too wide, items give way from its end, warnings last (above).
- In the pill, each item's width only grows while it is fine; a warning takes the width it needs and leaves none behind.

