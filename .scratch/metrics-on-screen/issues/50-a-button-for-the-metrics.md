# 50: A button that steps through the levels

**What to build:** A new **Operation** on the Buttons page, "Metrics on screen", that the Player can give to a button. Each press goes one on: off, Minimal, Normal, Full, off.

**Stories:** 24 to 26, 36 (the button's part)

**Blocked by:** 46 (The levels Normal and Full)

**Status:** ready-for-agent

- [ ] The Buttons page has the Operation in a group of the App's own, with no button at first. It can go on any button, the handhelds' extra ones too
- [ ] A press changes the display at once, in the style, place and size picked. One press is one step, however long it is held
- [ ] The new level is kept as if it was picked on the options page, which shows it
- [ ] From Custom, a press goes to off, and the next to Minimal. The Player's own items stay as they were, for when Custom is picked again
- [ ] A press while the Dock is open does nothing, and none is left over for the game when it closes
- [ ] With a game Built before this, the button does nothing, and Home says that the Build is out of date
- [ ] JVM tests for the steps from every level; the buttons' hook has its press in its own test, and the ledger its row
- [ ] Tried on the Nova with one of its two extra buttons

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
