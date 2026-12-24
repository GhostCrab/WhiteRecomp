# 57: The metrics page

**What to build:** The Companion gets a page with the frame rate, its graph and the device's numbers in large. While it is up, the **Metrics display** leaves the main screen.

**Stories:** 42, 43

**Blocked by:** 46 (The levels Normal and Full), 52 (The Companion, with turbo and speed)

**Status:** ready-for-agent

- [ ] The page shows what the Metrics display shows at Full, from the same core module: the same numbers, the same colors, the same items left out
- [ ] The frame rate and the graph take the most room, readable at arm's length
- [ ] While the page is up, the Metrics display is hidden; with another page, a dimmed or a hidden Companion, it is back as it was picked. The choice in the options isn't changed, and its button works on
- [ ] With the Metrics display off, the page works all the same
- [ ] Numbers are read once, not twice, when both could show them. Nothing is read when neither does
- [ ] It can be pinned as soon as ticket 55 has brought pins
- [ ] With a game Built before the graph, the page is there without it
- [x] JVM tests: when the display is hidden and when it is back (`MetricsPageTest`, and two cases in `CompanionTest`)
- [ ] The owner gets a screenshot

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

