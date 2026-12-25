# 66: HD Models+ and Body Sculpting

**What to build:** Character models that the Player made on their PC with Upstream's launcher are in the game on the handheld.

**Stories:** 38 (models)

**Blocked by:** 65 (HD Textures, made on a PC and picked as a folder)

**Blocks:** 67 (The PC program)

**Status:** ready-for-agent

- [ ] The finished files of each are recognized in a folder that was copied over. The page says which folders those are and lists the characters in them
- [ ] One switch for HD Models+ and one for Body Sculpting. Which model or shape is made is chosen on the PC, and the page says so
- [ ] Only files that the launcher finished are taken; what an earlier choice there left behind isn't
- [ ] They are in the changed set for the archive with the models, Body Sculpting's before HD Models+'s for the same character, as Upstream has it
- [ ] They work with HD Textures on and off, and with the other Mods
- [ ] **Against Upstream's launcher on the owner's PC:** the same entries as in its own set
- [ ] JVM tests: both for one character, one switched off, leftovers
- [ ] On a handheld: each changed character is seen in the field, in a battle and in a scene of the game's own engine, and the frame rate is noted
- [ ] The ledger has its rows. The owner gets a screenshot

**From the owner:** the files of HD Models+ (Nexus 11) and Body Sculpting (Nexus 19), and which characters they would like. Neither goes into the repo.

## Comments

### Built, before the handheld (2026-12-24)

**Taken** (`CharacterModels`, `ModelsKind`): the folder that holds a marker and `chr/`, wherever in the picked folder; a character only when its marker's words are the launcher's and every file they stand for is there, each `.trb` of the size it names (an `.imgb` names none: only that it isn't empty). The question names the characters, and those left out as not finished. A folder with both is taken as both.

**Without the launcher's settings** the App goes by the marker, which the launcher's "Apply" removes before it makes a character again and writes after. Which models are read follows from the marker's words, so a second model left by an earlier choice isn't taken. A choice changed on the PC without "Apply" leaves the earlier one in the folder, and the App takes that: the launcher would leave it out.

**Against Upstream's launcher** (PC, copies of the owner's finished models in the run's `models/`, one use of the launcher per set under `scripts/pc-lock.sh`, no tool of a mod started): HD Models+ alone, Body Sculpting alone and both, with `hd 0` and `hd 1`, six sets: each the same byte for byte (20, 12 and 20 entries in each `white_scr`; 5 of 5 files). The launcher was reset afterwards.

**Shaders.** `GameCombinations` takes the models of the Mods that are on: its note names each `.trb` by the sum of its content, and a list made with more than are on now serves as it is, so switching one off makes nothing anew. Over the game with the owner's 16 model files, `models.bin` and `effects.bin` are the same as over the game alone (the files do hold shaders, hundreds each): these models need no other combinations. The list is still read once more when they are first on.

**Claims, each with its test**

- Body Sculpting's before HD Models+'s, one off leaves the other, on HD Textures' copy, anew when switched: `mods/ModelsSetTest`.
- Only finished files, leftovers not taken: `ModelsTest.whatAnEarlierChoiceLeftBehindIsNotTaken`, `aCharacterWhoseFilesArentAllThereOrWholeIsLeftOutAndNamed`, `sculptingWantsBothModelsAndItsDigits`, `nothingFinishedOrNoMarkerIsRefused`.
- Cut off, never in use: `ModelsTest.cutOffAtAnyMomentNeitherIsInUse`.
- The list made again for other models and only then: `GameCombinationsTest.madeAgainForModelsItWasNotMadeWithAndServingAsItIsWithFewer`.

**Taken from Upstream's sources, for ticket 41:** the names of HD Models+'s choices for each character, which of them make two models, the models' numbers, and the markers' names and forms (`CharacterModels`).

**Decided without asking**

- One folder with both Mods is taken as both, and both are switched on.
- A character that isn't finished is left out and named; the others are taken.

**For ticket 67:** `CharacterModels.path`, `files` and `markers` say what belongs to each Mod by name; `Kind.folder` is its place.
