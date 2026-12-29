# 85: Smaller in setup and on Home

**What to build:** A new Player gets the smaller cutscenes without doing anything: setup goes on into them after the shaders, the game can be played at once, and Home says how many are ready.

**Stories:** 2, 10, 11, 13, 14, 22

**Blocked by:** 84 (Smaller, straight from Steam)

**Blocks:** 86 (Changing the choice, and repairing it)

**Status:** ready-for-agent

**Goes with** ticket 89 (`.scratch/faster-setup/`): its progress bar at the top of the Launcher and its way of going on with setup while cutscenes are missing are there to be used here, so that Home has one line about cutscenes, not two.

- [ ] Setup's Download step has the three choices. Smaller is chosen where it fits, else None. For Japanese voices it says what there is, and Original is chosen where it fits, else None (the owner, 2026-12-28) *(built, JVM: `setupPicksSmallerOnesWhereTheyFitElseNone`, `withJapaneseVoicesSetupPicksTheOriginalsWhereTheyFitElseNone`, `setupHasAllThreeChoicesWhateverIsPicked`, `setupSaysThatSmallerOnesAreThereForEnglishOnly`; unseen on a device)*
- [x] Setup's words on space and time count the choice: what is downloaded, what stays, and about how long converting takes by ticket 81's figures *(JVM: `setupAsksTheSameAndNamesTheWholeDownload`, `setupBeginsWithTheSpaceAndTheTimeOfEach`; the sizes follow `SmallerLevel`, which 81 still sets)*
- [ ] With Smaller, the game is downloaded with stand-ins and Built first. After the shaders, or a skip of them, the cutscenes begin by themselves *(the core by JVM tests: `withSmallerTheGameIsWholeAndPlayableBeforeTheFirstCutsceneComes`, `theCutscenesComeAfterTheShadersOrASkipOfThem`; that the App starts the work then is unseen)*
- [ ] Setup is done then: Home says Play, and the game starts *(JVM for the step and Home; the start is the handheld's)*
- [ ] Home has a line while cutscenes are missing: how many of 106 are ready, or why it waits, and leads to the Cutscenes page. With all there, or with None, there is no line *(built, JVM: `CutscenesLineTest`; unseen on a device)*
- [ ] Notifications: the progress, and one at the end if the App isn't in front. One too when it needs the Player: space, sign-in, a failure *(built, JVM for what it says and when: `theEndIsToldWhereTheAppIsNotInFront`, `soIsWhatNeedsThePlayer`, `anEndThatIsNoneIsNotTold`; none was seen on a device)*
- [ ] A cutscene that isn't ready is skipped cleanly, also one in the middle of a file of which others are ready *(tickets 80 and 82 saw the skip with an index; the second half is in the try below, unseen)*
- [x] A Player who has the App already meets no new default and no line that asks for something *(JVM: `setupKeepsWhatWasChosenOnce`, `whoeverHasTheAppAlreadyGetsNoLine`)*
- [x] JVM tests for setup's steps with each choice, the default by space, and Home's line in each state
- [ ] On one handheld: the way from the Build to the first smaller cutscene in play. The owner gets screenshots of setup's step and of Home *(open: the script is ready, below)*

## Comments

### 2026-12-28: the code, before any handheld

Every ticked item is proved by JVM tests alone. **No page, line or notification of this ticket was seen on a device, and the script below was never run.**

**What was built**

- **Setup's Download step** has Original, Smaller in both qualities, and None (`CutscenesPage.inSetup`, whose last component is now `setup`). `pickedAtFirst` picks the first quality that fits, else None. `withTheGame()` says what is downloaded, what stays and how long making takes; the Welcome step's words on space and time are the core's too (`spaceAtFirst`, `timeAtFirst`)
- **The space:** `StorageChoice` counts the result with the largest original beside it (`Room.WITH_SMALLER`, `tooLittle`), and the places and the device's verdict say so
- **After the shaders:** the press writes `after the shaders` and `from steam` into `files/cutscene-conversion.txt` before the download's record (`CutsceneConversion.beginInSetup`). `SetupFlow.cutscenesBegin` lets them begin once the shaders are done or skipped. The service is started beside the shaders, while the App is in front, and waits for them: afterwards the App may be out of sight, from where Android lets it start nothing. The mark goes when the work begins, so later shaders hold nothing up
- **One question about a metered connection:** the game's download counts the originals to come (`toCome`), and its yes is kept for both (`meteredYes(records, downloads)`). A no takes both back. A yes to less is asked about again
- **Home** has one row "Cutscenes" under the button (`CutscenesLine`, `DeviceCutscenes.line`), as the saves have theirs. It leads to the Cutscenes page. Setup's last page says the same
- **The notification at the end** (`CutscenesNotice`), number 17, a kind of its own that makes itself heard

**Tests,** all at seam 1: `SetupWithCutscenesTest` (each choice from the press to the last cutscene, over real files and a Steam of the test's own), `CutscenesLineTest`, and new ones in `CutscenesPageTest`, `StorageChoiceTest`, `SetupFlowTest`, `HomeTest`, `ReadinessTest`.

**Claims, each with the test that tries to break it**

- An update deletes and downloads nothing without a press, and a record of today reads as before: `setupKeepsWhatWasChosenOnce`, `whoeverHasTheAppAlreadyGetsNoLine`, `withNoneOrOriginalsSetupEndsWithTheShaders`
- Nothing half begun is taken for done: `aPressThatIsCutShortIsNotTakenForDone` (the process ended before each write of the press, over nothing, None, Original and the other quality)
- The question comes once, with the whole amount: `aMeteredConnectionIsAskedAboutOnceForTheGameAndItsCutscenes`, `aYesToLessIsAskedAboutAgain`, `aNoToItTakesAllOfItBack`, `onlyWhatIsToComeIsCounted`
- The space is looked at before: `smallerCutscenesAreCountedWithTheLargestOriginalBesideThem`
- Seven faults put into a copy of the code each made tests fail: the cutscenes before the shaders, the mark left out of the record, a yes to less that counts for more, a yes that isn't handed on, a new default and a line for whoever has the App, the largest original not counted

**For ticket 86: helpers to use**

- `CutscenesPage` with `setup` false shows one row while Smaller is chosen: the way back goes there, where `choices()` returns early
- `CutsceneConversion.done(records)`, `afterShaders(records)`, `toCome(records, downloads, game)`. After "done" with one missing, Home says how many are ready and no reason: 86's damaged one belongs there (`CutscenesLine.whyNotYet`)
- `CutscenesLine.of` is the one place for Home's words, and `CutscenesNotice.of` for the notification at the end. `Progress.held()` says why a download stands still
- `DownloadService.beginInSetup(context, change)`: the press in setup, over whatever is there
- `LauncherActivity.setupResults(context)` for whoever needs setup's step outside of the page
- Tests: `SetupWithCutscenesTest.World` (a new Player's device), `DownloadDevice.conversion` (the smaller ones that come after the game)

**With ticket 87** (agreed with its agent): it writes the choice "from my PC", its row in `choices()` and the page; this ticket writes setup, the Download step and Home. `CutscenesPage.awaited(there, wanted)` is its sentence for Home, and one call in `CutscenesLine.of`, with a test, is missing until both are merged.

**With ticket 81:** its new sizes in `SmallerLevel` change literals in `CutscenesPageTest`, `StorageChoiceTest` and `ReadinessTest`.

**For ticket 89:** nothing of it is built. `CutscenesLine` covers a download of originals over a game that is there, so that its bar can take that over and Home keeps one line. `SetupFlow` has no step for cutscenes.

**Release notes**

- No new permission, network address or folder. A new line in `files/cutscene-conversion.txt`, and a new kind of notification
- **A new Player gets smaller cutscenes unless they pick otherwise:** some 40 GB are downloaded in all, 21 of them after the game can be played. Before, it was the originals where they fitted
- New failures end closed: the game plays, a cutscene that isn't there is skipped, and Home and a notification say why the rest waits

**Decided without asking**

- Where Good doesn't fit and Smallest does, Smallest is picked
- Whoever began a download once keeps that choice in setup, also when the game's files are gone by now
- "Fits" counts the largest original beside the result and what the Build needs, so that Good needs nearly as much room as the originals while it is made
- Home's line counts a cutscene that still plays from its original as ready. While originals that are there are made smaller nothing is missing, so there is no line
- Home has the line once the game can be played, not before
- If the shaders stop with a fault, the cutscenes begin all the same
- No notification for what goes on by itself: a game, a low battery, a lost connection. That is in the notification of the progress

**Open decisions (owner)**

- **With Japanese voices setup picked None,** by the spec's "Smaller where it fits, else None". Settled below: Original
- **The new words,** once there are pictures: setup's Welcome and Download steps, Home's row, setup's last page, the two notifications. The rows of Smaller are ticket 84's

**The try on the handhelds,** one script in this ticket's worktree (`.tmp/try-85.sh`, not in git, never run; its header says more). Nothing in it reaches Steam:

- **`build`, `setup`, `gone`:** about 5 minutes on the Thor Max, whose free space Smaller asks for. The test App as a new Player has it, with a Steam that is a folder: Welcome, the Download step, the download with stand-ins, a skip of the shaders, the cutscenes that begin by themselves, Home, the notification. No game is played
- **`play`, `back`:** about 7 minutes on the Nova, the real App: a Build by the App, then the opening made smaller by itself from an original that comes from the PC, and in play (a peek); and a cutscene skipped of whose file another is there
- Not in it: a metered connection, too little space, a sign-in that ended, Prepare's own download on the way from setup to the Build

### 2026-12-28: open decisions settled

- **Japanese voices in setup: Original where it fits, else None** (the owner, passed on by the orchestrator). New work, done here: `pickedAtFirst`, with `withJapaneseVoicesSetupPicksTheOriginalsWhereTheyFitElseNone`. For English it stays Smaller, else None, and whoever began a download once keeps their choice whatever the voices (`setupKeepsWhatWasChosenOnce`)

**Decided without asking,** beside it:

- Voices changed before the download: what setup picks by itself follows them, and a press made with the voices before counts no more (`voicesThatChangeBeforeTheDownloadChangeThePick`)
- A download begun with smaller English ones, and Japanese voices since: the step still shows Smaller as picked, so that nobody goes on with a choice that they can't see (`aDownloadThatWasBegunKeepsItsChoiceThroughOtherVoices`)
- The Storage step spoke of 21 GB for the cutscenes alone. It has the Welcome step's words now

### 2026-12-28: `setup` begun on the Thor Max

The test App as a new Player has it, over a made-up game and a Steam that is a folder. **Seen:** Welcome with its new words, Smaller: Good picked by itself with 138 GB free, None and the second language below it, the words on what is downloaded and what stays; the game with 36 stand-ins and their indexes and no original; then, without a press, both cutscenes downloaded and made (68 s), and setup's last page with "105 of 106 are ready".

**Not seen there:** the shaders' step, since the made-up game lacked the files that shaders are read from and the App passed it over, so neither the wait nor the skip; Home, the notification. The script has the files now. The second walk hadn't begun when the usage limit came, and since then the owner plays on that handheld.
