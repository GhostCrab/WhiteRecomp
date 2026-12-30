# 105: Smaller for the Japanese voices

**What to build:** A Player with Japanese voices has the same choices as one with English voices: Original, Smaller in both levels, and None, made on the handheld or sent from a PC. The owner's wish of 2026-12-28, after the spec was written: "make japanese behave the same as english once the player is locked in", read as: once the English way is proven and settled.

**Stories:** 1, 2, 7, 8, 9 (which this replaces), 34, 35

**Blocked by:** 86 (Changing the choice, and repairing it), 88 (The PC program converts them)

**Blocks:** None

**Status:** resolved

- [x] Wherever a page, a question, setup, Home, a notification or the PC program treats Smaller as English only, it goes by the language of the voices. The sentence "Smaller cutscenes are there for the English voices only" goes
- [x] Setup picks the same for both: Smaller where it fits, else None. This replaces "Original where it fits" for Japanese voices, the owner's answer of the same evening
- [x] The Japanese files are converted, checked, repaired, moved and deleted as the English ones, by `CutsceneIndex`'s numbers for them
- [x] Voices changed: the other language's smaller cutscenes can be got and removed as its originals can, and what the choice says for one language isn't lost for the other
- [x] The PC program finds, converts and sends the Japanese ones where the App asks for them, and the App takes only the names of the language that it asked for
- [x] A Player who has the App already meets no new default, and nothing is downloaded or deleted without a press
- [x] The sizes and times that the pages name are right for Japanese too: the lengths are taken from `CutsceneIndex`, and the rate is looked at with one short Japanese cutscene
- [x] JVM tests: those of the English way that go by language run for both *(the page, Home's line, the conversion and setup; the slower ones run in English, with Japanese tests of their own: the owner, 2026-12-29)*
- [x] On one handheld: one short Japanese file made smaller, and a peek at a Japanese cutscene that plays from its MP4
- [x] The spec says it: story 9, "Default", and the first line of "Out of Scope"

## Comments

**Seen on the Nova, 2026-12-29:** the page with Japanese voices; `z020` made on the PC and sent over Wi-Fi; `z000` made on the Nova in 66 s (274 MB became 103 MB, the rate the pages assume) and playing in the game from its MP4.

**Open:** all Japanese ones in one go, and their download from Steam: never run. A release needs the new Mod Sender beside the new App: an older one knows no Japanese cutscenes.

**Decided without asking:**
- "Japanese cutscenes too" (or English) gets them the way the voices' own are: originals, smaller in the same quality, or from the PC
- A PC makes all in one quality: that of the first language with something missing
- After a change of voices, the question whether the other language's can go also comes with smaller ones
