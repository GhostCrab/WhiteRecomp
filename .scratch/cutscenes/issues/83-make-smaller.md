# 83: Make smaller

**What to build:** A Player who has the originals presses "Make smaller", and the handheld converts them one file at a time, in the background, and gives the space back. They can play at any time.

**Stories:** 5, 9, 12, 13, 15 to 18, 20, 21, 25, 29 to 31, 36, 54, 55

**Blocked by:** 81 (Converting on the handheld, tried out), 82 (Original or None, by language)

**Blocks:** 84 (Smaller, straight from Steam)

**Status:** ready-for-agent

- [ ] The Cutscenes page offers "Make smaller" while English originals are there, with the levels the owner picked. A question before says what it frees and that going back means a download
- [ ] For Japanese it says that Smaller is there for English only
- [ ] File by file: all its cutscenes converted, checked, the index written, then the stand-in in place of the original. **The original goes only when everything of its file is there and checked**
- [ ] Checked: the MP4 opens, frames, size, rate and the sound's length are the original's. Its size and SHA-256 are noted
- [ ] What isn't converted yet plays from its original meanwhile, also in the middle of a file
- [ ] A notification with progress and Pause. It goes on after Home and with the screen off, as fast as ticket 81 found possible, and the page says so if having the App open is faster
- [ ] It waits for the game, a Build, shaders being prepared, a move, and a low battery as the Build does, says for which, and goes on by itself. Play works at once
- [ ] Ended at any moment (App, process, device), it goes on where it was, and no finished cutscene is made again. Nothing half made is taken for whole
- [ ] A cutscene that fails twice is named, its file's original stays and plays, and the others go on
- [ ] The space is checked before the start and before each file
- [ ] **Repair leaves good smaller cutscenes alone** and downloads no original for them
- [ ] A Build from before this can't convert: the page says that a new Build is needed
- [ ] JVM tests with made-up originals of several cutscenes and a stand-in for the converter: the order for a file cut short at every step, failures, space, battery, a game in the middle
- [ ] On the Nova: one short file and one with several cutscenes, from the press to playing, once with a game started in the middle. The owner gets screenshots of the page, the question and the notification
- [ ] The shared log says how many are smaller, original and missing, and no more. The ledger has its rows
