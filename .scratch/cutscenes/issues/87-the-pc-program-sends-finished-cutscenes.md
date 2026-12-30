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

Seen on the Nova over Wi-Fi: seven cutscenes, 593 MB, with a break, a game in the middle, and one in play.

- **Names, sizes and indexes are looked up in the App's own table;** no path is built from what a PC sends. Nothing is taken without the Player's choice
- A PC with the code could send other pictures in place of the game's: the code is what is relied on, as with Mods
- The port stays open while a game holds the transfer (security review, stays)
- An older App refuses in words

**Not seen on a device:** the notification, the screen off, a low battery, too little room. The speed wasn't measured.

**The owner decided (2026-12-29):** the words are fine, and the name Mod Sender stays.

The full notes are in git: `git show 1ca9384:.scratch/cutscenes/issues/87-the-pc-program-sends-finished-cutscenes.md`.
