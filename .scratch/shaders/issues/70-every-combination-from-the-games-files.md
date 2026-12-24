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
- [ ] **The proof:** the list has every combination that a handheld has recorded, but for those of the Runtime's own shaders. What is missing is named by kind, with the reason **(holds for every model's draw, 1,423 of 1,423; effects 130 of 217; the program's own 0 of 102. Comments, "Verdict")**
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

**From the game's files alone, with no recorded list: every combination of the game's models, about half of the effects', none of the game's own screen passes.** So the proof as written doesn't hold in full. Ticket 70 is done with this. (Two earlier verdicts of the same day are replaced: the first said that the drawing state isn't in the files, which was wrong.)

Checked against the 1,744 different combinations recorded by 2026-12-24 (six lists of the two handhelds, and the starter list; mostly chapter 1). The lists are only checked against, never read to make the set:

| What a recorded combination is | How many | Made from the files | By what |
|---|---|---|---|
| A model drawn in the scene, with and without anti-aliasing | 1,110 | **1,110** | The material's flags, the mesh's vertex shape |
| A model drawn in a depth pass (before the scene, into shadow maps) | 313 | **313** | The same, and the three shaders that the depth passes' code draws with |
| An effect (particles and the like) | 217 | **130** | The effect data's vertex shape; the state is a choice, not traced |
| The program's own pairs (screen passes) | 102 | 0 | Each pass sets its own in the code |
| The Runtime's own shaders | 2 | 0 | not the game's |

**What to prepare,** with ticket 69's figures for the Nova so far (103 combinations a second on 8 cores, 18.5 KB each in Turnip's cache; one driver):

| | Combinations | Time | Size |
|---|---|---|---|
| Models (traced: exact where checked) | 37,046 | 6 minutes | 0.7 GB |
| Effects (shapes from the data, states chosen) | 9,312 | 1.5 minutes | 0.2 GB |
| **Both, as the handhelds play now** | **46,358** | **7.5 minutes** | **0.9 GB** |
| Both with anti-aliasing | 96,558 | 16 minutes | 1.8 GB |
| Both with interlaced 3D | 92,716 | 15 minutes | 1.7 GB |
| Models with every way of fading that the code has (instead of 37,046) | 61,315 | 10 minutes | 1.1 GB |

The starter list's 1,744 (about 30 MB) holds the program's passes and the effects that play has met; prepare it besides.

**What is missing, and why**
- **Effects, 87 of 217 recorded.** 36 have a vertex shape that their data doesn't hold: most are shapes of model meshes (effects drawn over a model), the others are built by code. 51 have a drawing state outside the 24 chosen (another depth test, depth write, depth bias, or no blending): the effects' code sets these from numbers that about twenty kinds of effect compute as they draw. **How many of the other 186 effect pairs' draws the set has can't be told:** none was recorded
- **The effects' 24 states are a choice by what the lists show,** not a cause: four ways of blending (the code's blend function has nine), three of culling, the alpha test on or off. Much of the 9,312 is never drawn
- **The program's own passes, 102 combinations of 40 pairs.** The code makes these shaders one by one and each pass sets its state and vertex shape itself; there is no table to read. They are a fixed set that doesn't grow with chapters: the starter list and play bring them. Looked at only as far as that
- **Fading by opacity:** the code can blend a model whose opacity is below 1; no list has such a draw, and the 37,046 leave it out
- **Other chapters:** the materials' flags and effect data cover their files; a way of drawing that chapter 1 never uses could still be missing

**Held back.** The models' state follows from the game's code, not from the lists. Two points of it were settled by what the lists show: which fading never turns the alpha test on, and which faces the shadow maps draw.

**Recommended for 74:** prepare the 46,358 and the starter list, if ticket 69 shows that the Nova bears 0.9 GB at the game's start and in memory; if not, the models' 37,046 first. The page says "known so far", not "every".

### 2026-12-24: where each setting comes from

A material's block has, in the first two bytes of its `PRAM`, a word of flags. The game's code (traced in the translated game: the functions that apply a material for the scene and for the depth passes, `docs/upstream-touchpoints.md`) sets the state from it:

| Setting (the key's field) | Where it is |
|---|---|
| Vertex and pixel shader | Material block: one vertex shader, 2 to 6 pixel shaders. Effects: the vertex shader before the pixel shader, their vertex shape in the same block |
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

- **Core:** `GameShaders` now also gives what the models and effects draw (`GameModels`, `VertexLayout`). `ModelCombinations` puts them together: `list` the models', `effects` the effects', each with the options' variants. For 74: `new ModelCombinations(found)` needs no list; 71 needs only the shaders
- **PC command:** `gameShaders`, with `--check`, `--learn` and `--out` (README). On the owner's copy: 10 s to read, 0.4 s for the combinations, in a 128 MB heap
- **Tests:** seam 1, `GameShadersTest` and `ModelCombinationsTest` with a made-up game (`MadeUpGame`); the real game read by the command gives the counts above

**Decided without asking**

- **The list holds what a model is likely to be drawn as,** not only what is certain: both states of the fading test, both faces in the shadow maps, with and without the depth write
- **Blending by fading is left out** of the set unless asked for (`Options.fading`): no list has it, and it adds two thirds
- **The three depth-pass shaders are written into the code by their hashes,** found by tracing which the depth passes' code draws with; a recorded list can still name others
- **The effects' states are in `effects`, apart from the models',** so that 74 can leave them out

**What isn't built:** nothing on the device uses `ModelCombinations`; the program's passes aren't made; a Mod's models aren't read over the game's

### 2026-12-24: checked against play outside the recorded lists (ticket 74)

The first check of the files' list by play that had no part in finding the rule: the owner on the Thor Max, in a place nobody had recorded, with 58 combinations beyond the starter list of then. **All 28 draws of models are in the files' list, 12 of the 27 effects, none of the 3 of the program's own.** So the models hold, and the effects are about as far as said above. The 58 are in the starter list now

### 2026-12-24: review fixes

- The ledger's "26,499 pair and vertex shape" stood in no Comments and is out
- **Interlaced combinations are needed only with Interlaced 3D on** (`ShaderNeeds`): the Runtime passes them over else, and the starter list holds 115 and 11 more that read a field. Found on the Thor Max, where they showed as passed over once the App held each batch against its list. The known set with it off is 46,525 on the Thor Max (46,645 before)
