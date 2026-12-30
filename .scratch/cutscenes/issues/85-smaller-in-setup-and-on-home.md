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

Seen on the Nova: a new Player's setup in the test App from Welcome to the notification, and the real game playing the opening that the App had made after its Build.

- The game comes first with stand-ins, then its Build and shaders; the cutscenes follow by themselves. A new Player downloads some 40 GB in all, 21 of them after the game can be played
- Where Good doesn't fit, Smallest is picked, else None
- Whoever has the App keeps their choice

**The owner decided (2026-12-28):** with Japanese voices setup picks Original where it fits, else None.

**Not tried on a device:** a metered connection, too little space, Japanese voices in setup, Home on the Thor's wide screen.

**The owner decided (2026-12-29):** the new words are fine.

The full notes are in git: `git show 1ca9384:.scratch/cutscenes/issues/85-smaller-in-setup-and-on-home.md`.
