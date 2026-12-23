# 17: The game's download, repair and the cutscenes switch

**What to build:** The Download step: depot 292122 fetched from Steam on the device by DepotPlan and DepotDownloader, in a foreground service with progress in a notification, with Repair and the cutscenes switch.

**Stories:** 19, 20, 21, 22, 23, 24, 25

**Blocked by:** 16 (Steam sign-in)

**Status:** ready-for-agent

- [ ] DepotPlan and DepotDownloader in the core, with JVM tests: files already valid skipped, retries, resuming, a wrong SHA-1, no space left, cutscenes left out as 4 KB stand-ins
- [ ] Goes on after a pause, a dropped connection, a reboot and a closed App
- [ ] The notification permission is asked for once, when the Player starts the first download, with a line saying it is for progress. If refused, the download runs all the same, with progress inside the App (the owner's decision, ticket 07)
- [ ] At Android 15's 6-hour limit the download pauses and keeps what it has, a notification says "Download paused by Android: open WhiteRecomp to continue", and opening the App continues it with no other press (the owner's decision, ticket 07). Proved in JVM tests, and on Android 15 when such a device is at hand
- [ ] Home says Download until the whole game is there. Today the core's `GameFiles` (ticket 10) goes by the game's program alone, as the Runtime does, so a download that got that file first would say Build or Play too early
- [ ] The download goes to the place `GameFiles` names (ticket 15), its card or folder included. A download and a move of the files (`MoveService`) never run at the same time: starting one says that the other runs
- [ ] A download into a folder that holds part of the game (a move that was cancelled, "Don't move") uses the files that are whole
- [ ] `XRC_MOVIES=bink` is written when cutscenes are included
- [ ] On the Nova: Repair on the files already there downloads nothing; one damaged file is found and fetched again. A full download is run on the Thor Max, which has the room (the owner, 2026-12-22)
