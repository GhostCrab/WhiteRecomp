# 15: The setup flow and the storage step

**What to build:** The guided first run (Welcome, Storage, Steam sign-in, Download, Prepare, Build, Done), resuming at the step the **Player** left, with the Storage step working. The core's SetupFlow gives the step from what is on the device, and StorageChoice lists the places with their free space. Later steps say they are coming until their tickets fill them, and a step whose result is already there is passed over: with the Nova's files, setup goes straight to Done.

**Stories:** 2, 3, 6, 7, 8, 9, 10, 11

**Blocked by:** 10 (The Launcher's Home)

**Status:** ready-for-agent

- [ ] SetupFlow and StorageChoice in the core, with JVM tests for every step, for resuming, and for a step undone later (files deleted)
- [ ] Home (the core's `Home` and `GameFiles`, ticket 10) says Set up until the game's folder exists and Download from then on, so the Storage step makes the folder. With the game outside App storage, `GameFiles` looks where `game_dir.txt` points
- [ ] The core decides which page the Launcher shows when it is opened, restored by Android or brought forward, with JVM tests; today `LauncherActivity` does. Restoring a page whose reason had gone crashed it once (ticket 10)
- [ ] Setup says before it starts how much space and time it needs: about 19 GB for the game, 43 GB more with cutscenes, and about 1.2 GB for the Build in the App's private folder wherever the game goes
- [ ] App storage is the default and asks for no permission. "All files" access is asked for only when the Player picks an SD card or another folder
- [ ] The game starts from a folder outside App storage, through the Runtime's `game_dir.txt` (`docs/upstream-touchpoints.md`), shown on the Nova's SD card with the owner's agreement
- [ ] Changing the place later, in Settings, offers to move the files. An interrupted move loses nothing
- [ ] The Player is told that uninstalling the App deletes App storage
