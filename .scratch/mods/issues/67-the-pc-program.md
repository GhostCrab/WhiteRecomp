# 67: The PC program that finds and sends Mods

**What to build:** A small program for Windows that finds the Mods which Upstream's launcher has finished, and sends them to the App over the home network. The Player types an address and a code, ticks what to send, and can walk away.

**Stories:** 40 to 46, 49

**Blocked by:** 66 (HD Models+ and Body Sculpting)

**Status:** resolved

- [ ] One file that runs on Windows 10 and 11 without an install, without administrator rights and without developer mode on the handheld -- waits for the owner: 49 KB, one file, run without an install or administrator rights on the PC (Windows 11); Windows 10 is unseen
- [x] It finds the launcher's data folder by the launcher's own rules, or lets the Player pick it, and lists the finished Mods with their size. It changes nothing on the PC -- `PcSenderTest`: `itListsWhatIsFinished`, `itFindsTheDataFolderByTheLaunchersRules`, `itSendsWhatIsTickedAndChangesNothingOnThePc`; the rule for `%LOCALAPPDATA%\ff13-launcher` is unchecked
- [x] The App's "Receive from a PC" shows an address and a code that is new each time, and listens only while that page is open or a transfer runs -- `PcReceiverTest`; on the Thor Max, screen off: nothing answered, and a new code after waking
- [x] The program calls the App, so that Windows asks for no exception. It also looks for the App in the network by itself; where that doesn't work, the address is typed -- it only calls (`Send.cs`); no firewall rule was made for it on this PC; it found the Thor Max over Wi-Fi by itself (round 3)
- [ ] It works over Wi-Fi, and over a USB cable with the handheld's connection shared. Both are tried, with their speeds in Comments -- waits for the owner: Wi-Fi 24 to 40 MB/s; the USB cable is theirs to try (steps below)
- [x] Without the right code nothing is taken and nothing told. After a few wrong ones the App stops listening -- `PcReceiverTest` (PC)
- [x] The App takes only the kinds of files that these Mods have, only into their own place, whatever path is sent, and never more than was announced -- `PcReceiverTest` (PC)
- [x] Each file is checked by size and SHA-256. A transfer that broke off goes on where it was, after either side was closed too -- `PcReceiverTest`, `PcSenderTest`; on the Thor Max both breaks went on where they were
- [x] The space is checked before it begins. Both sides show how far it is, and the handheld goes on with the screen off -- `PcReceiverTest.theRoomIsCheckedBeforeAnythingComes`; on the Thor Max the page, the notification and the window show it, and it went on with the screen off
- [x] Afterwards the Mod is ready on the Mods page, as if it had been picked as a folder -- on the Thor Max: on, `ff13.cfg` names it, the Runtime's log reads its files
- [x] JVM tests for the App's side: a wrong code, a wrong checksum, a path that leads elsewhere, too much data, a break. A test of the program against the App's side on the PC -- `PcReceiverTest`, `PcSenderTest`
- [x] HD Textures whole to the Thor Max, broken off once by Wi-Fi off and once by closing the program -- see "On the Thor Max"
- [x] The program holds nothing of Upstream's code and nothing of a mod's or the game's. Its source and how to build it are in the repo; publishing it is the owner's decision -- `whiterecomp-android/mod-sender/`
- [x] A security review of the App's listening side -- nothing to be mended, five "may", all mended
- [ ] The owner sends one Mod themselves, by the page's words alone

## Comments

### Built and tried on the PC, before any handheld (2026-12-24)

**Parts.** App's side in the core: `PcWire` (handshake, frames), `PcMod` (the files each Mod may hold), `PcInbox` (what has arrived), `PcReceiver` (listener, session, adding through `ModImport` over `ModSource.folder`, so the same recognizers, checks and going on as a picked folder; HD Textures are moved into place). In the App: `ReceiveSection` (the row "Receive from a PC" on the Mods page, a plain view), `PcLink` (addresses, the device), `ImportService` (a transfer is one of its runs: notification, wake lock, Cancel, battery pause, nothing else starts beside it). The program: `whiterecomp-android/mod-sender/`, C# for the compiler in `%WINDIR%\Microsoft.NET\Framework64\v4.0.30319` (C# 5; the PC also has Go, .NET and Rust, whose exe would be larger or need a runtime). One exe of about 40 KB; `build.cmd` builds it; `scripts/check.sh` and CI build and try it through `core`'s tests (skipped where that compiler is missing).

**SmartScreen:** unsigned, so a copy downloaded from the internet gets "Windows protected your PC" ("More info", "Run anyway"); a copy built or copied locally doesn't. An antivirus may also look twice at it: it calls 254 addresses to find the handheld. Not seen: Windows 10, another PC's SmartScreen.

**Permissions.** The App needs nothing new: INTERNET covers a listening socket at target SDK 36, and nothing is multicast. A Player is asked nothing. From target SDK 37 (Android 17) the permission ACCESS_LOCAL_NETWORK ("Nearby devices") is needed (`docs/android-constraints.md`). The program only calls, never listens, so Windows has no reason to ask about its firewall (unseen: the tests stayed on 127.0.0.1).

**Claims, each with its test** (`PcReceiverTest` unless named)

- Nothing taken or told without the code; few tries: `aWrongCodeTakesAndTellsNothing`, `afterFiveWrongCodesItListensNoLonger`, `aFrameWithoutTheHandshakeIsNothing`, `theCodeNeverGoesOverTheWire`, `aCodeIsNewEachTimeAndReadAsTyped`.
- Nothing it doesn't know: `anotherVersionOrKindIsRefusedInWords`, `aPathThatLeadsElsewhereIsNotTaken`, `twoNamesThatOnlyDifferInCaseAreNotTaken`.
- Nothing outside its place, nor more than announced: the same, `noMoreThanWasAnnouncedIsWritten`, `announcedSizesAreLimited`.
- Changed or repeated on the way: `aByteChangedOnTheWayEndsItAndNothingOfItIsTaken`, `aFrameSentTwiceIsNotTakenTwice`, `aWrongSumIsNotKeptAndTheFileMayComeAgain`.
- Listens only while the page is open or a transfer runs: `itListensOnlyWhileThePageIsOpenOrATransferRuns` (the core's half; that the page tells it on leaving and on going out of sight is unchecked until the handheld).
- A silent or slow peer: `aSilentPeerIsDroppedAndTheNextIsServed`, `aPeerThatDribblesIsDroppedAtTheHandshakesEnd`, `aPeerThatStopsInTheMiddleIsDroppedAfterAWhile`.
- Cut off at any moment, never in use, never whole; goes on: `aTransferThatBrokeOffGoesOnWhereItWasAfterEitherSideWasClosed` (7 places), `aRecordCutOffIsNotTrustedAndTheFileComesAgain`, `anAddingThatIsCutOffIsNeverInUseAndNeedsNothingSentAgain`, `theNextModOfAKindKeepsTheOldOneUntilItIsWhole`, `whatOnlyThePcNowHasIsWhatIsAdded`, `PcSenderTest.closingTheProgramBreaksOffAndGoingOnSendsOnlyTheRest`, `cancelledOnTheHandheldItIsToldAndGoesOnTheNextTime`; HD Textures' move itself is `HdTexturesTest`'s.
- The game's files are only read: `severalModsGoInOneConnectionAndTheLargeOneIsMovedNotCopied`.
- Beside other work, room, battery: `besideOtherWorkNothingIsReceived`, `theRoomIsCheckedBeforeAnythingComes`, `aLowBatteryPausesAndGoesOn`; that a game, a Build and the rest wait for a transfer goes through `ImportService.running()` (`ModTurnTest`; the App's wiring unchecked).
- Unchecked: a power cut while a file is written (the SHA-256 at its end is what catches it); a full storage in the middle.

The tests passed when first run, so six safeguards were broken one at a time (frame MAC, SHA-256, the list of names, the count of tries, the handshake's deadline, the room) and the closing after a transfer: each made a test fail, after the deadline's test was tightened.

### For the security review

**Relied on**

- The code: 10 letters of 32 (50 bits), `SecureRandom`, new each time it starts listening, never on the wire. K = PBKDF2-HMAC-SHA256(code, both sides' 32 random bytes, 200,000). Both prove K by HMAC over the whole hello and answer, the PC first. Frames are HMAC'd with a key per direction over a counter, type, length and payload (`PcWire`'s comment).
- A recording of a handshake, or a false App that takes the PC's proof, allows codes to be tried offline: 2^50 codes x 2^18.6 hashes each. That is why the code is this long and no password-authenticated exchange was built (neither Java nor the .NET Framework has one, and building one would be inventing). The code is worth nothing once the page is closed.
- **Not encrypted:** what goes over is the Player's own textures and models, their names, sizes and sums. Nobody gets in by reading them; changing them is what the MACs stop. Encrypting would add AES with the .NET Framework's parts (no AES-GCM there), for no secret.
- Names: only those of `PcMod.name`, stored in the App's spelling; partial files are named by their sum, never by the peer's name.
- Limits: 38 and 32 bytes before the proof (nothing else allocated), 15 s for the whole handshake, at most 8 callers in the handshake side by side, 30 s of silence after it, one proved session at a time, offer at most 4 MiB, 20,000 files a Mod, 8 GB a file, 64 GB in all, 1 MiB a data frame. Peers outside private, link-local and loopback addresses are closed unanswered. 5 wrong codes end the listening.

**Unsure of**

- A stranger that opens more than 8 connections within the fraction of a second that the PC's handshake takes can still push it out; silent ones no longer can. A stranger can also lock the listening with 5 wrong codes, as the ticket asks.
- Who finds the port learns that a WhiteRecomp waits there (the answer to the hello), nothing else.
- A VPN that routes private addresses reaches it like a home network.
- The custom protocol as a whole: TLS-PSK is in neither Java's nor Android's own library in a usable form, so it wasn't an option without a new dependency.
- The imports' own parsers (`ModKind`s) now also read what came over the network, though only from one who has the code.

**Decided without asking**

- C#, the .NET Framework's compiler; the source under `whiterecomp-android/mod-sender/`.
- Finding the handheld: the PC calls every address beside its own (/24, private ones) on port 47813 (to 47817): no broadcast and no listening, so no firewall question. The App shows a port only where it isn't 47813.
- What arrives lies in `Mods/received/` until added; a broken-off transfer is kept until it is sent again, added, or deleted on the page ("Delete what arrived").
- A Mod whose adding the App refuses (another version of the game) stays there too, so that only what changed is sent again.
- "A file that is there already isn't sent again" holds for what has arrived and isn't added yet; a Mod that is added is sent whole again.
- The launcher's markers go without their `zip=`, `zip_path=`, `archive=`, `archive_path=` lines (paths of the PC).
- The program also looks for `WhiteRecomp_data` in its own folder, in Downloads and on the Desktop, after the launcher's own places; the window shows which it took.
- HD Fonts and GUI goes only as part of HD Textures' folder, as the launcher keeps it; alone it isn't listed (the ticket's Mods are the three).
- While the page waits, the screen stays on; with the App out of sight and no transfer running, it stops listening, and coming back gives a new code. A transfer that breaks off while the page is open keeps the code.
- Voice language (story 47): HD Textures' page warns after the adding, as for a picked folder; the program says nothing of it.

**Open decisions (owner)**

- The words and looks of both the page and the window are plain; the design round follows.
- Whether the program is published, and signed (SmartScreen).

**Left open for the handhelds:** the page by controller; screen off during a transfer (whether Wi-Fi slows then); Wi-Fi and USB-shared speeds; HD Textures whole, broken off by Wi-Fi off and by closing the program; the notification; a game refused during a transfer. **Left for the owner:** the last item. **Left:** the security review.

**Screenshot:** `67-pc-program-window.png` (the window, drawn without being shown).

### After the security review (2026-12-24)

The review found nothing that must be mended and five "may"; all five are mended, each with a test that fails without it.

1. Callers go through the handshake side by side (8 at most; one more ends the oldest that hasn't said a word), and one that has proved the code waits its turn: `PcReceiverTest.silentStrangersDontKeepThePcOut`, `oneProvedConnectionAtATimeAndTheNextWaitsItsTurn`. The count of wrong codes and the answer to a proof are under one lock, and nothing is answered after the listening is locked: `wrongCodesAtOnceAreAnsweredFiveTimesAtMost`.
2. Before the proof the App sends a byte and no words, and the program says its own: `PcSenderTest.wordsOfAHostThatHasProvedNothingAreNotShown`.
3. A part's bytes are given to the first file of its content alone: `PcReceiverTest.twoFilesOfOneContentGoOnAfterABreak`.
4. `PcInbox` compares names without case, as the storage does: `aFolderThatChangedOnlyInCaseKeepsWhatIsSaidToBeHere`. Looked at the rest of the import: two more places did it with case and are mended, `ModStaging` (a mod's file named as the import's record in another case would have taken its place: `HdFontsTest.aFileNamedAsTheImportsRecordInAnyCaseIsRefused`) and `HdFontsKind` (files under a second spelling of `hd_textures` were left out without a word: `aFolderSpelledInTwoWaysIsTakenWhole`). `HdTexturesKind.movable` compares with case too, and there it only makes a copy in place of a move.
5. A line that voids the name goes into the record before the file is moved into place: `aKillBetweenAFileAndItsRecordLeavesNeitherTrusted`. A file changed by hand in `received/` is still trusted by its size.

Not verified, by the review and by me: that Android reports the window as gone when the screen goes off, on which "screen off stops listening" rests.

### The look, round 3

2026-12-24, for what comes from the PC (65 to 67) and the program's window. The pattern is ticket 60's "The look, round 1". Pictures: `look3-NN-what.png` in the run's screenshots.

**What was settled**

- **The list** has a third group, "Made on your PC" (`Mod.Group.PC`): the three with "Needs your PC", and "Receive from a PC" as its last row.
- **The three pages** are one (`FromPcSection`): "1. Make it on your PC", which opens the mod's page on Nexus, and "2. Bring it here, one way or the other", with "Receive from a PC" and "Add the folder". A folder seen in "WhiteRecomp Mods" stands before the two. "Add the folder" opens Android's folder picker at once. "Not finished" speaks of the folder.
- **Moving a folder in** is asked as what it is ("Move HD Textures in?", "Move it in"), with the focus on Cancel.
- **The voices:** the warning says both ways out, making them again or choosing the other voices in the Options.
- **Sizes** have their tenth above 10 GB too ("12.5 GB"), and never say less than it is (`ModImportTest`).
- **"Receive from a PC":** the code in 40 sp and the address in 20 sp in a dark box, in two numbered steps. What arrived and isn't added is said with how to go on. While it receives, the focus is on the box, which does nothing: Android had put it on the tab "Options". B goes back to the page it was opened from.
- **What a PC sent** is no longer followed by "Your folder was moved into WhiteRecomp" (`Mods.added`, with `received`).
- **The window** has two steps: tick, then open the page on the handheld and type its code. The button says how much it sends. It looks for the handheld again every 8 seconds until one waits, and fills in the address; one that was typed stays. Sending shows the amount and the time left, by the last half minute. After the end nothing is ticked, so that the same isn't sent twice. After a wrong code that field is ready to be typed over. With no launcher, or nothing finished, it says what to do, and reads the folder again when the window comes to the front.
- **Its look** (`Look.cs`): the App's colors where Windows is dark, lighter ones where it is light, the system's own with high contrast. All is drawn at the screen's scale. The exe is one file of 48 KB.
- **The voice language** of HD Textures stands in the window's list, from the launcher's marker.
- The sentences that the program says by itself since the security review fit the window's; none was changed.

**Seen.** The window on this PC (150 %, dark; light with a copy that was told so) against the core's receiver on 127.0.0.1 and, over Wi-Fi, against the test App on the Thor Max: found by itself, 600 MB of made-up textures and two made-up models sent in about 16 seconds by the times of the pictures and then added, a wrong code, five of them, cancelled on either side, gone on with on 127.0.0.1. No firewall question came up. The program read the owner's finished models in Downloads for a list and sent nothing of them. On the Thor Max every page of this round, and those of rounds 1 and 2 (Hard Mode, the Randomizer with one group and the typing of a seed; its switch wasn't touched): nothing there had to be mended. The new pages also at the Nova's size, set on the Thor Max for a moment.

**Unseen:** "Add the folder" and the question before a move with the new words, "Not finished", the folder offered from "WhiteRecomp Mods", the USB cable, the window at another scale, on Windows 10 and with high contrast, and the notification.

**Open decisions (owner)**

- Where a Player gets the Mod Sender: the page names it and can't say from where until it is published.
- The PC may go to sleep in the middle of a long transfer. The program could keep it awake while it sends; not built, since it is no matter of looks. Until then the transfer goes on where it was when "Send" is pressed again.
- A handheld's Cancel is told on the PC as "The connection broke off" at times: the receiver's word doesn't always arrive before the end.

### On the Thor Max (2026-12-24, debug APK and program built from this branch)

HD Textures (12,469,407,499 bytes, 25 files, the folder Upstream's launcher made for the run), sent over Wi-Fi to the card with 44 GB free:

| Step | Seen |
|---|---|
| The page | Code and address shown; `--find` found the handheld |
| Play during the transfer | "A mod is being added. Wait for it to finish, then try again." No game started |
| Break 1: Wi-Fi off 45 s (the handheld turned it on again by itself) | The page said the connection broke off and what arrived is kept; sent again with the page's code, it went on from 4.1 GB |
| Break 2: the program closed | Sent again, it went on from 5.2 GB, and again from 6.5 GB |
| Screen off during the transfer | It went on; 25 MB/s, against 24 MB/s just before with the screen on. The notification read "Adding a mod", 72 % |
| The end | "HD Textures is added and on." and the notification "The mod was added"; moved in, the card holding it once (32 GB free) |
| The game started once | The Runtime's log read `filelistu`, `white_imgu`, `filelist_scru` and `white_scru` from `Mods/hd`. Nothing was loaded or saved |
| Screen off with no transfer | Nothing answered on the port; after waking, another code |
| Remove | 44 GB free again, `ff13.cfg` byte for byte as before the run |

**Speeds by Wi-Fi,** sampled from the bytes arriving on the handheld over 30 to 60 s: 40, 28, 32, 24 and 25 MB/s. The last 6.0 GB took 262 s from "on the handheld already" to the end (23 MB/s), the check of the part that was there with it. The PC read and summed the 12.5 GB before sending in 6 to 7 s (its cache was warm).

**Found by the first break, and mended.** After the Wi-Fi went off, the handheld closed the connection, and no word of it ever reached the PC: nine minutes later the program still sat on it, its connection "established", and would have until its limit of ten. Now the App sends a sign of life every 5 s while a transfer runs (also in a pause for the battery), and the program gives a connection up after 60 s in which nothing went out and nothing came. Tried again: it ended 59 s after the Wi-Fi went off and said why. `PcSenderTest.itGivesUpOnAHandheldThatStopsAnswering`, `aHandheldThatStandsAndSaysSoIsWaitedFor`. The program now also reads between two pieces what the handheld says, so a Cancel there should arrive as its own words (round 3 had seen "broke off" at times; not tried again on the handheld).

**Also mended:** an empty folder `Mods/received` stayed after an adding (`PcReceiverTest.severalModsGoInOneConnectionAndTheLargeOneIsMovedNotCopied`).

**Unseen:** Cancel on either side on the handheld with this build, the pause for a low battery, the models by this way on the Thor (round 3 sent made-up ones), a second start of the game after the Remove.

### For the owner: the USB cable

1. Connect the handheld to the PC with a USB cable that carries data.
2. On the handheld, in Android's Settings: "Network & internet", "Hotspot & tethering" (the words may differ a little), and switch on "USB tethering", which shares the handheld's connection over the cable. Windows adds a network adapter for it by itself, and the PC's internet may go through the handheld while it is on.
3. In WhiteRecomp: Settings, Mods, "Receive from a PC". The page now names a second address, the cable's, which isn't the Wi-Fi one (192.168.1.153).
4. On the PC, start the Mod Sender. If the address it filled in is the Wi-Fi one, type the cable's in its place. Type the code, tick the mod, press "Send".
5. Note how long it takes for the amount it names, then switch "USB tethering" off.

Should the program not reach the cable's address, say so: that is the open question.

### Waits for the owner

- The USB cable, with its speed.
- Sending one mod by the page's words alone.
- A look at the program on Windows 10, where there is one.
