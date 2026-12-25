# 87: The PC program sends finished cutscenes

**What to build:** A Player who ran Upstream's Convert Movies on their PC sends the finished cutscenes to the handheld with the program of ticket 67. They play, and nothing is downloaded from Steam.

**Stories:** 41, 46, 47, 49 to 51

**Blocked by:** 67 (The PC program), 80 (MP4 cutscenes play on both handhelds), 82 (Original or None, by language)

**Blocks:** 88 (The PC program converts them)

**Status:** ready-for-agent

- [ ] The program finds the game on the PC and lists the finished English cutscenes there with their size, and says that their quality is Upstream's
- [ ] What a conversion that was cut short left behind isn't offered, nor an MP4 that is not whole
- [ ] It sends them with ticket 67's connection: the same code, checks, going on after a break, progress on both sides
- [ ] It makes the index from the originals and sends it along. An original that Upstream's launcher discarded has its index beside it already
- [ ] The App says which cutscenes it still needs, and only those are sent
- [ ] The App takes only the names of the game's own English cutscenes and their index, only into their own place, whatever path is sent, never more than was announced. Each is checked as one of its own before it is used
- [ ] "I'll send them from my PC" stands beside Smaller, on the page and in setup. Nothing is downloaded then, and Home says that the cutscenes are awaited. The choice can be taken back, and what has arrived stays
- [ ] Cutscenes sent over originals that are there: the original goes once everything of its file has arrived and is checked
- [ ] The game's folder on the PC is only read
- [ ] A security review of what the App newly accepts, by itself, before it is merged
- [ ] JVM tests for the App's side: a wrong name, a path that leads elsewhere, a missing or wrong index, too few frames, a break. A test of the program against the App's side on the PC
- [ ] On one handheld: one file with several cutscenes from the PC to playing, with a break. The owner gets pictures of the program's page and of the App's
