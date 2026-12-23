# 17: The game's download, repair and the cutscenes switch

**What to build:** The Download step: depot 292122 fetched from Steam on the device by DepotPlan and DepotDownloader, in a foreground service with progress in a notification, with Repair and the cutscenes switch.

**Stories:** 19, 20, 21, 22, 23, 24, 25

**Blocked by:** 16 (Steam sign-in)

**Status:** ready-for-human

- [x] DepotPlan and DepotDownloader in the core, with JVM tests: files already valid skipped, retries, resuming, a wrong SHA-1, no space left, cutscenes left out as 4 KB stand-ins
- [ ] Goes on after a pause, a dropped connection, a reboot and a closed App
- [ ] The notification permission is asked for once, when the Player starts the first download, with a line saying it is for progress. If refused, the download runs all the same, with progress inside the App (the owner's decision, ticket 07)
- [ ] At Android 15's 6-hour limit the download pauses and keeps what it has, a notification says "Download paused by Android: open WhiteRecomp to continue", and opening the App continues it with no other press (the owner's decision, ticket 07). Proved in JVM tests, and on Android 15 when such a device is at hand
- [x] Home says Download until the whole game is there. Today the core's `GameFiles` (ticket 10) goes by the game's program alone, as the Runtime does, so a download that got that file first would say Build or Play too early
- [x] The download goes to the place `GameFiles` names (ticket 15), its card or folder included. A download and a move of the files (`MoveService`) never run at the same time: starting one says that the other runs
- [x] A download into a folder that holds part of the game (a move that was cancelled, "Don't move") uses the files that are whole
- [x] `XRC_MOVIES=bink` is written when cutscenes are included
- [ ] On the Nova: Repair on the files already there downloads nothing; one damaged file is found and fetched again. A full download is run on the Thor Max, which has the room (the owner, 2026-12-22)

## Comments

### 2026-12-23: built; nothing has been downloaded yet

It needs the owner's sign-in (ticket 16). Everything but Steam's own side is tested.

**What was built**

- **The core:** `DepotPlan`, `DepotDownloader`, `GameDownload` (the Player's wish, kept in a record, and the run)
- **`JavaSteamDepot`:** the adapter, from ff9-recomp-android's `SteamFiles.java`
- **`DownloadService`** with a Pause button on its notification, and **`DownloadPane`**: setup's Download step, and "Repair the game" on Settings' Steam tab

**Tests and their seams**

- **Seam 1:** `GameDownloadTest` (26), over real files in a temporary folder and a Steam of the test's own (`FakeDepot`)

**Not proved**

- **Any download from Steam.** To do once somebody is signed in: Repair on the Thor Max's files, one damaged file, then a whole download there, and Repair on the Nova
- **Speed and memory** with 8 chunks at a time
- **Android 15's 6-hour limit:** neither handheld has Android 15

**Skipped, as the owner asked** ("no checks, skip ci stuff"): the commit hook, CI, the code review and the device check scripts

**Release notes**

- **A new permission that Android 13 and newer ask for:** notifications, once, with the first download. Refused, the download runs all the same
- **New network endpoints:** the download servers Steam names, when a download or repair runs
- **New libraries:** Bouncy Castle (MIT) and zstd-jni (BSD-2), whose native library is the APK's second beside the stub loader. The debug APK is 36.3 MB
- **Storage:** `game-download.txt`, `game-download-checked.txt` and `notifications-asked.txt` in the App's private folder; `.part` files in the game's folder during a download. `XRC_MOVIES=bink` in `ff13.cfg` once the cutscenes are whole
- **New failures, all closed:** a file that isn't as Steam has it never gets its name
- **The pinned Upstream release and the Toolchain kit are unchanged**

**Open decisions (owner)**

1. **Mobile data:** a download runs over it like over Wi-Fi, with no question. 19 to 62 GB can be costly
2. **During a repair that finds something damaged or missing** (cutscenes aside) Home says Download, and the game can't be played until that is fixed
3. **Cutscenes can be added later, not taken away:** a repair with them off leaves whole ones
4. **The wording** of the Download and Repair pages

**Decided without asking**

- **The program is downloaded last,** in place of a mark that says whether the game is whole
- **A lost connection** is waited for, trying again every 30 s, and given up after 40 tries without a new byte
- **Changing the game's place** waits until a running download is paused
- **A damaged file** has only its damaged chunks fetched again
