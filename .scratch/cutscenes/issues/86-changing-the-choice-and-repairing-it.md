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

Seen on the Nova in the test App: each way from one choice to another, also in the middle of the work, a repair, and (2026-12-29, evening) a move to the SD card while a cutscene was being made.

- About 12.5 GB have to be free for Good and 9 for Smallest while they are made
- One from somebody else (`found`) has no known quality, and stays when the other one is chosen
- None also deletes what a PC has sent

**Mended before the merge:** None, then Smaller before its deletion was over, lost the English originals (`originalsThatSmallerOnesAreWantedOfStay`).

**Left, stopped by the owner on 2026-12-29:** the run over all cutscenes with its figures (`worktrees/ticket-86/run-86.sh` in the run's folder), three large files in play, the owner's look at both levels.

**Open (owner):** the new words.

The full notes are in git: `git show 1ca9384:.scratch/cutscenes/issues/86-changing-the-choice-and-repairing-it.md`.
