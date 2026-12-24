# 57: The metrics page

**What to build:** The Companion gets a page with the frame rate, its graph and the device's numbers in large. While it is up, the **Metrics display** leaves the main screen.

**Stories:** 42, 43

**Blocked by:** 46 (The levels Normal and Full), 52 (The Companion, with turbo and speed)

**Status:** resolved (a game Built before the graph is seen in the preview only)

- [x] The page shows what the Metrics display shows at Full, from the same core module: the same numbers, the same colors, the same items left out (Thor Max: every item of Full, the graph's warning colors seen)
- [x] The frame rate and the graph take the most room, readable at arm's length (the owner's hands-on test on the Thor Max, 2026-12-24)
- [x] While the page is up, the Metrics display is hidden; with another page, a dimmed or a hidden Companion, it is back as it was picked. The choice in the options isn't changed, and its button works on (Thor Max, 2026-12-24: hidden with the page up, back with another tab, a film's dimming and "Hide", as picked; its button, given to R3 for the round, stepped the choice while the page was up)
- [x] With the Metrics display off, the page works all the same (Thor Max, switched off in the Dock)
- [x] Numbers are read once, not twice, when both could show them. Nothing is read when neither does (Thor Max, 2026-12-24: one "metrics" thread in the game's process with the page or the display, none with "Show" off and another page)
- [x] It can be pinned as soon as ticket 55 has brought pins (Thor Max, 2026-12-24: pinned through a battle and into the next game)
- [ ] With a game Built before the graph, the page is there without it
- [x] JVM tests: when the display is hidden and when it is back (`MetricsPageTest`, and two cases in `CompanionTest`)
- [x] The owner gets a screenshot (`57-thor-metrics-page.png`, `57-thor-display-off.png`)

## Comments

### 2026-12-23: the logic, with a plain look

The ticket stays open: nothing of it was seen on a device, and the look is a later step.

**Built**

- Core `Companion`: tells the game when the metrics page comes onto the second screen or leaves it (`Game.metricsPage`, from `settle`). Core `MetricsPage`: the page shows Full's table; it stands between the picked choice and the Metrics display, which is hidden while the page is up and is told the picked choice again afterwards. Seam 1: `MetricsPageTest`, `CompanionTest`.
- App: `CompanionMetricsPage` and `CompanionMetricsView` (the frame rate very large with 1% low and frame time beside it, the graph in all the height left, the other rows in two columns below; the display's colors and marks). `MetricsReader` is the reading thread, taken out of `MetricsOverlay` so that both use it; `MetricsView.Graph` the graph's bars, likewise.
- Numbers are read once: the page reads only while it is up, and the display, hidden then, stops its own reading (by the code, not by a count on a device).
- Debug APK: `CompanionPreviewActivity` shows the page with `MetricsPreviewActivity`'s made-up numbers (`--es page metrics`, `--ez calm true`, `--ez nograph true`, `--es save FILE`).

**Unseen**: every unticked item but the pin. The preview wasn't run either, so there is no screenshot.

**To do at the merge with ticket 53's dimming**: `Companion.settle` counts the page as there by `shows(Page.METRICS)`; a dimmed Companion has to count as not there, in that line, with its JVM case. Nothing else changes: the display comes back and the page empties.

**Not done here**: pinning (ticket 55 brings pins).

**Open decisions (owner)**

- A dimmed metrics page shows no numbers: the display is back then, and they are read once. The other way is dimmed numbers on both screens.
- The page's layout and words, for the look step.

**Decided without asking**

- The page is Full as a table, whatever style is picked; its place and size options are the display's alone.
- A reading that keeps failing leaves the page empty until it comes onto the screen again; the display stays hidden meanwhile.

**Release notes**: no new permission, Upstream release, kit, storage layout or endpoint, and no new Build. A failure leaves the page empty and the game playing.

### 2026-12-23: tried on the Thor Max

Ticket 52's Comments say which App and Build. The page comes up with the Companion and the Metrics display (minimal, pill) leaves the main screen; "Hide" from the Dock brings the display back and "Show" takes it away again; the options showed the choice unchanged meanwhile. With "Show" off the page works all the same. Home and lock take the page away and it is made anew on return; its first reading then has the slow frames of coming back (16 FPS, a red block in the graph), which are the game's, and it is at 60 a moment later.

**Unticked**: whether it reads at arm's length is the owner's to judge. Another page and a dimmed Companion weren't in this Build (53's came in after). That numbers are read once is by the code, not by a count. Pins are ticket 55's. No Built game from before the graph was at hand.

### 2026-12-23: the graph flickered as it moved

The owner, on the Thor Max: thin bars went in and out and heights changed as the graph moved. Frames were grouped by their place in the window, which slides, and the middle frame time changed by hundredths each time. Now the groups are fixed to the frames (`MetricsGraph.Trace` counts them, without a change to the hook), bars are one whole number of pixels wide and move together, and the scale holds until the middle frame time moves by 5 %. `MetricsGraphTest`; the Metrics display on the main screen has it too. Seen only in pictures drawn on the PC from made-up frames, not on a device.

### 2026-12-23: the look

Judged on made-up pictures at 1240x1080 from the Nova's preview (`57-look-*.png`), on the code with the steadier graph; not seen on the Thor Max.

- **The frame rate** has digits 11 mm high there (by the measures, 90 of 540; 64 before), 1% low and frame time beside it on the same line. **The graph** is a tenth higher than before.
- **The other numbers** are tiles, each value under its name, four in a line; with fewer they are shared out evenly over the lines (five as three and two).
- **What isn't fine** has the Metrics display's color on a tinted tile: a thin edge for a warning, a strong one for a bad number. That takes the place of the mark before the label.
- **Without a graph** the frame rate takes its room, in digits half as large again.

**Unticked still**: whether it reads at arm's length is the owner's to judge.

### 2026-12-24: the Thor Max again, with tickets 53 to 55

See the two items above. "Numbers are read once" is still seen only in the JVM tests.

### 2026-12-24: the last round on the Thor Max

The graph on the lower screen, by two screen recordings of display 4 compared update by update: the bars move left together by 10 to 15 pixels, under 1 % of the columns differ by more than 3 pixels (the video's own blur among them), and three late bars kept their height, width (to a pixel) and amber through every frame they were followed in. The ticks above name the rest. Pictures: `final-thor-metrics.png`, `57-thor-graph-late-bars.png`.

Left for the owner: whether it reads at arm's length. A game Built before the graph was not at hand (the preview shows the page without one).

### 2026-12-24: the owner's hands-on test

"hands on test all work" (the owner, on the Thor Max), to the four things they were asked to try: a fight with shifts by tap and their sound, the sound under Pause, the dimming in the dark, the metrics at arm's length. So the page reads at arm's length.
