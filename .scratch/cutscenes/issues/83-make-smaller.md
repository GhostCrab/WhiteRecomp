# 83: Make smaller

**What to build:** A Player who has the originals presses "Make smaller", and the handheld converts them one file at a time, in the background, and gives the space back. They can play at any time.

**Stories:** 5, 9, 12, 13, 15 to 18, 20, 21, 25, 29 to 31, 36, 54, 55

**Blocked by:** 81 (Converting on the handheld, tried out), 82 (Original or None, by language)

**Blocks:** 84 (Smaller, straight from Steam)

**Status:** resolved

- [x] The Cutscenes page offers "Make smaller" while English originals are there, with the levels the owner picked. A question before says what it frees and that going back means a download *(seen on the Nova; the levels are ticket 81's first values until the owner has picked)*
- [x] For Japanese it says that Smaller is there for English only *(seen on the Nova, whose Japanese opening is there; with Japanese voices by JVM tests alone)*
- [x] File by file: all its cutscenes converted, checked, the index written, then the stand-in in place of the original. **The original goes only when everything of its file is there and checked** *(JVM: `cutShortAnywhereItGoesOnAndNoCutsceneIsMadeTwice` and the others below)*
- [x] Checked: the MP4 opens, frames, size, rate and the sound's length are the original's. Its size and SHA-256 are noted *(`Mp4Test`, `onlyWhatIsAsTheOriginalPasses`; the reader was also run over 18 real MP4s, Upstream's and the Nova's)*
- [x] What isn't converted yet plays from its original meanwhile, also in the middle of a file *(the files and the line in `ff13.cfg` are right by JVM tests, and ticket 80 saw the Runtime play so; not seen with this ticket's own files: no cutscene of the half-made file was within reach)*
- [x] A notification with progress and Pause. It goes on after Home and with the screen off, as fast as ticket 81 found possible, and the page says so if having the App open is faster *(Nova: seen, and cutscenes made after Home and with the screen off; Pause was pressed on the page, not in the notification. By ticket 81 it isn't faster: 11.8 s in front, 11.7 after Home, 11.5 with the screen off, each run 12 s long. So the page says nothing about it)*
- [x] It waits for the game, a Build, shaders being prepared, a move, and a low battery as the Build does, says for which, and goes on by itself. Play works at once *(the waiting by JVM tests; that Play itself waits for nothing is read in the code; on the Nova with a game: below. A Build, shaders, a move and a low battery by JVM tests alone)*
- [x] Ended at any moment (App, process, device), it goes on where it was, and no finished cutscene is made again. Nothing half made is taken for whole *(JVM: the process ended before each operation on a file or record; on the Nova the App was ended in the middle and went on by itself; a restart of the device wasn't tried)*
- [x] A cutscene that fails twice is named, its file's original stays and plays, and the others go on *(JVM, for four kinds of failure)*
- [x] The space is checked before the start and before each file *(JVM)*
- [x] **Repair leaves good smaller cutscenes alone** and downloads no original for them *(JVM: `aRepairLeavesSmallerCutscenesAloneAndFetchesNoOriginal`. Finding a damaged one is ticket 86's)*
- [x] A Build from before this can't convert: the page says that a new Build is needed *(seen on the Nova with the library put aside, which the App takes the same way; a library that lacks the hook by JVM tests)*
- [x] JVM tests with made-up originals of several cutscenes and a stand-in for the converter: the order for a file cut short at every step, failures, space, battery, a game in the middle
- [x] On the Nova: one short file and one with several cutscenes, from the press to playing, once with a game started in the middle. The owner gets screenshots of the page, the question and the notification *(below; the pictures are the run's `screenshots/83-*.png`)*
- [x] The shared log says how many are smaller, original and missing, and no more. The ledger has its rows

## Comments

### 2026-12-28: the code, before any handheld

Everything here is proved by JVM tests or by the built APK alone. **No page, question or notification of it was seen on a device, and the game library was never started by it.** The try on the Nova is ready as a script (below).

**What was built**

- **`CutsceneConversion`** (core): the work, file by file, over ports for the device and the converter. What is left is looked up in the game's folder each time; its own record (`files/cutscene-conversion.txt`) holds only the pause, the end and the failures. That it is wanted, and how, is the choice in the download's record: `smaller:good`
- **`SmallerCutscenes`** (core): the MP4s in the movie folder and the record of the checked ones, `smaller-cutscenes.txt` beside them: name, size, SHA-256, quality
- **`Mp4`** (core): reads an MP4's own index. Every entry has to lie in the file, so that one cut off anywhere is refused
- **`SmallerLevel`** (core): the table of the qualities, the one place to change them. With one line left, no page names a quality
- **The App:** `ConversionService` (in the Launcher's process, with the notification and Pause), `CutsceneConverter` (the `:cutscenes` process, one cutscene each time), the Cutscenes tab. The voices' option, the Steam tab's line and the shared log know the new choice

**Changed of ticket 81's, kept small:** `smaller.c` not at all. `SmallerService`: it shares its notification with `ConversionService` (the same number, a text given to it, Pause), and one that can't begin says why in the status file and ends its process, where it stayed alive before.

**Tests,** all at seam 1 with real files: `CutsceneConversionTest`, `Mp4Test`, and new ones in `CutsceneChangeTest`, `CutscenesPageTest`, `GameLibraryTest`, `LogReportTest`, `OptionsTableTest`. The made-up MP4 (`MadeUpMp4`) has the boxes of the one that the Nova made of `z020_us`.

**Claims, each with the test that tries to break it**

- An original is never gone before every cutscene of its file is there, checked and noted: `cutShortAnywhereItGoesOnAndNoCutsceneIsMadeTwice` (the process ended before each of over 30 operations), `theOriginalPlaysUntilAllOfItsFileAreThere`
- Nothing half made is taken for whole: `oneThatWasCutOffAnywhereIsRefused` (at every byte), `onlyWhatIsAsTheOriginalPasses`, `oneThatLostItsEndIsNotThere`
- Nothing is deleted or converted while the game runs: `aGameInTheMiddleEndsTheConverterAtOnceAndIsWaitedFor`, `aGameThatStartsAtTheLastMomentKeepsTheOriginal`, `aConverterThatPlayEndedIsNoFailure`. That Play works at once is unchecked: it ends the converter's process and waits for nothing
- An update does nothing without a press: `withoutAPressNothingGoesOn`, `smallerOnesWithoutARecordCountAsWanted`
- Repair fetches no original of a good smaller cutscene: `aRepairLeavesSmallerCutscenesAloneAndFetchesNoOriginal`, `aRepairHalfwayLeavesTheOriginalsThatAreStillToBeMade`
- The space is looked at before each: `withoutRoomNothingIsMade`, `aSmallFileMakesRoomForALargerOne`, `aFullStorageIsNoFailureOfTheCutscene`
- Converting reads or writes no Save and never reaches the game's start: ticket 81's, unchecked here. It does write one option: `XRC_MOVIES`, from the Launcher's process
- Five faults put into a copy of the code each made tests fail: the original gone after the first cutscene, frames not compared, a game's kill counted as a failure, going on beside a game, a record believed without the file's size

**For tickets 84 to 87: helpers to use**

- `SmallerCutscenes.of(file)`: the cutscenes of a file, each with its MP4's name (`name`), its words for the Player (`label`) and its places: `in` (checked), `made` (whole, to be checked), `making`
- `SmallerCutscenes.check(cutscene, mp4, quality, read)`, then `put(game, cutscene, mp4, checked)` inside `unlessBusy`: the only way to a name and a line in the record. For what comes from a PC too, with `FOUND` as its quality; the path of what is received is built from `cutscene.made(game)`, never from what was sent
- `Cutscenes.look(game)`: `State.SMALLER`, `plays(language)` (each from its original or smaller), `count(language)` (smaller, original, missing), `anySmaller()`, `bytesSmaller()`. `complete` and `present` still mean originals
- `CutsceneChoice.made(level)` and `.smaller()`; `with(ENGLISH)` goes back to the originals
- `CutsceneConversion.begin`, `goesOn`, `pause`, `again`, `givenUp`, `needed` (the space for the next file). For 84: the download of one original is one more step in `run`, before `make`
- `ConversionService.beside(context, change)` for whatever counts or renames the game's files; `continueUnfinished`, `status()`
- `CutscenesPage.makeSmaller()`, `makesSmaller(change)`, `leftToMake()`, `gettingThem()`
- Tests: `CutsceneConversionTest.World` (device, records and a converter that fails as told), `MadeUpMp4`

**Left for later tickets, and what the page does until then**

- **While Smaller is chosen, the page shows neither Original nor None** (86 builds the way back; `putStandIn` for None doesn't delete the MP4s yet)
- Home says nothing, and no notification tells of the end or of a problem (85)
- A record of an MP4 made by somebody else says `found` as its quality (86, "the other quality")

**Release notes**

- No new permission or network address. A new foreground service of the same type as the others. New files: `smaller-cutscenes.txt` and up to 106 MP4s in the game's movie folder, `files/cutscene-conversion.txt` and `files/cutscenes/` in the App's own
- An App before this reads the choice `smaller:good` as none: it would neither fetch nor delete anything
- Failures end closed: the original stays until everything of its file is checked
- An update of WhiteRecomp can't be installed while cutscenes are being made or wait, as with a download: Pause first

**Decided without asking**

- One process for each cutscene, not one for each file: a failure then belongs to one cutscene, and a low battery is looked at between two
- The converter is ended at once for a game, a Build, shaders, a download, an import or a move: that costs the cutscene in work, some minutes at most. For a low battery the one in work comes to its end
- A file of which one cutscene failed twice is left where it is: its other cutscenes aren't made, since they would take room and free none. Those made before stay
- Three cutscenes in a row given up, with none made between, stop the work with a sentence: then it is hardly the cutscenes' fault
- The first file in the story's order that there is room for comes next, so that small ones make room for large ones
- An MP4 that the Player has put there from Upstream's launcher is checked and taken, not made again
- After a reinstall over smaller cutscenes on a card the page says so and offers "Go on"; nothing goes on by itself
- A Build made after "has to be Built again" is followed by itself; any other problem waits for "Try again" or a new start of the App, as a download does
- The room asked for is a file's smaller ones at 1.1 times the rate that the encoder is told, and 256 MB

**Open decisions (owner)**

- **The words of the page, the question and the notification,** once there are pictures of them
- None about the time that the question names: 2.4 seconds of cutscene in a second held in the longer ones on the Nova too (2.5). It is `CutscenesPage.SPEED`

**The try on the Nova,** one script in this ticket's worktree (`.tmp/try-83.sh`, not in git, never run; its header says more): `push` (`z020_us` with 1 cutscene and `z010_us` with 3, from the PC's copy, beside `z000_us` which is there), `build`, `make` (the page and the question, Home, the notification, the App ended, a game in the middle, the screen off, Pause: about 5 minutes), `play` (a cutscene from the middle of a file, a peek), `back`.

### 2026-12-28: the Nova

The real App and game, `.tmp/try-83.sh` in all its steps: `z000_us` (1 cutscene), `z010_us` (3) and `z020_us` (1), 9.5 minutes of film and 923 MB.

- **From the press to playing:** the page, the question, "Make smaller"; 5 MP4s, 360 MB together, each with the size and SHA-256 that its line in the record names; the three files stand-ins of 4 KB with their index; nothing half made left, the notification gone
- **A game in the middle:** Play pressed while a cutscene was being made. The game took input after 5 s, the converter was gone, the opening played from the MP4 made minutes before (5,160 frames by the Runtime's log; a peek of 8 s), the notification said that it waits, and nothing in the movie folder changed. After the game it went on by itself
- **The App ended in the middle** (force-stop): opened again, it went on, and no finished cutscene was made twice
- **After Home and with the screen off** one cutscene each was made and the next begun. Android 13 let the App start the converter out of sight, and showed one notification for both services
- **Pause:** no converter and nothing half made afterwards; "Go on" did the rest
- **Time:** 191 s of film in 75 s, 28 s in 12 s
- **A middle cutscene:** `z010_us`'s second, made here, played under the name of the one that a new game opens (a peek of 8 s)
- **Afterwards:** `saves-state.sh compare` "as it was", the movie folder's cutscenes as before, the opening's original pushed again from the PC. The App on the Nova is this ticket's, its Build made by itself

**Mended after the pictures:** the rows for "Make smaller" looked as if they were picked like "None" above them, so they have a heading of their own; "has to be Built again" stood below the edge of the screen and comes before the rows now.

**For ticket 81, whose table it is:** the five came out at 630 KB a second of film, where `SmallerLevel` says 530 for Good. By that all 106 would take 8.4 GB, not the 7.1 that the page names.

**Not tried on a device:** a low battery, a Build, shaders or a move meanwhile, Pause in the notification, too little space, a cutscene that fails.

### 2026-12-28: open decisions settled

- **The wording of these screens stays:** the page with "Make smaller", the question, the page at work, the notification, the page once all are made, and "needs a new Build" (the owner, from their pictures). Confirmed, with nothing to change. Later tickets that use these screens keep the sentences
