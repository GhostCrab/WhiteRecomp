# 12: Options in the Launcher and the game

**What to build:** The options screen in Settings, over the core's `OptionsTable`: boosters and the graphics options Upstream allows on Android, written to the Runtime's `ff13.cfg` and read back, so that the App's screen and the game's own menu never disagree. Upstream's launcher writes these keys in `cfg_game_lines` (`launcher_src/build_game.odin`), and the in-game menu's rows are in the Runtime's `xrc_menu.c`: together they give each option's key, values and default.

**Stories:** 42, 44, 45, 46, 47

**Blocked by:** 10 (The Launcher's Home)

**Status:** ready-for-agent

- [ ] The options are one table in the core: key, label, values, default, needs-rebuild. Its Android set leaves out what Upstream leaves out there (TAA, FSR, DLSS, HDR and window options), and says why for each
- [ ] Boosters can be switched on before launch: `XRC_BOOST=1` shows their rows in the game's menu, and `XRC_BOOST_SPEED`, `_STATS`, `_GIL`, `_ONE_HIT`, `_CP`, `_CPX` and `_DROPS` (read in the Bundle's `ovr_game.c`) are each checked on the Nova
- [ ] The graphics driver switch: Turnip or the phone's own (ADR 0004)
- [ ] A change made in the game's menu shows on the App's screen the next time it opens, and the App keeps every line of `ff13.cfg` it doesn't know. The App never writes the file while the game runs
- [ ] Options that need a rebuild are marked; every other change says it applies at the next launch
- [ ] JVM tests for writing, reading back, unknown lines, and values out of range
- [ ] On the Nova: one graphics option and one booster set in the App take effect in the game, and one changed in the game's menu shows in the App. The owner's own `ff13.cfg` is put back afterwards
- [ ] The keys and `ovr_game.c` are added to `docs/upstream-touchpoints.md`
- [ ] The owner picks which options are on the first screen and which under Advanced, from a list with a proposal
