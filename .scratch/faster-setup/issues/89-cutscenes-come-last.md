# 89: The cutscenes come last, and setup goes on without them

**What to build:** A new Player who wants the cutscenes doesn't wait for them. The 19 GB of the game come first, then setup goes on to the Build and the shaders, and the game can be played, while the 43 GB of cutscenes still download. A progress bar at the top of the Launcher shows the whole download all that time.

**Blocked by:** None (can start immediately)

**Blocks:** 90 (The Build runs during the download)

**Status:** resolved

**The order**

- [x] With cutscenes chosen, everything else is downloaded first. Each cutscene that isn't there yet has its stand-in by then, and the game's program gets its name before the first whole cutscene is fetched
- [x] From then on setup goes on by itself to Prepare, the Build and the shaders. Home offers Play once the game is Built, as it does without cutscenes
- [x] The shaders are prepared while only cutscenes are still to come. While anything else of the game is missing, they wait as today
- [x] A cutscene that isn't there yet is skipped cleanly, and one that has arrived plays, also before the last one is there
- [x] Whatever else waits for the download's end today (adding a Mod, for one) is looked through: it waits only where missing cutscenes matter to it. Comments list what was changed and what still waits

**The progress bar**

- [x] While a download runs or is unfinished, a bar stands at the top of the Launcher on every step of setup after the Download step, and on Home. It stays in its place when the page below changes
- [x] It shows the whole download, not only the part under way: how much of the total is there, the percentage, about how long is left, and whether the game or its cutscenes are being fetched
- [x] It also says when the download is paused, waits for Steam, waits for an answer about mobile data, waits for a running game, or has stopped with a problem
- [x] Pressed, it opens the download's page, with Pause and Continue. It can be reached with a controller, and never takes the focus by itself
- [x] It goes away once the download is done. The Download step keeps its own progress, and nothing is shown twice there

**What must stay true**

- [x] The question about mobile data and the check for free space count the whole download, before anything begins
- [x] A pause, a lost connection or a failure during the cutscenes holds up neither setup nor Play
- [x] After the App or the device was closed, the download goes on, and setup is where it was. A download begun by an older version goes on too, with nothing fetched twice
- [x] A repair follows the same order: a game that lacks only cutscenes can be played meanwhile, and one with any other damaged file can't
- [x] Setup's words on time say when the game can be played and when the cutscenes are there
- [x] JVM tests for the order, for a download cut short in each part, for setup's step and Home while cutscenes are missing, and for what the bar says in each state
- [x] On one handheld: the shaders are prepared and the game starts while cutscenes download, with a look at how much slower each gets. The owner gets screenshots of the bar on a setup step and on Home

**Found (2026-12-25)**

- Cutscenes that were wanted are fetched in the order of Steam's list, between the other files, and the game's program after all of them. Setup and Home take a folder for the game by that program
- A preparing of shaders counts as a running game for the download. Cutscenes go on under one, as long as each takes its stand-in's place, so the two can run side by side. What stops it is only that the preparing refuses to begin while any download runs
- The line in the game's options that has it play whole cutscenes is written at the download's very end. With a stand-in in the folder the Runtime plays none of the whole ones without it (the touchpoints ledger, "Cutscene playback"), so it has to be there before the first game starts
- Setup's own estimate at 100 Mbit/s: 25 minutes without cutscenes, an hour and a half with them

**Goes with:** the smaller cutscenes (`.scratch/cutscenes/`). Tickets 82 and 85 change the same step and Home's line, and build on this one when it is done first.

## Comments

**Open:** the test App is left on the Thor Max.

**Decided by the owner (2026-12-29):** as built. The bar shows the game's download alone, not the making of smaller cutscenes. It opens Settings, Steam, from where B goes to Home.

**To reuse:** `GameDownload.onlyCutscenesLeft`. On the Nova, shaders were 4 % slower beside a download (8,686 combinations in 30 s against 9,033), and the download went from 5 to 4 MB/s.

**Decided without asking:**
- Beside cutscenes now go: shaders, adding a mod, making the mods' files. Still waiting for the whole download: another choice or a PC's cutscenes, smaller ones, a move, signing out, an update of the App.
- A mod can take the room that the cutscenes need: the download then stops and says so.
- With None picked, setup names Steam and the PC for later (the owner's wish).
