# 90: The Build runs during the download

**What to build:** In setup, Prepare and the Build run while the game downloads, since neither needs the game's files. The shaders can then begin as soon as the 19 GB are there. It saves a new Player about 6 to 8 minutes.

**Blocked by:** 89 (The cutscenes come last, and setup goes on without them)

**Blocks:** None

**Status:** ready-for-agent

- [ ] Once the download has begun in setup, Prepare begins by itself, and the Build after it. Only on the way to the first game library: with one there, a Build waits for a press, as today
- [ ] Setup shows both at once: the steps that run are marked, and the progress bar of ticket 89 stays at the top
- [ ] The Build done first: setup says that it waits for the game's files, then goes on to the shaders by itself. The game there first: setup shows the Build, as today
- [ ] On mobile data there is one question, which names the game and what Prepare downloads together
- [ ] The check for free space counts what the Build needs too where both are on the same storage, before anything begins
- [ ] A Build that fails, is cancelled or pauses on a low battery doesn't touch the download, and a download that stops doesn't touch the Build
- [ ] After the App or the device was closed, both go on where they were
- [ ] Setup's words on time count it
- [ ] JVM tests for setup's steps with either one done first, failed or paused, and for the one question
- [ ] On one handheld: both side by side once, with the time each took and the highest temperature. If the Build slows the download down so much that nothing is won, that goes to the owner before the rest is built

**Found (2026-12-25)**

- The Builds page already offers a Build before the game's files are there (v1's ticket 19). Setup alone asks for the game first
- A Build takes about 6 minutes on a Snapdragon 8 Gen 2 and heats the processor to 96 °C on the Thor Max. Prepare downloads 111 MB
