# 93: What v0.0.44 could offer the Player

**What to build:** The owner picks which of v0.0.44's new features the App offers, and they become options or tickets. The Dock stands in for the Runtime's own menu, so none of them can be reached in the App until it offers them.

**Blocked by:** 92 (Upstream v0.0.44)

**Blocks:** None

**Status:** needs-info

- [ ] The owner has answered for each row below
- [ ] What was chosen is an option (`OptionsTable`, the Dock) or a ticket of its own; what wasn't stays in the list of what is left out

**Found (2026-12-25, read in the Runtime; nothing of it tried)**

| Feature | What the Player would get | What it takes |
|---|---|---|
| Quick Save | Saving and loading almost anywhere, also in a battle (the moment before it): ten slots with four copies each | Leaving out `XRC_QSAVE=0` (`GameActivity`), and `xrc_qsave_ask`, `xrc_qsave_slot` called from the Dock. The saves are in `xrc_quicksave.bin` beside the game's Saves, which neither the App's Backups nor the Sync take in. Upstream tried it in seven areas |
| Resolution while playing | A lower resolution without a restart, for a warm or slow device | `xrc_res_ask`; the option takes effect at the next start today |
| VSync off (`XRC_VSYNC=0`) | Less delay, and a picture that may tear | One line, live |
| CPU core layout (`XRC_CPU_LAYOUT`) | Another spread of the game's work over the processor's cores. Both handhelds are known to the Runtime as gaming handhelds and get "spread" by themselves | One line, at the next start |
| Touch buttons: size, place, opacity | Moving and fading the on-screen buttons | `xrc_touch_edit(1)` opens Upstream's editor; `XRC_TOUCH_OPACITY`, `XRC_TOUCH_LAYOUT` |
| Touch buttons: vibration | **On already,** by Upstream's default: a click at each press, and the game's rumble in the device while the on-screen buttons show | A switch: `XRC_TOUCH_HAPTICS=0` is off |
| "Preparing graphics" at the start | For a Player who skips preparing the shaders: the game waits at first instead of showing things late | Leaving out `XRC_VK_WARMUP=0` (`GameActivity`) where there is no pack |
| Frame generation (`XRC_LSFG`) | Twice the frames shown, from the Player's own paid copy of Lossless Scaling | Its library in the APK or fetched, the Player's `Lossless.dll` brought over; the heaviest of these |
| Upstream's own save backups | On already: the Runtime keeps the last 20 of each Save it overwrites in `xrc_backups` beside the Saves (300 KB each) | Showing them on the Saves page beside the App's own Backups |

**Not a question:** the Runtime has a list of shader combinations built in now (3,968, 1,583 pairs of shaders, of which 962 aren't in the App's starter list). The App names its own list, so the Runtime doesn't use it. A prepared pack covers the game's files anyway; merging it would help only a Player who skips preparing.
