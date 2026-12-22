# 12: Options in the Launcher and the game

**What to build:** The options screen in Settings, over the core's `OptionsTable`: boosters and the graphics options Upstream allows on Android, written to the Runtime's `ff13.cfg` and read back, so that the App's screen and the game's own menu never disagree. Upstream's launcher writes these keys in `cfg_game_lines` (`launcher_src/build_game.odin`), and the in-game menu's rows are in the Runtime's `xrc_menu.c`: together they give each option's key, values and default.

**Stories:** 42, 44, 45, 46, 47

**Blocked by:** 10 (The Launcher's Home)

**Status:** resolved

- [x] The options are one table in the core: key, label, values, default, needs-rebuild. Its Android set leaves out what Upstream leaves out there (TAA, FSR, DLSS, HDR and window options), and says why for each
- [x] (all seven taken by the game; CP and drops in play are the owner's, ticket 09) Boosters can be switched on before launch: `XRC_BOOST=1` shows their rows in the game's menu, and `XRC_BOOST_SPEED`, `_STATS`, `_GIL`, `_ONE_HIT`, `_CP`, `_CPX` and `_DROPS` (read in the Bundle's `ovr_game.c`) are each checked on the Nova
- [x] The graphics driver switch: Turnip or the phone's own (ADR 0004)
- [x] A change made in the game's menu shows on the App's screen the next time it opens, and the App keeps every line of `ff13.cfg` it doesn't know. The App never writes the file while the game runs
- [x] Options that need a rebuild are marked; every other change says it applies at the next launch
- [x] JVM tests for writing, reading back, unknown lines, and values out of range
- [x] On the Nova: one graphics option and one booster set in the App take effect in the game, and one changed in the game's menu shows in the App. The owner's own `ff13.cfg` is put back afterwards
- [x] The keys and `ovr_game.c` are added to `docs/upstream-touchpoints.md`
- [x] The owner picks which options are on the first screen and which under Advanced, from a list with a proposal

## Comments

### 2026-12-22: built (ticket 12)

**What was built**

- **The Options tab in Settings:** 14 options on the first screen, 31 more behind Advanced, each with a line about what it does. Two-way options change over when pressed, the others open a list. `OptionsPane` shows the core's table
- **The core:** `OptionsTable` (every option, and in its header what is left out and why), `Option`, `OptionLines` (reading a value the way the game's own menu does) and `RuntimeConfig` (`ff13.cfg`'s text, changed one key at a time)
- **Added by the owner while it was built:**
  - Resolution: the default is the screen's own size, the list has sizes of the screen's shape, and "Show other shapes" adds the rest
  - On-screen buttons: Auto, Always on or Off. Always on takes a hook in the game, `game-hooks/touch_controls.c`, and so a new Build
- **At Play** the App writes the defaults that the game doesn't have by itself: Turnip, the screen's size, FXAA 4x, 16x anisotropic filtering
- **Turning a booster on turns Boosters on,** and turning Boosters off turns each one off: the game takes each one's line whatever the main switch says

**Found on the way**

- **Without `-MSAA=` the game does MSAA 4x by itself, while its own menu says OFF.** So it did on the Nova since ticket 05. Read from the game's program, not measured. The App now always says which
- **A booster changed in the game's menu is never kept,** so it can't show in the App. The Boosters row says so
- **Real controller presses can be sent over adb** (`pad_press` in `adb.sh`, through `sendevent`): the game takes them, unlike `input keyevent`

**Tests and their seams**

- **Seam 1:** `OptionsTableTest` (27) and `RuntimeConfigTest` (9)
- **Seam 2, on the Nova (all passed):** `options-check.sh`, new, in three parts; `game-start-check.sh` with each driver, `game-end-check.sh`, `home-check.sh` and `on-device-build.sh` again
- **By hand over adb,** from ticket 08's test save with every booster on: 999,999,999 gil in the menu, 99,999 HP, a battle won in 5 seconds. Nothing was saved

**Record** (Retroid Pocket Nova, Android 13)

- 59.8 fps in one window of 30 s at 1280x960 with FXAA 4x and 16x filtering, standing at The Hanging Edge's save station; worst frame 27.5 ms, main thread 82%, GPU 58% at 550 MHz. Ticket 08 had 59.8 to 59.9 fps there at 1280x720
- Relinking the game with the new hook: 1.3 s on the device, 28 s for all of `on-device-build.sh`
- `options-check.sh`: 50, 56 and 33 s a part

**Not proved:** four times the CP, item drops, and max CP need a later save: moved to ticket 09. Frame rates above 60, and most of Advanced, were only checked to be written and read back

**Review fixes**

- **Spec:** "Uncapped" is now "The screen's rate (VSync)"; Airship says that it is experimental and may crash, as Upstream does; a value set by hand is in its list; more 4:3 sizes; true reasons for what is left out
- **Standards:** headers that spoke of one hook, log lines missing from the ledger, a check that a failed screenshot would have passed, `Display.getMode()` in the constraints
- **Left as it is:** `game-start-check.sh` still sets the driver it is asked to check. It now keeps every other line of `ff13.cfg`; before, it replaced the file

**Release notes**

- **The game's defaults change:** the screen's own size instead of 1280x720, FXAA 4x instead of the game's hidden MSAA 4x, 16x anisotropic filtering
- **A new Build is needed for On-screen buttons: Always on.** With a game Built before, it does the same as Auto
- **No new permission or network endpoint. The pinned Upstream release and the Toolchain kit are unchanged**
- **New failures:** an `ff13.cfg` that can't be read or written says so on the page, and never stops the game. None exposes anything

**Open decisions (owner)**

1. **Is the wording and the order right?** Screenshots were sent while it was built
2. **On-screen buttons are under Advanced, Controls.** Or on the first screen?
3. **Start + Select, which opens Upstream's menu:** with the Dock (ticket 13), as noted there?
4. **Button mapping (ticket 24) next,** before the Dock?

**Decided without asking**

- **B** goes from a list of values to the options, from Advanced to the first screen, then to Home. L1/R1 and a rotation go back to the first screen
- **The resolutions** are 22 common ones of Upstream's 87. A screen of an uncommon shape gets fractions of its own size
- **Shadows Off** keeps their size, so the game's menu brings the same ones back
- **A choice made while the game runs** isn't taken, and the page says so
- **Korean text isn't offered:** this edition has only placeholders for it
- **No option is marked as needing a rebuild yet:** the optimization level and link-time optimization come with ticket 19
- **The 60 fps default stays**

### 2026-12-22: open decisions settled

**The owner decided**

1. **The wording and the order stay as built.** Confirmed
2. **On-screen buttons stay under Advanced,** Controls. Confirmed
3. **Start + Select stops opening Upstream's menu once the Dock is there,** and the menu stays reachable from the Dock. New work: ticket 13
4. **Button mapping comes before the Dock.** New work: ticket 24, which has the owner's four answers about it

**Decided without asking**

- **No new glossary term and no ADR:** each of these is easy to change later

### 2026-12-22: retro

- **`scripts/check.sh` compares Upstream's option keys with the core's:** one that `OptionsTable` neither has nor names as left out fails
- **`device-checks/run.sh`** runs several device checks in a row, closes the game between them and sums up
- **The core's tests end with the check for Java calls that Android 10 lacks**
- **Reviewers read the staged files,** and a request of the owner's that comes in mid-ticket has a rule (`docs/agents/ticket-workflow.md`)
- **The fake-device tests count the hooks themselves,** and `adb.sh` says that Android reads out only what is visible
