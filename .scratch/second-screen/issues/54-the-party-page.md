# 54: The party page, read from the running game

**What to build:** The Companion shows the party of the game being played: play time, gil, and for each character their CP, roles with levels, and equipment. It is the first page that reads the game's memory, so the safe way to do that comes with it.

**Stories:** 15, 16, 26 to 30, 46, 47

**Blocked by:** 52 (The Companion, with turbo and speed)

**Blocks:** 55 (The battle page with the party)

**Status:** ready-for-agent

- [ ] The page shows play time, gil, and a card for each character with name, CP, and the roles they have with their levels, as the game's own menu does at the same moment
- [ ] Only characters the game has marked as present are shown
- [ ] Equipment is shown by name. If names of items can't be had safely, that is said here, equipment becomes a ticket of its own, and the page goes on without it
- [ ] Names are the game's own, in the language it runs in. Each is asked for once and kept
- [ ] At the title menu, and until a Save is loaded, the page says that no game is loaded. After another Save is loaded it shows that one
- [ ] **The hook** reads on the game's own thread at a point once a frame, follows no pointer it hasn't checked, writes nothing, and leaves a snapshot that the App asks for ten times a second, for the page that is up alone. With the Companion hidden it reads nothing
- [ ] It compares a few places of the game's code with the pinned Upstream release first. If they differ, the page says that it isn't available in this Build, and the game plays on
- [ ] The hook's own test, in seconds, against a made-up memory: good data, a pointer to nowhere, a record that is half there, another release
- [ ] JVM tests for the page: characters not met, a missing name, no game loaded
- [ ] Every address and function used is in the touchpoints ledger, with what to check on a new release
- [ ] The owner gets a screenshot
