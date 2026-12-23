# 15: The setup flow and the storage step

**What to build:** The guided first run (Welcome, Storage, Steam sign-in, Download, Prepare, Build, Done), resuming at the step the **Player** left, with the Storage step working. The core's SetupFlow gives the step from what is on the device, and StorageChoice lists the places with their free space. Later steps say they are coming until their tickets fill them, and a step whose result is already there is passed over: with the Nova's files, setup goes straight to Done.

**Stories:** 2, 3, 6, 7, 8, 9, 10, 11

**Blocked by:** 10 (The Launcher's Home)

**Status:** resolved

- [x] SetupFlow and StorageChoice in the core, with JVM tests for every step, for resuming, and for a step undone later (files deleted)
- [x] Home (the core's `Home` and `GameFiles`, ticket 10) says Set up until the game's folder exists and Download from then on, so the Storage step makes the folder. With the game outside App storage, `GameFiles` looks where `game_dir.txt` points
- [x] The core decides which page the Launcher shows when it is opened, restored by Android or brought forward, with JVM tests; today `LauncherActivity` does. Restoring a page whose reason had gone crashed it once (ticket 10)
- [x] Setup says before it starts how much space and time it needs: about 19 GB for the game, 43 GB more with cutscenes, and about 1.2 GB for the Build in the App's private folder wherever the game goes
- [x] App storage is the default and asks for no permission. "All files" access is asked for only when the Player picks an SD card or another folder
- [x] The game starts from a folder outside App storage, through the Runtime's `game_dir.txt` (`docs/upstream-touchpoints.md`), shown on the Nova's SD card with the owner's agreement
- [x] Changing the place later, in Settings, offers to move the files. An interrupted move loses nothing
- [x] The Player is told that uninstalling the App deletes App storage

## Comments

### 2026-12-22: built (ticket 15)

Built beside ticket 25, in a worktree of its own, with the Thor Max as the device. **The game from an SD card was shown on the Thor Max's card,** not the Nova's: the Nova was in use by ticket 25, and the Thor Max is free to use.

**What was built**

- **Setup** (`SetupPage`, the core's `SetupFlow`): Welcome, Storage, Steam sign-in, Download, Prepare, Build, Done. The step is worked out from what is on the device each time. Welcome and Storage work, and the four after them say that they come later. It replaces `LaterPage`
- **Storage** (`StoragePane`, `PlacePicker`, the core's `StorageChoice`): the same list in setup and in Settings: App storage, each SD card, or a folder picked in Android's picker, with free space and what choosing it means
- **The chosen place** is kept in the Runtime's `game_dir.txt`. `GameFiles` reads it as the Runtime does, and tells a place that is gone, and one the App lost its access to, from no place at all
- **Moving the game** (`MoveService`, the core's `GameMove`): copies everything, switches the game over, then deletes the old files; on one volume it renames the folder
- **The page the Launcher shows** is the core's decision now (`LauncherPage`)

**Tests and their seams**

- **Seam 1:** `SetupFlowTest` (7), `StorageChoiceTest` (15), `GameFilesTest` (5), `LauncherPageTest` (5), two more in `HomeTest`. **A seam beyond the ticket's list:** `GameMoveTest` (21), on real files in a temporary folder. It cuts a move, a rename and a cancelled move short at every step and checks that a whole copy of the game is left each time
- **Seam 2, by hand on the Thor Max:** below. `home-check.sh`, `game-start-check.sh` and its fake-device test follow the change. **`home-check.sh` hasn't been run since;** `game-start-check.sh` passed on the Thor Max

**Record** (AYN Thor Max, Android 13, a 256 GB exFAT card)

- The game's files, 215 of them, 19.7 GB (cutscenes left out but the first), moved from App storage to the card in about 11 minutes, 40 to 50 MB/s, with one kill in between. The names and sizes were the same afterwards, and two of the largest files' SHA-256 matched the PC's
- It went on with the screen off. Killed in the middle of a file, it went on when the App was opened, with no press, and began that file again
- The game was started during the move and still ran when the game was switched to the card. All 215 old files stayed until it ended, then went within 5 seconds
- The game started from the card: "the game: /storage/721F-BB8D/FINAL FANTASY XIII", 55719 translated functions, a swap chain
- A move back to App storage was cancelled at 1.2 GB: its copies went, and the game stayed on the card
- With "All files" access refused, nothing changed and the page said so; taken away later, Home and setup said that it is missing
- An on-device Build took 332 s through `adb shell` there

**Not proved**

- **A card pulled out during a move,** by hand: ticket 09. The core's tests cover either place going away
- **The rename on a device:** only a folder on the storage the game is on already leads to it. The core's tests cover it
- **Android 10,** where App storage alone is offered, and Android 15's 6-hour limit

**Review fixes**

- **Spec:** Home and setup could send the Player round in a circle after a card was put back in, and Play didn't look again whether the card was still there; a new place that failed right after the switch left no way back to the old files, though they were whole; a cancelled move started again if the App was killed while cancelling; a move cut short could be refused for the room its own unfinished file took; a picked folder never showed its free space; a game could be started in the moment its folder was renamed; files weren't forced onto the storage before the originals were deleted
- **Standards:** X pressed whatever had the focus, "Move" included: the Launcher and its questions now take X and Y; "Cancel the move" stayed when it could no longer do anything; two platform rows; `home-check.sh` left a mark behind
- **Found on the Thor Max:** the Storage tab opened during a move showed no progress
- **Left as they are:** Home and the Storage tab each word the same states for themselves, and the sizes in Welcome's text are written out

**Release notes**

- **A new permission in Android's list, off until the Player switches it on:** "All files" access (`MANAGE_EXTERNAL_STORAGE`). Asked for only when an SD card or another folder is chosen. Granted without asking: foreground service (two entries) and wake lock, for moving the game
- **Storage:** `game_dir.txt` in the App's folder when the game isn't in App storage; `setup-welcomed.txt` and, during a move, `game-move.txt` in the App's private folder. A game already in App storage stays as it is, with nothing to migrate
- **No new network endpoint. The pinned Upstream release and the Toolchain kit are unchanged**
- **New failures, all closed:** a place that can't be reached or written to changes nothing and says so. The App never falls back to another copy of the game by itself

**Open decisions (owner)**

1. **An SD card needs "All files" access,** as the spec has it, and the game stays there after an uninstall. The other way: the App's own folder on the card, which needs no permission, but goes with the App
2. **A place with too little room can still be chosen,** with a line saying so
3. **"Don't move"** changes the place and leaves the old files, which keep taking up space
4. **An unfinished move goes on by itself** when the App is opened, as a paused download will
5. **The wording** of Welcome, Storage and the questions, shown in screenshots

**Decided without asking**

- **The game can be played during a move;** the old files wait for it to end
- **Welcome is shown once,** also when the files are deleted later
- **A picked folder** gets a folder `FINAL FANTASY XIII` in it, unless it is the game's own already
- **A folder with other files in it** is refused for a move
- **A chosen place that is gone** never makes the App use another copy of the game
- **The move's notification** stays out of sight until notifications are allowed, which ticket 17 asks for
- **Android 10** offers App storage alone

### 2026-12-22: open decisions settled

**The owner decided** (shown six screenshots from the Thor Max)

1. **The game goes to the top of the SD card,** with "All files" access, and stays there when the App is uninstalled. Confirmed
2. **A place with too little room can be chosen,** and its row says so. Confirmed
3. **"Don't move" stays,** beside Move and Cancel. Confirmed
4. **The Thor Max keeps the game** on its SD card and the Build folder, for the coming tickets

**Decided without asking**

- **An unfinished move goes on by itself** when the App is opened: the owner decided the same for a paused download (ticket 07)
- **The wording** stays as shown, open to change at any time
- **App storage** is in the glossary. No ADR: each of these is easy to change later

### 2026-12-22: retro

- **A session keeps to its own handheld:** `scripts/worktree.sh --device` pins a worktree's device scripts to one (`device-checks/device.env`, read by `adb.sh`), through an adb server of its own. With several devices and none chosen, `adb.sh` says so. It copies the linters too: this ticket's checks had skipped them
- **Two sessions on two tickets,** and how the second one gets onto `main`: `docs/agents/ticket-workflow.md`
- **Helpers for any app's screen** in `adb.sh`: `press_starting`, `tap_text`, `on_screen`. An empty name presses nothing
- **A move's progress line** is drawn only when its text changed: on the Thor Max the screen was read 5 times out of 5 during a move
- **`home-check.sh`** works with the game on an SD card, and at any screen size. It passed on the Thor Max (56 checks), so nothing changed by this ticket is left unrun
- **The fake adb** starts three programs fewer for each call: a part of `game-start-test.sh` takes 11 s, not 15
