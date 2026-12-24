# 49: Your own set, place and size

**What to build:** The Player picks each item themselves with the level Custom, puts the display in one of six places, and makes it smaller or larger. A sample on the options page shows what the choice looks like.

**Stories:** 16 to 20

**Blocked by:** 46 (The levels Normal and Full), 48 (The pill)

**Status:** resolved

- [x] Custom has a switch for each of the eleven items, shown only with Custom. It begins with the items of the level shown before, and is kept when another level is picked meanwhile
- [x] Custom works for the table and the pill. An item that the pill has no short form for isn't offered there
- [x] Six places: top or bottom, left, middle or right. The top right stays the default
- [x] Sizes of 75, 100, 125, 150 and 200 %. At the largest on the Nova, the table still fits the screen or leaves out what doesn't fit from the bottom up (Nova: all of Full's table at 200 % fits, 888 px of 960)
- [x] The options page shows a sample with made-up numbers, drawn by the same View as the display, that follows every choice at once: in the Launcher, and in the Dock, which covers the default place
- [x] Everything takes effect at once in a running game and is kept. An unknown value in the file counts as the default
- [x] The page can be used by controller and by touch, and stays readable in the Dock's narrow form
- [x] JVM tests: Custom's beginning and keeping, each choice written and read back
- [x] Looked at in all six places, at the smallest and largest size, on both handhelds. The owner gets screenshots of the page in the Launcher and in the Dock (both handhelds, by the preview; screenshots of both pages)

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
- Custom picked while the display is off begins with the items of the level last shown, Minimal's when none ever was (story 17; changed after the review).
- In Custom the pill still warns of temperature, battery and memory, also with their switches off.
- The switches' names are the display's own words ("FPS", "Graph", "1% low", "Frame time", "GPU", "CPU", "Temperature", "Power", "Battery", "Memory", "Driver"), each with a sentence; "Place" reads "The corner or edge it stands at.", "Size" reads "Smaller or larger.", and "Show" no longer says "at the top right".
- The six places are called "Top left", "Top middle", "Top right", "Bottom left", "Bottom middle", "Bottom right".

**Decided without asking**
- Custom's items are written when Custom is first picked, and stay from then on, whatever level or style is picked; table and pill share them, and items the pill has no form for are kept unseen.
- With every switch off, a table is no window at all.
- A line of items with no name the App knows counts as not there (Minimal's items).
- A display in the middle of an edge keeps clear of that edge's cutout only, not of the corners.

### 2026-12-23: the look

**The sample** is in two parts now, because the screen drawn small couldn't be read in the Dock and "Show" was all that stood under it:
- The display itself, as large as over the game where there is room, and smaller where there isn't: Normal and less as they are, Full as a table at 0.64, Full as a pill in the Dock at 0.58 (about 7.5 dp, the smallest text there is).
- The screen in small, with a block where the display will stand and as much of it as it will take. So place and size are true at every size, also where the sample itself can grow no more.
- It stays at the top while the group's rows scroll under it, and goes away with the group's last row. Its height goes by the style alone, so a switch doesn't move the rows.
- A row that gets the controller's focus comes to stand below it (`PaneScroll.pin`). A touch on it does nothing, also not to a row under it.

**Seen on the Thor Max**
- The Launcher's page in the test App: by D-pad down and up through all of Custom, a switch pressed; by touch Show and Custom. With files of several choices: both styles, 75 and 200 %, four of the places.
- The Dock's page in the real game: by controller Style, Show to Custom (beginning with Full's eleven items), a switch, down to "Buttons" and up again; by touch Place and Size. Each took effect at once, from the top to the bottom too.
- The preview: a table and a pill in all six places, Full at 75 and 200 %. At 200 % the table fits with all its rows.

**Unseen:** the Nova; Custom with the pill (by the tests alone); the on-screen buttons under a display at the bottom; `buttons-check.sh --page` (the rows are the same, so its counting should hold).

**Decided without asking**
- The wording stays: read on the page in both forms, it says what is needed.
- No sample while the display is off: a picture of something that isn't there would say the wrong thing, and the first choice brings it.
- In the Launcher, rows that scroll away can be seen in the strip under Android's own bar above the sample, as everywhere on these pages.

**Open decisions (owner)**
- The sample as it is now, by the screenshots `05-49-look-options-*.png`.

### 2026-12-23: after the review

- Story 17: hiding Full with the button and then picking Custom for the first time gave Minimal's items. A switch to off now keeps the level in `WHITERECOMP_METRICS_LAST`, a line of the fork's own, and Custom begins with it (`OptionsTableTest`, `PlayingOptionsTest`, seen to fail first). Not seen on a device.
- Each item holds its own sentence, and the options' values and the preview's read one lookup each. No wording changed.

### 2026-12-23: the device part on the Thor Max (the Nova still to come)

The App of dd4bd1c, the real game, 1920x1080, the automatic Sync off (asked before every opening). The title and its movie behind the display; no Save loaded.

**Seen**
- Home called the Build "from an older WhiteRecomp"; a Build in the App compiled 2 of 305 files in about 4 s, and Home then said "Ready to play.".
- Custom as a table and as a pill in the running game, set in the Dock: the Style and a switch (Graph) took effect at once, and so did Place (top right to bottom right). That the pill isn't offered switches it has no form for rests on the JVM test.
- Story 17, the review's fix: Full, then "Show" to Off (the App wrote `WHITERECOMP_METRICS_LAST=full`), then Custom for the first time: all eleven of Full's items.
- A table at the bottom right over the face buttons: a finger held on B under it lit the on-screen button (one pair of pictures), so the touch went through.
- Level, items, style and place were back after a quit and a new start; Size 150 % after another.
- Home: the display's window has no surface and no layer is composed (`dumpsys window`, `dumpsys SurfaceFlinger`); back in the game it showed again. The Dock lay over it. After a quit no `Metrics` window was left. No crash, and no warning or error of the App's in the log.
- At Full, both the game's layer and the `Metrics` layer are composed by the display hardware (`DEVICE`) on this display.
- Screenshots: `screenshots/06-49-thor-*.png` in the run's folder.

**Unseen here:** the button's step (no extra button to try it with in this pass); `buttons-check.sh --page`. `ff13.cfg` was put back, and `saves-state.sh compare` said "as it was". The App of this commit and its Build stay on the handheld, closed.

### 2026-12-23: the device part on the Nova (9545b4c)

**Seen**
- The preview: table and pill, Full, all six places at 75 and 200 %; every window inside the screen with 16 px to the edges (`06-49-nova-places-*.png`). At 200 % the table keeps all its rows; the pill keeps the frame rate, graph and 1% low.
- In the game, set in the Dock: Style, Place (top right to bottom left), Size 200 %, Custom and two of its switches, each at once.
- The options page at 1280x960 in the Launcher and in the Dock (`06-49-nova-options-*.png`): the sample follows the choices and can be read, the pill at Full in the Dock too; with Custom the focus stays below the sample by controller, and a touch on a switch takes.
- From Custom the button went to off, then Minimal, and Custom came back with its own items.
- `buttons-check.sh --page` passed.

**Not tried on the Nova:** on-screen buttons under a display at the bottom (seen on the Thor Max); Size 75 % in the game; Home and back with this App; a held button on the page.

**Open decisions (owner)**
- The sample and the look, by the screenshots.

### 2026-12-23: open decisions settled

The owner's answers:
- In Custom, an item that is switched off stays off: the pill's warnings come by themselves at the fixed levels alone. New work, done here (`MetricsDisplay.Choice.warnsOf`), with JVM tests, and seen on the Nova in the preview: with a chip, battery and memory past their limits, Minimal shows all three and Custom with FPS and graph alone shows none. Custom's pill with nothing switched on shows nothing, as the table does.
- The sample, no sample while the display is off, the names and sentences, and the six places. Confirmed.
