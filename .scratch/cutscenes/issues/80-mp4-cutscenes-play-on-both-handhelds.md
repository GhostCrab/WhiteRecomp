# 80: MP4 cutscenes play on both handhelds

**What to build:** A trial that answers whether cutscenes made smaller play in the App at all: two that Upstream's converter made on the PC play on the Nova and the Thor Max, with picture, sound and subtitles.

**Stories:** 23 to 28, 52

**Blocked by:** None. It waits until the Mods' run of 2026-12-24 is done with the handhelds

**Blocks:** 81 (Converting on the handheld, tried out), 87 (The PC program sends finished cutscenes)

**Status:** resolved

- [x] The opening cutscene and one from the middle of a file that holds several, both made on the owner's PC with Upstream's converter. The PC's game folder is as before afterwards *(the opening, and `z016_us` at 183886044; names, sizes and times of the PC's folder compared)*
- [x] Both play on both handhelds, from the MP4 by the Runtime's log: the frames counted, none "skipped", sound to the end *(Nova and Thor Max: the opening peeked at, `z020_us` in the middle one's place whole, 848 of 848 frames, none black, none left out)*
- [x] The one from the middle is tried with the index beside its stand-in and without. The log says whether it is needed, and the spec and the ledger say what was seen in place of what the code says *(Nova: needed, and for a clean skip too)*
- [x] Colors: a dark and a bright picture of the opening beside the same frames of the original, on one handheld. A difference that is seen is explained *(Nova: no difference; figures below)*
- [x] Which player comes first: with an MP4 beside a stand-in the MP4 plays, with a whole original and no MP4 the original plays, with neither it is skipped cleanly. The setting for that is named in the ledger *(Nova: `XRC_MOVIES`; skipped cleanly only with the index)*
- [x] Pause and skip work, and the picture's options (brightness, contrast, saturation, colors) count for the MP4 too *(Nova: `cutscenes-check.sh --options`)*
- [x] The cutscene of the middle is reached without a long way through the game, or by giving its MP4 the name of one that is reached early. How is in Comments *(it is the first of a new game)*
- [x] Both handhelds are as before afterwards: files, settings, Saves *(compared on both; what an App and a game that ran leave behind is named below)*
- [x] The way to put a cutscene on a handheld is a step that tickets 81, 83 and 87 can use again *(`device-checks/cutscene.sh`)*
- [x] The ledger's row on cutscene playback says what an MP4 has to be, the names, the index and the choice of player *("Cutscenes from MP4s" and "Which cutscene a scene opens")*

## Comments

Seen on both handhelds, with peeks and `z020_us` played whole in a middle cutscene's place (848 of 848 frames).

- **A stand-in needs its index:** without it the game stands on black for up to 3.6 minutes; with it a missing cutscene is over in 0.1 s
- The MP4's colors, sound and the picture's options are the original's
- One playback of three on the Thor Max had a single late frame, without prepared shaders. The cause isn't known
- With "Gamepad scanning: Once" the Thor's game took no Start in three starts. Not looked into
- A new game's first cutscene is `z016_us`'s second, so checks reach a middle one at once

**Not run since the last changes to `cutscenes-check.sh`:** `--original`, `--none` and `--options` on the Nova.

The full notes are in git: `git show 1ca9384:.scratch/cutscenes/issues/80-mp4-cutscenes-play-on-both-handhelds.md`.
