# 62: Translation packs

**What to build:** The Player adds translation packs, chooses one, and the game's menus, texts and subtitles are in that language.

**Stories:** 15 (texts and pictures together), 35, 36

**Blocked by:** 59 (Better Button Icons, picked from a file), 61 (The Seventh Ark fixes)

**Status:** resolved

- [x] A pack in Upstream's format is recognized as a ZIP or a folder, and listed with its name, author, version and base language. One for another game is refused with a sentence *(`TranslationsTest.aPackIsToldByItsManifest...`, `aPackInAFolderOfItsArchive...`, `aPackForAnotherGame...`; Thor: a ZIP picked in Download, listed with its author, version and language. A folder and a refusal were not picked there)*
- [x] Several can be there, one or none is on, and each can be removed *(`severalPacksOneOrNoneOn`, the removing in `aPackSwitchesTheText...`; Thor: one pack switched off, on and removed; several were not there)*
- [x] Texts, subtitles and whole files of the pack are in the changed set. Lines and files that it leaves out stay the game's own *(`TranslationSetTest`)*
- [x] The game's text option goes to the pack's base language when it is switched on, and back to the Player's choice when it is switched off. Meanwhile the options page says why it can't be changed *(Thor: the menu in German with a German-based pack, the row "Text: German" with its sentence and a press that changed nothing; switched off and removed, `ff13.cfg` byte for byte as before. `aPackSwitchesTheText...`, `whileAPackIsOnTheTextOption...`; the Dock's row is unseen)*
- [x] A line that the game couldn't show is named, and the rest of the pack still works *(`aLineTheGameCannotShowIsNamedAndTheRestIsTaken`; Thor: the line with an emoji named on the page, the rest in the game)*
- [x] It works together with the Seventh Ark fixes, HD fonts and button icons *(the Seventh Ark: `TranslationSetTest` and the comparison with Upstream's. HD fonts and button icons have lines and folders of their own; unseen together with a pack)*
- [x] **Against Upstream's launcher on the owner's PC:** a small pack made for the test, every changed entry the same byte for byte once unpacked *(9 of 9 files the same byte for byte, with the Seventh Ark off and on, both voice languages)*
- [x] JVM tests: the text there and back with its codes, accents and Japanese; a pack with missing lines; a broken one *(`ZtrTest`, `TranslationsTest`, `TranslationSetTest`)*
- [x] On a handheld: a menu and a subtitle in the changed language. The ledger has its rows. The owner gets a screenshot *(Thor: the title menu and the opening scene's subtitles in the pack's made-up lines, accents and all; screenshots `62-01` to `62-04`; rows in the ledger)*

## Comments

**Against Upstream's launcher** (PC, the full copy of the game, hd 0): a made-up pack (`testpack62` in the run's folder, `upstream/`) with accents, the signs of Windows-1252, Japanese, codes, an empty line, a line with an emoji and one without a tab, subtitles of a zone's cutscene and of the Ark's, a line in the Ark's zone text, and four `files/` (one over an Ark tile, one of random bytes, one that the game has no entry for). `:pc:modFiles make ... --translation` and `compare`: 9 of 9 files the same byte for byte, without and with the Seventh Ark (10 entries changed by each voice language without it, 37 with it). Both launchers leave out the same two lines.

**The try on the Thor Max** (2026-12-24, `ticket-62` with `mods` at 63; the game on the SD card)

- A made-up pack based on German (title-menu lines and every cutscene's subtitles: 360 text files, 100 KB zipped) added from Download with the picker. Import 8 to 13 s (every file is synced), then the set: 6.4 s, 46 archives changed, 3.4 MB; the Java heap at most 39 MB of the sampled moments (the import's own figure in the log: 9 to 11 MB).
- The title menu, the choice of difficulty (the game's own German lines) and the first scene's subtitles came as the pack and the language say. A new game, nothing saved.
- The first pack used the IDs `$_Tt_...` for the title menu: the game doesn't show those there; `$title_...` it does.
- Switched off: the set gone, both language lines gone. Removed: `ff13.cfg` had the bytes it had before the pack. The Saves as at the start.
- Found and mended: "1 line ... stay as the game has them".
- On the Thor's title menu the D-pad's axis (`play.sh pad:UP`) did nothing while `pad:544` moved the cursor; in the question after it, the other way round.
- Unseen: the Dock's locked row, Play with a set to make (it was made after the import), the pause for a low battery.

**For the tickets that build on this**

- `ModFiles.sources(config, translations)`: the list's order is who has an entry; a source that claims one and then returns null gives way to the next (`Plan.change`). The Randomizer goes first.
- `Ztr.line` takes any character the game has, and throws `Ztr.Unshowable` for another.
- `ModImport.Found.folder` may be two steps (`translations/name`); what an import left unfinished is swept there too.
- `OptionsTable.locked(option, file)` and `PlayingOptions.locked` are how a page asks whether a Mod holds an option.
- A making and an import now shut each other out (`ModTurn.Busy.importing`, `ModImport.inTheWay`'s `making`).

**Claims, each with its test**

- An import cut off is never in use: `anImportCutOffAtAnyMomentLeavesNoPackAndKeepsTheOneThatWasThere`, `whatAKilledImportLeftIsNoPackAndGoesWithTheNext`.
- An archive writes nothing outside its place: `anArchiveWritesNothingOutsideThePack`, `namesThatDifferInCaseAloneAreOnePackAndNoNameLeadsOutOfItsFolder`.
- A removed or switched-off pack leaves the settings as before: `aPackSwitchesTheTextToItsBaseLanguageAndOffPutsThePlayersChoiceBack`, `aPackWhoseStorageIsGoneLeavesThePlayersChoice`, `cutOffBetweenTheChoiceAndTheFileNothingIsLost`, `playingWithoutThePackPlaysInThePlayersLanguageAndTheNextPlayWithItAgain`.
- The set is made again when the pack changed, and only then: `theSetIsMadeAgainWhenThePackChangedAndOnlyThen` (a pack's files by size and date).
- The App's wiring has no test. Seen on the Thor: the section, the option's row, the look after an import and after a switch; the healing as Options opens is unchecked.

**Taken from Upstream's sources, for ticket 41**

- The pack's layout and rules (`translation.odin`), the suffix of each language (`translation_ff13.odin`, `TL_LANGS`), the text's characters (`ztr.odin`, `ztr_text_line`, with its row of Latin letters).
- `cp932.bin` in the core is code page 932 without its user area, generated from the JDK's `windows-31j`; it came out byte for byte the same as Upstream's `launcher_src/cp932.bin`.

**Decided without asking**

- One row "Translation packs" on the Mods page, with a row and a "Remove" for each pack behind it; an import switches the new pack on.
- A pack's folder is its name in lower case, letters, digits, "-" and "_" (with a number made of the name where that loses something), so that a name in another case or an update of the pack replaces it.
- The Player's text language is kept in `ff13.cfg` itself (`WHITERECOMP_TEXT_BEFORE`), written in the same write as the pack's: nothing can be cut off between them.
- A pack made for another game is refused (Upstream takes it and warns); one based on Korean is taken, as Upstream takes it.
- A text file that would grow past what the game's files hold, or has a layout that isn't read, stays the game's without a word, as in Upstream's launcher.
- "Play without it" plays in the Player's own language.
- Adding and removing a Mod are refused while the Mods' files are being made, and no making starts beside them.

**Open decisions (owner)**

- The words and layout are plain; the design round may change them. The locked option says "Set by the translation that is on. Switch it off under Mods to choose."

### From the review of the branch (2026-12-24)

- A pack removed and cut off came back half: `ModCutTest.addingReplacingAndRemovingAPack`.
- A pack on a card that is out is said on the list and the page: `TranslationsTest.aPackOnAStorageThatCantBeReachedIsSaidToBeThere`.

**Taken from Upstream's sources, for ticket 41** (also): the layout of the game's text files, `.ztr`, as `ztr.odin` reads and writes it (listed in ticket 61 too).

**Open decisions (owner)** (also)

- The Dock's row "Text" is locked too while a pack is on, as the options page's is: it keeps the pack's language. Not seen on a handheld.
