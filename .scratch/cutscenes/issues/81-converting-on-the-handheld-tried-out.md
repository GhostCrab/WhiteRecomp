# 81: Converting on the handheld, tried out

**What to build:** A trial that answers whether the handheld can make a cutscene smaller by itself: the game's own decoder, outside of a game, feeds Android's encoder, and the result plays. With the figures that decide how the rest is built, and clips from which the owner picks the quality.

**Stories:** 5, 6, 52, 53

**Blocked by:** 80 (MP4 cutscenes play on both handhelds)

**Blocks:** 83 (Make smaller), 88 (The PC program converts them)

**Status:** resolved

- [x] The game's library starts in a mode of ours, as the preparing of shaders does, opens `z020` (28 s) with the game's decoder and writes an MP4 with Android's encoder, picture and sound. Or what stands in the way, which routes were tried, and what else there is *(it works, by the first route tried, in the App's own process on the Nova)*
- [ ] The result has the original's number of frames, size without its padding, and rate, sound in 5.1 of the same length, and the colors of the MP4s of ticket 80. It plays on both handhelds *(all of it on the Nova. One made by a handheld played on the Thor Max is to do in the last round at the end of the spec; Upstream's MP4s play there since ticket 80)*
- [x] No Save and no option is read or written, nothing is seen or heard, the game's own start isn't reached *(Saves compared before and after; `ff13.cfg` is never looked for; the process has no Activity and opens no sound output; the hook's test fails if the game's start is reached)*
- [x] **Figures on the Nova,** each taken once: time for a second of cutscene, temperature after a longer one, memory, size. With the App in front, after Home, and with the screen off: preparing shaders was about 6 and 14 times slower there. If this is much slower too, what helps against it *(not slower)*
- [x] What is the slow part, decoding or encoding, and whether two cutscenes at once are faster *(decoding; yes, 1.8 times)*
- [ ] H.265 once: whether it plays on both through the Runtime as it is, and how much it saves at the same look *(plays on the Nova, saves about a quarter; the Thor Max only matters if it is wanted)*
- [x] **Clips for the owner:** the same 20 seconds of a dark, a fast and a bright scene as the original and in three or four sizes, on a handheld, without saying which is which. The owner picks the levels Good and Smallest, or one, and their values are in the spec
- [x] The same clips from Upstream's converter on the PC, with the values that look like the two levels *(`--crf 20` and `--crf 25`)*
- [x] The figures are in Comments, with what they mean for all 3.7 hours. No limit is set on the time (the owner). **If converting doesn't work on the handheld, the owner is told, 83 to 86 are written anew or dropped, and 87 and 88 come first**
- [x] The hook's own test, in seconds. The ledger has its rows: the decoder's calls, their layouts and how to look at them with a new release *(`smaller-check.sh --hook`, 9 s; the ledger's "Making cutscenes smaller")*
- [x] The trial's code is good enough to go on with in ticket 83, or lies on a branch named here. Nothing of the game's cutscenes is in the repo *(83 is built on it)*

## Comments

`game-hooks/smaller.c` makes them in a process without the game; 14 cutscenes in a row on the Nova stayed at 59 °C at most.

- **Speed:** 2.7 times as fast as they play, about 85 minutes for all, an estimate
- **Size:** 8.3 GB for Good, 5.1 GB for Smallest, in place of 21.4, an estimate
- **An average rate alone starves fast scenes,** so the coarsest picture is bounded (`coarsest=`). Android 10 and 11 can't bound it: larger files, worse fast scenes

**The owner decided (2026-12-28):** both levels stay, Good is the default; `smaller.c` may write its own blocks where no game runs, and nothing wider.

**Open (owner):** H.265, a quarter smaller. Suggested: no.

**Left:** an MP4 made by a handheld, played on the Thor Max.

The full notes are in git: `git show 1ca9384:.scratch/cutscenes/issues/81-converting-on-the-handheld-tried-out.md`.
