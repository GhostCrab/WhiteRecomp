# 49: Your own set, place and size

**What to build:** The Player picks each item themselves with the level Custom, puts the display in one of six places, and makes it smaller or larger. A sample on the options page shows what the choice looks like.

**Stories:** 16 to 20

**Blocked by:** 46 (The levels Normal and Full), 48 (The pill)

**Status:** ready-for-agent

- [ ] Custom has a switch for each of the eleven items, shown only with Custom. It begins with the items of the level shown before, and is kept when another level is picked meanwhile
- [ ] Custom works for the table and the pill. An item that the pill has no short form for isn't offered there
- [ ] Six places: top or bottom, left, middle or right. The top right stays the default
- [ ] Sizes of 75, 100, 125, 150 and 200 %. At the largest on the Nova, the table still fits the screen or leaves out what doesn't fit from the bottom up
- [ ] The options page shows a sample with made-up numbers, drawn by the same View as the display, that follows every choice at once: in the Launcher, and in the Dock, which covers the default place
- [ ] Everything takes effect at once in a running game and is kept. An unknown value in the file counts as the default
- [ ] The page can be used by controller and by touch, and stays readable in the Dock's narrow form
- [x] JVM tests: Custom's beginning and keeping, each choice written and read back
- [ ] Looked at in all six places, at the smallest and largest size, on both handhelds. The owner gets screenshots of the page in the Launcher and in the Dock

## Comments

### 2026-12-23: the logic, with a plain view (the look and the device part still to come)

The tick is by the JVM tests (seam 1: `MetricsDisplayTest`, `OptionsTableTest`, `PlayingOptionsTest`; each new one seen to fail first, against stubs). `:core:test`, the debug Java compile and `lintDebug` pass. Nothing was seen on a device.

**Built**
- Core: `MetricsDisplay` has `Level.CUSTOM`, `Place` (with its `offset` clear of cutouts and the corner on its side), `Choice` with `place`, `size` and `own`, `fittingHigh` (rows that don't fit are left out from the bottom up, the frame rate stays) and `sample` (made-up numbers for the page). `OptionsTable` has the rows "Place", "Size" and a switch for each item, and `offered` says which rows the page has. The button's step from Custom goes to off, now tested with the real level.
- New lines of `ff13.cfg`: `WHITERECOMP_METRICS=custom`, `_PLACE`, `_SIZE`, `_ITEMS` (`fps,graph,...` or `none`).
- Shell: `MetricsView.size(percent, tallest)`; `MetricsOverlay` places the window in any of the six places and applies everything at once; `MetricsSample` is the screen in small (at most 200 dp high) with the display in its place and size, above the group's first row; `OptionsPane` brings it into view after a choice in the group, as far as the focused row allows.
- Debug APK: the preview takes `--es place`, `--ei size` and `--es level custom` (frame rate and graph).
- `buttons-check.sh` presses the D-pad further down (two rows more on the page). Not run.

**To do on the handhelds (the device part)**
- Both: the preview in all six places at `--ei size 75` and `200`, table and pill, Full: clear of the rounded corners; on the Nova at 200 nothing is cut off (by calculation all of Full fits there: 444 of 480 dp).
- Both: the options page in the Launcher and in the Dock: the sample follows Show, Style, a switch, Place and Size; nothing on it takes the focus; with 200% and Custom the choices can all be reached. Screenshots of both pages. Is the sample's text readable enough in the Dock (it is the screen at about 4/10)? Do its graph bars survive the scaling?
- Both, by controller: Show to Custom and back, Style in Custom, a switch: the focus stays on the row pressed, and a held A or D-pad presses nothing extra. By touch likewise.
- In the game: a changed place, size and switch take effect at once, also from bottom to top places (the window is moved, not made anew); kept after a new start; the Runtime takes the new lines.
- With the display at a bottom place: the on-screen buttons under it still take touches.
- `buttons-check.sh --page`.

**Open decisions (owner)**
- With "Show" off the page has no sample.
- The sample is the whole screen in small, so place and size are true to it; its text is small in the Dock.
- Custom picked while the display was off begins with Minimal's items.
- In Custom the pill still warns of temperature, battery and memory, also with their switches off.
- The switches' names are the display's own words ("FPS", "Graph", "1% low", "Frame time", "GPU", "CPU", "Temperature", "Power", "Battery", "Memory", "Driver"), each with a sentence; "Place" reads "The corner or edge it stands at.", "Size" reads "Smaller or larger.", and "Show" no longer says "at the top right".
- The six places are called "Top left", "Top middle", "Top right", "Bottom left", "Bottom middle", "Bottom right".

**Decided without asking**
- Custom's items are written when Custom is first picked, and stay from then on, whatever level or style is picked; table and pill share them, and items the pill has no form for are kept unseen.
- With every switch off, a table is no window at all.
- A line of items with no name the App knows counts as not there (Minimal's items).
- A display in the middle of an edge keeps clear of that edge's cutout only, not of the corners.

