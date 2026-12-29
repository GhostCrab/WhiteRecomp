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

### 2026-12-28: what needs no device

- **The way to put a cutscene on a handheld:** `device-checks/cutscene.sh` (`index`, `put`, `cut`, `back`). Seam 2's own script, with `test/cutscene-test.sh` against the fake device: on and off again to the byte and the minute, a cut or a push that ended halfway, a name that is taken, a folder that somebody else changed, a running game.
- **The way to a middle cutscene is short:** by the game's own table a new game begins in `z016`, with `FMV` at 16, `OPN` at 183886044 and `em_hang_100` at 535752572. So no cutscene needs another's name.
- **The MP4s** by a copy of Upstream's converter from a copy of `z016_us` cut after its third cutscene: 3,782, 6,480 and 1,859 frames, as the originals have. The opening movie's (5,160 frames) was there already and was copied. The PC's game folder has the same names, sizes and times as before.
- **The index is needed by the code,** and the owner's own log of 2026-12-24 shows the case without it: `z008_us` at 2336102408 "has no stream", skipped.

### 2026-12-28: the Nova

The App that was there (0.1.0-dev, a Build of v0.0.44), the owner's options but for the lines named, no Save loaded or written. All of it is `device-checks/cutscenes-check.sh`, four starts of the game; every check passed, the part `--short` after three changes to the check itself. Pictures: the run's `screenshots/80-*.png`.

**What stood in for what** (the owner, 2026-12-28: no long cutscene is played through). The opening movie was looked at for 20 s and skipped, four times. It was played whole once before that word came, from its original. For a whole playback `z020_us` (28 s, 848 frames, Upstream's converter) lay under the middle cutscene's name, `z016_us.win32_183886044.mp4`, with an index that gives it 848 frames. The middle cutscene's own MP4 was played for 12 s and more, paused, resumed and skipped.

- **From the MP4:** the opening 811 frames decoded, none black, none skipped, sound in 5.1; the short one 848 of 848, none black, none skipped, its sound unbroken over the last 19 s, as far back as Android's record goes, and to its end.
- **The index:** without it the log says "has no stream at 183886044" and "skipped (no stream there", although the MP4 is there. With it the MP4 plays.
- **A skip isn't clean without the index.** The game stood on black with the scene's subtitles for 140 s, until pause and skip by hand (the scene has 216 s). With the index and no MP4 it was over after 0.1 s. The Runtime then knows the last frame and jumps to it.
- **Colors, against the same frame of the MP4 decoded by FFmpeg on the PC,** 0 to 255, the mean difference of a pixel: dark (frame 183, mean 47) MP4 0.4, original 1.8; bright (frame 731, mean 186) MP4 0.4, original 1.4. The averages of red, green and blue are within 0.5 of the PC's for all four. No difference to explain.
- **Which player:** `XRC_MOVIES=mp4`: the opening's MP4 beside its whole original plays, the original with no MP4 plays ("not from its MP4 (no MP4"), and with neither it is skipped. With `bink` and a stand-in the MP4 plays.
- **Options:** brightness 70, contrast 80, saturation 0 and colors "original" together: the bright frame's average is 125.1, where the four by the Runtime's own formula give 125.
- **Subtitles** stand over the MP4's picture. That they fit the words is the owner's to hear.
- **Afterwards:** `saves-state.sh compare` "as it was", the movie folder's names, sizes and times, `ff13.cfg`, the media volume (3) and the last game's log as before. The Runtime's own list `vk_pipelist.bin` grew from 284 to 556 bytes, as after any game.

**Beyond this ticket, written down and not built**

- **Today's App has the black wait.** It writes stand-ins without an index (`DepotPlan`), so without cutscenes a new game begins with up to 3.6 minutes of black, unless the Player pauses and skips. The words on black of ticket 76 are probably that. Its own line is `XRC_MOVIES=bink`, tried here only with `mp4`; the skip is the same code, and the owner's log of 2026-12-24 has it with `bink`. Tickets 82, 85 and 89 say "skipped cleanly" and need the index for every stand-in; it can't be made from the 4 KB, but the headers of the later cutscenes stand at known places in the original.
- **A clip shorter than its scene** leaves the rest of the scene black: for checks, skip the rest by hand; for a real one, the frames have to be the original's.
- The Nova's controller gives another name to the kernel since a restart ("Retroid Pocket Controller"), so every script that presses it refused. `adb.sh` takes both names now.

**Decided without asking**

- The middle cutscene is `z016_us`'s second and not one of a smaller file: a new game opens it, so nothing has to stand under another's name
- `cutscene.sh` renames an original and never deletes one
- `cutscenes-check.sh` raises the media volume to 8 for its minutes and puts it back

**Release notes:** nothing reaches Players; the App is unchanged.

### 2026-12-28: the Thor Max

The debug App of `cutscenes` (b0ee999), a Build made by the App itself (312 files, 4 min 44 s), the shaders' preparing skipped, the owner's options and Mods, their 36 whole originals. `cutscenes-check.sh --none` passed whole; `--short` but for one line.

- **The opening from its MP4,** beside its whole original: a peek of 27 s, 790 frames, none black, none late, with sound. Pictures: `screenshots/80-thor-*.png`
- **The middle cutscene with the index and no MP4:** over after 0.1 s
- **`z020_us` in its place, whole:** 848 of 848 frames decoded, none black, the sound unbroken to its end, four times. The frames were counted in the first of these alone, and there the game was told once that it was a frame late ("1 skipped"). The same half minute had one frame of 200 ms. The shaders weren't prepared, which would explain it; that isn't shown. In the later ones the line about the frames never came, since it takes the skip of the scene's rest: twice the skip wasn't taken, for a reason nobody looked at, and in the last the device was asleep, its lid closed by the look of Android's log (a sleep key, 18:33)
- The frames were counted twice more the same evening: next entry

**As before afterwards:** the Saves ("as it was", nothing added under `cdrive`), names, sizes and times of the 72 files in the movie folder, `ff13.cfg`, the volume (6), the last log. The original of `z016_us` was renamed and put back; as its time was another after the second run, its content was compared with the PC's by SHA-1: the same. New there: the Build, what Prepare downloaded, and some 40 s of prepared shaders. Android's question about notifications was closed unanswered, and the App's note of having asked was taken away again, so that the owner is asked; so were its marks of the games that the checks ended by force.

**Seen on the way, not built**

- **With the owner's "Gamepad scanning: Once"** (`XRC_PAD_ONCE=1`) the game took no Start in three starts, though the Dock took the controller; with 0 it did, each time. Why isn't known, and the owner played with that option the same day
- **A direction held for 0.1 s goes round the whole title menu** on this device, back to where it was. A first version of the check pressed on after that, into Load Game, up to "Load this data?"; nothing was loaded or saved. It presses A now only where it saw the hand

**The scripts since then:** `cutscene.sh` has `away` and `folder`, undoes in reverse order, and puts the time of a renamed original back (`cutscene-test.sh`). `cutscenes-check.sh` works on both handhelds. `--original` now expects the index that the App writes. Neither that part nor the new way through the title has run on the Nova since the change.

### 2026-12-28, later: the last line, on the Thor Max

The App prepared the shaders from Settings, Shaders (46,589 combinations, 10 min 32 s, the screen on, on the charger). Then `cutscenes-check.sh --short` twice, every check passed: 848 of 848 frames decoded, none black, **none late**, the sound unbroken to its end.

- **The late frame didn't come again:** one in three counted playbacks, without prepared shaders. What it came from isn't known. That half minute has one frame of 200 to 270 ms in all three, so the shaders don't explain that hitch, and where it lies wasn't looked at
- **The lost skips** didn't come again either: it went through at the first press, twice. The log kept of the last run before has the game in the background and back five times during the playback, so the device was falling asleep and waking all along, its lid shut by the look of it. The two before left no log. The check now says when the game left the front
- **The question "Begin playing in NORMAL MODE?"** stood at No in two runs before these, for each press moved the hand by two lines: the owner's speed of 3x was on. The check holds each press for another time than the one before
- **Afterwards:** the Saves "as it was", the 72 files of the movie folder, `ff13.cfg` and the volume as before, the App closed. The prepared shaders stay

**Unrun since these changes:** `--original`, `--none` and `--options` on the Nova.
