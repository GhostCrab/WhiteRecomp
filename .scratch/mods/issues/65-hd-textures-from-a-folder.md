# 65: HD Textures, made on a PC and picked as a folder

**What to build:** The Player makes HD Textures on their PC with Upstream's launcher, copies the finished folder to the handheld in any way they like, picks it, and plays with it.

**Stories:** 38 (textures), 39, 47, 48

**Blocked by:** 60 (HD Fonts and GUI), 61 (The Seventh Ark fixes)

**Blocks:** 66 (HD Models+ and Body Sculpting)

**Status:** ready-for-agent

- [ ] The page says in a few steps how to make it on the PC and which folder to copy
- [ ] The folder is recognized by the launcher's marker, wherever it was put. One in `WhiteRecomp Mods` at the top of the storage or the card is offered by itself, if Android lets the App see it
- [ ] It goes to the storage where the game is. If it is there already, it is moved in place of being copied, where Android allows that; else the page says that the copy can be deleted afterwards
- [ ] About 12.5 GB: the space is checked before, with progress, going on after a break, and cancelling, as in ticket 60
- [ ] A folder that isn't finished, or whose files have the wrong size, is refused
- [ ] It says for which voice language it was made, and warns when the game runs with the other
- [ ] It works together with HD Fonts and GUI and with every Mod that changes the game's data: those are made anew when it is switched on or off, and the Runtime's log says that both were taken
- [ ] Removing it brings the game's own textures back. Moving the game to another place takes it along or says that it stays
- [ ] On the Nova and the Thor Max: loading times, memory and frame rate with it and without, in the field and in a battle. What it costs is said on the page
- [ ] JVM tests with a small made-up folder. The ledger has its row. The owner gets screenshots of one place with and without it

**From the owner:** the file of the HD Project (Nexus 17, 6.5 GB). The agent makes the Mod on the owner's PC, which needs about 25 GB for a while. Neither goes into the repo.

## Comments

### Built, before any handheld (2026-12-24)

**Size.** The folder that Upstream's launcher v0.0.43 made from the HD Project (English voices) is 12,469,407,607 bytes (PC, the run's `upstream/game`), not the 8 GB assumed; `sys/` has 4 files (the two archives 1.56 and 1.20 GB), `zone/` 20.

**Taken** (`HdTexturesKind`): a folder with the launcher's marker, wherever in the picked folder; its `sys/` pairs, the zone archives of its region, and `hd_textures/` beside them. The marker says region, zones and models but no sizes. These come from the folder's own lists: every archive ends where the last entry of its lists ends (on the real folder exactly, `white_scr` rounded to the sector), and each list names the same files as the game's. The real folder is accepted (`:pc:modFiles --args="look ..."`, 1.3 s with the build's start). Damage inside a file that keeps its size is not found.

**Where** (`HdTextures`): `Mods/hd/textures/` holds what the import moved in with one rename; `sys/` and `zone/` go to `Mods/hd/`, where the Runtime looks, only while the Mod is on, and `hd_textures/` goes aside while HD Fonts is off beside it. `Mods.writeLines` settles this before it writes `ff13.cfg`.

**Against Upstream's launcher on top of HD Textures** (PC, `hd 1`, one use per set under `scripts/pc-lock.sh`, `hd 0` again): the Seventh Ark alone (7 of 7 files) and Ark, the test translation pack and Randomizer `0000ABCD standard` together (8 of 8 files; 374 entries in each `white_img`, 29 in each zone) are the same byte for byte.

**Shaders:** HD Textures need no other combinations. `GameCombinations` run over the game and over the same tree with HD's `sys/` and `zone/` in place made `models.bin` and `effects.bin` with the same SHA-1. The list is read from the game's folder, so switching HD Textures makes nothing anew.

**Moving instead of copying.** Routes:

| Route | Came of it |
|---|---|
| Rename from a folder at the top of the storage or card into `Android/data/<package>` | another mount (`docs/android-constraints.md`, seen on the Thor Max): **to be tried from the App on a handheld** before anything is built |
| The same with "All files" access | the destination is in `Android/data` all the same: as above |
| Keep the Mods outside `Android/data` where "All files" is held, so that a rename works | not built: it changes where the Mods lie and what an uninstall leaves (open decision) |
| Use the Player's folder where it is | not built: "Remove" would delete the Player's folder, and HD Fonts would have to move into it |

**Claims, each with its test** (`HdTexturesTest` unless named)

- Cut off at any moment, never in use and never looking whole: `cutOffAtAnyMomentItIsNeverInUseAndGoingOnEndsWithTheSameFiles`, `anImportCutOffKeepsTheOneThatIsInPlace`, `aMoveCutBetweenTwoPartsIsMendedBeforeTheFileNamesTheFolder`, `ModsTest.aModWhoseFilesCantBePutInPlaceGivesNoLine`.
- Going on after a break starts inside a large file (a part is noted every 256 MB, so a break costs that much at most): `goingOnStartsInsideALargeFileAndNotAgainAtItsStart`. A RAR starts its file again, as before.
- The game's files and the picked folder are only read: `theGameAndThePickedFolderAreOnlyRead`.
- The set is made from the copies while on, and anew when switched: `mods/HdTexturesSetTest`.
- Switched off or removed, the settings are as before and the room is free: `switchedOffOrRemovedTheFileIsAsItWasAndNothingLiesWhereTheGameLooks`, `removingOneOfTheTwoLeavesTheOther`, `aFolderWithHdFontsInItIsTakenAsBothAndEachSwitchesAlone`.
- Unfinished, a wrong size, another game: `aFolderThatIsNotFinishedOrHasAWrongSizeIsRefused`, `texturesOfAnotherGameAreRefused`.
- Room, and nothing beside a game: `theRoomIsCheckedForTheWholeCopyBesideThePickedFolder`, `besideAGameNothingIsTaken`.
- Unchecked: the launcher's marker being written last is the launcher's (read in `hd.odin`); a power cut inside the noted part; the App's screens.

**Decided without asking**

- The check reads the folder's lists before anything is copied, and no checksum of the whole files.
- Moving the game leaves the Mods where they are; the question says so when there are any. HD Textures and HD Fonts on two storages after such a move: the fonts aren't taken, and the page says to add them again.
- A folder with HD Fonts in it switches both on.
- The launcher's marker isn't kept (it names a path of the PC); the App keeps its own record.

**Open decisions (owner)**

- The words of the page (the steps, the warnings) are plain; the design round may change them.
- Whether Mods may lie outside the App's folder where "All files" access is there, to save the copy of 12.5 GB.

**Left open:** the handhelds; frames, memory and loading times (once, at the end of the spec, on the Nova, with HD Fonts).
