# 80: MP4 cutscenes play on both handhelds

**What to build:** A trial that answers whether cutscenes made smaller play in the App at all: two that Upstream's converter made on the PC play on the Nova and the Thor Max, with picture, sound and subtitles.

**Stories:** 23 to 28, 52

**Blocked by:** None. It waits until the Mods' run of 2026-12-24 is done with the handhelds

**Blocks:** 81 (Converting on the handheld, tried out), 87 (The PC program sends finished cutscenes)

**Status:** ready-for-agent

- [ ] The opening cutscene and one from the middle of a file that holds several, both made on the owner's PC with Upstream's converter. The PC's game folder is as before afterwards
- [ ] Both play on both handhelds, from the MP4 by the Runtime's log: the frames counted, none "skipped", sound to the end
- [ ] The one from the middle is tried with the index beside its stand-in and without. The log says whether it is needed, and the spec and the ledger say what was seen in place of what the code says
- [ ] Colors: a dark and a bright picture of the opening beside the same frames of the original, on one handheld. A difference that is seen is explained
- [ ] Which player comes first: with an MP4 beside a stand-in the MP4 plays, with a whole original and no MP4 the original plays, with neither it is skipped cleanly. The setting for that is named in the ledger
- [ ] Pause and skip work, and the picture's options (brightness, contrast, saturation, colors) count for the MP4 too
- [ ] The cutscene of the middle is reached without a long way through the game, or by giving its MP4 the name of one that is reached early. How is in Comments
- [ ] Both handhelds are as before afterwards: files, settings, Saves
- [ ] The way to put a cutscene on a handheld is a step that tickets 81, 83 and 87 can use again
- [ ] The ledger's row on cutscene playback says what an MP4 has to be, the names, the index and the choice of player

## Comments

### 2026-12-28: what needs no device

- **The way to put a cutscene on a handheld:** `device-checks/cutscene.sh` (`index`, `put`, `cut`, `back`). Seam 2's own script, with `test/cutscene-test.sh` against the fake device: on and off again to the byte and the minute, a cut or a push that ended halfway, a name that is taken, a folder that somebody else changed, a running game.
- **The way to a middle cutscene is short:** by the game's own table a new game begins in `z016`, with `FMV` at 16, `OPN` at 183886044 and `em_hang_100` at 535752572. So no cutscene needs another's name.
- **The MP4s** by a copy of Upstream's converter from a copy of `z016_us` cut after its third cutscene: 3,782, 6,480 and 1,859 frames, as the originals have. The opening movie's (5,160 frames) was there already and was copied. The PC's game folder has the same names, sizes and times as before.
- **The index is needed by the code,** and the owner's own log of 2026-12-24 shows the case without it: `z008_us` at 2336102408 "has no stream", skipped.
