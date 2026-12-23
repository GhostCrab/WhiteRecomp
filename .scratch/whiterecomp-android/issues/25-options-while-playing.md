# 25: The App's options while playing

**What to build:** Options in the **Dock** opens the App's own options page over the running game, the same as Settings, Options in the **Launcher**, in place of the **Runtime**'s menu. A change takes effect at once where the running game can take it, and is saved either way. Expected by the owner on trying the Dock (2026-12-22, ticket 13).

**Stories:** 47b, 58

**Blocked by:** 13 (The Dock, with the device's metrics)

**Status:** resolved

For the work on the Nova: `on-device-build.sh --hooks` puts a changed hook into the App in 10 seconds, `play.sh load` goes to the field, and `adb.sh` has the check of the sound (`sound_stopped`, `sound_goes_on_whole`) for the volume options.

What ticket 13 found out:

- **How the Runtime's menu changes an option** (`change` in `xrc_menu.c`): `xrc_setenv(key, value, 1)`, for the minimap's shape and the HUD's layout a function besides (`xrc_minimap_apply`, `xrc_uw_hud_apply`), then it writes the changed keys into `ff13.cfg`. The game's code looks again whenever a value was set (`XRC_ENV_CHANGED`, `xrc_env.h`). None of these is static, so a fork-owned hook can call them; `game-hooks/dock.c` has the way from Java into the game
- **Boosters** aren't taken from the file while the game runs: `xrc_boost_speed`, and a bit in `xrc_boost_press` for each press, as `game-hooks/buttons.c` does. The bits switch to the next state, so the state now has to be known first
- **Only in the Runtime's menu:** Photo Mode (`XRC_FREE_CAMERA`, `XRC_CINEMA`, never saved) and Return to Orphan's Cradle (`xrc_airship_can_return`, `xrc_airship_return`)
- **Not in the Runtime's menu,** so not known to be taken at once: resolution, MSAA, shadow sharpness, graphics driver, voices, text language and on-screen buttons. Hardcore mode isn't there either, but by `ovr_game.c` it is looked at again

The owner's answers (2026-12-22):

1. **The App's page replaces the Runtime's menu completely.** What is only there becomes a group of its own, "While you play", shown only from the Dock
2. **What the running game can't take is shown in the same place,** marked "Next time you start the game", and saved at once
3. **Boosters changed while playing are kept** for the next start, as the Launcher keeps them. The booster buttons still switch only until the game closes
4. **It comes before ticket 14**

- [x] The options come from the one `OptionsTable`, which also knows for each whether the running game takes it, with JVM tests. No second list
- [x] The page over the game works by controller and by touch, fits 1280x960, keeps to the Dock's rules about held buttons, and leaves enough of the game in view to judge a graphics change. The owner sees the screenshot first
- [x] (Those that only play shows: moved to ticket 09) Every option marked as taken at once is seen or read in the log to be so, on the Nova. One that isn't is marked "Next time you start the game"
- [x] Two writers of `ff13.cfg` never lose each other's lines: today the App never writes it while the game runs, because the Runtime's menu may. With that menu out of reach but for a keyboard's F1, the ticket says which one writes, and tests it
- [x] Changing an option while the game is paused works, and shows once the game goes on
- [x] (The return: moved to ticket 09) "While you play": free camera, cinematography, and Return to Orphan's Cradle where the Runtime says it can. The return itself needs a save after the ending: ticket 09, unless one is at hand
- [x] A game library Built without the new hook still opens the Runtime's menu from the Dock
- [x] (Updated, not run) `options-check.sh --game`, `game-end-check.sh` and `dock-check.sh` follow, and the ledger has the new rows

## Comments

### 2026-12-22: built (ticket 25)

**What was built**

- **Options in the Dock shows the App's own page,** in the same drawer, 300 dp wide: just under half of the Nova's screen. The same options as in Settings, the Buttons page included, plus "While you play" at the top
- **The core:** each entry of `OptionsTable` says which of its values a running game takes at once. `PlayingOptions` saves a change, tells the game, and says what waits
- **The hook** (`game-hooks/options.c`) sets a value in the running game as the Runtime's own menu does. Boosters needed more: it reads their states from the note the game makes of them, and presses each one until it is right
- **What waits for the next start:** resolution, graphics driver, voices, text, MSAA (also from MSAA to something else), and another shadow size. Shadows off and on, and FXAA, are at once
- **`buttons.c`** reads its line again after a change, so a button given in the Dock works at once

**Who writes `ff13.cfg`:** the App alone. A keyboard's F1 opened the Runtime's menu from inside its own file; it opens the Dock now, so that menu can't be opened at all. The Launcher writes only while no game runs, the game's process only while one does

**Found on the way**

- **The game never takes a booster if Boosters were off as it started:** it asks once. The hook answers yes until the game has made its first note, and with the truth from then on. So Boosters can be switched on in the middle of a game
- **The first press of the D-pad after a touch only shows the focus,** in the Dock's options as in the Launcher

**Tests and their seams**

- **Seam 1:** `PlayingOptionsTest` (14), five more in `DockTest`
- **Seam 2, on the Nova (all passed):** `dock-check.sh --hook`, with three new cases, and `buttons-check.sh --hook`, with two
- **Not run:** `dock-check.sh --game` and `--touch`, `options-check.sh --game` and `game-end-check.sh` press and read other things now. Their helpers `quit_from_dock` and `start_and_select` were tried on the way

**Seen on the Nova to count at once** (Retroid Pocket Nova, the owner's newest save loaded and not written, and the opening movie)

- **By the Runtime's log:** frame rate, interlaced 3D, the three volumes, every booster but one-hit kills and max CP (which go the same way), and Boosters switched on in a game started without them
- **By the picture or the sound:** FXAA, shadows off (a small change where the party stood), anisotropic filtering, field of view, brightness, contrast, saturation, stretch, minimap shape, sound, on-screen buttons, better camera, cutscene brightness, contrast and saturation, the free camera and Cinematography, and a reassigned button
- **While paused:** brightness, which showed as the game went on
- **An older game library** (ticket 13's) still opens the Runtime's menu from the Dock

**By the Runtime's code alone,** which looks at each again after a change; moved to ticket 09: vibration, camera damping, touch camera speed, controller search, effects resolution, HUD size, HUD layout, cutscene blur, cutscene colors, accessorize, quick paradigm shift, hardcore mode, airship, and the return to Orphan's Cradle

**Review fixes**

- **Both reviews:** Boosters off left the game fast when the speed's button had it on, and that button did nothing any more
- **Spec:** a speed button cleared in the Dock left the game at normal speed with a faster one picked; the page's first line was untrue for what waits and for what isn't kept; options seen by nobody weren't on ticket 09's list
- **Standards:** device scripts that would have read the screen while the Dock's numbers change, which Android's screen reader can't; new names missing from `scripts/check.sh`'s rule for the Nova; stale lines in the ledger and in headers; a row for the D-pad's repeats in the constraints
- **Left as it is:** `OptionsPane` asks in several places whether it is in the Dock

**Release notes**

- **A new Build is needed.** A game Built before opens the Runtime's menu from the Dock, as until now
- **The Runtime's menu is gone** from a new Build, for a keyboard's F1 too
- **No new permission, network endpoint or storage change. The pinned Upstream release and the Toolchain kit are unchanged**
- **New failures:** a change that can't be saved says so on the page and isn't given to the game either. A booster the game won't take is given up after six presses, with a line in the log. None exposes anything

**Open decisions (owner)**

1. **The wording, the width and the order:** screenshots were sent while it was built. "While you play" is at the top, before Graphics
2. **Start or Select closes the whole Dock from the options,** and B goes back one page
3. **Free camera and Cinematography stay on until they are switched off in the Dock,** or the game closes
4. **Game speed picked in the Dock while its button has it off** waits for that button, as the option says in Settings too

**Decided without asking**

- **F1 opens the Dock**
- **The Buttons page is in the Dock too,** and counts at once
- **Boosters shows what the running game has,** also where a button switched one. Only a choice on the page is saved, never what a button did
- **An imported `XRC_PAD_MAP`** that the Buttons page replaces while playing still counts until the next start
- **No ADR and no new glossary term:** the Dock's entry says "the App's options" now

### 2026-12-22: open decisions settled

**The owner decided**

1. **The wording, the width and the order stay,** "While you play" at the top. Confirmed
2. **B goes back a page, Start or Select closes the whole Dock.** Confirmed
3. **Free camera and Cinematography stay on after the Dock closes,** until they are switched off there or the game closes. Confirmed
4. **A speed picked in the Dock waits for its button** when one has it off. Confirmed

**Decided without asking**

- **No new glossary term and no ADR:** each of these is easy to change later

### 2026-12-23: retro

- **`play.sh` has steps for this kind of work:** `start:KEY=VALUE` with the device's own `ff13.cfg` kept aside, `quit` that puts it back, `options`, `advanced`, `down:N` and `log:PATTERN`. Finding an option by its name took two seconds a look, counted presses take a third of a second
- **`scripts/check.sh --staged` runs once a ticket,** by the commit after the review's fixes, and skips the App's Gradle build when it passed on the same files
- **The rule that keeps checks at fixed places on the Nova** finds adb.sh's helpers by itself: a typed list had gone stale
- **The Dock's first page can hardly be read by a UI dump:** three of four failed on the Nova, after 12 s each. A row in `docs/android-constraints.md`, and `read_screen` says so
