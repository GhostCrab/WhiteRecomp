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

- **The levels:** both stay, Good is the default, with the values suggested here: Good `rate=4500000`, `coarsest=26`, Smallest `rate=2000000`, `coarsest=30`; on the PC `--crf 20` and `--crf 25`. The owner watched the clips on the Nova: "maybe the 4 looked the best for the 'fast' set? they all looked very similar on all sets, to be honest. The resolution on the nova screen might have been to small to make differences in encoding noticable. the 'pc' sets had a weird speed up first second or 2, which was the only problems I noticed in any of the sets." Fast 4 was Good.
- **The exception in the rule "the game's memory is the game's":** the owner agreed to it as it stands in 81c2676, passed on by the orchestrator: `ours()` alone, the hook's own blocks, in a mode where no game runs. It covers no wider access; anything beyond it is a new question for the owner.

### 2026-12-28: in the App, and what makes the sizes

**In the App's own process** (`SmallerService`, a Build made by the App in 6 s): `z020` in front 11.8 s, after Home 11.7 s, with the screen off 11.5 s; adb's shell needed 11.2 s. The process stays in Android's `foreground` group of cores and the fastest core at its full clock in all three, so what slowed preparing shaders isn't here. 220 MB at most.

**An average alone doesn't make a small size.** The first try's way (an average rate, VBR) keeps calm scenes good and starves fast ones, and the Nova's H.264 encoder has no constant quality. Asked in addition how coarse a picture may get at most (`coarsest=`, Android's `video-qp-max`), it goes above the average where a scene needs it. Two whole cutscenes (`z000`, 172 s with much motion; the first of `z016`, 126 s, dark), 20 s of three scenes, VMAF against a nearly lossless copy (mean, and the twentieth of the pictures that is worst):

| Asked for | `z000` / `z016` | Dark | Bright | Fast | All 3.7 hours, about |
|---|---|---|---|---|---|
| 5 Mbit/s | 110 / 69 MB | 97.3, 93.5 | 97.1, 94.6 | 98.2, 88.1 | |
| 3 Mbit/s | 75 / 48 MB | 95.6, 90.6 | 95.0, 90.5 | 91.5, 74.8 | |
| 2 Mbit/s | 57 / 37 MB | 93.4, 85.8 | 91.4, 86.8 | **82.1, 56.8** | |
| 1.2 Mbit/s | 39 / 27 MB | 88.7, 71.3 | 87.4, 72.4 | **59.9, 48.1** | |
| 4.5 Mbit/s, 26 (**Good** for now) | 103 / 66 MB | 97.3, 93.4 | 97.0, 94.5 | 99.5, 97.0 | 7.4 GB |
| 3 Mbit/s, 28 | 82 / 48 MB | 94.5, 88.0 | 95.0, 90.3 | 98.3, 93.1 | 5.7 GB |
| 2 Mbit/s, 30 (**Smallest** for now) | 62 / 39 MB | 93.5, 85.4 | 91.4, 86.8 | 96.0, 88.5 | 4.4 GB |
| 1.3 Mbit/s, 33 | 48 / 29 MB | 89.5, 79.5 | 89.0, 76.8 | 89.0, 79.2 | 3.4 GB |
| PC, `--crf 20` | 104 / 70 MB | 97.3, 93.6 | 95.1, 90.3 | 99.9, 99.8 | |
| PC, `--crf 25` | 59 / 38 MB | 94.8, 89.2 | 89.9, 81.6 | 98.3, 93.1 | |

The original has 273 / 184 MB, and all of them 21.4 GB. The last column goes by these two cutscenes' bytes for a second, so it is an estimate. B frames and a longer way between pictures that stand alone gained nothing worth having (93.3 and 93.8 against 93.4 on `z020`).

**Where the bound isn't there:** Android 10 and 11 have no word for it, and an encoder may refuse it: the hook then asks for an average half as high again. An encoder that passes it over in silence works by the average alone: fast scenes look worse, and nothing fails. The first two were tried on copies of the hook made to behave so; the last can only be seen on such a device, where `smaller-check.sh --hook` fails and says so.

**The clips** (what they are: `clips-key.txt` in the run's folder, not for the owner before they have picked): 20 s of a dark, a bright and a fast scene, each as the original and in the four bounded sizes, numbered at random, the files of a scene of one length in bytes. Beside them, in a folder of their own, the PC's two for each scene. Which of them are Good and Smallest is settled below.

### 2026-12-28: the long run, two at once, H.265, and the PC clips' start

**Fourteen cutscenes of fourteen files, 18.9 minutes of film, in the App with the screen off,** first as Good, then at once again as Smallest:

| | Good | Smallest |
|---|---|---|
| Time | 7 min 1 s | 7 min 3 s |
| Speed against the film | 2.7 times | 2.7 times |
| Memory at most | 220 MB | 219 MB |
| Processor, hottest core | 43 to 57 °C | 45 to 59 °C |
| Board, from and to | 32 to 39 °C | 39 to 42 °C |
| Battery, on the charger | 28 to 30 °C | 30 to 31 °C |
| Size for a second of film | 423 to 859 KB, 593 on average | 292 to 571 KB, 360 on average |

(The sizes include `z000` and the first of `z016` from before: 16 cutscenes, 24 minutes.) It never became slower as it went on. For comparison, the game itself has this processor at 57 to 67 °C.

**For all 3.7 hours:** about **85 minutes** of converting in either level, and 7.9 GB as Good or 4.8 GB as Smallest, in place of 21.4 GB. `SmallerLevel` names a twentieth more, 8.3 and 5.1 GB, and asks for free space by almost twice the average. The time is the same in both because the game's decoder decides it (62 % of it; the picture's range 18 %, the sound 9 %, waiting for the encoder 1 %).

**Several at once are faster:** measured over adb's shell, where one alone took 68 s for 126 s of film: two took 75 s together (1.8 times as fast), four 70 s (nearly 4 times). In the App one alone is quicker (44 s), so the gain there will be smaller; that isn't measured. It would need a process for each. Not built: 85 minutes with the screen off, while one may play in between, didn't seem to call for it.

**H.265:** `z020` made as H.265 by the same hook plays through the Runtime as it is, on the Nova: 848 of 848 pictures, none black, none skipped, the sound unbroken. At the same look (VMAF) the two cutscenes above take 121 MB in place of 169 (near Good) and 77 in place of 101 (near Smallest, with the fast scene a little worse): about a quarter less, some 2 GB of Good's 8.

**The speed-up at the start of the PC's clips was the cutting, not the converter.** Those clips were copied out of whole MP4s without encoding again, which has to begin at the last picture that stands alone: 100 to 202 pictures (3.3 to 6.7 s) lie before the clip's start, and an entry in the MP4 (its edit list) tells a player to leave them out. The Nova's player rushes through them instead. Upstream's whole MP4s have none of that: in the owner's `z000_us` beside the PC's game, in `z016_us`, `z020_us` and one made with `--crf 20`, the first picture stands at 0, every step is 33.4 ms, and picture and sound start together. Nothing for 87 and 88 to do, as long as they send whole MP4s. The handheld's clips began at such a picture, so they had none before the start.

**Found on the way and mended:** `cutscene.sh back`, run a second time after it had failed, deleted a file that it had just put back (781bbf0). It took an index that the App had written, which the App wrote again. The two originals on the Nova are the PC's by SHA-256.

**The Nova afterwards:** clips, sample originals and the trial's programs are gone, 12 GB free, Saves as they were, the App with a Build of its own of this ticket's hooks.

**Open decision (owner)**

- **H.265 for a quarter less?** My suggestion is no: 8 or 5 GB are small enough, H.264 is what Upstream's own converter makes, and the PC would need longer for it. For a yes, one look on the Thor Max is missing

**Decided without asking**

- One cutscene at a time, not several
- The size named to the Player is a twentieth above what was measured

**Release notes:** the App makes cutscenes smaller on the device (ticket 83 has the page). A new Build is needed, seconds. No new permission. Android 10 and 11 can't bound how coarse a picture gets, so files are larger there and fast scenes less good. A cutscene that can't be made fails closed: its original stays.

**To do at the end of the spec, in the last round on the handhelds:** an MP4 made by a handheld played on the Thor Max (`cutscenes-check.sh --short` with it in CLIPS). The owner plays there now.
