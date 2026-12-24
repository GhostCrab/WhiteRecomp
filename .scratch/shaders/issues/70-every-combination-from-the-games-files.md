# 70: Finding every combination in the game's files

**What to build:** A command on the PC that reads the owner's game files and lists every shader combination the game can need, checked against all that the handhelds have ever needed. Or the answer that it can't be told from the files, with how far it goes.

**Stories:** 39, 40, 41

**Blocked by:** None (can start immediately)

**Blocks:** 74 (Every shader in the game)

**Status:** resolved

**Limit:** one session for finding out where the settings come from. After that, what is there is written down and the owner decides whether to go on.

- [x] The core reads the game's archives entry by entry and finds the shaders with the Runtime's own hashes: 127 vertex and 20,641 pixel shaders in the owner's copy. Ticket 61 of the Mods needs the same reading: if it was built first, that is used; if not, this is made so that it can write later
- [x] Which vertex and pixel shaders belong together is taken from what the files say about each material, not from being in the same entry alone (that gives 85,490 pairs, most of them never used)
- [x] The drawing settings are looked for in the materials' blocks: blending, depth, culling, alpha test, the shape of the data. For each, Comments say where it was found, or that the game's code sets it
- [x] For what the code sets, a rule from similar shaders, with how many combinations it adds and how many known ones it foresees
- [ ] **The proof:** the list has every combination that a handheld has recorded, but for those of the Runtime's own shaders. What is missing is named by kind, with the reason **(failed: the files don't give it. For the owner, with ticket 74; Comments, "Verdict")**
- [ ] The number of combinations for the whole game, without anti-aliasing and with it, and what ticket 69's figures make of that in time and space **(the numbers are in Comments; ticket 69's time for a combination wasn't there yet)**
- [ ] It runs in the small memory an App has and in minutes on a handheld, or it is said what would have to change **(128 MB heap and 10 s on the PC; on a handheld unseen: at the end of the spec)**
- [x] JVM tests with small made-up archives and materials. The formats are described in our own words in the ledger, and nothing of the game's files is in the repo
- [x] **If the proof fails,** Comments say what share of play is covered, and the owner decides whether that is enough

## Comments

### 2026-12-24: part 1, the reading

- The core's `GameArchive` reads an archive's list and entries one at a time, and `GameShaders` finds each shader once (with its code, for the compiling) and the pairs: a material's block (`SEDBshd`) holds one vertex shader and its pixel shaders, and in effect data a pixel shader goes with the vertex shader before it. The formats are in the ledger
- **On the owner's copy** (PC command `gameShaders`, 128 MB heap): 127 vertex and 20,641 pixel shaders, 20,514 pairs from materials and 222 from effects, nothing unreadable, 8.6 s on the PC, one thread. On a handheld unseen
- The Mods' ticket 61 can use `GameArchive`: its entries keep the list's codes. Nothing writes

### 2026-12-24: verdict

**The files don't give every combination.** They give which shaders belong together and the shape of the vertices. They don't give the drawing state (culling, alpha test, blending, stencil, the targets), which the game's code sets. **So ticket 70's proof doesn't hold, and ticket 74 isn't clearly passed.**

Checked against all 1,744 different combinations recorded by 2026-12-24 (six lists of the two handhelds, and the starter list; mostly chapter 1):

| What a recorded combination is | How many | Its two shaders from the files | Its vertex shape from the files |
|---|---|---|---|
| A model drawn in the scene (1 sample and anti-aliasing) | 1,110 | yes | yes, every one |
| A model drawn in the depth pass, with 3 pixel shaders of the program | 313 | yes | yes, every one |
| An effect (particles and the like) | 217 | yes | no, not read |
| The program's own pairs | 102 | no | no |
| The Runtime's own shaders | 2 | not there | not there |

**The rule for the state** (the third source of the spec): for a mesh's flag byte, every state that at least a share of its recorded draws used, given to all meshes of that byte. Without anti-aliasing:

| Share a state needs (scene, depth) | Combinations in all | Recorded ones among them | At the Nova's 16.7 KB each, one driver |
|---|---|---|---|
| 0.3, 0.3 | 30,591 | 927 of 1,744 (53 %) | 0.5 GB |
| 0.07, 0.03 | 67,535 | 1,351 (77 %; 95 % of the models' draws) | 1.1 GB |
| every state ever seen | about 250,000 | 1,423 (82 %, all the files can give) | 4 GB |

With anti-aliasing the middle row is 154,028 (2.6 GB), with interlaced 3D 135,070 (2.3 GB).

**Held back**, so that the share isn't just fitted:
- Learned from the Thor Max's lists alone, checked against the Nova's: 1,313 of 1,711 recorded; of the 1,406 that are models' draws, 93 %
- Scene pass, learned from four fifths of the pixel shaders, checked on the fifth (a script in `.tmp/`): 698 of 738 (95 %) at 0.07
- Both are within what has been played, mostly chapter 1. Other chapters may use states that no list has

**What this means for play.** The recorded lists (1,744, about 30 MB of cache) are all that is known to be right. The rule's 67,535 would hold most of what models draw, in 1.1 GB that the Runtime reads whole at each start, and most of them never drawn; effects and the program's own would still come late.

**Ways on, for the owner** (recommended: the first, ticket 74 stays open):
1. Prepare the known ones (71 to 73), the page says "known so far". The lists grow with play
2. Also prepare the rule's likely ones: 1.1 GB a driver, if ticket 69 shows that the Nova bears it. 95 % of the models' draws, not all
3. Look in the game's translated code for where a material's drawing state comes from. That is the open lead: the mesh's flag byte and the material's name go with the state, but neither settles it. Not begun

### 2026-12-24: where each setting comes from

| Setting (the key's field) | Distinct in the lists | Where it is |
|---|---|---|
| Vertex and pixel shader | 45 and 665 | Material block: one vertex shader, 2 to 6 pixel shaders. Effects: the vertex shader before the pixel shader |
| Vertex attributes and strides | 67 layouts | The mesh's vertex shape with the vertex shader's inputs: exact for all 1,423 models' draws |
| Render targets and depth format | 4 | The pass, which is code's |
| Samples, alpha to coverage | 1 or 4 | The anti-aliasing option; the game's hair takes coverage for the alpha test |
| Interlaced variant of the pixel shader | 2 | The option "Interlaced 3D" |
| Depth write left out | 2 | Only for shaders that write depth, decided by the Runtime as it draws |
| Culling | 3 | Code. 87 % are one value; the material's name ("hair") goes with it |
| Alpha test | 2 | Code. 66 % off; no parameter, flag or block settles it |
| Blending | 8 | Code. 99 % of the scene's models draw without |
| Depth test and write, depth bias, topology, stencil | 6, 2, 4, 5 | Code, settled by the pass for nearly every model's draw |

Looked in, and no state found: the material block's `VCAP` (3 values) and `PCAP` (17: which pixel shader for which case, by its shape), `PRAM` (shader constants, textures, samplers), the mesh's `RSTP` and `PRTP` (empty or a file type).

### 2026-12-24: built

- **Core:** `GameShaders` now also gives what the models draw (`GameModels`, `VertexLayout`), and `LikelyCombinations` is the rule. Ticket 74 would use it; 71 needs only the shaders
- **PC command:** `gameShaders`, with `--learn` and `--check` (README). On the owner's copy: 9 s to read, 0.4 s for the rule, in a 128 MB heap; with every state (share 0) that heap is too small
- **Tests:** seam 1, `GameShadersTest` and `LikelyCombinationsTest` with a made-up game (`MadeUpGame`); the real game read by the command gives the counts above

**Decided without asking**

- **The rule goes by the mesh's flag byte,** not by the material's name, which foresees a little more (with names an artist chose, "hair") but isn't a setting
- **The shares 0.07 and 0.03** are the command's default: the knee of the table
- **The effects' vertex shape and the program's pairs weren't looked for:** the gate is already failed by the drawing state

**What isn't built:** nothing on the device uses the rule; a Mod's models aren't read over the game's
