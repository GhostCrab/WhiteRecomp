# 87: The PC program sends finished cutscenes

**What to build:** A Player who ran Upstream's Convert Movies on their PC sends the finished cutscenes to the handheld with the program of ticket 67. They play, and nothing is downloaded from Steam.

**Stories:** 41, 46, 47, 49 to 51

**Blocked by:** 67 (The PC program), 80 (MP4 cutscenes play on both handhelds), 82 (Original or None, by language)

**Blocks:** 88 (The PC program converts them)

**Status:** resolved

- [x] The program finds the game on the PC and lists the finished English cutscenes there with their size, and says that their quality is Upstream's *(`PcSenderCutscenesTest`; the owner's own folder: `z000_us`, 131.8 MB; the sentence is in `87-pc-program.png`)*
- [x] What a conversion that was cut short left behind isn't offered, nor an MP4 that is not whole *(`itListsWhatIsFinishedAndNothingThatAConversionLeft`; the owner's folder has such leftovers of `z002`, and they aren't listed)*
- [x] It sends them with ticket 67's connection: the same code, checks, going on after a break, progress on both sides *(on the Nova over Wi-Fi, both sides pictured; the notification is unseen)*
- [x] It makes the index from the originals and sends it along. An original that Upstream's launcher discarded has its index beside it already *(`fromADiscardedOriginalItSendsTheIndexThatIsBesideIt`. The App compares it with its own and keeps its own: Comments)*
- [x] The App says which cutscenes it still needs, and only those are sent *(`theAppSaysWhatItNeedsAndOnlyThat`, `itSendsWhatIsNeededAndChangesNothingOnThePc`)*
- [x] The App takes only the names of the game's own English cutscenes and their index, only into their own place, whatever path is sent, never more than was announced. Each is checked as one of its own before it is used *(`PcCutscenesTest`; "For the security review" below)*
- [x] "I'll send them from my PC" stands beside Smaller, on the page and in setup. Nothing is downloaded then, and Home says that the cutscenes are awaited. The choice can be taken back, and what has arrived stays *(the choice, the page's words and what it changes by JVM tests; `CutscenesLineTest.thoseThatAPcSendsAreAwaited` for Home, in the row that ticket 85 built. The page and Home seen on the Nova; setup's step is unseen)*
- [x] Cutscenes sent over originals that are there: the original goes once everything of its file has arrived and is checked *(JVM: `whatIsSentIsInItsPlaceAndItsOriginalGoesWithTheLast`, `endedAnywhereNoOriginalIsGoneTooEarlyAndNothingHalfIsTaken`)*
- [x] The game's folder on the PC is only read *(names, sizes and times before and after, made-up and the owner's)*
- [x] A security review of what the App newly accepts, by itself, before it is merged *(2026-12-29, by another agent beside the merge into `cutscenes`: nothing that had to be mended first; "After the security review" below)*
- [x] JVM tests for the App's side: a wrong name, a path that leads elsewhere, a missing or wrong index, too few frames, a break. A test of the program against the App's side on the PC *(`PcCutscenesTest`, `PcSenderCutscenesTest`)*
- [x] On one handheld: one file with several cutscenes from the PC to playing, with a break. The owner gets pictures of the program's page and of the App's *(the Nova, below; the pictures are the run's `screenshots/87-*.png`)*

## Comments

### 2026-12-28: the code, before any handheld

Every ticked item is proved by JVM tests, by the program run on this PC, or by the built APK alone. **No page, question or notification of it was seen on a device, and the script for that was never run.**

**What was built**

- **`PcCutscenes`** (core): what this game still needs, what of an offer is taken, and each one checked, noted and put in its place by ticket 83's `SmallerCutscenes`; an original goes with the last of its file
- **`PcReceiver`**: a second kind of session over the same handshake and frames (`PcWire`, kind 2). What the two kinds share is `Session`; that of the Mods does what it did
- **The choice** `from-pc` (`CutsceneChoice.fromPc`) in the download's record, its row, question and sentences (`CutscenesPage`), and "Receive from a PC" in the Cutscenes tab: ticket 67's page, which takes both kinds from either tab
- **`ImportService`** stands by such a transfer as by one of Mods, but a game can be started at any time: the transfer stands while it runs, and says so on the PC
- **The program:** a page "Cutscenes" beside "Mods" (`Cutscenes.cs`, `Window.cs`), `--cutscenes --game --files` without the window. A thread of its own reads what the App says, for Mods too

**Tried on this PC with real MP4s** (Upstream's converter from the owner's originals, by copies of the tools, all in RUN/trial): `z010_us` whole (3 cutscenes) and four more, 593 MB, into a scratch folder over 127.0.0.1. The program was closed 0.9 s after it began, and the next time went on: one cutscene was there already, six came in 5 s, and `z010_us`'s made-up original was a stand-in afterwards.

**Claims, each with the test that tries to break it** (`PcCutscenesTest` unless named)

- What comes from a PC lands only under the names of the game's own English cutscenes, in their own place: `onlyTheNamesOfTheGamesOwnEnglishCutscenesAreTaken` (15 names, 4 names of indexes, one file twice), `aMissingOrAnotherIndexIsRefused`; and never more than announced: `noMoreThanWasAnnouncedIsWrittenAndNoMoreCanBeAnnounced`
- An original is never gone too early, and nothing half received is taken for whole: `endedAnywhereNoOriginalIsGoneTooEarlyAndNothingHalfIsTaken` (the process ended before each operation on a file, and gone on with), `aTransferThatBrokeOffGoesOnWhereItWasAfterEitherSideWasClosed` (7 places), `anotherSumIsNotKeptAndItMayComeAgain`, `oneThatIsNotAsItsOriginalIsRefusedAndTheOthersGoOn`, `oneThatCameWholeIsTakenByTheNextTransferWhateverItSends`
- Nothing is received or deleted while the game runs: `whileTheGameRunsNothingIsWrittenAndItGoesOnAfterwards`, `aGameThatStartsAtTheLastMomentKeepsTheOriginalUntilItEnds`, `PcSenderCutscenesTest.aGameOnTheHandheldIsWaitedForAndSaidSo`. On the device it is looked twice a second whether one runs, so that up to half a second of data can still be written after Play, into `received` and nowhere else. That Play works at once is read in the code, unchecked: it waits for one rename or one stand-in at most
- Nothing without the Player's press: `withoutTheChoiceNothingIsToldOrTaken`; a record of today reads as before: `CutsceneChangeTest.anOlderRecordMeansWhatItDid`, `CutscenesPageTest.theRecordKeepsThatTheyAreAwaited`
- Nothing is downloaded for them, by a repair neither, and no original goes by the choice alone: `CutsceneChangeTest.awaitedFromAPcNothingIsDownloadedAndNoOriginalGoes`; the choice taken back: `takingThatBackLeavesWhatHasCome`
- The space is looked at before all and before each: `theRoomIsLookedAtBeforeAnythingComesAndBeforeEach`
- On the PC the game's folder is only read, and nothing is left behind: `PcSenderCutscenesTest.itSendsWhatIsNeededAndChangesNothingOnThePc`. The program opens no file for writing anywhere
- Seventeen faults put into copies of the code: fourteen made a test fail. One hung its test, which now ends and fails; one showed that an arrival cut off before its place was only taken when it was sent again, and has its own test now. Taking out one of the two limits on a cutscene's bytes alone changes nothing: the other holds

### For the security review

What the App newly accepts, only from a peer that has proved ticket 67's code (its handshake, frames, limits before the proof and count of wrong codes are untouched, and `PcReceiverTest` passes unchanged but for the number of an unknown kind):

| Accepted | Checked where | Test |
|---|---|---|
| Kind 2 in the hello | `PcReceiver.serve`: only after the code; then `PcCutscenes`' constructor: a game is there, and the Player's choice is "from my PC" or Smaller | `withoutTheChoiceNothingIsToldOrTaken`, `besideOtherWorkNothingIsTaken` |
| An offer, 64 KB at most | `PcWire.MOST_CUTSCENES`, `PcCutscenes.offer`: at most 18 files, each once; nothing may be left over | `onlyTheNames...` |
| Names of MP4s and indexes, 100 bytes at most | `offer`: looked up, letter for letter, among the App's own names of what is still missing. **No path is ever built from them:** `Cutscene.name()` gives it | `onlyTheNames...` |
| An index, 4 KB at most | `offer`: has to equal `CutsceneIndex.text(file)`; then it is thrown away and never written | `aMissingOrAnotherIndexIsRefused` |
| A size | `offer`: above 0, and at most twice what the cutscene takes in its original; then the room | `noMoreThanWasAnnounced...`, `theRoomIsLookedAt...` |
| Which one comes, and its SHA-256 | `PcCutscenes.begin`: one of this offer that isn't there yet; the sum in hex names the part (`PcInbox`) | `noMoreThanWasAnnounced...`, `aPartOfAnotherContentDoesntStay` |
| Its bytes | `PcReceiver.Session.pieces` and `PcInbox.Arriving.write`: never more than announced; into `white_data/movie/received/cutscenes/part` alone | `noMoreThanWasAnnounced...` |
| The MP4 itself | the sum, then `SmallerCutscenes.check` with `Mp4`, ticket 83's reader, which now reads what came over a network: pictures, size, speed, sound, every entry within the file. The Runtime and Android's decoder play it later, as they play whatever lies there | `oneThatIsNotAsItsOriginal...`, `Mp4Test` |
| A word for its quality | only one of `SmallerLevel`'s, else "found" | `anotherOfferMayFollow...` |
| Signs of life from the PC | ignored; without them, or data, for 30 s the connection ends | the same |

What it tells such a peer: the wanted quality and the names of the missing cutscenes, and in words why it waits or refuses.

**Unsure of:** a peer with the code can send well-formed MP4s with other pictures, and originals go for them: the code is what is relied on, as with Mods. One that has it can also hold the transfer open for hours with signs of life; Cancel ends that, and a game starts all the same.

### For ticket 88: helpers to use

- **The wire is ready for it:** after its last cutscene the program may make another offer, of what it has converted meanwhile (`anotherOfferMayFollowAndAPcThatIsStillMakingOneIsWaitedFor`). While it has nothing to send it writes `Working` every few seconds, or the App ends the connection after 30 s. FILEOK 1 means checked and in its place: the PC's copy may go
- `Transfer.Send(List<Mod>, out bool)` in `Send.cs` reads what is needed; `Offered` sends one offer. Its `Quality` is "found": 88 gives the level's word there, and the App notes it. The App's first line, `quality WORD`, is the level chosen on the handheld, or `any` with "I'll send them from my PC", which has none: where a Player picks it then is 88's to settle
- `Cutscenes.Game`, `Cutscenes.Finished` and `Mp4.Whole` in `Cutscenes.cs`: the game, what is finished, and whether an MP4 is whole. `Finished` lists only files with a finished one: 88 needs all of `Scenes` too
- `Launcher.Find` for the tools' folder
- While the transfer is open the App starts no Build, download or import. For hours of converting, a connection for each cutscene may be better: the App keeps listening while its page is open
- Tests: `CutsceneHandheld` (a handheld that waits), `PcClient.needs`, `offerCutscenes` and `cutscene`, `ModSender` (the program built and run), `PcSenderCutscenesTest.original` (a sparse file with the real places)
- RUN/trial/87-pc-game: a game folder with real MP4s, `z010_us` whole

**For tickets 85 and 86**

- Home's row (`CutscenesLine`) says how many have come from the PC, and in setup the row for it stands among 85's choices: "Download" does the rest
- `CutsceneChoice.wantsSmaller()`: made here or sent. `fromPc` and `smaller` exclude each other
- None and Original leave the MP4s that have come where they are and playing: taking them away is 86's
- After a reinstall over smaller ones on a card the App takes them for made here (`asChoice`), so that "Go on" would offer the download of the rest

**Release notes**

- No new permission. The same port as for Mods, under the same rules, takes one more kind of thing
- New: `white_data/movie/received/cutscenes` while something is on its way, and `from-pc` in `files/game-download.txt`, which an App before this reads as none: it would fetch and delete nothing
- An older App refuses the program's cutscenes in words, and an older program goes on sending Mods to this App
- New failures end closed: what isn't taken is deleted, the original stays and plays
- An update of WhiteRecomp can't be installed during a transfer, as with Mods

**Decided without asking**

- The index that comes along is compared and not kept: since ticket 82 the App has the numbers of all of them. It shows whether the PC has the same edition of the game
- With another choice (Original, None) nothing is taken, and the program says where to choose. Else a PC could cost originals that the Player wants
- The choice is taken back by picking another one. What has come stays and plays, with None too
- A game stops the transfer where it stands, for hours if need be, and the connection stays. A Build, a download, a move or an import can't begin meanwhile, as with Mods
- The row is there with English voices only
- What is on its way lies in the game's movie folder, so that putting a cutscene in its place is a rename on any storage, and a move of the game takes it along
- A part that a download from Steam left of an original goes with that original's last cutscene
- All that is finished is ticked in the window; it shows the game's files, not each of the 106

**Open decisions (owner)**

- The words of the row, the question, the page and the program's window, once there are pictures of the App's
- The program is still called "WhiteRecomp Mod Sender", though it sends cutscenes too

**The try on the Nova,** one script in this ticket's worktree (`.tmp/try-87.sh`, not in git, never run; its header says more): `push` (`z010_us`'s original from the PC's copy, 605 MB, so that it is seen to go), `send` (this App; the page, the question, the code; the program closed in the middle, sent again, Play in the middle of that; about 4 minutes), `play` (a cutscene from the middle of a file, a peek), `back`.

**Left:** that try with its pictures (done on 2026-12-29, below).

### 2026-12-29: after the security review

It found nothing that had to be mended before the merge, two "should" and five "may". Each test named here was seen to fail without its mend.

1. **Mended: a PC that has the code and reads nothing any more outlasted a Cancel,** with Mods too. A cancelled connection is closed after 3 s if it is still open: `PcCutscenesTest.aPcThatReadsNothingDoesntOutlastACancel`, `PcReceiverTest.aPcThatReadsNothingDoesntOutlastACancel`. The reviewer saw it hold on Linux alone; with nothing unread it holds on Windows as well. Asked for a Cancel again and again, as the service does, the App still says its last words: `cancelledTwiceThePcIsStillToldSo`. Unseen on a handheld
2. **Mended: an MP4 of tiny boxes kept the reader busy for minutes.** More than 1,000 boxes round the index are refused: `Mp4Test.oneMadeOfTinyBoxesIsNotReadToItsEnd`. For one made here too, which has four
3. **Mended: the program kept whatever an App said without being asked,** with Mods too. It hangs up at more than 8 frames: `PcSenderCutscenesTest.aHandheldThatSaysMoreThanWasAskedIsLeft`
4. **Stays: the port is open and the code good while a game holds the transfer.** Closing it then would cost the going on: after the game the page is there again with the same code, so that a break is followed by "Send" alone, or by the program itself (88's hours of converting). A new code would have to be typed on the PC each time. What it leaves a stranger in the home network is to end the listening with five wrong codes, or to keep it busy: both are possible whenever the page is open, neither touches the transfer that runs, and trying codes against a recording takes hundreds of GPU-years by the review's own reckoning
5. **Mended: a move of the game that ended just before the transfer had its turn** left the old folder's path. The folder is looked up again after the turn, and the cutscenes go into the new one: `aGameThatWasMovedJustBeforeGetsThemInItsNewPlace`. Mods don't share this: they lie in the App's own folder and are used where they are
6. **Meant, and said now in `ModTurn.whyNotReceive`:** the Mods' set may be made while cutscenes come, since a game needs it before it starts. It can't hurt a cutscene that arrives: it reads the game's data and writes into the App's own folder. They share the room alone, which is looked at before each cutscene, and a full storage refuses that one with what is there kept
7. **Doesn't hold: the end of one session can't cancel the next one.** The `cancel()` in the beat is `TimerTask`'s own and ends that beat, not the receiver's. It says `this.cancel()` now, so that nobody reads it otherwise, and `theEndOfOneConnectionLeavesTheNextAlone` fails if it is made the receiver's

### 2026-12-29: the Nova

The real App and game, `.tmp/try-87.sh` in all its steps, with the program's own window. Sent over Wi-Fi: `z010_us` whole (3 cutscenes, over its original), 3 of `z016_us` and `z020_us`, 593 MB.

- **From the choice to playing:** the page, the question, "Wait for my PC", nothing deleted by it; the code; seven MP4s, each with the SHA-256 that was noted and the PC's; `z010_us`'s original gone with its last cutscene, the stand-ins with their index, `XRC_MOVIES=mp4`, nothing left in `received`
- **A break:** the program closed after 46 MB, with one cutscene there. The page said so and kept its code; sent again, that one was "on the handheld already"
- **A game in the middle:** Play pressed while the third came. The game took input after 4 s, nothing in the movie folder changed while it ran, and the program said "The handheld waits: the game is running". After the game it went on by itself and ended well
- **In play:** a new game's first cutscene (`z016_us`'s second) played from the MP4 that had come, 6,480 frames by the Runtime's log (a peek of 8 s)
- **Afterwards:** `saves-state.sh compare` "as it was", the cutscenes, the records and `ff13.cfg` as before, the PC's game folder too. The App on the Nova is this ticket's

**Mended after the pictures:** "Receive from a PC" lay below the choices, off the Nova's screen, and stands above them now; Home said "Cutscenes" twice, and says "7 of 106 have come from your PC."

**Not measured:** the speed. **Not seen on a device:** the notification, the screen off and a low battery during such a transfer (Mods' were seen, ticket 67, by the same service), too little room, Cancel with a PC that reads nothing, setup's step.

**For the owner:** the words, from the pictures: `87-page`, `87-question`, `87-chosen`, `87-receive`, `87-receiving`, `87-broken-off`, `87-home-awaited`, `87-home-after`, and of the program `87-pc-program`, `-sending`, `-waits`, `-done`.
