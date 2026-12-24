# 70: Finding every combination in the game's files

**What to build:** A command on the PC that reads the owner's game files and lists every shader combination the game can need, checked against all that the handhelds have ever needed. Or the answer that it can't be told from the files, with how far it goes.

**Stories:** 39, 40, 41

**Blocked by:** None (can start immediately)

**Blocks:** 74 (Every shader in the game)

**Status:** ready-for-agent

**Limit:** one session for finding out where the settings come from. After that, what is there is written down and the owner decides whether to go on.

- [x] The core reads the game's archives entry by entry and finds the shaders with the Runtime's own hashes: 127 vertex and 20,641 pixel shaders in the owner's copy. Ticket 61 of the Mods needs the same reading: if it was built first, that is used; if not, this is made so that it can write later
- [x] Which vertex and pixel shaders belong together is taken from what the files say about each material, not from being in the same entry alone (that gives 85,490 pairs, most of them never used)
- [x] The drawing settings are looked for in the materials' blocks: blending, depth, culling, alpha test, the shape of the data. For each, Comments say where it was found, or that the game's code sets it
- [x] For what the code sets, a rule from similar shaders, with how many combinations it adds and how many known ones it foresees
- [ ] **The proof:** the list has every combination that a handheld has recorded, but for those of the Runtime's own shaders. What is missing is named by kind, with the reason **(holds for every model's draw, 1,423 of 1,423; not for effects, 217, and the program's own, 102. For the owner, with ticket 74; Comments, "Verdict")**
- [x] The number of combinations for the whole game, without anti-aliasing and with it, and what ticket 69's figures make of that in time and space
- [ ] It runs in the small memory an App has and in minutes on a handheld, or it is said what would have to change **(128 MB heap and 10 s on the PC; on a handheld unseen: at the end of the spec)**
- [x] JVM tests with small made-up archives and materials. The formats are described in our own words in the ledger, and nothing of the game's files is in the repo
- [x] **If the proof fails,** Comments say what share of play is covered, and the owner decides whether that is enough

## Comments

### 2026-12-24: part 1, the reading

- The core's `GameArchive` reads an archive's list and entries one at a time, and `GameShaders` finds each shader once (with its code, for the compiling) and the pairs: a material's block (`SEDBshd`) holds one vertex shader and its pixel shaders, and in effect data a pixel shader goes with the vertex shader before it. The formats are in the ledger
- **On the owner's copy** (PC command `gameShaders`, 128 MB heap): 127 vertex and 20,641 pixel shaders, 20,514 pairs from materials and 222 from effects, nothing unreadable, 8.6 s on the PC, one thread. On a handheld unseen
- The Mods' ticket 61 can use `GameArchive`: its entries keep the list's codes. Nothing writes

### 2026-12-24: verdict

**The files give every combination of the game's models, not those of effects and of the game's own screen passes.** So the proof as written still doesn't hold in full, and ticket 74 is the owner's to decide. An earlier verdict of the same day said that the drawing state isn't in the files. **That was wrong:** it is, in each material, and the game's code was where it showed.

Checked against all 1,744 different combinations recorded by 2026-12-24 (six lists of the two handhelds, and the starter list; mostly chapter 1):

| What a recorded combination is | How many | From the files, to the byte |
|---|---|---|
| A model drawn in the scene, with and without anti-aliasing | 1,110 | **all** |
| A model drawn in a depth pass (before the scene, and into shadow maps) | 313 | **all** |
| An effect (particles and the like) | 217 | none: its vertex shape isn't read |
| The program's own pairs (screen passes) | 102 | none |
| The Runtime's own shaders | 2 | not there |

**What the whole set comes to,** with ticket 69's figures for the Nova so far (103 combinations a second on 8 cores, 18.5 KB each in Turnip's cache; one driver):

| | Combinations | Time | Size |
|---|---|---|---|
| The models, as the handhelds play now | 37,046 | 6 minutes | 0.7 GB |
| with anti-aliasing | 77,934 | 13 minutes | 1.4 GB |
| with interlaced 3D | 74,092 | 12 minutes | 1.4 GB |
| with every way of fading that the code has (below) | 61,315 | 10 minutes | 1.1 GB |

**Held back.** The state follows from the game's code, not from the lists. Two points were settled by what the lists show: which fading never turns the alpha test on, and which faces the shadow maps draw. Reading which shaders draw the depth passes from the Thor Max's lists alone, the Nova's model draws are all there (1,406 of 1,406 that aren't effects', the program's or the Runtime's).

**What is not known**
- **Fading by opacity:** the code can blend an object whose opacity is below 1. No list has such a draw, so the 37,046 leave it out. With it, 61,315
- **Effects:** 36 of 222 effect pairs have been recorded, with 217 combinations. The other 186 would be about 1,100 more at that rate, an estimate only. Their vertex shape and blending weren't traced (their data holds vertices, but no declaration was found in the hour)
- **The program's own:** 40 pairs recorded; screen effects, which the lists collect with play
- **Other chapters:** the flags cover them. A way of drawing that chapter 1 never uses could still be missing

**Recommended:** build 74, if ticket 69 shows that the Nova bears 0.7 GB at the game's start and in memory: the models are what a new area is made of. The page would still say "known so far" for effects. Else leave 74 open and go on with the known ones (71 to 73).

### 2026-12-24: where each setting comes from

A material's block has, in the first two bytes of its `PRAM`, a word of flags. The game's code (traced in the translated game: the functions that apply a material for the scene and for the depth passes, `docs/upstream-touchpoints.md`) sets the state from it:

| Setting (the key's field) | Where it is |
|---|---|
| Vertex and pixel shader | Material block: one vertex shader, 2 to 6 pixel shaders. Effects: the vertex shader before the pixel shader |
| Vertex attributes and strides | The mesh's vertex shape with the vertex shader's inputs |
| Culling | Flag 0x8: back faces culled; cleared, none. The shadow maps draw a single-sided material's other faces too |
| Alpha test | Flags 0x2 and 0x4; on also for some fading objects (never seen with flag 0x800) |
| Blending | Flag 0x1; flags 0x100 and 0x200 say how (else source alpha onto its inverse) |
| Depth write | Flag 0x10 |
| Depth test and function, stencil, topology, fill, targets | The same for every model in a pass |
| Depth bias | On in the pass before the scene |
| Samples, alpha to coverage | The anti-aliasing option; flag 0x4 and the game's hair take coverage for the test |
| Interlaced variant of the pixel shader | The option "Interlaced 3D" |
| Depth write left out | Only for shaders that write depth, decided by the Runtime as it draws: both are listed |

The `PCAP` block (which pixel shader for which case) wasn't decoded: every pixel shader of a material is listed, so the set holds some that are never drawn. Decoding it could make it smaller.

### 2026-12-24: built

- **Core:** `GameShaders` now also gives what the models draw (`GameModels`, `VertexLayout`), and `ModelCombinations` puts the models' combinations together. Ticket 74 would use it; 71 needs only the shaders
- **PC command:** `gameShaders`, with `--learn` and `--check` (README). On the owner's copy: 9 s to read, 0.3 s for the combinations, in a 128 MB heap
- **Tests:** seam 1, `GameShadersTest` and `ModelCombinationsTest` with a made-up game (`MadeUpGame`); the real game read by the command gives the counts above

**Decided without asking**

- **The list holds what a model is likely to be drawn as,** not only what is certain: both states of the fading test, both faces in the shadow maps, with and without the depth write
- **Blending by fading is left out** of the set unless asked for (`Options.fading`): no list has it, and it adds two thirds
- **Which of the program's shaders draw the depth passes is read from the lists,** not written into the code

**What isn't built:** nothing on the device uses `ModelCombinations`; effects' combinations aren't made; a Mod's models aren't read over the game's
