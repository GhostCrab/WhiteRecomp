# 88: The PC program converts them

**What to build:** The Player connects the handheld and presses Start. The PC converts the cutscenes of the game that is on it, in the quality set on the handheld, and sends each as it is ready.

**Stories:** 40, 42 to 45, 48 to 50, 54

**Blocked by:** 81 (Converting on the handheld, tried out: the two levels), 87 (The PC program sends finished cutscenes)

**Blocks:** None

**Status:** resolved

- [x] The program finds Upstream's converter in the data folder of Upstream's launcher, by the launcher's own rules, and FFmpeg there or where Windows finds programs. Each can be picked by hand *(`itFindsTheToolsOrSaysWhatIsWrong`; the search in the launcher's folder with copies of the owner's tools. The file dialogs of "Tools..." weren't opened)*
- [ ] If one is missing, it says in a few steps what to download, from where, and what to press: the launcher unpacks both at its first Convert Movies, which can be stopped at once. The way back to Start needs no restart. **We ship and download neither** *(built, and tried in parts: the words are in `88-pc-program-cutscenes.png`, and the window looks again when it comes to the front. That the words lead somebody there: not done: closed without it, the owner, 2026-12-29)*
- [x] An FFmpeg that lacks what is needed, and a converter of another version that takes other options, are named as the reason *(the same test)*
- [x] The App tells it the quality when it connects. It is shown and can be changed, with the values of ticket 81 that look like the handheld's *(`theQualityIsTheHandheldsUnlessAnotherIsPicked`; the window told "The handheld wants Smallest". See the first open decision)*
- [x] One cutscene at a time is converted into a folder of its own, sent, and deleted once the App has confirmed it. The next is converted while one is sent *(`theNextIsMadeWhileOneIsSent`)*
- [x] The space on the PC is checked before. Nothing is left behind at the end, after Stop, or after the next start if it was ended *(`withoutTheSpaceNothingIsMade`, `stopEndsTheToolsTellsTheHandheldAndLeavesNothing`, `whatAnEndedProgramLeavesGoesWithTheNextStart`; the window stopped and closed with the real tools at work)*
- [x] The game's folder is only read, and nothing appears in it or in the folder that the program was started from: Upstream's converter writes a file where it is started for one of its commands *(names, sizes and times of the owner's folder before and after, five runs with the real tools; the converter starts in the program's own folder)*
- [x] Finished cutscenes beside the game are offered first, as in ticket 87 *(`itSendsWhatIsFinishedAndMakesTheRestAndLeavesNothingBehind`)*
- [x] A break on either side, or the handheld gone for a while: it goes on, and converts nothing again that has arrived *(JVM: `afterABreakItGoesOnByItselfAndMakesNothingTwice`, `oneWhoseAnswerWasLostIsNeitherMadeNorSentAgain`, and the App's side in `PcCutscenesTest`. On the Nova with its screen off and Wi-Fi gone for a minute)*
- [x] One that can't be converted is named, and the others go on *(`oneThatCannotBeMadeIsNamedAndTheOthersGoOn`, `oneThatFailsOnceIsMadeAgain`, `oneWhoseOriginalIsGoneIsNamed`)*
- [x] The computer stays usable: the converter leaves it one core at least and runs at low priority *(`theComputerKeepsACoreAndGoesFirst`)*
- [x] A test on the PC with the shortest cutscene: tools found, tools missing, a break, Stop *(`theRealToolsMakeTheShortestOne`: `z020_us` in both qualities, stopped, and with a break; missing tools with stand-ins)*
- [ ] On one handheld: two files from the PC to playing. One look at the same scene from the PC and from the handheld in both levels *(the first half is seen on the Nova, 2026-12-29. The look: not done: closed without it, the owner, 2026-12-29)*
- [ ] The time for all English cutscenes on the owner's PC, once, with what is left behind on both sides *(not done: closed without it, the owner, 2026-12-29)*
- [ ] The owner does it once by the program's words alone *(not done: closed without it, the owner, 2026-12-29)*. The ledger has a row on the converter's options and where the launcher keeps it

## Comments

Seen on the Nova over Wi-Fi: four cutscenes made on the PC and sent, with the handheld gone for a minute, Stop, and one in play.

- 4.3 times as fast as they play on the owner's PC: about 52 minutes for all, an estimate
- Each is tried twice, for virus scanners
- A transfer that breaks off is held for 15 minutes with the same code
- **Security:** no folder on a network is taken unless picked by hand, and no tool is started before Start

**Without a test:** a converter that stands still for 10 minutes, the PC staying awake, a mapped network drive, the last catch of the making thread.

**Never run:** all in one go; the owner's try.

**The owner decided:** "I'll send them from my PC" takes Good and doesn't ask; the words are fine.

The full notes are in git: `git show 1ca9384:.scratch/cutscenes/issues/88-the-pc-program-converts-them.md`.
