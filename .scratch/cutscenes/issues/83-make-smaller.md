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

Seen on the Nova with the real game: five cutscenes of three files, 923 MB to 360, with a game in the middle, the App ended, Home, the screen off and Pause.

- **An original goes only when every cutscene of its file is there, checked and noted**
- A cutscene that fails twice keeps its file's original; three given up in a row stop the work
- A game, a Build, shaders, a download, an import or a move ends the converter at once: that costs the cutscene in work
- An MP4 from Upstream's launcher is checked and taken

**The owner decided (2026-12-28):** the wording stays.

**Not tried on a device:** a low battery, a Build or shaders meanwhile, Pause in the notification, too little space, a cutscene that fails.

The full notes are in git: `git show 1ca9384:.scratch/cutscenes/issues/83-make-smaller.md`.
