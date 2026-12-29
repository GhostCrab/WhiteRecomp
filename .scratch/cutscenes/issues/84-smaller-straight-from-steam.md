# 84: Smaller, straight from Steam

**What to build:** A Player without cutscenes picks Smaller, and the handheld gets them one file at a time: download, convert, check, delete the original. The 21 GB never have to fit.

**Stories:** 1, 3, 4, 17, 19, 20

**Blocked by:** 83 (Make smaller)

**Blocks:** 85 (Smaller in setup and on Home)

**Status:** resolved

- [x] The Cutscenes page has Smaller beside Original and None, with both sizes: what is downloaded and what stays *(seen on the Nova)*
- [x] One original at a time is on the device beside the smaller ones. The next is downloaded when there is room for it, so that the converter needn't wait where there is space for two *(JVM: `theNextIsDownloadedMeanwhileWhereThereIsRoomForTwo`)*
- [x] The space needed is that of the result, the largest original with its smaller ones, and a margin. It is said before, and looked at again before each file *(JVM: `theSpaceForTheDownloadIsLookedAtBefore`, `theRoomThatIsAskedForIsEnoughForAll`)*
- [x] On a metered connection it asks once, with the whole amount to come. A yes counts to the end *(JVM; the question itself is the one of the game's download)*
- [x] A lost connection is waited for as in the game's download, and what is there is converted meanwhile *(JVM; Wi-Fi off belongs to the last item)*
- [x] While the game runs, neither downloading nor converting goes on *(JVM: `nothingChangesWhileTheGameRuns`)*
- [x] Not signed in to Steam any more: it says so, and goes on after the sign-in *(JVM, and seen on the Nova in the test App, whose sign-in was taken away and put back: no real one was ended)*
- [x] Cut short in a download, between download and converting, or in converting, it goes on from there *(JVM: `cutShortAnywhereItGoesOnWhereItWas`)*
- [x] Originals that are there already are used, and only the rest is downloaded *(JVM)*
- [x] JVM tests with a Steam of the test's own: each of the above, and that never more originals are there than allowed
- [x] On one handheld: two short files from Steam to playing, with Wi-Fi off once *(the Nova, from the real Steam, below. The press itself was tried in the test App: it is for all 18 files)*

## Comments

### 2026-12-28: the code, before any handheld

Every ticked item is proved by JVM tests alone. **No page, question or notification of this ticket was seen on a device, nothing was downloaded from Steam, and neither script below was ever run.**

**What was built**

- **`CutsceneDownload`** (core): one original from Steam, on a thread of its own beside the converter. It is planned, checked and waited for by the parts of the game's download: `DepotPlan.original`, `DepotDownloader`, and `DepotRounds`, which was the loop inside `GameDownload.run`
- **`CutsceneConversion`** (core): the originals that aren't there come one at a time, if the Player said yes to that (`from steam` in `files/cutscene-conversion.txt`). There are never more than two originals beside those that the Player had, or that failed and stay
- **`CutscenesPage`** (core): Smaller in each quality among the choices, its question, and the space for the whole way
- **`DepotDownloader`** writes each piece through its device: beside the conversion that is under the lock of all its changes, since a move of the game's files counts them. The game's download writes as before
- **The App:** `ConversionService` asks before a metered connection (`Metered.What.CUTSCENES`), and the page has a second line for the download, and "Go to Steam" when Steam ended the sign-in
- **The test App's own Steam** reads large files in pieces, and can be out of reach (`files/steam-stand-in-offline`)

**Tests,** all at seam 1 with real files and a Steam of the tests' own, the download on its own thread as on the device: `SmallerFromSteamTest`, and new ones in `CutscenesPageTest`.

**Claims, each with the test that tries to break it**

- An original is never gone before every cutscene of its file is there, checked and noted, and nothing half downloaded is taken for whole: `cutShortAnywhereItGoesOnWhereItWas` (the process ended before each operation on a file or record and at each piece, on both threads; more than 50 cuts)
- Never more originals than allowed, and the space is looked at before each: `theRoomThatIsAskedForIsEnoughForAll` (all 106 cutscenes, with the real sizes, on just the room that the page asks for), `theNextIsDownloadedMeanwhileWhereThereIsRoomForTwo`, `withoutRoomForOneNothingIsDownloaded`, `whatFitsIsDoneBeforeItSaysThatTheRestDoesNot`, `anOriginalThatStaysIsCountedInTheRoom`, `originalsThatAreThereAreUsedAndOnlyTheRestIsDownloaded`
- Nothing is downloaded or converted while the game runs: `nothingChangesWhileTheGameRuns` (Play at each piece in turn, with others on their way: none is written). That Play works at once is unchecked, as in 83: it can wait for one piece of 1 MB to be written
- An update downloads nothing without a press, and "Make smaller" fetches nothing: `withoutThatPressNothingIsDownloaded`
- Repair fetches no original for them, and leaves the part of one that is to come: `aRepairLeavesThePartOfOneThatIsToCome`, and 83's
- A move in the middle: `aMoveInTheMiddleGoesOnInTheNewPlace`

**For tickets 85 to 87: helpers to use**

- `CutsceneConversion.begin(records, downloads, choice, fromSteam)`; `beginAfterDownload(records, fromSteam)` where the game's download isn't over and takes the choice itself: that is setup's case (85). Without `fromSteam` only what is there is made: "I'll send them from my PC" (87) is that
- `ConversionService.begin(context, change, fromSteam)` does either. The service can be started at once: it waits while a download runs, and ends quietly while the game isn't whole
- `CutscenesPage.inSetup` leaves Smaller out by its last component, `smallerToo`: 85 turns it on. `toDownload(change)`, `tooLittle`, `question` and `makesSmaller` count the originals to come
- `CutsceneConversion.neededWithDownload(there, level)`: the room for the whole way. `Cutscenes.toDownload()`: the files whose originals have to come
- `Progress.downloading()`: the download in a line, or why there is none any more. `Progress.stage() == DOWNLOADING` when nothing is there to make one from
- `DepotRounds.run`, `DepotPlan.original`: a single original for whatever else needs one (86, a damaged one)
- Tests: `CutsceneConversionTest.World` is a class of its own now, with a Steam, an account and a metered connection; `SmallerFromSteamTest.World(files that are left to do)` has the others made already, and a storage of a given size; `FakeDepot.withEnglish()`

**For 85:** in setup the question about a metered connection comes with the game's download, and counts only that. For "once, with the whole amount" it has to count the cutscenes too, and its yes be handed on (`CutsceneConversion.meteredYes(records).keepYes()`). The same is true here over a repair that isn't over.

**For 86:** a smaller one that is damaged after all are done is not looked for: the record says "done" until something begins it anew.

**To try "Make smaller" over a few originals only,** as 83's script did: the page now offers it when all English originals are there, else Smaller with the download of the rest. Without the download: `cutscenes=smaller:good` and `state=DONE` in `files/game-download.txt`, and no `files/cutscene-conversion.txt`; the App then goes on by itself.

**Release notes**

- No new permission, and the same Steam servers as the game's download. New lines in `files/cutscene-conversion.txt`
- New failures end closed: without room, a sign-in or a connection the originals that are there are made smaller first, then it says why it stopped, and the parts stay
- An update of WhiteRecomp can't be installed meanwhile, as with a download

**Decided without asking**

- With all English originals there, "Make smaller" stays the one way to Smaller; with a part of them or none, Smaller stands among the choices. Never both
- With Japanese voices Smaller isn't among the choices, and the sentence that it is there for English only stands there, as before
- A part that is there already comes first, then the story's order, as far as there is room
- A low battery keeps the next download from beginning; one under way comes to its end
- Without a Build that can make them, nothing is downloaded
- A no to a metered connection takes the choice back while nothing has changed yet. Later it pauses everything, the making too. Unanswered, what is there is made meanwhile
- After 40 tries in a row without a connection, about 20 minutes and more, it stops and says so, as the game's download does
- An original whose cutscene failed twice stays and takes its room; the others go on around it

**Open decisions (owner)**

- **The new words,** once there are pictures: Smaller's two rows, the question "Get the English cutscenes smaller?", too little space, and the line about the download. The sentences that the owner has seen are as they were

**The tries on a handheld,** one script in this ticket's worktree (`.tmp/try-84.sh`, not in git, never run; its header says more):

- **`build`, `standin`, `gone`:** about 5 minutes on either handheld that has a Build with ticket 81's hook, without the real Steam and without a game. The test App gets a Steam that is a folder with `z020_us` and `z022_us` from the PC's copy, the real App's game library, and the two files of the game that the converter reads; the other 16 files count as made. The page, the question, no connection, the download beside the making, the sign-in gone and back, the App ended in the middle, both MP4s
- **`real`, `back`:** the last item, from the real Steam. It downloads `z020_us` (45,844,572 bytes) and `z022_us` (149,432,204), 195 MB in all, and Steam's list of the game's files. On the Nova, which by the notes is signed in to the owner's account since 2026-12-23; the script looks first and doesn't sign in. The owner agreed to that on 2026-12-28, by the orchestrator's word. No Saves tab, and it refuses with the Sync on
  - **How it ends after the second file:** the page's press is for all 18, so it isn't used. The record is written as the press leaves it, with the other 16 files given up; after the two the App says that it is done. Then the script takes the record away and puts the choice back, without which nothing is downloaded
  - **The hard stop:** a watcher on the handheld, which needs no adb, adds up twice a second what came over Wi-Fi. Above 230 MB, at a part of any other file, or after 10 minutes it does the same at once. The script shows first that it counts. Between two looks some megabytes more can come
- **A metered connection** is in neither: only the JVM tests have it

### 2026-12-29: the Nova

All by `.tmp/try-84.sh`, whose header has the steps. `saves-state.sh compare` said "as it was" before and after.

**The test App, with a folder as its Steam** (`standin`, `limit`, `metered`; `z020_us` and `z022_us` from the PC's copy, the other 16 files made up as done)

- The page with both sizes, the question, and too little room: with nothing there Good asks for 18 GB, and the Nova has 12
- Steam out of reach at the press: the page says so, and it went on by itself within 30 s
- `z022` came while `z020` was being made. The App ended in the middle of it, with 25 MB there: opened again, it went on from those
- Without the sign-in the page says so, with "Go to Steam", and the part stayed; with it again, the opened App did the rest by itself
- **A metered connection** (the Nova's Wi-Fi marked as one, over adb, and unmarked afterwards): the question names 196 MB, which is both files. "Not now" took the choice back to None with nothing downloaded; a yes was kept, and the download began

**The real Steam** (`real`, once): the two files that the owner agreed to, and no others

| | |
|---|---|
| From the App's opening to `z020_us` there | 10 s, the connection and Steam's list 7 of them |
| Wi-Fi off for 40 s, with 3 MB of `z022_us` there | nothing of it changed, and `z020_us` was made meanwhile |
| Wi-Fi again | it went on by itself; all was there 122 s after the beginning |
| What came over Wi-Fi, for 195 MB of files | 209 MB, 3 of them the script's own |
| The MP4s | 14,788,123 and 70,324,140 bytes, each with the SHA-256 that was noted, and as large as those made from the PC's copy |
| In the game | `z022_us`'s played under the name of the cutscene that a new game opens (a peek) |

- The hard stop wasn't needed. Before, it was tried with a limit of 2 MB: it ended the App and put the records back
- Afterwards the cutscenes, the records and `ff13.cfg` are as they were

**Mended after the pictures:** the download's line had two units ("25 MB of 0.2 GB"), and says "25 of 150 MB" now (`theDownloadIsSaidInOneUnit`).

**What went wrong on the way**

- The script's list of the 16 other files had Windows' line ends, so that the App knew none of the names. With the real Steam it would have begun with `z002_us`, until the hard stop. Found in the test App; the record is checked by its form now, and was tried there first
- My first run of `metered` was cut short and left the Nova's Wi-Fi marked as metered for some hours, until the next look. It is as it was
- `gone` uninstalled the test App, which had been on the Nova before this ticket, with whatever was in its folders. It is installed again, and empty

**For ticket 81's table:** Good made 522 and 767 KB a second of film of these two, where the table says 640.

**Not seen on a device:** a game, a low battery or a move during a download, too little room in the middle, a sign-in that Steam itself ended.

**Open decisions (owner):** the new words, from the pictures `84-*.png`: the page, the question, too little space, waiting for Steam, at work, signed out, the metered question.
