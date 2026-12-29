# 86: Changing the choice, and repairing it

**What to build:** No choice is for ever: from Smaller to Original, to the other quality or to None, a damaged cutscene made again, and the cutscenes taken along when the game moves. Ends with one run over all English cutscenes.

**Stories:** 23, 24, 26, 32 to 35, 37, 38

**Blocked by:** 85 (Smaller in setup and on Home)

**Blocks:** None

**Status:** ready-for-agent

- [x] From Smaller to Original: the size of the download and the space are said before. Each smaller one goes when its file's original is whole, and plays until then *(JVM: `smallerOnesPlayUntilTheirOriginalIsThereAndGoThen`, `eachWayFromThemIsAskedAbout`; the page is unseen on a device)*
- [x] To the other quality: the originals are downloaded one at a time again, which is said before. The present ones play until they are replaced *(JVM: `theOtherQualityReplacesThemOneAfterTheOther`; unseen on a device)*
- [x] From Smaller to None: deleted after the question, with their notes. **The stand-ins' index stays:** ticket 80 saw that the game stands on black without it, which this item was written before *(JVM: `noneTakesThemAwayWithoutSteam`; unseen on a device)*
- [ ] A choice changed while work is going on: it ends cleanly and the new one begins from what is there *(the core by JVM tests: `anotherChoiceInTheMiddleBeginsFromWhatIsThere`; that the App's service ends first and then begins, `ConversionService.instead`, is unseen)*
- [x] Voices changed to Japanese with Smaller there: the option leads to the page, which offers the Japanese originals and asks about the English ones *(JVM: `afterTheVoicesWereChangedTheSmallerOnesCanGo`, and the page's; unseen on a device)*
- [x] Repair finds a damaged or missing smaller cutscene by the noted size and SHA-256, and makes only that file's again *(JVM: `aRepairMakesOnlyWhatIsDamagedAgain`; unseen on a device)*
- [x] A move of the game takes the smaller cutscenes, their index and what is known of them along. A move that is cancelled leaves them whole *(JVM: `GameMoveTest.theSmallerCutscenesGoAlongAndStayWholeWhenItIsCancelled`; nothing had to be built)*
- [x] JVM tests for each of these, each cut short once *(before every operation on a file, a record or a piece from Steam)*
- [ ] **One run over all English cutscenes,** once, on one handheld, begun with None: time, temperature, size, failures, whether anything needed a hand. The numbers in setup's words, on the page and in the spec are set by it *(open: the script is ready, below; it waits for the Thor Max)*
- [ ] By the Runtime's log, the first, a middle and the last cutscene of three large files play from their MP4s
- [ ] The owner watches a few, with subtitles, in both levels
- [x] Release notes for the spec: storage, network, new failures and how each ends *(below)*

## Comments

### 2026-12-29: the code, before any handheld

Every ticked item is proved by JVM tests alone. **No page or question of this ticket was seen on a device, and the run over all cutscenes hasn't begun.**

**What was built**

- **`CutscenesPage`** (core): from smaller ones the rows are Original, both qualities, "I'll send them from my PC" while some are missing, and None, each with its sizes and its question. With Japanese voices "English cutscenes too" says how many smaller ones there are, and takes them away
- **`GameDownload`** (core): a language that goes takes its smaller ones along. Where originals are wanted, the smaller ones of a file go as its original gets its name (`DepotDownloader.Device.placed`). A repair reads the smaller ones, takes away what isn't as it was noted, and has it made again (`CutsceneConversion.repair`)
- **`CutsceneConversion`** (core): what isn't there in the wanted quality counts as still to be made. What another choice left halfway goes first: a part of an original can be gigabytes
- **`SmallerCutscenes`** (core): each looked at with its quality; `delete`, `forget` and `damaged`. One that is whole and not noted yet has its quality in its name (`NAME.mp4.good.new`), so that it is never noted as the other
- **The App:** `ConversionService.instead` ends the work and then begins the other choice. The choices now stand below the progress, under "Or another choice", and "Go on" or what went wrong above them
- **The space that Smaller asks for** (found by ticket 84's try on the Nova, passed on by the orchestrator): it reckoned all 106 at the most that a single one can take, 18 GB. Now it is the result at its usual size, the largest original with its own smaller ones at their most, and a margin: **about 12.5 GB for Good and 9 GB for Smallest** on an empty place, of which 8.3 and 5.1 stay. Setup's pick and the places' words follow

**The space, tried:** `theRoomThatIsAskedForIsEnoughForAll` (all 106, at the usual size, in just that room), `largerOnesThanUsualStopItCleanlyBeforeAFile` (5, 15 and 40 % larger: where it isn't enough, the work stops before a file and says so, with no original halfway and every file whole; with more room it goes on), `theRoomThatIsAskedForTheOtherQualityIsEnough`.

**Claims, each with the test that tries to break it** (`CutsceneWayBackTest` unless named)

- Each cutscene can be seen at any moment on the way to Original and to the other quality, and nothing half has its name: `theWayToTheOriginalsCutShortAnywhere`, `theOtherQualityCutShortAnywhere`
- None leaves nothing behind, whatever cuts it short: `theWayToNoneCutShortAnywhere`. An MP4 that the App never noted is somebody else's and stays: `anMp4WithoutANoteIsLeft`
- Repair fetches no original of a good smaller cutscene, and begins nothing that wasn't asked for: `aRepairMakesOnlyWhatIsDamagedAgain`, `aRepairCutShortAnywhere`, `aRepairWithNothingDamagedBeginsNothing`, `aRepairBeginsNothingThatWasNotAskedFor` (paused, and from a PC), `wholeOnesWithoutANoteAreFound`
- Nothing is deleted while the game runs: `nothingGoesWhileTheGameRuns`, `aDamagedOneStaysWhileTheGameRuns`
- Never more than two originals at once in the other quality either: in `theOtherQualityReplacesThemOneAfterTheOther`
- A no to a metered connection goes back to all that there was, a pause and failures too: `aNoToTheMeteredConnectionLeavesTheSmallerOnes`, `aNoToTheMeteredConnectionGoesBackToTheOldQuality`
- A transfer from a PC takes no original away that has come for the other quality: `PcCutscenesTest.anOriginalThatIsToBeMadeInTheOtherQualityStays`
- **Faults put into a copy of the code** made tests fail: all smaller ones going at the end only, the note deleted before its cutscene, the index deleted too, a repair by the size alone, a repair that tells of a damaged one only after it is gone, a no that loses what was known, the largest original not counted. Two of these showed that a test was too weak, which is sharper now. That a half-made one of the other quality isn't taken for this one, and that what is of no use any more goes first, failed before they were built, but not each by itself in that trial

**The one run over all English cutscenes** is a script in this ticket's worktree, `.tmp/run-86.sh` (not in git; its header says more), with its summary (`run-86-result.py`) and a test of its device halves against the fake device (`run-86-test.sh`, passed; the recorder and the presses in the App are untried). It fits the Thor Max alone. The steps: `look` (reads only), `copy`, `begin` (OWNER_SAID_YES=1), `follow`, `result`, `play`, `smallest`, `back`, `gone`.

- **A second game folder** without cutscenes, `/sdcard/whiterecomp-run-86`, copied on the device. The owner's own is only read, and listed before and after
- **What it touches of the owner's, and how each is undone** (`back`, which also runs without a PC, after any cut and any number of times): the App's line for the game's place; its record of the choice of cutscenes, with the two beside it; `ff13.cfg`; the Mods' changed files, renamed so that the App makes none of theirs anew. Kept as copies on the handheld and on the PC before the first change
- **The order keeps the originals safe:** with Smaller chosen over the owner's folder the App would delete originals. So the choice is None before the App is pointed away, and the owner's own again before it is pointed back. Tried with each half cut off before each of its lines (49 cuts)
- **It goes on by itself:** a recorder on the handheld writes a line every 10 s and is the hard stop: at 23.5 GB, after 10 hours, with more than two originals, or when the App points elsewhere, it ends the App and pauses the work
- **`play`** looks at the first, a middle and the last cutscene of `z008`, `z019` and `z029` for some seconds each, under the name of the one that a new game opens. The game reaches the others only by being played there, so that they are found under their own names is seen for `z000` alone, here and in tickets 80 and 83
- **`smallest`** makes `z000`, `z010` and `z022` in the other quality, for the owner to compare, from copies of their originals: nothing is downloaded for it

**Then left:** the run's numbers into `SmallerLevel`, `CutscenesPage.SPEED`, `timeAtFirst` and the spec; the owner's look at a few; pictures of the page.

**For ticket 105:** what goes and is deleted goes by the language already (`Cutscenes.languages`, `anySmaller`, `bytesSmaller`, `CutsceneChoice.without` but for its first line, `SmallerCutscenes.delete`, a repair). English is still written into `CutscenesPage.english`, `toDownload`, `hasAll`, and all of the conversion.

**For ticket 88:** a cutscene from a PC that names no quality (`found`) is as good as any and is never made anew. With the level's word it is replaced when the other one is chosen. One in another quality than the handheld's own choice is noted as `found`: the Player picked it on the PC, and with its word the handheld would make it anew from Steam (`PcCutscenesTest.oneInTheQualityThatWasPickedOnThePcIsNotMadeAnew`).

**Release notes, for the whole spec**

- **Storage:** new in the game's movie folder: up to 106 MP4s, `smaller-cutscenes.txt`, an index beside each stand-in, and while something is on its way `*.wmp.part`, `*.mp4.QUALITY.new` and `received/cutscenes`. In the App's own folder `files/cutscene-conversion.txt` and `files/cutscenes/`. All cutscenes take about 8.3 GB (Good) or 5.1 GB (Smallest) in place of 21; while they are made about 12.5 or 9 GB have to be free
- **Network:** Steam as before. A new Player downloads some 40 GB in all, 21 of them after the game can be played. Another quality, or the way back to Original, downloads the 21 GB again. From a PC: the Mods' port, for one more kind of thing
- **No new permission.** One more foreground service, and one more kind of notification
- **An update does nothing by itself:** who has the App keeps their cutscenes and choice. A Build again, of seconds, before cutscenes can be made smaller. An App before this reads the new choices as none, and deletes and downloads nothing for them
- **New failures, each closed:** no room, no sign-in, no connection, a low battery, a game: the work stops or waits and says why, and what is there plays. A cutscene that fails twice keeps its file's original. One that is found damaged is taken away and made again. Until then it is skipped

**Decided without asking**

- The choices stand below the progress and can be pressed meanwhile. A download of originals is paused first, as since ticket 82
- One from somebody else (`found`) has no quality that the App knows: it stays when the other quality is chosen
- None also throws away what a PC had sent of a cutscene that isn't whole
- A repair keeps a pause. From a PC, a damaged one is awaited again
- A repair notes whole MP4s that have no note, so that nothing is downloaded for them
- With Japanese voices the page offers no quality for the English ones, only whether they stay
- An original that was fetched for the other quality and whose cutscene fails twice stays, as before, though the old smaller one still plays

**Open decisions (owner)**

- **The new words,** once there are pictures: the rows from smaller ones, "Or another choice", the questions "Get the original English cutscenes?", "Keep the original English cutscenes?" and "Make them anew in the other quality?", and the sentence on the repair page
- **None takes away what a PC has sent, too.** Ticket 87 left it; its question now names the space, as for all others

### 2026-12-29: the pages on the Nova

In the test App with a folder as its Steam (`.tmp/try-86.sh`), all checks passed: the choices with Smaller there, the question of each way, another quality and None in the middle of the work, a damaged cutscene repaired, back to Original, what a PC sent deleted by None. That the App's service ends first and then begins anew is seen by that. Mended after the pictures: the choice there is isn't listed again under its own progress, a question goes by what is there now, and what is needed is named rounded up, so that a sentence never has the same number twice.

**Open, stopped by the owner on 2026-12-29 (no long tests):** the run over all English cutscenes with its figures, three large files in play, and the owner's look at both levels. `cutscene.sh` no longer writes over a file that was put away (the review's one "must").
