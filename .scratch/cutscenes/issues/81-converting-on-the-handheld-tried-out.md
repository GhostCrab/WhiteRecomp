# 81: Converting on the handheld, tried out

**What to build:** A trial that answers whether the handheld can make a cutscene smaller by itself: the game's own decoder, outside of a game, feeds Android's encoder, and the result plays. With the figures that decide how the rest is built, and clips from which the owner picks the quality.

**Stories:** 5, 6, 52, 53

**Blocked by:** 80 (MP4 cutscenes play on both handhelds)

**Blocks:** 83 (Make smaller), 88 (The PC program converts them)

**Status:** ready-for-agent

- [x] The game's library starts in a mode of ours, as the preparing of shaders does, opens `z020` (28 s) with the game's decoder and writes an MP4 with Android's encoder, picture and sound. Or what stands in the way, which routes were tried, and what else there is *(it works, by the first route tried; on the Nova over adb so far, not yet in the App's own process)*
- [ ] The result has the original's number of frames, size without its padding, and rate, sound in 5.1 of the same length, and the colors of the MP4s of ticket 80. It plays on both handhelds
- [ ] No Save and no option is read or written, nothing is seen or heard, the game's own start isn't reached
- [ ] **Figures on the Nova,** each taken once: time for a second of cutscene, temperature after a longer one, memory, size. With the App in front, after Home, and with the screen off: preparing shaders was about 6 and 14 times slower there. If this is much slower too, what helps against it
- [ ] What is the slow part, decoding or encoding, and whether two cutscenes at once are faster
- [ ] H.265 once: whether it plays on both through the Runtime as it is, and how much it saves at the same look
- [ ] **Clips for the owner:** the same 20 seconds of a dark, a fast and a bright scene as the original and in three or four sizes, on a handheld, without saying which is which. The owner picks the levels Good and Smallest, or one, and their values are in the spec
- [ ] The same clips from Upstream's converter on the PC, with the values that look like the two levels
- [ ] The figures are in Comments, with what they mean for all 3.7 hours. No limit is set on the time (the owner). **If converting doesn't work on the handheld, the owner is told, 83 to 86 are written anew or dropped, and 87 and 88 come first**
- [x] The hook's own test, in seconds. The ledger has its rows: the decoder's calls, their layouts and how to look at them with a new release *(`smaller-check.sh --hook`, 9 s; the ledger's "Making cutscenes smaller")*
- [ ] The trial's code is good enough to go on with in ticket 83, or lies on a branch named here. Nothing of the game's cutscenes is in the repo

## Comments

### 2026-12-28: `z020` made on the Nova, and played there

**It works.** `z020_us` (28.3 s, 46 MB) becomes an MP4 of 15 MB in 11.2 s, two and a half times as fast as it plays, with the sound and the picture of the PC's. Over adb's shell so far, by a game library linked on the PC with the Build's flags; the App's own process, the figures and the clips come next.

- **How:** `game-hooks/smaller.c`. The App (or a small program over adb) loads the game library and calls `whiterecomp_smaller_start` with a request file. The Runtime loads the game and the game's decoder (0.08 s), and the hook takes over just before the game's entry. No Activity, no window, no graphics, no `ff13.cfg`, no `ff13.log`, no Saves' sync: none of that is reached. So it isn't bound to a screen, as preparing shaders is.
- **Against the PC's MP4 of the same cutscene:** 848 pictures both; the sound of all six channels in the same place to the sample, alike to 0.998 or more; tags the same. Against a nearly lossless one, at the first rate tried (5 Mbit/s asked for, 3.9 given): VMAF 98.8, where Upstream's converter has 99.5 with 4.8 Mbit/s. A hard cut to another scene costs one softer picture (seen at 3 places).
- **In the game:** `cutscenes-check.sh --short` with this MP4 in the middle cutscene's place: 848 of 848 decoded, none black, none skipped, 5.1, sound unbroken to its end. The picture differs from the MP4's own frame by 0.4 of 255. Picture: `screenshots/81-made-on-the-nova-playing.png` in the run's folder.
- **Where the time goes** (11.2 s): the game's decoder 7.2 s, the picture's range and its way into the encoder 1.8 s, the sound 0.9 s, waiting for the encoder 0.1 s. The decoder is the slow part, and it runs on one core: the Runtime lets one thread of the game's run at a time.

**Two things about Android's AAC encoder that nothing says,** both measured against the PC's sound and held by the hook's test on any device it runs on: it takes the channels in AAC's own order (center, front pair, back pair, bass), whatever the channel mask says, and it puts 2,048 moments (43 ms) before the first. The MP4 can't tell a player to leave those out, so the first 43 ms of sound are left out in their place, and picture and sound stand together.

**What ticket 83 finds here**

- The request (its header has the lines): the original, any number of `make=PLACE FILE`, rate, codec. The status: how far, which one is in work, why it failed. An MP4 is `FILE.making` until it is whole and on storage. The request names what is still to be made, so a cut costs the cutscene in work. The test cuts it off and goes on.
- `SmallerService`: a foreground service in a process of its own, ":cutscenes", with its notification; `end()` stops it at once. It asks nothing about a running game, the battery, space or a Build: that is `CutsceneConversion`'s.
- `SmallerStart` in the debug APK begins it over adb.
- A library Built before this says "this Build can't make cutscenes smaller" and starts nothing. The hooks' id changes, so the App offers a Build again, which takes seconds.

**Tests:** `device-checks/smaller-check.sh --hook`, on the Nova in 9 s, with Android's own encoders and a made-up decoder: two cutscenes from one file decoded again and looked at (60 pictures each in their order, colors, each channel in its place, the length), cut off and gone on with, an original that ends early, another release's decoder, a place that can't be written. With a wrong channel order, without the 43 ms, with the full range left in and with the MP4 under its own name from the start, it fails as it should (tried on copies). `--compile-only` runs in `check.sh`.

**Beyond this ticket, written down and not built:** since ticket 82 the App writes `z016_us.win32.wmp.heads` itself, so `cutscenes-check.sh` finds its place taken and stops ("is on the device already"). It ran here with the App's index moved aside and put back. The check needs that built in.

**Open decision (owner), settled below**

- **The rule that a hook reads the game's memory only through the checked reader, and never writes it, has a second exception,** beside `prepare.c`'s: `smaller.c` gives the decoder blocks of its own from the Runtime's allocator, fills them and reads pictures and sound out of them directly, some 1.4 MB for each picture. It can't reach anything else that way (`ours()` answers for its own blocks alone), the decoder's own records go through the checked reader, and no game and no Save is there in this mode. `CODING_STANDARDS.md` and the check in `scripts/check.sh` name that one line. The rule is the owner's, so the exception is theirs to look at

**Decided without asking**

- The sound's first 43 ms go, and not the picture's place against it
- The sound ends with a whole frame of AAC's, up to 21 ms after the picture
- H.264 High with a picture that stands alone every 2 s; no B frames so far

### 2026-12-28: open decisions settled

- **The exception in the rule "the game's memory is the game's":** the owner agreed to it as it stands in 81c2676, passed on by the orchestrator: `ours()` alone, the hook's own blocks, in a mode where no game runs. It covers no wider access; anything beyond it is a new question for the owner.
