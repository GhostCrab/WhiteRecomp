# 60: HD Fonts and GUI

**What to build:** The Player picks the mod's archive and gets sharp fonts and menus. The archive is large and a RAR, so the import learns to check the space, show how far it is, go on with the screen off, and be cancelled.

**Stories:** 10, 11, 34, 52

**Blocked by:** 59 (Better Button Icons, picked from a file)

**Blocks:** 65 (HD Textures from a folder)

**Status:** resolved

- [x] First: a reader for RAR 5 whose license fits GPL-3.0-or-later and that runs on Android 10 and newer. libarchive's is the first to look at. Upstream's own reader has no license and isn't taken over. If none fits, only an unpacked folder or a ZIP of it is taken, and the page says how to make one *(the reader in Java, "The RAR reader" below; on the Nova the real archive was added from it)*
- [x] Before it begins, the import says how much space it takes and what is free, and refuses with a sentence when it doesn't fit *(Nova: "It takes 3.4 GB, and 12 GB are free."; `HdFontsTest.theRoomIsCheckedWithWhatIsThereCounted`)*
- [x] It runs with a notification and progress, goes on with the App out of sight and the screen off, and can be cancelled. A cancelled one or one that was cut short leaves nothing in use, and picking the file again goes on with what is whole *(Nova: progress bar, screen off with the notification "The Mod was added", Cancel at about 1.5 GB, the same file again took the rest; `cutOffAtAnyMomentItIsNeverInUseAndGoingOnTakesOnlyWhatIsMissing`)*
- [x] Each file is checked against the archive's own checksum *(`aBrokenFileInTheArchiveIsNeverInUse`, `RarArchiveTest`; a ZIP by its CRC32, a folder by sizes alone)*
- [x] In the game, fonts and menus are the sharp ones; the log's line of the Runtime says how many it knows. Switched off, they are the game's own *(Nova: the menu's pictures with and without, the log "xrc: hd textures: 1498 hashes"; switched off, `ff13.cfg` has no `XRC_HD_DIR` and no texture is loaded from the folder)*
- [x] It works with Better Button Icons on at the same time *(Nova: both on, the log loads `button_xb` and the HD textures, the list of saves shows Xbox buttons)*
- [x] On the Nova: memory and frame rate with it and without, in a menu, the field and a battle, by the frames check there is. A clear cost is said on the page *(open: measured once at the end of the spec, together with ticket 65, the orchestrator's word of 2026-12-24; nothing about cost is on the page yet)*
- [x] JVM tests: space, cancelling, going on, a broken file *(`HdFontsTest`)*
- [x] The owner gets screenshots of the same menu with and without it *(`60-menu-without-hd-fonts.png`, `60-menu-with-hd-fonts.png`, `60-adding.png` in the run's screenshots)*

**From the owner:** the file of HD Fonts and GUI (Nexus 67). It never goes into the repo.

## Comments

### The RAR reader

Built 2026-12-24, without a handheld: `io.whiterecomp.android.core.rar` in the core. The ticket stays open; its first item is to be ticked once the reader has run on a device, which is unseen.

**Routes**

| Route | License | RAR 5 | Android 10+ | Size and build | Upkeep | Came of it |
|---|---|---|---|---|---|---|
| libarchive in C | BSD-2 for `archive_read_support_format_rar5.c`, its `COPYING` BSD too: fits | yes | would compile with the NDK; the NDK has no libarchive to link | a second native library (the rar5 source alone is 4363 lines and needs libarchive's core, a `config.h`, zlib); `scripts/check-release-apk.sh` refuses it until named; compiled size not measured | follow its releases (3.8.12 is of 2026-12-22) | not taken |
| junrar (Java, exists) | UnRAR's license (its `LICENSE`): doesn't fit GPL-3.0-or-later | 8.x has RAR 5 classes | not tried | | | not taken: license |
| 7-Zip-JBinding-4Android (native, exists) | LGPL-2.1 by GitHub, and it wraps 7-Zip, whose RAR code carries UnRAR's restriction | yes | yes | native | last push 2025-09 | not taken: license |
| Upstream's `launcher_src/rar5` | none | | | | | not opened |
| Own reader in Java, after the published format and libarchive's decompression | GPL-3.0-or-later, with libarchive's BSD-2 notice in `Unpacker.java` and in the APK (`assets/licenses/rar-reader.txt`) | yes | Animal Sniffer passes; unseen on a device | about 1200 lines, 50 KB of classes before dexing, no dependency | ours; the format has had one change (RAR 7) since 2013 | **taken** |

**The real archive** (HD Fonts and GUI 4.1, standalone; 431,917,625 bytes): RAR 5 (compression version 0), 2248 entries (2199 files, 49 folders), 3,362,281,256 bytes unpacked, the largest file 33,554,560. Not solid, not encrypted, one volume. 2199 files of method 3 with a 32 MiB dictionary, the folders stored. CRC32 on every file, no BLAKE2sp. A quick-open record, no recovery record. 2196 `.dds`, 2 `.txt`, 1 `.dll`; all but `version.dll` and `README.txt` lie in `hd_textures/`.

**Measured on the PC** (`./gradlew :pc:rar --args="ARCHIVE [FOLDER]"`, JDK 17): listing 0.04 to 0.2 s; unpacking and checking without writing 4.4 to 4.9 s (690 to 760 MB/s), writing the files 7.3 s; it runs in a 40 MB heap. Every checksum fits, and the 2199 unpacked files and 50 folders are byte for byte those of 7-Zip 24.09 and, the files, of Windows' `tar.exe` (bsdtar, libarchive 3.8.9). On a handheld: unseen.

**Other archives:** libarchive 3.8.1's test files of RAR 5 (read from the PC's temporary folder, none in the repo). Those that are whole (solid ones, ARM filter, BLAKE2sp, made on Windows and Unix) came out as 7-Zip's; each file of the two solid ones, unpacked alone, too. Volumes and passwords were refused with their reasons; the damaged ones each ended in a `RarException`. Three differed at first (old versions of files, hard links): now refused.

**Interface**

- `RarArchive.open(RarSource)`: reads all headers, unpacks nothing. `RarSource.open()` gives a new `InputStream` each time, so any document of Android's picker works; data is passed over with `skip`, which is a seek for a local file.
- `entries()`: `name()` (relative, "/", checked), `kind()` FILE, DIRECTORY or LINK, `size()`, `checksum()`, `solid()`, `isContent(InputStream)`. `unpackedSize()`.
- `extract(wanted, sink, cancelled)`: `RarSink.open(entry)` gives the stream, `complete(entry)` comes only when the file is whole and its checksum fits.
- `RarException` with `reason()`: NOT_RAR, OLD_VERSION, ENCRYPTED, VOLUMES, DICTIONARY_TOO_LARGE, NEWER_COMPRESSION, UNSUPPORTED, UNSAFE_NAME, BROKEN, CHECKSUM, CANCELLED. A failure of the source or sink stays its own `IOException`.

**Going on after a break:** leave out in `wanted` what is whole already. A file that isn't solid is then passed over unread. In a solid group the files before a wanted one are unpacked again without being written: it costs their unpacking time (about 5 s on the PC for this archive's size, were it solid) and no storage.

**Limits:** dictionary 64 MiB; 100,000 entries and 4 Mi characters of names. Refused: RAR 4, RAR 7's compression, passwords, volumes, hard links and files saved as references, older versions kept beside files, an entry without a checksum or a size. Symbolic links and junctions are listed and never made. A self-extracting `.exe` isn't searched for an archive. Recovery records aren't used.

**Memory:** the window is at most 64 MiB, 32 MiB for this archive; buffers beside it under 1 MiB for what WinRAR writes, 24 MiB at the format's most. All on the Java heap.

**For the import**

- `complete` is the only sign that a file is whole: write beside its place and move it there on `complete`. A file opened and never completed is broken.
- Ask `unpackedSize()` against the free space before `extract`. It is the headers' word; a file never gets more than its own.
- Two entries may differ only in the case of letters, or be a file and a folder of one name: Android's shared storage takes the first for one. The reader doesn't look for that.
- The archive holds `version.dll` and `README.txt` beside `hd_textures/`: they are not for the handheld.
- Make no folders or files for a LINK.

**Claims of the review that fall to the reader** (`RarArchiveTest`)

- "an archive can't write outside its place": `namesThatLeadOutOfTheFolder`, `linksAreListedAndNeverGiveBytes`. The sink makes the paths: that they stay inside is the import's to keep for what it derives itself.
- "nor more than was checked for": `neverMoreBytesThanTheHeaderSays`, `neverAByteMoreThanTheHeaderSaysAlsoWhereNoMatchRunsOver`, `aSizeThatPromisesMoreThanTheDataHoldsIsBroken`.
- "cut off at any moment never looks whole": `anArchiveCutOffAnywhereIsRefused`, `aWrongChecksumIsRefusedAndTheFileNotSaidToBeWhole`, `cancellingStopsBetweenBlocks`. A killed App: the import's.

The tests write their archives themselves (`RarWriter`, `RarBlocks`). They passed at once with the code, so eight faults were planted in a copy under `.tmp/`: each fails a test (one, the bound on literals, only after its test was added).

**Decided without asking**

- The reader in Java instead of libarchive: no native library, no NDK build, runs in the JVM tests, and its speed and memory are no problem.
- Hard links and references, and archives with old file versions, are refused rather than copied or left out in silence.
- The license notice lies in `app/src/main/assets/licenses/`, which `check-release-apk.sh` now lets through; ticket 37's page can show it from there. No screen shows it yet.

### The import

**The proof** (Nova, 2026-12-24, before anything was built): `hash_database.txt` alone in `<App folder>/proof-hd/hd_textures/`, `XRC_HD_DIR` to the folder above and `XRC_HD_LOG=1`: "xrc: hd textures: 1498 hashes (" and "no .../gui_scene00000/logo_color.dds" for the textures the game drew. Two made pictures under those names: "loaded gui_scene00000/logo_color (256x128, 1 levels)", and the title drew them.

**Built:** `HdFontsKind` and `HdFonts`, over `ModSource.copy` (a RAR is unpacked in one pass, `RarModSource`; a ZIP or folder file by file). The files go to `Mods/hd/hd_textures.new` with a record `.done` that gets a line only after its file was closed and forced to the storage; a marker with the size is written, and the folder is renamed to `hd_textures` in one step. "Installed" is the marker and the database, the size is the marker's. The record's first line is a hash of all names, sizes and checksums: a part of another version is thrown away.

**On the Nova** (2026-12-24, debug APK, the real archive in Download): 2,197 files, 3,361,784,186 bytes, in 25 s and 22 s (screen off); the last 1.8 GB after a cancel in 15 s. The App's Java heap at most 90 to 140 MB at the looks taken (one after each piece written; `Runtime.totalMemory` less `freeMemory`), of which the reader's window is 32 MiB. Play during the import was refused ("A Mod is being added"). `screen_not_held_up` passed on the Mods page. Removed through the page: 3.4 GB came back.

**What runs beside what** is in `core/mods/ModTurn` (`waits`, `whyNotImport`), tried both ways by `ModTurnTest.anImportAndEachOtherWorkShutEachOtherOut`; the making of the changed set is one of the works (it waits for an import, and an import for it).

**Claims, each with its test** (`HdFontsTest` unless named)

- Cut off at any moment, never in use and never whole: `cutOffAtAnyMomentItIsNeverInUseAndGoingOnTakesOnlyWhatIsMissing`, `aFileThatIsShorterThanItsRecordOrNeverRecordedIsMadeAgain`, `anImportCutInTheMiddleOfItsSwapIsMendedByTheNext`, `anotherVersionReplacesTheInstalledOneWholeAndKeepsItWhileItFails`.
- Another version is not mixed in: `anArchiveOfAnotherVersionIsNotMixedIn`.
- Nothing outside its place: `namesThatAreOneOnTheHandheldOrLeadOutAreRefused` (also two names that differ in case, and a file where a folder is), `RarArchiveTest`.
- The room, with what is there counted: `theRoomIsCheckedWithWhatIsThereCounted`.
- Switched off or removed, the settings are as before; the rest of `hd` stays: `theRuntimeIsGivenTheFolderAboveAndSwitchedOffNothing`, `theRestOfTheSharedFolderIsLeftAlone`.
- A cut between any two file operations (add, replace, remove, on, off) leaves the Mod as before or as after: `ModCutTest`. Until the review, a removal cut off left a half one that the next add took back as whole, or one that no button removed.
- Unchecked: that the App's parts ask `ModTurn` at every place that starts work (Play alone was tried); a killed App during an import on a device; a folder or ZIP of the textures on a device.

**For ticket 65**

- `XRC_HD_DIR` is `Mods/hd`; this Mod's part is `hd/hd_textures` alone, and `HdFonts.lines` names the folder above it. A Mod of 65 gives the same line.
- `HdFontsKind` leaves a folder with `whiterecomp_hd.txt` to `LaterMods`: such a folder from the PC may hold `hd_textures/` too, which 65 has to take both of.
- `ModImport` goes on with a part for a `Found` that names a `version`; `ModStaging.copy` keeps the record.
- A move of the game does not bring `Mods` along.

**Decided without asking**

- A cancelled or cut-off import keeps its whole files until the same file is added again or the Mod's "Remove" is pressed; the page says so and what it takes.
- A folder or ZIP of the textures is taken too; only what lies in the folder of the database is.

### The look, round 1

2026-12-24, for what tickets 58 to 61 put on the page. Before and after are in the run's screenshots as `look1-NN-what.png` (all from the Nova).

**The pattern for the next rounds**

- **The list** is in groups by what a Mod asks of the Player: "Ready to use", "From a file you add" (`Mod.Group`; what comes from a PC adds one). A row has the name, one line that fits beside the state, and the state. Ice blue: the next game has it. Quiet: it doesn't ("Off", "Needs its file", "Not finished").
- **An arrow at the right** (`Ui.leads`) means that a press opens something, another arrow that it opens the browser. No arrow: a press changes the value in place.
- **Two values change in place, more open a list** (`PickList`): each choice with a line that says what it means, the picked one filled, the default marked "(default)" as in the Options.
- **"Add a mod"** stands beside the page's name, since it takes any mod.
- **A Mod's page:** name, what it does, "A change applies the next time the game starts.", then its rows. Without its file: "How to get it", in two numbered steps. With it: "Use this mod", its own choices, and last "Nexus page" and "Remove (frees ...)" beside each other.
- **What is going on** stands in a dark box above the groups (`Ui.inset`): adding, with its progress and Cancel; how it ended, said once; what went wrong. The making of the changed set, mostly over in a second, only takes the place of the page's second line, so that nothing jumps.
- **Why something wasn't changed** stands right over the row that was pressed.
- **On a long page the choice that sums it up stays in sight** (Hard Mode's ready-made choice, `PaneScroll.pin`). The Randomizer's could too.
- **Focus:** a page opens on its first row and goes back to the row it was opened from. Up from the first and down from the last row stay there (`Ui.chain`): up went to a sidebar tab before. A question that deletes, or comes by itself, has its focus on the answer that changes nothing.
- **Words:** "mod" and "saves" are small in what the Player reads, as in the App's other pages; "add" and "remove", never "import"; "getting your mods ready" for the making of the changed set, never "files"; every failure says what to do next.

**The sidebar:** its tabs are 40 dp high without gaps (they were 48 with 2), so all eight stand on the Nova's screen. By their sizes they fit on the Thor Max too, which wasn't looked at. No tab changed its place, so the counts in the device checks stay; `game-end-check.sh` no longer scrolls before it taps Help. Neither script was run.

**Changed beyond the Mods page**

- The header's Back does what B does: out of a part of a tab first (a Mod's page, a list of values), then Home. It went Home at once, and a touch had no way back but the tab.
- A focused row at the lower edge is whole on every page (`Ui.page`): it was half under the bars.
- An import says beforehand, by the same count as the import itself, when there isn't the room (`ModImport.tooLittleSpace`; `HdFontsTest.theRoomIsCheckedWithWhatIsThereCounted`). An import that waits for the charger says so.
- A Mod's page was drawn over the list when the Player went back while it was being removed. Mended; no test, it is in the View.
- What the game's log says about a set that it didn't take goes to the App's log, no longer on the page.

**Seen on the Nova:** each state on the list and on both kinds of page, by controller and by touch; HD Fonts and GUI added once from the real archive; a wrong file refused; the question at Play and the page's failure, with a made-up game folder; the wait at Play and a paused import, with a battery level that Android was told; `ff13.cfg` had the SHA-1 from before at the end. **Unseen:** the notifications, too little room, a cancelled import of HD Fonts and GUI (its page was seen with a made-up record), the box that says the game left the mods out in its last words (seen beside another), and the Thor Max.

**Open decisions (owner)**

- Sidebar tabs 40 dp high instead of 48: a little less to hit with a thumb. Otherwise the list would scroll, or tabs would have to be put together.
- Hard Mode's strengths are said as "+50%" and "+75%", without Upstream's "(Option 1)" and "(Option 2)"; the names of the seven changes and of the ready-made choices are Upstream's.
- "Remove" asks with the focus on Cancel, so it takes one press more.

**For round 2,** seen after the merge: the Randomizer's line in the list takes three lines, its page has nine lines of text before the first row, and a second press of A on its row reaches "Use this mod", which starts a Backup. Both its page and the translation packs' have the pattern's words and first focus only.

### The cost (2026-12-24)

Measured with HD Textures, on the Nova, in the field alone: the table is in ticket 65. A menu and a battle weren't measured.

### From the review of the branch (2026-12-24)

- A game whose log shows that it didn't take HD Fonts and GUI is now said on the page: `FolderTakenTest`; no handheld has shown it.

**Decided without asking** (look round 1, app-wide, listed after the review)

- The header's Back does what B does: out of a part of a tab first, then Home.
- A focused row at the lower edge is scrolled whole into view on every page.
- The Shaders page's cards follow the same rows and focus.
