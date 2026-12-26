# Upstream's mod support, and what it means for the App

Upstream's desktop **Launcher** (`launcher_src/`, Features & Mods) integrates several mods. Its desktop Launcher's own files don't reach Android; the App's Mods (`.scratch/mods/spec.md`, tickets 58 to 67) prepare them on the device or take them from a PC. This records what upstream has and what the App does with each.

## How upstream applies mods

The install is never changed. The Launcher prepares files in its data folder, and a `.cfg` key points the runtime at them:

| `.cfg` key | What the runtime does with it |
|---|---|
| `XRC_MOD_DIR` | Overlay for the game's archives: changed table and text entries are read as if appended to `white_img*.win32.bin`, with a swapped filelist (`mods.odin`; runtime `hle_kernel32_io.c`) |
| `XRC_HD_DIR` | Reads HD Textures' rebuilt archive copies instead of the install's (`hd.odin`) |
| `XRC_BUTTON_ICONS` | A folder with the button-prompt textures (`buttons.odin`; runtime `hle_d3d9.c`) |
| `XRC_FORCE_BUTTONS` | Which button prompts the game shows; no files needed. On Android, no line means the game's own pictures since v0.0.44 |

For cross builds, which include Android, upstream writes only `XRC_FORCE_BUTTONS`. It leaves the other three out because their paths point into the PC's data folder (`build_game.odin` `cfg_game_lines`), not because the runtime lacks them. The Runtime's code for them has no exception for Android (read in v0.0.43's `hle_kernel32_io.c` and `hle_d3d9.c`), so an App that prepares the files on the device and writes device paths works. Seen on the Thor Max for `XRC_MOD_DIR` (ticket 61: a changed line of the title) and on the Nova for `XRC_BUTTON_ICONS` (ticket 59) and `XRC_HD_DIR`'s `hd_textures` (ticket 60).

## The mods

| Mod | Where upstream does the work | Path to Android |
|---|---|---|
| Hard Mode options (`XRC_HARD`) | The Runtime itself, in memory, for a game begun with HARD on the title (`HARD_MODS` in `mods.odin` lists the options) | **Done** (ticket 58): the App's Mods page writes the line (core `HardMode`); no files |
| Randomizer (seed + options) | Native Odin (`rando.odin`) → `XRC_MOD_DIR` | **Done** (tickets 63 and 64): all 24 parts, the ready-made choices and the list of what moved, core `mods/rando` |
| Translation packs | Native Odin (`translation.odin`, `ztr.odin`) → `XRC_MOD_DIR` | **Done** (ticket 62): packs are added from a ZIP or a folder (core `Translations`, `archive/Ztr`) |
| Seventh Ark data fixes | Native Odin (`ark.odin`) → `XRC_MOD_DIR` | **Done** (ticket 61): core `mods/SeventhArk` over `mods/ModFiles` |
| Better Button Icons (Nexus 60, the player's ZIP) | Native: cuts one texture into `.dds` files (`buttons.odin`) | **Done** (ticket 59): the App's Mods page takes the file (core `ButtonIconsKind`, `ButtonIcons`) |
| HD Fonts and GUI (Nexus 67, a RAR 5 archive) | The Runtime swaps the textures by their contents (`hle_d3d9.c` `hdt_*`); the launcher only unpacks the archive, with a RAR reader of its own (`rar5/`) | **Done** (ticket 60): the App reads the RAR with its own reader (core `rar`, `HdFontsKind`, `HdFonts`) |
| HD Textures (HD Project, Nexus 17, the player's ZIP) | The mod's own **Windows `.exe` tools** (ff13tool, FFXIII_HDProject), through Wine off Windows (`hd.odin`) | **Done** (ticket 65) for the finished folder: made on a PC and added to the App (core `HdTexturesKind`, `HdTextures`); about 12.5 GB |
| HD Models+ (Nexus 11) / Body Sculpting (Nexus 19) | The mods' **Windows `.exe` tools** (`hdmodels.odin`, `sculpt.odin`) → `XRC_MOD_DIR` | **Done** (ticket 66) for the finished models: made on a PC and added to the App (core `CharacterModels`, `ModelsSource`) |

All of this lives in upstream files. Porting any of it is new fork code that follows upstream's file formats, so record each port in the upstream touchpoints ledger.
