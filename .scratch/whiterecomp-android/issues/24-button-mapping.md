# 24: Button mapping, turbo and the extra buttons

**What to build:** The **Player** chooses what the controller's buttons do in the game, on a page of its own under Settings, Options. A handheld's extra buttons (the Nova has two beside its shoulder buttons), which the game ignores today, can be given a job: another button's, **turbo** (a button pressed over and over while it is held, such as A to accept), or a booster's switch, such as game speed on and off. Asked for by the owner on 2026-12-22, during ticket 12.

**Stories:** none in the spec yet; add one with this ticket

**Blocked by:** 12 (Options)

**Status:** ready-for-agent

What ticket 12 found out:

- **The buttons.** The Nova's built-in pad ("Xbox Wireless Controller", 2022:3002) has two buttons beyond the usual ones, `BTN_C` and `BTN_Z`, which Android's `Generic.kl` calls `BUTTON_C` and `BUTTON_Z`. That these are the extra shoulder buttons still has to be seen; the owner was away from the Nova. It also has `KEY_F24`
- **What the Runtime has.** `XRC_PAD_MAP` gives any of the 16 usual inputs the job of another (`hle_dinput.c`, `pad_map_init`). `XRC_BOOST_HOTKEYS` gives one of those 16 to a booster, and with `XRC_SPEED_MODE=toggle` the "speedhack" one turns the chosen game speed on and off (`xrc_menu.c`). Both are plain `ff13.cfg` lines
- **What it lacks.** `pad_button` (`xrc_android.c`) knows no `BUTTON_C` or `BUTTON_Z`, and there is no turbo. Both need a fork-owned hook, and so a new **Build**. The place to try first is a wrap of `xrc_android_player`, through which the game reads its one merged controller (called from `hle_dinput.c`, defined in `xrc_android.c`), with a wrap of `AKeyEvent_getKeyCode` to learn of the two buttons

The owner's answers (2026-12-22):

1. **Every button can be reassigned.** The page lists the operations, each with the button it has now. Pressing an operation asks "Press a button", and the next button pressed is given to it
2. **A button has one operation only**
3. **Turbo presses 10 times a second**
4. **The extra buttons do nothing until the Player gives them something**

- [ ] The page as the owner describes it, by controller and by touch: the game's own operations with their usual buttons, then turbo A (accept) and the boosters' switches (game speed on and off, and the others), which start with none. "Press a button" can be left without choosing, and an operation set back to its default
- [ ] A button already in use: proposal, as Upstream's Input Map does it, the two operations swap buttons, so accepting can never be left without one. The owner confirms it with the first screenshot
- [ ] Any button Android reports can be picked, the extra ones included, by what is pressed: nothing depends on knowing them beforehand. Those the Launcher itself uses (A, B, L1, R1) can be picked too while it asks
- [ ] The mapping is decided in the core, with JVM tests: one operation for each button, the swap, back to the default, lines of `ff13.cfg` it doesn't know kept
- [ ] The hook has its row in `docs/upstream-touchpoints.md`, and without a mapping the game gets the same input as before
- [ ] Turbo and the game speed switch on the Nova's extra buttons are checked over adb with `pad_press` (`device-checks/adb.sh`), whose presses reach the game like real ones, and then tried by the owner by hand
