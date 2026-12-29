# 88: The PC program converts them

**What to build:** The Player connects the handheld and presses Start. The PC converts the cutscenes of the game that is on it, in the quality set on the handheld, and sends each as it is ready.

**Stories:** 40, 42 to 45, 48 to 50, 54

**Blocked by:** 81 (Converting on the handheld, tried out: the two levels), 87 (The PC program sends finished cutscenes)

**Blocks:** None

**Status:** ready-for-agent

- [x] The program finds Upstream's converter in the data folder of Upstream's launcher, by the launcher's own rules, and FFmpeg there or where Windows finds programs. Each can be picked by hand *(`itFindsTheToolsOrSaysWhatIsWrong`; the search in the launcher's folder with copies of the owner's tools. The file dialogs of "Tools..." weren't opened)*
- [ ] If one is missing, it says in a few steps what to download, from where, and what to press: the launcher unpacks both at its first Convert Movies, which can be stopped at once. The way back to Start needs no restart. **We ship and download neither** *(built, and tried in parts: the words are in `88-pc-program-cutscenes.png`, and the window looks again when it comes to the front. Left: that the words lead somebody there, the last item)*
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
- [ ] On one handheld: two files from the PC to playing. One look at the same scene from the PC and from the handheld in both levels *(the first half is seen on the Nova, 2026-12-29. The look: the owner's, see "Left")*
- [ ] The time for all English cutscenes on the owner's PC, once, with what is left behind on both sides
- [ ] The owner does it once by the program's words alone. The ledger has a row on the converter's options and where the launcher keeps it

## Comments

### 2026-12-29: the code, before any handheld

Proved by JVM tests, by the program with copies of the real tools on this PC, and by its real window driven by a script. **Nothing of it was seen on a handheld.**

**What was built**

- **`Tools.cs`:** finds the converter and FFmpeg and tries both with all that they will be told; makes one cutscene with the converter's command `list`, which takes a place in a file, so that nothing of the game is copied. `Job` ends all it started with the program, however that ends, below normal priority and without the lowest two of Windows' processors (one core). `Workshop` is the only folder it writes to, in Windows' temporary one
- **`Making.cs`:** makes the next while one is sent, two at most on the PC; connects again after a break, every 5 s, for as long as it takes; names what couldn't be made. The PC doesn't go to sleep by itself meanwhile, but may while the handheld is gone
- **The window:** "Make the missing ones on this PC", the quality, "Tools...", Start and Stop. Without a window: `--make`, `--tools`, `--quality`, `--anew` (`Program.cs`)
- **The App, where the program needs it:** a transfer of cutscenes that breaks off with the page out of sight is held for 15 minutes and goes on with the same code (`PcReceiver`, `returnMs`); before, the App stopped listening, so one lost connection in the night would have ended it. The page shows the code then. A stop on the PC is told as one. The page says how many of 106 are here, and that the PC makes the next one

**Tests:** `PcMakesCutscenesTest` (seam 1, the program against the App's side, with stand-ins for the tools and a cable that can be pulled), five more in `PcCutscenesTest`. Eleven faults put into copies of the program: ten made a test fail. Without the look at the space before the first one nothing failed, since the look before each cutscene gives the same words.

**Figures, this PC (8 processors, 6 of them used), Good, over 127.0.0.1:** `z020_us` and `z015_us`, six cutscenes of 6 min 26 s, in 90 s, 209 MB: 4.3 times as fast as they play. So all 3.7 hours take about 52 minutes and some 7 GB, an estimate. `z020_us` alone has 13.8 MB in Good and 7.5 MB in Smallest.

**Found on the way: the converter fails when another program looks at its files just then** ("cannot cut a track to the others' length"): once in 6 cutscenes and once in 25 with a script reading that folder beside it, never in 25 alone. A virus scanner could do the same, so each is tried twice.

**Claims, each with its test**

- On the PC the game's folder is only read, and nothing is left behind: `itSendsWhatIsFinishedAndMakesTheRestAndLeavesNothingBehind` (`snapshot`, `nothingIsLeft`), the kill in `whatAnEndedProgramLeavesGoesWithTheNextStart`
- Nothing that has arrived is made again: `oneWhoseAnswerWasLostIsNeitherMadeNorSentAgain`
- A held transfer is one transfer for the App, ends once, and can be cancelled: `aTransferThatBrokeOffOutOfSightIsHeldForThePcToComeBack`, `aPcThatDoesNotComeBackIsGivenUp`, `whileItIsHeldThePlayerCanCancelAndNoModComes`
- Unchecked: that a converter which stands still for 10 minutes is ended; the file dialogs; that the PC stays awake

**For a security reader:** new since the review of 87 is that the port stays open, with the same code and the same count of wrong ones, for up to 15 minutes after a break with the page out of sight, and that such a transfer is taken up by whoever proves the code. A session for Mods is refused meanwhile.

**For ticket 105:** `Cutscenes.All(game, voices)` takes the language as the part of the file's name; `Making`, `Tools` and the workshop go by the names that the App asks for and know no language.

**Release notes**

- No new permission, port or address. The PC program writes to `%TEMP%\WhiteRecompModSender` and starts two programs that the Player has
- New failures end closed: without tools or space nothing starts; what fails is named, and its original stays

**Decided without asking**

- Files that aren't ticked are made anew in the chosen quality, if the handheld needs them
- The order is the finished ones first, then the story's
- What was picked by hand under "Tools..." counts until the window is closed: the program keeps no settings
- After a break with another code on the handheld it ends and asks for the new one; at most two finished cutscenes are lost with that
- Upstream's Convert Movies leaves its half-made files beside the game when it is cancelled, as the words ask for. They are Upstream's, and the next Convert Movies writes over them

**Open decisions (owner)**

- With "I’ll send them from my PC" the handheld has no quality to tell, so the program takes Good unless another is picked there. It takes the handheld's only where Smaller is chosen on it. Should that choice ask for the quality too? (86 has that page)
- The program's words, in `88-pc-program-cutscenes.png`, and those on the App's page once there are pictures
- The App's row still says "Made smaller by WhiteRecomp for Windows"; "Your PC makes them smaller" would fit now

**Left**

- **The look at both levels from both sides:** the owner has seen the same three scenes from the PC and from the handheld in both levels (ticket 81's clips: "they all looked very similar"). Whether that is enough is the owner's to say
- **The time for all,** once, when the orchestrator says so: `bash scripts/pc-lock.sh 88 bash .tmp/all-88.sh all good`
- The owner does it once by the program's words alone; then `Status`

### 2026-12-29: the try on the Nova

The App of 0aa3c5f, the program with copies of the real tools on the PC, over Wi-Fi. `.tmp/try-88.sh`: `send` and `back` passed whole. `play` passed what it looked at; its last line, which closes the game, was missing, and the script's own ending closed it.

- **From the PC to the handheld:** `z010_us` (three cutscenes) and `z020_us`, in Good, 36, 37, 130 and 14 MB, each with the SHA-256 that the App noted. Both files are stand-ins with their index then, and nothing was left on the PC
- **Gone for a minute:** after the first cutscene the screen went off, and Wi-Fi 3 s later for about a minute. The PC said that the handheld doesn't answer and went on making. The App held the transfer and showed the code, and the rest came by itself with the same code
- **Stop** while the fourth was made again: "3 of 106 are here" on the handheld, nothing left on the PC
- **In the game:** `z010_us`'s second cutscene, under the name of the one that a new game opens, plays from its MP4 (a peek of some seconds)
- **Afterwards:** the movie folder's originals and stand-ins, `ff13.cfg`, the App's records and the Saves as before; the PC's game folder too
- **Pictures** in the run's `screenshots`: `88-app-making.png`, `88-app-held.png`, `88-app-after.png` (the end), `88-app-stopped.png`, `88-app-home.png`, `88-app-done.png`, `88-playing.png`

**Seen, not mended:** after a break the page counts what came since: "3 cutscenes have come and are checked. 4 of 106 are here", though all four came from this PC in one go. "Receive from a PC" lay below the Nova's edge; ticket 87 moves it up.

### 2026-12-29: after the security review's second look

Findings 8 to 12 are mended, each with a test that fails without its mend (tried on copies).

- **8 (must): a text file beside the program could have it run somebody else's program.** Both halves. A folder that nobody picked is taken only from a drive of this PC (`Launcher.OnThisPc`): the pointer file, `RECOMPLAUNCHER_DATA`, the launcher's setting for the game, Steam's folders, PATH and the other places for FFmpeg; `//`, `\\?\UNC\` and `\\.\` are refused too, before anything is asked of a network. And no tool is started before Start is pressed: until then the page goes by the files that are there and names the folder that Start will run them from. A pointer to a folder on this PC stays good. *(`whatLiesOnANetworkIsNotTakenByItself`, `theWindowStartsNoToolBeforeStartIsPressed`, which drives the real window)*
- **9 (should): Cancel of a held transfer** ends the listening, also with the page open; the page then has a new code, and the program ends and says so *(`cancelledWhileItIsHeldThePcDoesNotComeBack`)*
- **10: five wrong codes** end a held transfer at once, with words of their own *(`fiveWrongCodesEndOneThatIsHeld`)*
- **11: where the program's folder is a link,** it writes and deletes nothing and says so *(`whereItsFolderIsALinkNothingIsWrittenOrDeleted`)*
- **12: a PC that is back as it is given up** begins a transfer of its own, which runs *(`aPcThatComesBackAsItIsGivenUpBeginsAnew`)*
- After a break the page counts all that came: "4 cutscenes have come and are checked. 4 of 106 are here." *(`aTransferThatBrokeOffOutOfSightIsHeldForThePcToComeBack`)*

**What changes for a Player:** whether a tool will do is said after Start and no longer before. A game or a launcher on a network drive isn't found by itself any more, for Mods too, and is picked by hand; HD Textures that lie beside a game on a network drive aren't listed then.

**Unchecked:** a drive letter that stands for a network's folder is refused by Windows' own word for the drive (`DriveInfo.DriveType`); no such letter was made on the owner's PC to try it. A symbolic link on this PC that leads to a network isn't looked through: making one takes a program that already runs here.

**Said for completeness:** a first version of the test for 8, with the share refused, found the launcher in the owner's own Downloads and started its converter and FFmpeg for a moment, to ask what they can do. They made nothing, and no file there has another time. The test only looks now.
