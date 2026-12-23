# 24: Button mapping, turbo and the extra buttons

**What to build:** The **Player** chooses what the controller's buttons do in the game, on a page of its own under Settings, Options. A handheld's extra buttons (the Nova has two beside its shoulder buttons), which the game ignores today, can be given a job: another button's, **turbo** (a button pressed over and over while it is held, such as A to accept), or a booster's switch, such as game speed on and off. Asked for by the owner on 2026-12-22, during ticket 12.

**Stories:** 47a

**Blocked by:** 12 (Options)

**Status:** resolved

What ticket 12 found out:

- **The buttons.** The Nova's built-in pad ("Xbox Wireless Controller", 2022:3002) has two buttons beyond the usual ones, `BTN_C` and `BTN_Z`, which Android's `Generic.kl` calls `BUTTON_C` and `BUTTON_Z`. That these are the extra shoulder buttons still has to be seen; the owner was away from the Nova. It also has `KEY_F24`
- **What the Runtime has.** `XRC_PAD_MAP` gives any of the 16 usual inputs the job of another (`hle_dinput.c`, `pad_map_init`). `XRC_BOOST_HOTKEYS` gives one of those 16 to a booster, and with `XRC_SPEED_MODE=toggle` the "speedhack" one turns the chosen game speed on and off (`xrc_menu.c`). Both are plain `ff13.cfg` lines
- **What it lacks.** `pad_button` (`xrc_android.c`) knows no `BUTTON_C` or `BUTTON_Z`, and there is no turbo. Both need a fork-owned hook, and so a new **Build**. The place to try first is a wrap of `xrc_android_player`, through which the game reads its one merged controller (called from `hle_dinput.c`, defined in `xrc_android.c`), with a wrap of `AKeyEvent_getKeyCode` to learn of the two buttons

The owner's answers (2026-12-22):

1. **Every button can be reassigned.** The page lists the operations, each with the button it has now. Pressing an operation asks "Press a button", and the next button pressed is given to it
2. **A button has one operation only**
3. **Turbo presses 10 times a second**
4. **The extra buttons do nothing until the Player gives them something**

- [x] The page as the owner describes it, by controller and by touch: the game's own operations with their usual buttons, then turbo A (accept) and the boosters' switches (game speed on and off, and the others), which start with none. "Press a button" can be left without choosing, and an operation set back to its default
- [x] A button already in use: proposal, as Upstream's Input Map does it, the two operations swap buttons, so accepting can never be left without one. The owner confirms it with the first screenshot
- [x] Any button Android reports can be picked, the extra ones included, by what is pressed: nothing depends on knowing them beforehand. Those the Launcher itself uses (A, B, L1, R1) can be picked too while it asks
- [x] The mapping is decided in the core, with JVM tests: one operation for each button, the swap, back to the default, lines of `ff13.cfg` it doesn't know kept
- [x] The hook has its row in `docs/upstream-touchpoints.md`, and without a mapping the game gets the same input as before
- [x] Turbo and the game speed switch on the Nova's extra buttons are checked over adb with `pad_press` (`device-checks/adb.sh`), whose presses reach the game like real ones. Tried by the owner by hand: moved to ticket 09

## Comments

### 2026-12-22: built (ticket 24)

**What was built**

- **The Buttons page** (`ButtonsPane`), opened from Settings, Options, Controls: 24 operations, each with its button. The game's own 16, Turbo accept, and seven booster switches
- **The core's `ButtonMap`:** the operations, the swap, clearing, the defaults, and the line in `ff13.cfg`
- **The hook** (`game-hooks/buttons.c`), linked in by the Build. It gives the game's inputs the buttons they were given, does turbo, and switches the boosters
- **Asked for by the owner while it was built:**
  - A button outside the usual 16 is shown by the number Android reports ("Extra button 98"), never by a name
  - B on a line that has a button clears it, and so does a long press on the screen. Both ask first, in a modal (`ConfirmDialog`)
  - The Nova may be used without asking (`CLAUDE.md`). The first run of the hook's test there came before the owner had been asked

**A better approach than the ticket's hint:** one hook and one line of the fork's own, `WHITERECOMP_BUTTONS`, instead of `XRC_PAD_MAP` and `XRC_BOOST_HOTKEYS`. Those know the 16 usual buttons alone and can't leave an operation without one. `XRC_SPEED_MODE=toggle` was set aside untried: by its code, the first press does nothing when a speed is already picked

**Tests and their seams**

- **Seam 1:** `ButtonMapTest` (26)
- **Seam 2, on the Nova (all passed):** `buttons-check.sh`, new, in five parts: the hook alone (`buttons_hook_test.c`), the page by touch, by controller, refusals and clearing, and the real game. Again `game-start-check.sh --no-push`, `game-end-check.sh`, `options-check.sh`, `home-check.sh --pages` and `on-device-build.sh`
- **`scripts/check.sh`** compares the operations' names in the core with the hook's, and compiles the hook's test

**Seen on the Nova** (Retroid Pocket Nova, Android 13), with presses sent over adb

- Turbo loaded a save and won a battle by itself. The hook's test counts 20 presses in 2 s
- The game speed switch went from 4x to normal and back, with the game's own note at the top left
- The kernel's `BTN_C` and `BTN_Z` arrive as 98 and 101. `KEY_F24` has no key code, only the scan code 194, and can be given too
- What the buttons do: X the map, Y the main menu, Select the minimap, Start pause, R1 the enemy's information in battle, L3 and R3 the current position on the map. L2 and R2 did nothing in the field or on the map. L1 (Paradigms) is from two guides: chapter 1 has none yet

**Review fixes**

- **Spec:** letting go of an A held long confirmed its own question; a second button held while the page asks pressed something afterwards; Guide given an operation would also have gone to the home screen; an extra button held as the game lost the focus could have stayed held; Reset was refused although A was free; a file that gives a button twice kept it so; camera and media keys can be given too
- **Standards:** a speed check that passed on an older line of the log, docs that said more than was seen, headers, one number with three meanings in the hook
- **Left as it is:** `buttons-check.sh` and `turnip-hook-check.sh` each compile and run a test of their own in a similar way

**Release notes**

- **A new Build is needed.** With a game Built before, the page's choices do nothing, and the game takes the buttons as they are
- **No new permission or network endpoint. The pinned Upstream release and the Toolchain kit are unchanged**
- **New failures:** an `ff13.cfg` that can't be read or written says so on the page. None exposes anything

**Open decisions (owner)**

1. **The swap, as built:** two operations swap buttons; one that loses its button to an operation with none is left with none; Accept is never left without one
2. **The game speed switch:** the game starts at the speed picked in Options, and the button goes between that and normal. Or start at normal until it is pressed?
3. **With no speed picked, the switch gives 2x.** Fine?
4. **Leaving the page by controller:** B clears on a line with a button, so it takes D-pad left, then B. Good enough?
5. **The names and the order** of the operations

**Decided without asking**

- **Giving a booster's switch a button turns Boosters on:** the game takes none of them otherwise
- **A button that is cleared or moved away does its usual thing again,** if that operation has none
- **The on-screen buttons keep their own meaning,** and so do the buttons in Upstream's menu, and Start + Select, which opens it
- **"Press a button" is left** by Cancel, by Android's Back, or by waiting 10 seconds. The volume, power and Home keys can't be given
- **"Reset" beside each changed operation of the game's, and "All back to the usual buttons",** which asks first
- **An `XRC_PAD_MAP` in a file from elsewhere** is shown, and taken over with the first change
- **A handheld that gives an extra button another one's number** can't be helped by an App

### 2026-12-22: open decisions settled

**The owner decided**

1. **The swap stays as built,** Accept never without a button. Confirmed
2. **With a button for the game speed, the game starts at normal speed,** and a press turns on the speed picked in Options. Without one, the speed picked counts from the start, as before. New work, done here: the hook, and so a new Build
3. **With no speed picked, the switch gives 2x.** Confirmed
4. **X clears a line, and B goes back, as on every other page.** New work, done here. It replaces the owner's first wish, B to clear
5. **The names and their order stay.** Confirmed

**Decided without asking**

- **"Operation" is a term in `GLOSSARY.md`.** No ADR: each of these is easy to change later
- **The Game speed option says** that with a button for it, it counts only once that is pressed

**Seen on the Nova:** `buttons-check.sh` (the hook, the page by controller, and the real game, which starts at normal speed with 4x picked), `options-check.sh --game` and `game-start-check.sh --no-push` passed again with the new hook

**Found while checking it**

- **X on a line without a button opened "Press a button":** Android makes a press of an X that nobody takes. Fixed, with a row in `docs/android-constraints.md`
- **The in-game check took a frame of the opening movie for the title,** and pressed while the title still faded in. It looks at more points now, and waits for each screen

### 2026-12-22: retro

- **Which press counts while the page asks is the core's `ButtonPress`,** with JVM tests (11). The Launcher's B, and X on the Buttons page, no longer act on a release alone
- **The device scripts run on the Nova alone,** on another device only with `DEVICE_OK=1` (`adb.sh`, and a case in `game-start-test.sh`)
- **Two rules in `CODING_STANDARDS.md`:** a screen that takes buttons accounts for held ones (an item in ticket 13 too), and a device check waits for a state, never a time (`soon`, `applog_last_says`)
- **One way to build and run a hook's own test:** `hook_test_build` in `adb.sh`
- **`play.sh` presses the Nova's own controller** (`pad:`, `hold:`) and lays its screenshots three to a row
