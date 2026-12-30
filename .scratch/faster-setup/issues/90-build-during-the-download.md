# 90: The Build runs during the download

**What to build:** In setup, Prepare and the Build run while the game downloads, since neither needs the game's files. The shaders can then begin as soon as the 19 GB are there. It saves a new Player about 6 to 8 minutes.

**Blocked by:** 89 (The cutscenes come last, and setup goes on without them)

**Blocks:** None

**Status:** resolved

- [x] Once the download has begun in setup, Prepare begins by itself, and the Build after it. Only on the way to the first game library: with one there, a Build waits for a press, as today
- [x] Setup shows both at once: the steps that run are marked, and the progress bar of ticket 89 stays at the top
- [x] The Build done first: setup says that it waits for the game's files, then goes on to the shaders by itself. The game there first: setup shows the Build, as today
- [x] On mobile data there is one question, which names the game and what Prepare downloads together
- [x] The check for free space counts what the Build needs too where both are on the same storage, before anything begins
- [x] A Build that fails, is cancelled or pauses on a low battery doesn't touch the download, and a download that stops doesn't touch the Build
- [x] After the App or the device was closed, both go on where they were
- [x] Setup's words on time count it
- [x] JVM tests for setup's steps with either one done first, failed or paused, and for the one question
- [x] On one handheld: both side by side once, with the time each took and the highest temperature. If the Build slows the download down so much that nothing is won, that goes to the owner before the rest is built

**Found (2026-12-25)**

- The Builds page already offers a Build before the game's files are there (v1's ticket 19). Setup alone asks for the game first
- A Build takes about 6 minutes on a Snapdragon 8 Gen 2 and heats the processor to 96 °C on the Thor Max. Prepare downloads 111 MB

## Comments

**Open:** no review by other agents: their budget is used up. A low battery's pause wasn't tried on a handheld.

**To reuse:** measured on the Nova with real files from Steam: the download went from 17.4 to 15.0 MB/s beside the Build, which took 5 min 5 s against 4 min 9 s alone. 95.9 °C at most.

**Decided without asking:**
- Setup shows the Build while both run. Once the game is Built it shows the Download step again, with a sentence that the shaders follow.
- A Build that failed or was cancelled is shown as long as the download runs. With that paused too, the download is shown.
- "Not now" to the one question holds for both.
- Prepare begins with the first piece of the game that arrives, also with WhiteRecomp out of sight.
