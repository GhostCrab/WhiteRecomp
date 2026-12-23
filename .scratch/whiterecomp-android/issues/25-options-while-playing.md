# 25: The App's options while playing

**What to build:** Options in the **Dock** opens the App's own options page over the running game, the same as Settings, Options in the **Launcher**, in place of the **Runtime**'s menu. A change takes effect at once where the running game can take it, and is saved either way. Expected by the owner on trying the Dock (2026-12-22, ticket 13).

**Stories:** 47b, 58

**Blocked by:** 13 (The Dock, with the device's metrics)

**Status:** ready-for-agent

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

- [ ] The options come from the one `OptionsTable`, which also knows for each whether the running game takes it, with JVM tests. No second list
- [ ] The page over the game works by controller and by touch, fits 1280x960, keeps to the Dock's rules about held buttons, and leaves enough of the game in view to judge a graphics change. The owner sees the screenshot first
- [ ] Every option marked as taken at once is seen or read in the log to be so, on the Nova. One that isn't is marked "Next time you start the game"
- [ ] Two writers of `ff13.cfg` never lose each other's lines: today the App never writes it while the game runs, because the Runtime's menu may. With that menu out of reach but for a keyboard's F1, the ticket says which one writes, and tests it
- [ ] Changing an option while the game is paused works, and shows once the game goes on
- [ ] "While you play": free camera, cinematography, and Return to Orphan's Cradle where the Runtime says it can. The return itself needs a save after the ending: ticket 09, unless one is at hand
- [ ] A game library Built without the new hook still opens the Runtime's menu from the Dock
- [ ] `options-check.sh --game`, `game-end-check.sh` and `dock-check.sh` follow, and the ledger has the new rows
