# 48: The pill

**What to build:** The second style: one short line, with levels of its own. It warns by itself when something gets critical.

**Stories:** 11, 14

**Blocked by:** 46 (The levels Normal and Full)

**Blocks:** 49 (Your own set, place and size)

**Status:** resolved

- [x] The options page has Style: table or pill. The table stays the default
- [x] Minimal is the frame rate; Normal and the temperature; Full and the graph, 1% low, battery, power and the device's memory, in the order of the spec's sketch
- [x] When temperature, battery or memory reaches a warning, it appears in the line at every level, in its color, and goes again once it is over. It doesn't flicker at the limit
- [x] Power is left out while a charger is in
- [x] The line never gets wider than three quarters of the screen, on the Nova's either; its width only grows while a game runs, a warning's coming and going aside (Nova: 805 px of 1280 at Full in the game, 918 with all three warnings in the preview, 959 at 125 %; that its width only grows rests on the code)
- [x] JVM tests: each level's items, each warning at a level that leaves it out, coming and going
- [x] The owner gets a screenshot of each level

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

### 2026-12-23: the look (with ticket 49's)

Seen on the Thor Max: each level over a sky, a dark battle and plain white in the preview, with and without warnings; Full in the real game (title, save list, field), begun from the file and changed to the table in the Dock.

**Chosen**
- The frame rate is a little larger (16 dp) than the rest (13).
- The chip's temperature has a thermometer before it and the battery a battery, each 7 dp wide; the memory has the word "RAM". The battery's own temperature stands behind its sign, so two temperatures can't be mixed up. A W needs nothing.
- A number that isn't fine stands in a box: tinted amber for a warning, full red with dark text for a bad one. It is seen without reading, and not by its color alone. It replaces the mark in the pill; the table keeps the mark.

**The width:** Full is 443 dp in the preview, 499 with all three warnings (measured on the Thor Max, with the preview's made-up numbers). The Nova has 480 at most, so with all three of them the power gives way there, by the rule there is. From 125 % on, some of Full gives way on the Nova; at 200 % on the Thor Max the battery, power and memory do.

**Unseen:** the Nova; a warning coming and going in play.

**Open decisions (owner)**
- "RAM" and the two signs in the pill, which the spec's sketch doesn't have.
- At 125 % and more a pill at Full leaves numbers out without saying so; the sample on the options page shows it.

### 2026-12-23: the final App on the Nova (9545b4c)

In the field the pill at Full is 805 px wide (63 %), nothing cut off (`06-48-nova-pill-full-dark.png`). Picked in the Dock it took effect at once. The preview's levels with and without warnings are in `06-48-nova-pill-levels-warnings-preview.png`: with all three warnings the power gives way, and at 125 % the 1% low too.

**Not tried:** a warning coming and going in play (by the tests alone).

**Open decisions (owner)**
- Those above (the sentence for "Style", "RAM" and the two signs, numbers left out at large sizes), and the look by the screenshots.

### 2026-12-23: open decisions settled

The owner's answers, all confirmed: "RAM" and the two signs, the sentence for "Style", and that a large pill leaves out what doesn't fit.
