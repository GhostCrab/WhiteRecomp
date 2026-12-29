# 85: Smaller in setup and on Home

**What to build:** A new Player gets the smaller cutscenes without doing anything: setup goes on into them after the shaders, the game can be played at once, and Home says how many are ready.

**Stories:** 2, 10, 11, 13, 14, 22

**Blocked by:** 84 (Smaller, straight from Steam)

**Blocks:** 86 (Changing the choice, and repairing it)

**Status:** resolved

**Goes with** ticket 89 (`.scratch/faster-setup/`): its progress bar at the top of the Launcher and its way of going on with setup while cutscenes are missing are there to be used here, so that Home has one line about cutscenes, not two.

- [x] Setup's Download step has the three choices. Smaller is chosen where it fits, else None. For Japanese voices it says what there is, and Original is chosen where it fits, else None (the owner, 2026-12-28) *(built, JVM: `setupPicksSmallerOnesWhereTheyFitElseNone`, `withJapaneseVoicesSetupPicksTheOriginalsWhereTheyFitElseNone`, `setupHasAllThreeChoicesWhateverIsPicked`, `setupSaysThatSmallerOnesAreThereForEnglishOnly`; Smaller picked by itself seen on both handhelds, Japanese voices by JVM tests alone)*
- [x] Setup's words on space and time count the choice: what is downloaded, what stays, and about how long converting takes by ticket 81's figures *(JVM: `setupAsksTheSameAndNamesTheWholeDownload`, `setupBeginsWithTheSpaceAndTheTimeOfEach`; the sizes follow `SmallerLevel`, which 81 still sets)*
- [x] With Smaller, the game is downloaded with stand-ins and Built first. After the shaders, or a skip of them, the cutscenes begin by themselves *(the core by JVM tests: `withSmallerTheGameIsWholeAndPlayableBeforeTheFirstCutsceneComes`, `theCutscenesComeAfterTheShadersOrASkipOfThem`; on the Nova after a skip, with a made-up game from the download on, with the real one from the Build on. After shaders that ran to their end: unseen)*
- [x] Setup is done then: Home says Play, and the game starts *(JVM; Home on the Nova while cutscenes come, and the real game started once the opening was made)*
- [x] Home has a line while cutscenes are missing: how many of 106 are ready, or why it waits, and leads to the Cutscenes page. With all there, or with None, there is no line *(built, JVM: `CutscenesLineTest`; on the Nova while it waits, works and is paused, and gone at the end)*
- [x] Notifications: the progress, and one at the end if the App isn't in front. One too when it needs the Player: space, sign-in, a failure *(built, JVM for what it says and when: `theEndIsToldWhereTheAppIsNotInFront`, `soIsWhatNeedsThePlayer`, `anEndThatIsNoneIsNotTold`; the one at the end seen on the Nova, those that need the Player by JVM tests alone)*
- [x] A cutscene that isn't ready is skipped cleanly, also one in the middle of a file of which others are ready *(on the Nova: a new game's first one, the second of its file, with the file's first there: over after 0.1 s)*
- [x] A Player who has the App already meets no new default and no line that asks for something *(JVM: `setupKeepsWhatWasChosenOnce`, `whoeverHasTheAppAlreadyGetsNoLine`)*
- [x] JVM tests for setup's steps with each choice, the default by space, and Home's line in each state
- [x] On one handheld: the way from the Build to the first smaller cutscene in play. The owner gets screenshots of setup's step and of Home *(the Nova, below; the pictures are the run's `screenshots/85-*.png`)*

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

### 2026-12-29: the Nova

**`setup`, the test App** with a made-up game, a Steam that is a folder and the files that shaders are read from. The Nova has 12 GB free, so its test App was built from a copy of the tree that adds 60 GB to what Android says; that is in no commit. From Welcome to the notification without the script pressing anything for the cutscenes but Pause and "Go on":

- Smaller: Good picked by itself; 36 stand-ins with their indexes and no original at the end of the download
- **They wait for the shaders,** and Home says so: "104 of 106 are ready. Waits: shaders are being prepared." After the skip the first is downloaded at once, and setup's last page and Home say how many are ready
- Pause on the page, and Home says that; out of sight it went on to the end, and the notification came: "The cutscenes are ready". With the App in front it was gone, and so was Home's line. Both MP4s have the size and SHA-256 that their lines in the record name

**`play`, the real App and game:** the game library, the shaders and nothing else put aside. The Build by the App (its objects were there, so it took seconds), then the shaders; no converter ran beside either, and the original stayed. After the skip the opening was made by itself, its original became a stand-in, and the game played it from the MP4 made there (a peek). A new game's first cutscene wasn't there, while another of its file was: over after 0.1 s.

**Mended after it**

- **Home's look at the files held the screen's thread up,** some 60 ms every 2 s beside the work, against the rule in CODING_STANDARDS.md. It has a thread of its own now (`DeviceCutscenes.lookAside`). Seen on the Nova: no look of Home's is among the long ones any more
- **The gate after the shaders looked at them a second time on that thread** (267 ms with it, 162 without), and took a look that something was in the way of for "nothing is missing". It goes by the last look now, and counts shaders as due until one has told (`ShaderFiles.due`)

**The same walk over the mended App,** with ticket 81's sizes in setup's words: every check passed, the cutscenes waited for the shaders and began after the skip, and the longest hold of the screen's thread was 145 ms, most of it from before this ticket

**Afterwards:** the opening's original is the PC's by SHA-256, the movie folder, the records and `ff13.cfg` as before, the shader pack back in its place, the Saves "as it was". This ticket left its App of 2026-12-29 0:51 on the Nova, with a Build made by it. The test App that was there without any files is so again.

**The Thor Max, for the last round there:** since 2026-12-28 20:21 it has the App of `cutscenes` 0d4642c over the debug App from before, and a Build made by that App ("Build again", 1 s; the look at the shaders found nothing missing). The owner's options, Mods, originals, sign-in and records were listed before and after and are the same. The test App and its files are off it again. The Saves were compared before the first step, not after the last.

**For the last round, on the Thor Max:** Home, setup's shaders step and the notification on its wide screen, and the Saves compared.

**Not tried on a device:** a metered connection, too little space, a sign-in that ended, shaders that ran to their end before the cutscenes, Japanese voices in setup. The way from Steam's own download to the Build in one go is only seen in its two halves.

**Open (owner):** the new words, from the pictures. The first set of them had 8.6 GB for Good, the present one has ticket 81's 8.3
