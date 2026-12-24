# 50: A button that steps through the levels

**What to build:** A new **Operation** on the Buttons page, "Metrics on screen", that the Player can give to a button. Each press goes one on: off, Minimal, Normal, Full, off.

**Stories:** 24 to 26, 36 (the button's part)

**Blocked by:** 46 (The levels Normal and Full)

**Status:** resolved

- [x] The Buttons page has the Operation in a group of the App's own, with no button at first. It can go on any button, the handhelds' extra ones too (Nova: the page, an extra button given to it; a usual one by `ButtonMapTest`)
- [x] A press changes the display at once, in the style, place and size picked. One press is one step, however long it is held (Nova: table and pill, one step for a 3 s hold. Place and size are ticket 49's; a press writes the level's line alone)
- [x] The new level is kept as if it was picked on the options page, which shows it (Nova: `ff13.cfg` and the Dock's options page)
- [x] From Custom, a press goes to off, and the next to Minimal. The Player's own items stay as they were, for when Custom is picked again (`PlayingOptionsTest`, and seen on the Nova with the final App)
- [x] A press while the Dock is open does nothing, and none is left over for the game when it closes (Nova, and both hook tests)
- [x] With a game Built before this, the button does nothing, and Home says that the Build is out of date (Nova, with the library from before)
- [x] JVM tests for the steps from every level; the buttons' hook has its press in its own test, and the ledger its row (JVM and both hook tests passed on the Nova, ledger row)
- [x] Tried on the Nova with one of its two extra buttons (the kernel's 309, sent over adb, not by a finger)

## Comments

### 2026-12-23: the code (nothing seen on a device yet)

**Built**
- Core: `ButtonMap` has the operation `metrics`, "Metrics on screen", in the group "The app", with no button. `MetricsDisplay.Level.next()`: off, Minimal, Normal, Full, and off from any other level, so ticket 49's Custom needs the level alone. `PlayingOptions.stepMetrics()` writes it as a pick on the page does; Custom's own items are lines it doesn't touch.
- Hooks: `buttons.c` tells of a press once however long it is held, also with Boosters off; while the Dock is open a switch counts as held, so one still down as it closes is no press (the boosters' switches go by the same line now). `dock.c` calls `GameActivity.stepMetrics`, looked up apart, so an App without it keeps the Dock.
- The write is on the game process's main thread, as the Dock's options are, through the one `PlayingOptions` of the game. The Runtime's one writer of `ff13.cfg` is its menu (`xrc_menu.c`, `cfg_write`), which never opens.

**The new name in the line**
- The Runtime (v0.0.43's code, `WHITERECOMP_BUNDLE`): no file in it names `WHITERECOMP_BUTTONS`. `cfg_apply` (`xrc_android.c`) puts any `KEY=value` into the environment. Its own two settings for buttons, `XRC_PAD_MAP` (`hle_dinput.c`, `pad_map_init`, which passes over names it doesn't know) and `XRC_BOOST_HOTKEYS`, are other keys, which the App never puts the name into.
- A library Built before: `read_line` passes over a pair whose name isn't in its table (`if (operation >= 0)`), and that code is unchanged here. So an extra button given to it does nothing there. A usual button given to it is taken from its own operation by the pairs beside it, which the old hook knows (`y=none,metrics=y`), so it does nothing either. Hook test case `unknown`; an older library itself wasn't run.
- Home: the hooks' id is a hash of their files (`GameHooks.id`), so a game Built before reads "from an older WhiteRecomp". Not seen for this change.

**Tests**
- Seam 1: `ButtonMapTest` and `PlayingOptionsTest` (6 failed before the code, all pass with it).
- Seam 2: cases `metrics` and `unknown` in `buttons_hook_test.c`, and the call in `dock_hook_test.c`. Compiled with every warning an error; not run.

**To do on the Nova**
- `buttons-check.sh --hook` and `dock-check.sh --hook`; the case `metrics` against the hook as it was, to see it fail.
- `buttons-check.sh --page` (the page has one row more, its device checks were written for 24).
- In the game, Built with the new hooks: an extra button given to it steps through the levels at once; `ff13.cfg` and the Dock's options page have the level; a press with the Dock open and one held as it closes do nothing.
- With a game Built before: the button does nothing, Home says out of date.

**Open decisions (owner)**
- The group is headed "The app", beside "The game", under the Boosters.
- The line under the operation: "Each press goes on: off, Minimal, Normal, Full." "All back to the usual buttons" now names it in its question.

**Decided without asking**
- The press counts as the button goes down, as the boosters' switches do.
- From a level this App doesn't know (a file from a newer one) it reads Off, so a press gives Minimal.

### 2026-12-23: the device part, on the Nova

With ticket 48 and ticket 45's device part merged in (14bfd7e).

- `buttons-check.sh --hook` and `--page`, `dock-check.sh --hook`: all passed. Against the hook as it was, the case `metrics` fails (9 lines) and `unknown` passes, which is the older library passing over the name.
- The Buttons page: "The app", "Metrics on screen", "None"; the extra button 101 given to it (speed lost it). Screenshot `04-50-nova-buttons-page.png`.
- In the field, table and pill: each press one level, shown at once (off, Minimal, Normal, Full, off), a 3 s hold one step. With the pill picked a press keeps the pill. The Dock's options page said "Normal" after the presses.
- With the Dock open a press changed nothing; one held while the Dock closed changed nothing, and the next press counted.
- The library from before this ticket (ticket 45's first hooks, its record with their id): Home said "This Build is from an older WhiteRecomp", and four presses at the title, one of 2 s, left `ff13.cfg` and the screen as they were, with no window.
- Afterwards: the App's own library, record and `ff13.cfg` as before, the Saves compare as before, the App closed.

Custom, not there yet at the time, is covered by ticket 49's test since the merge.

### 2026-12-23: open decisions settled

The owner's answers, confirmed: the group "The app", the sentence under the Operation, and the question before all buttons are put back.
