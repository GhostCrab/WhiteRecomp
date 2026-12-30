# 82: Original or None, by language

**What to build:** A Cutscenes page in Settings where the Player picks Original or None, for the language they hear, and can change their mind. English alone is 21 GB in place of 43, and None gives the space back.

**Stories:** 1, 3, 4, 7, 8, 32, 34, 35, 39

**Blocked by:** None (can start immediately)

**Blocks:** 83 (Make smaller), 87 (The PC program sends finished cutscenes)

**Status:** resolved

**Goes with** ticket 89 (`.scratch/faster-setup/`), which changes the same Download step: there the cutscenes come after everything else, and setup goes on meanwhile. Whichever is built second keeps what the first one did.

- [x] Settings has a Cutscenes page with Original and None. Each says how much is downloaded and how much space it takes. "Include cutscenes" is gone from the Steam tab, and setup's Download step asks the same as the page
- [x] Original gets the cutscenes of the language set under Voices. The other language can be added, with its size
- [x] None deletes what is there, after a question that names the space, and leaves the game's stand-ins, so that each cutscene is skipped cleanly. It needs no connection where the originals are whole
- [x] The voices option says when that language's cutscenes aren't there, and leads to the page. After getting them, the page asks whether the other language's can go, with their size
- [x] Until they are there, cutscenes in that language are skipped. The game goes on
- [x] Too little space is said before anything begins, by the sizes of the choice. The question about mobile data has the right amount too
- [x] **An update does nothing by itself.** A record of today reads as before: with cutscenes is Original in both languages, without is None. Nothing is deleted or downloaded without a press
- [x] Repair follows the choice: it doesn't fetch a language that wasn't asked for, and leaves whole originals of it alone
- [x] Nothing is deleted while the game runs
- [x] The edition with Japanese voices only: the page offers what there is
- [x] There is a place for Smaller, but the page doesn't show it yet
- [x] JVM tests for each change from one choice to another in each language, for the old records, and for a change that is cut short
- [x] On one handheld: None and back with one short cutscene, and a change of voices. The owner gets screenshots of the page and the questions

## Comments

Seen on the Nova with the real game, and on the Thor Max in the test App.

- **Every stand-in gets its index** (`CutsceneIndex`), also in the folder of an older App, by itself after an update. Before, 88 of 106 missing cutscenes could leave the game on black
- Cutscenes are no longer downloaded while a game runs
- An update deletes and downloads nothing without a press
- A damaged original of a language that isn't wanted stays as it is
- An edition with other files than depot 292122 would get wrong numbers. None is known

**The owner decided (2026-12-28):** the wording of the pages stays.

**Not seen:** originals coming back over the real Steam; a cutscene of this ticket played through.

The full notes are in git: `git show 1ca9384:.scratch/cutscenes/issues/82-original-or-none-by-language.md`.
