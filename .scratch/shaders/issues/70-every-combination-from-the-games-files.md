# 70: Finding every combination in the game's files

**What to build:** A command on the PC that reads the owner's game files and lists every shader combination the game can need, checked against all that the handhelds have ever needed. Or the answer that it can't be told from the files, with how far it goes.

**Stories:** 39, 40, 41

**Blocked by:** None (can start immediately)

**Blocks:** 74 (Every shader in the game)

**Status:** ready-for-agent

**Limit:** one session for finding out where the settings come from. After that, what is there is written down and the owner decides whether to go on.

- [ ] The core reads the game's archives entry by entry and finds the shaders with the Runtime's own hashes: 127 vertex and 20,641 pixel shaders in the owner's copy. Ticket 61 of the Mods needs the same reading: if it was built first, that is used; if not, this is made so that it can write later
- [ ] Which vertex and pixel shaders belong together is taken from what the files say about each material, not from being in the same entry alone (that gives 85,490 pairs, most of them never used)
- [ ] The drawing settings are looked for in the materials' blocks: blending, depth, culling, alpha test, the shape of the data. For each, Comments say where it was found, or that the game's code sets it
- [ ] For what the code sets, a rule from similar shaders, with how many combinations it adds and how many known ones it foresees
- [ ] **The proof:** the list has every combination that a handheld has recorded, but for those of the Runtime's own shaders. What is missing is named by kind, with the reason
- [ ] The number of combinations for the whole game, without anti-aliasing and with it, and what ticket 69's figures make of that in time and space
- [ ] It runs in the small memory an App has and in minutes on a handheld, or it is said what would have to change
- [ ] JVM tests with small made-up archives and materials. The formats are described in our own words in the ledger, and nothing of the game's files is in the repo
- [ ] **If the proof fails,** Comments say what share of play is covered, and the owner decides whether that is enough

## Comments

### 2026-12-24: part 1, the reading

- The core's `GameArchive` reads an archive's list and entries one at a time, and `GameShaders` finds each shader once (with its code, for the compiling) and the pairs: a material's block (`SEDBshd`) holds one vertex shader and its pixel shaders, and in effect data a pixel shader goes with the vertex shader before it. The formats are in the ledger
- **On the owner's copy** (PC command `gameShaders`, 128 MB heap): 127 vertex and 20,641 pixel shaders, 20,514 pairs from materials and 222 from effects, nothing unreadable, 8.6 s on the PC, one thread. On a handheld unseen
- The Mods' ticket 61 can use `GameArchive`: its entries keep the list's codes. Nothing writes
