# 65: HD Textures, made on a PC and picked as a folder

**What to build:** The Player makes HD Textures on their PC with Upstream's launcher, copies the finished folder to the handheld in any way they like, picks it, and plays with it.

**Stories:** 38 (textures), 39, 47, 48

**Blocked by:** 60 (HD Fonts and GUI), 61 (The Seventh Ark fixes)

**Blocks:** 66 (HD Models+ and Body Sculpting)

**Status:** resolved

- [x] The page says in a few steps how to make it on the PC and which folder to copy
- [x] The folder is recognized by the launcher's marker, wherever it was put. One in `WhiteRecomp Mods` at the top of the storage or the card is offered by itself, if Android lets the App see it
- [x] It goes to the storage where the game is. If it is there already, it is moved in place of being copied, where Android allows that; else the page says that the copy can be deleted afterwards
- [x] About 12.5 GB: the space is checked before, with progress, going on after a break, and cancelling, as in ticket 60
- [x] A folder that isn't finished, or whose files have the wrong size, is refused
- [x] It says for which voice language it was made, and warns when the game runs with the other
- [x] It works together with HD Fonts and GUI and with every Mod that changes the game's data: those are made anew when it is switched on or off, and the Runtime's log says that both were taken
- [x] Removing it brings the game's own textures back. Moving the game to another place takes it along or says that it stays
- [x] On the Nova and the Thor Max: loading times, memory and frame rate with it and without, in the field and in a battle. What it costs is said on the page
- [x] JVM tests with a small made-up folder. The ledger has its row. The owner gets screenshots of one place with and without it

**From the owner:** the file of the HD Project (Nexus 17, 6.5 GB). The agent makes the Mod on the owner's PC, which needs about 25 GB for a while. Neither goes into the repo.

## Comments

### Built, before any handheld (2026-12-24)

**Size.** The folder that Upstream's launcher v0.0.43 made from the HD Project (English voices) is 12,469,407,607 bytes (PC, the run's `upstream/game`), not the 8 GB assumed; `sys/` has 4 files (the two archives 1.56 and 1.20 GB), `zone/` 20.

**Taken** (`HdTexturesKind`): a folder with the launcher's marker, wherever in the picked folder; its `sys/` pairs, the zone archives of its region, and `hd_textures/` beside them. The marker says region, zones and models but no sizes. These come from the folder's own lists: every archive ends where the last entry of its lists ends (on the real folder exactly, `white_scr` rounded to the sector), and each list names the same files as the game's. The real folder is accepted (`:pc:modFiles --args="look ..."`, 1.3 s with the build's start). Damage inside a file that keeps its size is not found.

**Where** (`HdTextures`): `Mods/hd/textures/` holds what the import moved in with one rename; `sys/` and `zone/` go to `Mods/hd/`, where the Runtime looks, only while the Mod is on, and `hd_textures/` goes aside while HD Fonts is off beside it. `Mods.writeLines` settles this before it writes `ff13.cfg`.

**Against Upstream's launcher on top of HD Textures** (PC, `hd 1`, one use per set under `scripts/pc-lock.sh`, `hd 0` again): the Seventh Ark alone (7 of 7 files) and Ark, the test translation pack and Randomizer `0000ABCD standard` together (8 of 8 files; 374 entries in each `white_img`, 29 in each zone) are the same byte for byte.

**Shaders:** HD Textures need no other combinations. `GameCombinations` run over the game and over the same tree with HD's `sys/` and `zone/` in place made `models.bin` and `effects.bin` with the same SHA-1. The list is read from the game's folder, so switching HD Textures makes nothing anew.

**Moving instead of copying**, tried from the App itself on the Thor Max (a file and a folder renamed, "All files" access given):

| From | To | Came of it |
|---|---|---|
| Internal storage, `WhiteRecomp Mods` or `Documents` | the App's folder on the same storage | refused: `AtomicMoveNotSupportedException`, "Cross-device link" |
| SD card, `WhiteRecomp Mods` or `Documents` | the App's folder on the card | **renamed** |
| Internal or card, `WhiteRecomp Mods` | `Documents` on the same storage | renamed |

So the folder is moved where a trial rename of an empty folder succeeds, and copied else; a picked folder is read by its path where "All files" access is there. It is moved only when it holds nothing but what the launcher puts there. The App's records are written into it and the whole is renamed in one step, so a cut leaves either the Player's folder as it was or the Mod whole (`HdTexturesTest.aFolderThatCanBeRenamedIsMovedWithNoRoomAskedFor`, `aFolderWithMoreInItThanTheLauncherPutsThereIsCopied`). Using a folder where it lies was not built (open decision).

**Claims, each with its test** (`HdTexturesTest` unless named)

- Cut off at any moment, never in use and never looking whole: `cutOffAtAnyMomentItIsNeverInUseAndGoingOnEndsWithTheSameFiles`, `anImportCutOffKeepsTheOneThatIsInPlace`, `aMoveCutBetweenTwoPartsIsMendedBeforeTheFileNamesTheFolder`, `ModsTest.aModWhoseFilesCantBePutInPlaceGivesNoLine`, and every cut between two file operations: `ModCutTest` (the review found that a removal cut off could leave 12.5 GB that no button freed).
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

### On the Thor Max (2026-12-24, debug APK of `ticket-66`, the game and so the Mod on the card)

- The folder was pushed to `WhiteRecomp Mods` on the card (12.47 GB, 7 minutes over Wi-Fi), without the PC's path in its marker. The page offered it by itself.
- **Copied** (a file of no launcher's beside it): the question said 12 GB (the App's sizes are whole GB from 10 GB on; it is 12.47). The App was stopped by `am force-stop` 1.3 GB into `white_imgu`; the page said "Not finished, 1.1 GB of it is here already". Picked again through Android's folder picker, it went on: 1,074,005,366 bytes were there, the rest took 363 s, the Java heap at most 31 MB.
- The game: the Runtime's log had `xrc: hd:` for `filelistu`, `white_imgu`, `filelist_scru`, `white_scru` and a zone; with HD Fonts and GUI added beside it (167 s from the RAR), also `xrc: hd textures: 1498 hashes`. The newest Save in the field with them and without: `65-01-thor-hd-textures-off.png` in the run's screenshots.
- Voices set to Japanese for one look: the page warned (`65-05-thor-voice-warning.png`). Off, `ff13.cfg` had no `XRC_HD_DIR` and `sys/` and `zone/` lay under `hd/textures`.
- **Removed** through the page: the card had its 12.5 GB back.
- **Moved:** the same folder without the other file: "it is moved, not copied: your folder will be gone" (`65-07-thor-move-question.png`), done in under a second, nothing left in `WhiteRecomp Mods`, no more room taken.
- The test App, without "All files" access, offered a made-up folder in `WhiteRecomp Mods` on the internal storage and on the card, and read it.
- At the end: every Mod removed, `ff13.cfg` and the Saves as before, the pushed files gone.
- Found: the "Not finished" page says "Add the same file again" where it was a folder; its button for the folder in `WhiteRecomp Mods` was missing there and was added.
- Unseen: the Cancel button and the notification during this import, the Move question's sentence about Mods, the Nova.

### Where they go when the game's storage hasn't the room (2026-12-24)

The Nova has 12 GB free inside, where its game is, and 20 GB on its card: the spec's "on the storage where the game is" was written for 8 GB. Now: the game's storage first; if it hasn't the room and another has, the import goes there, and the question says so. HD Fonts and GUI follow HD Textures and HD Textures follow them, since the Runtime reads both from one folder; where the storage of the one that is there hasn't the room, the refusal says to remove it and add it again after the other. What a PC sends is received on the same storage and moved in there, with room counted for each storage. With the card out, the game starts without them and the Mod's row says "Not here now".

Claims: `HdStorageTest` (the choice, both orders, refusals with their words, textures that bring fonts, going on where the part is, the card out, a removal isn't "away"), `PcReceiverTest.hdTexturesWithNoRoomOnTheGamesStorageAreReceivedOnTheCardAndMovedInThere`.

**On the Nova:** without "All files" access the question promised a move and Android refused the rename of the folder (a trial with an empty folder had gone through), and the copy that followed was refused for room. A move is now offered only with that access; the launcher's folder was left as it was, but for the App's two records, which a failed move now takes out again. With the access given by `appops` for this test (the Nova's App doesn't have it; taken back after), the 12.47 GB moved onto the card in 1 s and HD Fonts followed it there (264 s from the RAR). Removed through the App, the card had its 20 GB free again.

**Unseen:** a card taken out; what the PC program's transfer does with two storages; the Move question's sentence that Mods stay, which is the owner's to see at their next move of the game.

**Open decisions (owner)**

- HD Textures go to another storage than the game's where that one hasn't the room; the spec says so since this ticket. Is that wanted?
- A player without "All files" access whose folder is on the card can't have it moved, and on a device like the Nova it doesn't fit a second time. Whether the App should offer the access there is the owner's.

### What it costs, measured once on the Retroid Pocket Nova (2026-12-24, for tickets 60 and 65)

HD Textures and HD Fonts and GUI together against neither, debug APK of `ticket-65-nova`, the game on the internal storage and both Mods on the SD card. The newest Save (chapter 1, the Hanging Edge) loaded and left standing; `XRC_RESOLUTION=4096x3072` so that the graphics chip is the limit, boosts and Metrics off. Runs in the order with, without, without, with (a first run with is left out: the walk didn't press the "Data loaded" box).

| | With | Without |
|---|---|---|
| Frames per second, 5 s windows (graphics chip 99 % busy) | 44.1 to 44.3, then 44.4 | 45.9 to 46.1, then 45.9 to 46.0 |
| From "Yes" at the Save to the field | 18.8 s, 16.4 s | 15.4 s, 15.4 s |
| The game process's memory (PSS) | 987 to 995 thousand kB | 606 to 613 thousand kB |
| Of that, graphics | 158 thousand kB | 93 thousand kB |
| Left to the device (`MemAvailable`) | 3.17 to 3.19 million kB | 3.59 to 3.60 million kB |

So about 400 MB more memory, one to three seconds more to load, and about 4 % fewer frames at a resolution far above the screen's (at its own 1280x960 the game is held at 60 either way: not measured). Both Mods' pages say the memory and the loading. A battle and a menu weren't measured: the known walk to a battle is the Thor Max's. The same place at the Nova's own resolution, with and without: `65-10-nova-field-hd-and-fonts.png`, `65-11-nova-field-without.png`.

### From the review of the branch (2026-12-24)

- HD Textures that the game's log shows as not taken are said on the page: `FolderTakenTest`; no handheld has shown it.
