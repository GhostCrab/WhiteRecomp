# 61: The Seventh Ark fixes, and the game's data changed without touching it

**What to build:** With the Airship option on, the Seventh Ark has a complete map and its texts. It is the smallest Mod that changes entries of the game's archives, so the way to do that comes with it: read an entry, change it, and lay it beside the archive for the Runtime.

**Stories:** 14, 16, 17, 37, 50, 51

**Blocked by:** 58 (The Mods page, with Hard Mode)

**Blocks:** 62 (Translation packs), 63 (Randomizer: the Crystarium and enemies), 65 (HD Textures from a folder)

**Status:** resolved

- [x] (Ticket 70 of the shaders needs the same reading. If it was built first, that is used and only the writing is added) *(`GameArchive` reads; added: `ArchiveList`, which writes a list again, and the reading of a set back)*
- [x] The core reads the game's lists of files and single entries out of the archives, within the small memory an App has, and writes a changed set as the Runtime takes it. The game's files are only read *(`ModFilesTest`; an entry in memory at a time and the extension written as it goes; the Thor made the set within the App's heap; `theGamesFilesAreOnlyRead`)*
- [x] For the Airship option on, the set has the Seventh Ark's map pieces and texts, for both voice languages when both are there. With it off, there is no set *(both sets the same as Upstream's; Thor: made with the option on, gone with it off)*
- [x] The set is made in the background after a change, looked at again at Play, and made anew only when what it was made from has changed: the choices, the archives' sizes and dates. A repair or a move of the game is such a change *(Thor: made 0.8 s after the switch in Options, made again at Play when its record was taken away, gone after the switch back; a changed date, size or place of the game: `itIsMadeAgainWhenSomethingItWasMadeFromChangedAndOnlyThen`)*
- [x] Never while the game runs. A change made then waits for its end *(the decision: `ModTurnTest`; a change from the Dock while the game runs was not tried on a handheld)*
- [x] When it can't be made, Play says why and offers to play without it. Nothing half made is ever in use *(Thor, a made-up game folder with a broken list: the question with Cancel focused, no set left, no game started; "Play without it" itself not pressed. `aSetCutOffAtAnyEntryIsNeverInUseAndNeverLooksWhole`)*
- [x] The Runtime's log says that it took the set; if it didn't, the Mods page or the option says so after that start *(Thor: the log named the four archives and the App's note said "taken"; the warning line for the other case has not been seen on a handheld, `ModTakenTest`)*
- [x] **Against Upstream's launcher on the owner's PC:** the same game and option, every changed entry the same byte for byte once unpacked. A command of the PC module makes the App's side. How the launcher was set up is noted, in a folder of its own, with the Steam game unchanged by checksums *(7 of 7 files the same byte for byte, from the PC and from the set the Thor made)*
- [x] JVM tests with small made-up archives: reading, changing, writing, reading back; made anew and not made anew; cut short; too little space *(`core/mods` and `core/archive` tests)*
- [x] The formats relied on are in the ledger *(three rows in `docs/upstream-touchpoints.md`)*
- [x] That the game starts and plays with the set is tried on a handheld. The Seventh Ark itself can only be reached after the ending, so seeing it is the owner's, some day *(Thor: the title, and the newest Save loaded to the field with the set in place; the Ark itself is unseen)*

## Comments

**The proof first (Thor Max, the game on its SD card, App of 2026-12-24 14:41).** A set that Upstream's launcher made for a one-line translation pack, pushed into a folder of the App's, and `XRC_MOD_DIR` in a copy of `ff13.cfg`: the Runtime took it on Android. The log had "xrc: mods: 2 archives changed", "sys/white_imgu.win32.bin with its mods (sys/filelistu.win32.bin)" and "... read with .../white_imgu.win32.bin.xrcext (107533 bytes)", and the title showed the pack's line where NEW GAME stands (screenshot `61-01-proof-changed-title-line.png` in the run's folder). The handheld's `sys` lists have the SHA-1 of the PC copy that the references are made from.

**Against Upstream's launcher (PC, the full copy of the game, hd 0, airship 1).** `./gradlew -q :pc:modFiles --args="make ... --airship"` and `compare` against the launcher's set: both voice languages, 29 entries changed by each in `zone/white_z105u_img` and `z105c_img` and the zone's list in `white_imgu` and `white_imgc`, all the same unpacked, and all 7 files (manifest, lists, extensions) the same byte for byte. It took 355 ms. How the launcher was set up, and that Steam's game is unchanged by checksums, is in the run's notes (`notes/upstream-launcher.md`).

**For the tickets that build on this (62, 63, 64, 66)**

- A source of changes is a class in `core/mods` that implements `ChangeSource`, and one line in `ModFiles.sources`. The list's order is who has an entry: the first source that claims it (Upstream's order: Randomizer, translation, Seventh Ark, models). `Changes.point` (the Randomizer's remaps) gives way to any claim.
- `changes(archive, read, changes)` is called for each region's `MAIN` archive, `MODELS` archive and each `ZONE` it says yes to in `changesZone`. A `Change` is called when its turn comes and reads the game's own entry through `Original`, so one entry is in memory at a time; null leaves the entry.
- `madeFrom()` holds the choices, the version of the rules and the sizes and dates of the source's own files; the game's archives are recorded by `ModFiles`. `bytes()` is about what its changes take. `withoutIt()` adds words to "Play without it?" (for the Randomizer's Saves).
- A file of the source's own (the spoiler log) has no way into the set yet: 63 adds one.
- No models change, so `GameCombinations`' "mods" text stays empty. 66 fills it, from its source alone.
- `Ztr` reads and writes the game's text files; its `line` takes ASCII and `{xx}` codes only. 62 adds the other characters.
- `:pc:modFiles` makes and compares sets for any choices: add the new ones to `ModFilesCommand`'s arguments.
- `Mods.writeLines(file, set)` puts `XRC_MOD_DIR` in and takes it out.

**Claims for the review**

- "The game's own files are never opened for writing": `ModFilesTest.theGamesFilesAreOnlyRead` (the made-up game read-only, its sums and dates unchanged after making and removing); `GameArchive` opens for reading alone.
- "A set cut off at any moment is never in use and never looks whole": `aSetCutOffAtAnyEntryIsNeverInUseAndNeverLooksWhole`, `whatAKillLeftBehindDoesNotCount`. A power cut during the write of an entry rests on each file being synced before the record and the folder's one rename: unchecked on a device.
- "Made again when something it was made from changed, and only then": `itIsMadeAgainWhenSomethingItWasMadeFromChangedAndOnlyThen`.
- "Nothing is made beside a game, a Build, a preparing or an update, in both directions": the decision is `ModTurnTest`; what ends a making between two entries is the progress call that `aSetCutOffAtAnyEntry...` tries. The App's wiring (`ModWork.whyNot`, `ModService.at`, and `Updates.whyNotInstall`, which counts any running service) is unchecked by a test.
- "Switched off, the settings are as before": `switchedOffTheSetGoesAndTheSettingsAreAsBefore`.
- "Play with nothing to make is as fast as before": `withNothingWantedNoFileOfTheGameIsLookedAtAndNothingIsMade`; Play then goes on in the same call (`ModsAtPlay.get`). "Nothing large is read on the screen's thread": see the handheld's try.
- "An archive can't write outside its place": `aZoneListCannotLeadAWriteOutOfTheSetsFolder` (the set's names come from a zone's name of a fixed shape, never from an entry's path).
- "An old Build with the new App, and a new Build with an older App": `XRC_MOD_DIR` is the pinned Runtime's in every Build of this App. A Runtime that ignored the line shows as not taken (`ModTakenTest.aGameThatSaysNothingOfThemDidNotTakeThem`). An older App would keep the line it doesn't know and not make the set anew; Android doesn't install an older App over a newer one. Unchecked.

**Taken from Upstream's sources, for ticket 41**

- The 28 lines of the Seventh Ark's text with their IDs (`ark.odin`, `ARK_TEXT`), word for word.
- The redrawing of the minimap tiles: the outline and fill colors, the rule for what is outline, the noise's constants, and the DXT1 encoder's choice of a block's two colors (`ark_restyle`, `dxt1_encode`).
- The compressor's choices (`zlib_compress`: one fixed-Huffman block, the window, the tries, the hash), and the way a changed list and its extension are laid out (`filelist_write`, `mods_apply`), followed so that sets compare byte for byte.
- The text files' layout as `ztr.odin` reads and writes it.

**Decided without asking**

- The set is `mods/` in the App's folder on shared storage, made in `mods.new` and renamed; the one that stood before is removed first.
- The compressor follows Upstream's rather than Java's, for the byte for byte comparison; any zlib stream would load.
- The Seventh Ark has no row. How far a making is, why it failed, and "the game didn't take it" stand at the top of the Mods page.
- A notification tells of the end only when the App is out of sight.
- A battery that is low with no charger pauses a making, as it does a Build.
- When a making fails at Play and can't be laid to one Mod, "Play without it" leaves out all Mods that change the game's data, for that press alone.

**Open decisions (owner)**

- The words of the wait at Play ("Getting the Mods ready"), of the question ("The Mods' files couldn't be made ... Play without ...?") and of the lines on the Mods page are plain; the design round may change them.

**The short try (Thor Max, the App with `mods` merged in for the last run)**

- Airship switched on under Options: "mods: the files are made, after 794 ms, 4 archives changed". The set pulled from the Thor: 7 of 7 files the same byte for byte as Upstream's.
- Play after `made.txt` was removed by hand: made again (882 ms), then the game. `ff13.log`: "4 archives changed", "with its mods" for both zone archives and both `white_img`. `ff13.cfg` had `XRC_MOD_DIR`; `screen_not_held_up` passed.
- Switched off: the set was gone at once, `XRC_MOD_DIR` left `ff13.cfg` at the next Play, and that game logged no Mods.
- The newest Save loaded to the field with the set in place (58 FPS shown in the Metrics pill); Quit.
- A set that can't be made (`game_dir.txt` pointed at a made-up folder in the App's own, then put back): the question came up; screenshot `61-02-question-when-the-set-cannot-be-made.png` in the run's folder, taken before the reason was shortened.
- Not seen: the wait with its progress bar (the making is over before it shows), the notification (the App was in front), the pause for a low battery, the lines on the Mods page.
- `ff13.cfg` ended as it was. The handheld has one Save file more than the run's record: `cdrive/.../save/ff13-07.dat`, byte for byte and with the date of `WhiteRecomp Saves/ff13-07.dat`, which was in the record; the Runtime copies newer Saves from the Shared save folder in when a game starts.

**A fault found at the merge, mended on `ticket-63`:** the set was `mods/`, the imports of ticket 59 lie in `Mods/`, and shared storage takes no notice of case, so on a handheld they were one folder: removing the set would have removed the imported Mods. The set is now `changed-data/` (`SharedFolderNamesTest`, `ModFilesTest.makingAndRemovingTheSetLeaveAnImportedModInItsPlace`). Nothing was released.

### From the review of the branch (2026-12-24)

- "Nothing is made beside a game or a Build": the making removed the set and read every archive before its first look; it now looks before each archive (`ModFilesTest.whatBeginsWhileTheArchivesAreReadEndsTheMakingThen`). A choice changed meanwhile ends it without a "couldn't be made ready" (`choicesThatChangeMeanwhileAreNoFailure`). Preparing counts as a Build for the making, and "Move" in the move's question looks again (both unchecked, in the App).
