# whiterecomp-android

The fork's Android **App** for FINAL FANTASY XIII (`GLOSSARY.md` at the repo root has the terms). The design is in `.scratch/whiterecomp-android/spec.md`, and the decisions on record are in `docs/adr/`. This folder is the fork's own: no **Upstream** file is edited (ADR 0002), and nothing of Upstream's **Runtime** or translated code is ever put here (ADR 0001).

Licensed under the GNU General Public License, version 3 or later (`LICENSE`). Every source file opens with `SPDX-License-Identifier: GPL-3.0-or-later`. For C files, `scripts/check-no-sources.sh` requires that line as the first line, because it refuses every other C file in the repo. A part written after someone else's code keeps that license's notice in its source and in `app/src/main/assets/licenses/`, which the APK brings: so far the reader of RAR archives, after libarchive's (BSD).

## Layout

| Path | What it is |
|---|---|
| `core/` | Plain Java with no Android classes. It makes the App's decisions, and its JVM tests run on the PC (the spec's seam 1). |
| `app/` | The Android shell: the APK `io.whiterecomp.android`, labelled "WhiteRecomp". Java 17, plain Views, arm64-v8a, Android 10 (API 29) and newer. |
| `app/src/debug/` | What only the debug APK carries: a way to a stand-in for GitHub, in the test App one to a stand-in for Steam, and one to pretend that Android hides an earlier installation's Backups (`app/src/release/` has the release APK's own classes in their place). |
| `app/src/main/jni/` | The stub game loader, the APK's only native library (built with ndk-build). |
| `game-hooks/` | The fork's own C files that the **Build** compiles into the game and links in with `-Wl,--wrap` (ADR 0002). Each file's header says what it does. |
| `device-checks/` | adb scripts that check the App on a connected handheld (the spec's seam 2). |
| `pc/` | Commands run on the PC that drive the core against the real world. Never part of the APK. |

## How the game starts

1. The App's icon opens `LauncherActivity` in the main process, on Home. The core's `Home` decides what Home's one big button does, from what is on the device:

   | Button | When |
   |---|---|
   | Set up | no place has been chosen for the game yet, or the chosen one can't be reached: its card is out, or the App lost its access |
   | Download | the place is there, but the game's program isn't in it |
   | Build | the game's files are there, but no game library is in the App's private folder (`files/game/libmain.so`) |
   | Play | both are there |

2. Set up, Download and Build lead to the guided setup ("Setup and storage" below), at the step that is due.
3. Play starts `GameActivity` in a separate `:game` process, so a game crash leaves the main process alive. The Launcher stays open underneath, so a game that ends comes back to Home, also after a crash (`UnderGameActivity` lies between the two, because Android closes the screen below a crashed one). Before the start, the Launcher writes into `ff13.cfg` the options' defaults that the game doesn't have by itself (the core's `OptionsTable`; "Options" below).
4. `GameActivity` is a `NativeActivity`, Android's built-in Activity for apps written in C. NativeActivity loads only a library packaged in the APK, so it loads the stub `libgameloader.so`. The stub asks `GameActivity` for the game library's path, loads that library and passes NativeActivity's startup call on to it. It is `singleTask`, and a Launcher opened while the game runs brings that game forward (`GameProcess`), so there is never a second copy. The `:game` process ends with the game's Activity, also when the library can't be loaded.
5. After a game that ended badly, Home says how in a sentence, in place of "Ready to play.", and shows the last lines of the game's log or the loader's reason. The core's `LastGame` decides it from the marks the game leaves in the App's private folder (`files/last-game.txt`, the core's `GameRun`) and Android's own record of the process (Android 11 and newer). It stays there until Play is pressed, or the App is closed completely and opened again. A quit shows nothing. A game that Android closed in the background isn't started again by itself: the App opens on Home, which says so.

The game library must sit in the App's internal private folder. Shared storage, `Android/data` included, doesn't allow running code from it.

Everything else the game uses is in the App's folder on shared storage, `Android/data/io.whiterecomp.android/files`. The Launcher has Android make that folder on its first start. Upstream's **Runtime** finds the folder by itself: it reads the game from `FINAL FANTASY XIII` there, or from the folder that `game_dir.txt` there names, and its options from `ff13.cfg`, and it writes `ff13.log`, its saves (`cdrive/`) and its shader cache there. It also copies saves to and from the **Shared save folder** (`docs/upstream-touchpoints.md` has the details).

### Setup and storage

Setup (`SetupPage`) goes through Welcome, Storage, Steam sign-in, Download, Prepare, Build and Done. The core's `SetupFlow` works the step out from what is on the device, each time, so setup goes on where it was left, passes over what is there already, and goes back when files were deleted. Only Welcome leaves a mark of its own, `files/setup-welcomed.txt`.

Steam sign-in (`SteamPane`, also Settings' Steam tab) shows a QR code for the Steam app, or takes a password and Steam Guard's approval or code. The core's `SteamSignIn` decides each step over a `SteamPort`, whose adapter is `JavaSteamPort`:

- Only an account that has the game's North America / Europe edition is kept: Steam gives it the key of depot 292122.
- `files/steam-account.txt` in the App's private folder holds the account's name and a sign-in token, never the password. Neither goes into the log. When Steam no longer takes the token, the core's `SteamAccount` forgets it and setup asks again.
- Steam closes a connection that nobody is signed in on after about a minute. The adapter connects anew and goes on with the same sign-in.
- Every connection signs in with a random number of its own (the core's `SteamAccount`): of two sessions with the same one Steam ends the older, and a download, a sync of the saves and a second handheld may run side by side.

Download (`DownloadPane`, and the repair on Settings' Steam tab) fetches depot 292122 from Steam. The core's `GameDownload` runs it over a `DepotPlan` and a `DepotDownloader`, in `DownloadService`:

- A file is downloaded into a `.part` beside it, in Steam's chunks of up to 1 MB. Each chunk's SHA-1 is checked as it comes, and again in the `.part` when a download goes on, so nothing is fetched twice. A file gets its name once its own SHA-1 is right.
- The game's program comes last, and is put aside while other files are missing: Home and setup take a folder for the game by it.
- Cutscenes that aren't wanted become their first 4 KB, Upstream's stand-in, with the file's index beside it (`NAME.wmp.heads`, the core's `CutsceneIndex`): without one the game stands on black where a later cutscene of the file would be. Stand-ins of an App before this get theirs when the Launcher comes forward. A whole one that is there stays, unread: only the Player's press deletes an original.
- `files/game-download.txt` keeps the choice of cutscenes (`CutsceneChoice`: a language, both, smaller ones or none; the `yes` and `no` of older Apps mean both and none) and whether the download runs, is paused or is done; `files/game-download-checked.txt` lists the files found whole until it is over. A download that was cut short goes on when the App is opened, unless the Player paused it.
- It never runs at the same time as a move of the files.
- **On a metered connection it asks first** (the core's `MeteredQuestion`), once Steam has said how much is still to come and before a file is touched, and again when it comes upon one halfway. Meanwhile it waits with no connection open, and goes on by itself over another one. The yes is kept in `files/game-download.txt` until the download is over. A no pauses a download that had begun, and takes back one that hadn't. `Metered` shows the question over whatever page the Launcher has; with the App out of sight, the download's notification says that it waits. Prepare and an update of the App ask in the same way. The saves' sync doesn't.
- **Nothing changes under a running game.** Such a game has its files open, so from the moment Play is pressed (`GameProcess`) no file is put aside, repaired, renamed or deleted, and nothing is downloaded, cutscenes neither. Whatever is left waits for the game's end, without a connection to Steam, and then goes on by itself.

Cutscenes have a tab of their own in Settings (`CutscenesPane`), and setup's Download step asks the same (`CutsceneRows`). The core's `Cutscenes` knows the game's files of each language and what stands in their place, and `CutscenesPage` has every word and what each press asks for:

- **Original** gets the files of the language set under Voices, and the other one's can be added. **None** gives the space back. A press is followed by a question with the size, after a look at the free space.
- **A change is a download over the cutscenes alone** (`GameDownload.change`): what goes is deleted first, one file at a time and each in one step, and Steam is only asked when something has to come from it. So None works without a connection.
- After cutscenes were fetched for new voices, the tab asks whether those of the voices before can go.
- The voices' option says when its cutscenes aren't there, and leads to the tab.
- **Make smaller** has the English originals made anew on the device (the core's `CutsceneConversion`, over `SmallerCutscenes`), which takes about a third of the space. `ConversionService` runs it in the Launcher's process, and starts `SmallerService` for each cutscene: the game library in a process of its own, `:cutscenes`, in the mode of `game-hooks/smaller.c`. `SmallerLevel` is the table of the qualities.
  - **An original goes only when all cutscenes of its file are there, checked and noted.** An MP4 is `NAME.mp4.QUALITY.new` until its pictures, size, speed and sound's length are the original's (`Mp4`). `white_data/movie/smaller-cutscenes.txt` notes each one's size, SHA-256 and quality, and moves along with the game. Cut off at any moment, it costs the cutscene in work.
  - **It waits** for a game, a Build, shaders, a download, an import and a move of the files, and ends the converter for them at once. For a low battery it waits before the next cutscene. `files/cutscene-conversion.txt` says whether the Player paused it, whether it is over, and which cutscenes failed: one that fails twice keeps its file's original.
- **I'll send them from my PC** has nothing downloaded or made: a PC sends the smaller ones (the core's `PcCutscenes`, over `PcReceiver`), and "Receive from a PC" opens in the tab. The App tells the PC which it needs and takes those alone, each by its name in the App's own table, checked as one that was made here. What is on its way lies in `white_data/movie/received/cutscenes`. An original goes with the last cutscene of its file. A game can be started at any time: the transfer stands while it runs. Without that choice (`from-pc` in `files/game-download.txt`) or Make smaller, nothing is taken.
  - The choice in `files/game-download.txt` is then `smaller:good`, by which a repair fetches no English original. `XRC_MOVIES` becomes `mp4`: smaller ones first, and an original where there is none.
- **Smaller, without the originals there,** is the same work with a download beside it (the core's `CutsceneDownload`, on a thread of its own). One original is on the device at a time, and the next comes while the converter works, if there is room for both and what is made of them. Originals that are there already are used first, and a part of one is gone on with.
  - The press says what is downloaded and what stays, and looks at the space for the whole way: the result as large as it usually is, the largest original with its own smaller ones as large as they can be, and a margin. It is looked at again before each file.
  - It waits for a connection as the game's download does (`DepotRounds`), and makes what is there meanwhile. Before a metered one it asks once, with all that is to come. A no before anything has changed takes the choice back.
  - Only `from steam` in `files/cutscene-conversion.txt` lets it download: without that line it makes smaller what is there, and no more.
- **No choice is for ever.** From smaller ones the tab leads to each other choice, also while they are being made: that ends first (`ConversionService.instead`), and what is made and checked is used.
  - **To Original:** the game's download gets them (`GameDownload.change`), and as each has its place, whole, the smaller ones of its file go. They play until then.
  - **To the other quality:** the same work once more, from the originals again. A cutscene that is there in another quality than the choice's counts as still to be made (`SmallerCutscenes.has` with a level), and plays until the new one takes its name. One from somebody else (`found`) has no quality that the App knows, and stays.
  - **To None,** or without the English ones after the voices were changed: the smaller ones and their notes are deleted. Every stand-in keeps its index, without which the game would stand on black.
  - **A repair reads them all** and compares them with their notes. One that is damaged or gone is taken away and made again from its file's original, which alone is downloaded (`CutsceneConversion.repair`); from a PC it is awaited again.
- **In setup a new Player has Smaller picked** where it fits, else None; with Japanese voices, Original where it fits, else None (`CutscenesPage.pickedAtFirst`). Who began a download once keeps that choice. The game comes with stand-ins, and its Build and shaders first: `after the shaders` in `files/cutscene-conversion.txt` holds the cutscenes back until the shaders are prepared or skipped (`SetupFlow.cutscenesBegin`). They are no step of setup, which is done by then. The game's question about a metered connection counts them too, and its yes holds for both.
- **Home has one line about cutscenes** while some that were asked for are missing: how many of 106 are ready, or why the rest waits (the core's `CutscenesLine`; `DeviceCutscenes.line`). It leads to the tab. With the App out of sight, a notification says when they are ready, or what they need the Player for (`CutscenesNotice`).

Prepare gets what a **Build** needs, with nothing to press (`PrepareService`, the core's `Prepare`). On the way to the first game library the Build is asked for along with it, and follows by itself (`SetupFlow.buildsByItself`); later ones wait for a press:

- It downloads two pinned release assets, 112 MB together: Upstream's, which the **Bundle** is in (`UpstreamRelease.PINNED`), and the **Toolchain kit** (`ToolchainKitFetch.PINNED`). A new pin also means new unpacked sizes in `Prepare`. A download cut short goes on where it stopped, and one whose SHA-256 isn't the pinned one is deleted.
- It unpacks them into `files/build/bundle` and `files/build/kit` in the App's private folder, 0.85 GB, and deletes the downloads (`files/build/download`).
- `files/build/prepared.txt` names the SHA-256 that each was unpacked from. A folder with its line there is passed over. An App that pins another release does only that one again, and files that an older Bundle left are deleted.

Build makes the game library, and so does the Builds page's Now tab, with the same pane (`BuildPane`) over `BuildService` in the `:build` process:

- **The core's `GameBuild`** runs it: `BuildPlanner` gives the units, their flags and the link, the same as `device-checks/game_build.sh` (`BuildPlannerTest` compares them), and `BuildRunner` carries them out, as many compilers at once as there are cores and half gigabytes of free memory.
- **It Builds in `files/build`**, beside what Prepare unpacked: the fork's own C files from the APK (`hooks/`) and the objects (`obj/`, 0.2 GB). All of it stays after a Build, so the next one compiles only what changed. An object gets its name once it is whole, so a Build cut short at any moment goes on from those it had.
- **The library goes to `files/game/libmain.so`** once it is linked, and then its record beside it (`BuildRecord`): the Upstream release, the kit, the options and the App's C files it was made from. When one of them is another now, Home says so and keeps Play, and the Builds page offers a new Build. One that needs another release or kit runs Prepare first, and never while a Build runs.
- **`files/builds`** has the last 20 Builds, a record and a log each (`BuildHistory`, the History tab), `now.txt`, how far the running one is, for the Launcher in its own process, and `wanted.txt`, there until the Build that the Player asked for is done, failed or cancelled. With it there, a Build that a crash or a restart cut short goes on when the App is opened.
- **A notification says that it is done or failed** (`BuildNotice`) when neither the Launcher nor the game is in front. Pressed, it opens Home, or the Builds page. A cancelled Build gives none. With shaders to prepare next, a done Build's says to open WhiteRecomp for them. A preparing of shaders that ends out of sight tells in the same way (`ShaderNotice`): ready, or its problem; none for one that the Player stopped or skipped.
- **It pauses** at 15 % battery or less with no charger plugged in: no new compiler starts, and the device may sleep. Heat never pauses it.
- **Its two options** are on the Options tab, behind Advanced: the optimization level and link-time optimization (`BuildOptions`, in `files/build-options.txt`). `ff13.cfg` has nothing of them.

The Storage step and Settings' Storage tab are the same pane (`StoragePane`), a list of the core's `StorageChoice`:

- **App storage** is the App's folder on shared storage. It needs no permission, and Android deletes it with the App.
- **An SD card, or a folder picked in Android's picker,** needs "All files" access. `PlacePicker` asks for it only once an SD card or "Another folder" is pressed, before the folder picker opens, and goes on only if it was given. The game goes into a folder `FINAL FANTASY XIII` there, unless the picked folder is the game's own. Android 10 has no such access to give, so it offers App storage alone.
- **The choice is kept in `game_dir.txt`** in the App's folder, which the Runtime reads. There is none for App storage. Home goes by the same file (`GameFiles`), and never by another place where the Runtime might find a game.
- **Changing the place** offers to move the files. The core's `GameMove` copies them all, switches the game over, and only then deletes the old ones, so a move cut short at any moment leaves a whole game; on one volume it renames the folder. `MoveService` runs it as a foreground service, and an App opened with an unfinished move (`files/game-move.txt`) goes on with it by itself.

### Updates

Settings' Updates tab (`UpdatesPane`) shows a newer version, downloads it and installs it, one press each. While there is one, Home has an Update button in its header.

- **The check:** `Updates` asks GitHub for the list of the fork's releases (`AppRelease.REPO`) when the App is opened, at most every 6 hours, and says nothing when that fails. The core's `UpdateCheck` reads only the App's tags, passes over a release whose APK has no size or SHA-256, and offers beta versions only when they are switched on. A build of your own (`0.1.0-dev`) never checks: it has another key, so no release can go over it.
- **The download** (`UpdateService`, the core's `Download`) goes into `files/update` of the App's private folder. It goes on where it stopped, connects to GitHub's own hosts alone (`UrlHttp.GITHUB`), and keeps nothing whose size or SHA-256 is another.
- **Installing** is Android's (`UpdateInstaller`): it asks the Player, refuses a file signed with another key, and ends the App. It is refused while the game or any service of the App's runs, and a game or work that starts while Android's question is open takes the update back.
- **A token for a private repo** is typed there and kept, with the beta choice, in `files/updates.txt` of the private folder. The core's `ReleaseSource` gives it to `api.github.com` alone, for the fork's own files: the App's and the **Toolchain kit**'s. A redirect to another host doesn't get it.
- **To look at an update that isn't released,** the debug APK takes a stand-in for GitHub on the PC (`app/src/debug/java/io/whiterecomp/android/GitHub.java`). Give it a released version's name: `./gradlew assembleDebug -PappVersionName=0.1.0`.

### Help: this device, and the logs

Settings' Help tab (`HelpPane`) says whether this device can run the game, and shares the logs.

- **The core's `Readiness`** answers "supported" (Snapdragon 8 Gen 2 or newer), "best effort", or "can't run the game" (no Vulkan 1.1) from what `DeviceFacts` reads: the processor's model, the Vulkan version its maker declares, the graphics driver, the memory and the free space. Setup's Welcome step says the same before anything is downloaded. Too little free space is named, and leaves the answer as it is.
- **One text file is shared** (`LogShare`; the core's `LogReport`): the App's version, that answer, the newest Build's log (`files/builds/<when it began>.log`), the log of the last game that ended badly, how many shader combinations the last game knew and how many came new ("Shaders" below), and `ff13.log`. `SharedLog` hands it to the app that the Player picks in Android's share sheet, and hands out nothing else. The Builds page shares one Build's log the same way.
- **A game that ends badly has its log kept** in `files/last-bad-game.txt` (the core's `BadGame`) before the next game starts `ff13.log` over. It stays until another game ends badly.
- **Nothing private goes in.** Only the logs are read for it: no save, nothing of the saves' sync, and neither the Steam account's file nor the Updates tab's. The core's `LogText` takes the account's name and token and the GitHub token out of every text that is shared, and anything that looks like an email address, such a token or a SteamID.

### Options

Settings' Options tab (`OptionsPane`) shows the core's `OptionsTable`: boosters, graphics, language, sound and the rest, the less common ones behind Advanced. Their only place is the Runtime's `ff13.cfg`, which the game reads as it starts. The Dock shows the same page over the running game:

- The page reads the file each time it opens, so a change made in the other place is there. A choice is written at once and leaves every line alone that isn't the App's to write.
- In Settings, a choice applies the next time the game starts. While a game runs nothing can be chosen there.
- In the Dock, the running game takes most choices at once: the core's `PlayingOptions` saves them and tells the Build's own hook (`game-hooks/options.c`). The others are marked "Next time you start the game". Each entry of `OptionsTable` says which it is.
- Only in the Dock, under "While you play", and never saved: the free camera, Cinematography, and Return to Orphan's Cradle where the game allows it.
- One process writes the file at a time: the Launcher's while no game runs, the game's while one does.
- The group "Metrics on screen" is the App's own (the core's `MetricsDisplay`): level or Custom with a switch for each item, style, place and size, with a sample of it drawn by the display's own View (`MetricsSample`).
- The Companion's battle page (`BattlePageView`, the core's `BattlePage`) has the paradigm deck, with a shift at a tap by the game's own function, and each member's HP and present role, read by `game-hooks/game_state.c` only while the page is up. It comes by itself with a battle and the party page follows it; a tab holds until the battle begins or ends, and the pin holds through everything and is kept in `ff13.cfg` (the core's `Companion`).
- The Companion's page "Actions" (`ActionsPage`, the core's `QuickActions`) has the speed of the speed switch, a switch for each booster, Pause (the Dock's own hold) and Options (the Dock's options page). During film cutscenes the second screen is dimmed, and a tap wakes it.
- The Companion's metrics page (`CompanionMetricsPage`) shows Full's items in large from the same core module, and the display over the game is hidden while the page is up and lit (the core's `MetricsPage`).
- A new option is one entry in `OptionsTable`. Its header says what Upstream's launcher has that isn't there, and why.

### Mods

Settings' Mods tab (`ModsPane`) lists the core's `Mods`, each with its own page (`ModSection`). The Runtime reads what they need from `ff13.cfg`, and the game's own files are never changed. Spec and tickets: `.scratch/mods/`.

- **Hard Mode** (`HardMode`, `HardModeSection`) is the Runtime's own: HARD on the title works already. The page says what it changes, in `XRC_HARD`, and writes no line for "Hard", which is what the Runtime does without one.
- **The Mods from a file** (`ImportedMod`: `ButtonIcons`, `HdFonts`, `HdTextures`, `ModelsMod`) are added and removed by `ModImport`, one `ModKind` each. What goes is renamed to `.gone` before it is deleted, `.old` is the Mod that an add has not replaced yet, `.new` what an add is unpacking (`ModCutTest` cuts each operation). The game's log says whether it took them (`FolderTaken`).
- **HD Textures** (`HdTextures`): the folder that Upstream's launcher made on a PC, on the storage with the room; its `sys/` and `zone/` lie where the Runtime looks only while the Mod is on. **HD Models+ and Body Sculpting** (`ModelsMod`): the finished models made on a PC, put into the changed set.
- **Receive from a PC** (`ReceiveSection`, `PcLink`, the core's `PcReceiver` and `PcInbox`): takes those three from the Mod Sender below over the local network, with a code, while the page is open or a transfer runs.
- **A new Mod** is a class in the core that implements `Mod`, a `ModSection` in the App, and one line each in `Mods.of` and `ModsPane.section`. A Mod that needs a line in `ff13.cfg` names its key in `keys()` and gives the line in `lines()` while it is on: `Mods.writeLines`, run at Play, puts it in and takes it out again.
- **How the page looks:** a Mod's `group()` says under which heading its row stands; a value is ice blue where the next game has it and quiet where not; an arrow (`Ui.leads`) marks a row that opens a page. More than two values open a `PickList`. A Mod with several pages keeps them in a `PageStack`. One that is made on a PC extends `FromPcSection`. Ticket 60's "The look, round 1" has the pattern and the words.
- **The changed set** (the core's `mods/ModFiles`): a Mod that changes the game's data is a `ChangeSource` in a file of its own and a line in `ModFiles.sources`; all that are on go into one set, `changed-data/` in the App's folder, which `XRC_MOD_DIR` names. It is made anew when a choice, a rule's version, or an archive's size, date or place changed: after a change and after a game in the background (`ModService`), and at Play before the shaders (`ModsAtPlay`), never beside a game, a Build, a preparing or a move of the game. The Seventh Ark's fixes come with the option "Airship".
- **The Randomizer** (`RandomizerMod`, `RandomizerSection`, `mods/rando`): each step is a file, listed in `Randomizer` in the order they are done, and those that point entries at others (music, encounters) beside them. A run keeps the version of the rules it began with (`RandoVersions`). The list of what moved is a file of the changed set, shared through the share sheet. A change of its switch, seed or parts backs up every save first (`CloudSync.backUpThen`), and while it is on the automatic sync pauses (`CloudSync.paused`); what the Player presses still works.
- **Translation packs** (`Translations`, `TranslationKind`, `TranslationSource`, `TranslationSection`): several in `Mods/translations/`, one or none on. The chosen one's text goes into the changed set, and its base language into `XRC_LANGUAGE`, with the Player's own line kept in `WHITERECOMP_TEXT_BEFORE`, which also locks the option "Text".

### Shaders

What the graphics driver compiles is a **combination**: a vertex and a pixel shader with the settings they draw with. The Runtime makes each when the game first draws with it and leaves that thing out until it is ready, so things pop in. It compiles the ones it knows as soon as the game loads their two shaders. The core's `ShaderList` reads and writes its lists:

- **The device's own list** (`vk_pipelist.bin` in the App's folder) is the Runtime's: every combination the game has needed there.
- **The starter list** (`app/src/main/assets/starter-list.bin`) comes with the App. At Play `Shaders` puts it into the App's folder, and `ff13.cfg` names it (`XRC_VK_PLIST_SEED`). The Runtime only reads it. It holds hashes and drawing settings, no code.
- **The list from the game's files** (the core's `GameCombinations`): all that the game's models and, in part, its effects can draw (`ModelCombinations`; ticket 70 says what is missing). The first preparing makes it, in `files/shaders/list/`, from the Player's own files, and it is made again when those change. It holds no option's variants, which follow from a record, and isn't given to the Runtime: it is what a preparing compiles, beside the two lists above.
- **What a list can't do:** the game loads an area's shaders right before it draws them, so on a new driver many are known and still come late (ticket 68's Comments have the numbers). The option "Something that isn't ready" makes the game wait for them instead.
- **A Shader pack** is what the App has compiled ahead for one driver. Each driver has a folder of its own in the private folder (`files/shaders/turnip`, `files/shaders/system`), with one pack for each version of the driver that there is one of; the game is told at its start which cache to use. The pack of an earlier version goes once the new one is done. With Turnip a pack is the folder of the driver's own disk cache (Mesa's), which the game reads as it needs each shader and adds to by itself; the device's own driver keeps one cache file. A Turnip cache file from before the packs stays in use until Turnip's pack is made. The lists are no part of a pack. What is in a driver's folder is the business of the core's `ShaderPack` alone.
- **When they are prepared** (the core's `ShaderTurn`): at Play, after the sync and before the game, and as the next step after a Build, on its page or setup's, when something is missing for the driver and the options in use. The game then starts by itself, unless the Player leaves; "Skip" holds until the driver, its version, anti-aliasing, interlaced 3D or the App's list changes, or a pack is purged. What the game has met in play holds nothing up. With nothing missing, one small record is compared (`files/shaders/play.txt`).
- **The shared log** says how many combinations were known when the last game started, and how many came new. A Player's Build has none of the Runtime's own lines about it.

**To bring more with the next version of the App,** copy the lists of handhelds that have been played on, and put them in:

```sh
adb pull /sdcard/Android/data/io.whiterecomp.android/files/vk_pipelist.bin nova.bin   # the App's; com.whiterecomp.ff13 is Upstream's own app
./gradlew -q :pc:starterList --args="nova.bin thor.bin"                               # says how many of each were new
```

Then commit `starter-list.bin`. A list of another version of the Runtime's format is refused. When a new Upstream release changes the format, the starter list begins again from lists of that release (`docs/upstream-touchpoints.md`, "Shader lists").

### Buttons

The Buttons page (`ButtonsPane`, opened from the Options tab) shows the core's `ButtonMap`: the game's own operations, turbo, the boosters' switches and the step through the Metrics display's levels, each with the button that does it. It is kept in one line of `ff13.cfg`, `WHITERECOMP_BUTTONS`, which only the Build's own hook reads (`game-hooks/buttons.c`), again after a change in the Dock: a game Built without it takes the buttons as they are.

- The 16 usual buttons are saved by their names, and any other by the number Android reports for it: its key code or, where it has none, the kernel's scan code. So any button of any handheld can be given, but the page can't say what is printed on one outside the 16. A button that sends the same number as another can't be told apart from it.
- A button has one operation. Giving one that is in use swaps the two, and Accept always keeps one.
- The on-screen buttons keep their own meaning, and so do the buttons in the Dock.

### Saves

Settings' Saves tab (`SavesPane`) is made of sections: the switch of the automatic sync with Steam Cloud and "Sync now" (`SaveSyncSection`), the game's saves with how each stands to Steam's (`SaveListSection`), and the **Backups** (`BackupsSection`). The two lists need no Steam sign-in, and are read from the device each time the tab is shown or the App comes forward. The automatic sync is off until the **Player** switches it on.

- **While it is off, only what the Player does on this tab connects to Steam's cloud.** Whatever comes by itself calls `CloudSync.sync`, which then does nothing. The Player's own ways are `look` (the tab was opened, or come back to: it asks Steam for its list and replaces no save), `syncNow`, `send`, `get` and `settle`. Both kinds share one record of what was last in step, kept for each Steam account.
- **How a save stands** (the core's `Standing` and `SaveState`) is worked out from the device as it is now and Steam's list as it was at the last look, whose time the tab shows. A save that differs is fetched once, so that its chapter and play time can be shown.
- **"Send to Steam" and "Get from Steam"** are for one save, and the press is the decision, also about a Conflict. The question shows both saves first. Like an answer, it counts only for the two that were shown. "Get from Steam" is refused while a game runs.
- **Home has a line** (the core's `SyncNeed`) when the automatic sync is on and needs the Player: Steam ended the sign-in, a Conflict waits, the storage is full, or Steam keeps the saves in an unknown way. Not for being offline.

- **A save says itself what is in it** (the core's `SaveDescription`): chapter, place and play time, in the language the game was in, from its bytes alone, so it doesn't matter where they came from. The core's `Save` puts the number and the date to it and decides what counts as a save. One whose description can't be read is listed all the same, and a file of the wrong size isn't one.
- **The core's `CloudSync` decides each save by itself:** the same save on both sides is in step, the side that alone changed since the last sync wins, and a save that one side doesn't have comes from the other. Nothing is ever deleted. While Steam still lists what an upload from here has just replaced, that number is left alone; an hour after the upload the Player is asked. `files/save-sync.txt` in the App's private folder keeps the switch, the account it is for (and the lines of other accounts), what Steam had when it was last looked at, what each save was when it was last in step, the Conflicts that wait, a decision to keep both that isn't finished, and when a save from Steam was written.
- **Everything else is a Conflict,** on the first sync as on any later one, and the Player decides it: before Play, one after the other, or on the Saves tab (`ConflictQuestion`). Until then that save stays as it is on both sides, while the others are synced. An answer counts only for the two saves that were shown: `CloudSync.settle` compares both sides' SHA-1 again, and if either has changed nothing is replaced and the question comes again. The one that isn't kept is a Backup first, and stays one.
- **Both can be kept,** while a number from 00 to 98 is free on this device, on Steam and in the **Shared save folder**. Steam's keeps its number, since a PC may be using it, and this device's gets the lowest free one, which the question names. The record says so (`both.` lines) before anything moves; then this device's is written under its new number, and only then does Steam's come to the old one. So a sync that finds it half done does the rest without asking, and makes no second copy.
- **It works on the game's own save folder,** and never writes to the **Shared save folder**, which is the Runtime's. A save from Steam gets the time it came here: with an older one, the Runtime would put the shared folder's copy back over it.
- **A newer save in the Shared save folder comes first.** The next game takes it in, so until then the sync leaves that save alone here and on Steam, and says so. The sync after that game treats it as a change made here. Nothing is asked about it either, on the first sync too. Where Android doesn't let the App see into that folder, the sync can't know of it.
- **Every save it replaces is backed up first,** and nothing is replaced when that Backup can't be written.
- **The core's `SaveBackups` owns the Backups:** it makes them (the Player's press on a save, "Back up all", or the App before it replaces one), names, lists and deletes them. The Player's, a Conflict's, imported ones and every one with a name stay until the Player deletes them; of the App's others the newest 10 of each save stay, and the one with the longest play time. The same bytes for the same save aren't kept twice. The tab also lists what the Runtime put aside, which stays in its own folder.
- **A Backup is one file:** the save's 300,600 bytes as they were, and behind them a label with the save's name, the reason, both dates, the Player's name for it and a SHA-1 (`BackupFile`). Its file name means nothing, so a Backup can lie in any folder and be read by an App that never saw it. Saves that older versions put aside (`ff13-02.dat.steam-...`) become Backups the first time the tab is opened.
- **Backups outlive an uninstall.** They lie in `Documents/WhiteRecomp Backups` (the test App's in `WhiteRecomp test Backups`), which needs no permission from Android 11 on. On Android 10, and where that folder can't be written to, they go into `save-backups` in the App's folder and with the App; the tab says so. Those in `save-backups` move over the first time the tab is opened after that works: each is copied, compared, and only then deleted.
- **After a new install** Android doesn't show the App the files of the earlier one. `SaveBackups` finds out before it first writes there, and the tab then offers "Find earlier backups": the Player points at the folder once in Android's picker, and each Backup becomes a file of the App's own. An empty folder, or none, brings no such offer.
- **To see that on a device that shows them all the same,** the debug APK leaves them out while `files/earlier-files-hidden.txt` is in its private folder (`app/src/debug/java/io/whiterecomp/android/EarlierFiles.java`).
- **Export and import** (the core's `BackupExchange`, over a folder picked in Android's picker, with no permission): an exported file is the Backup's own, so an import, here or on another device, gives the same Backup with its number, reason, name and dates. A Save file of the PC game (`ff13-02.dat`) right in the folder comes in too, dated by its file. An import only makes Backups, never a Save; what came in stays until the Player deletes it, whatever its reason was. Files that aren't whole Saves are passed over and counted. A file is written as `....backup.part` and gets its name once it was read back the same; nothing in the folder is ever replaced.
- **Restoring is `CloudSync`'s,** like all that replaces a save: never while a game runs or starts, nor over a number whose newer save waits in the Shared save folder, with the sync on or off.
- **When the automatic one comes** (`SaveSync`, in the Launcher's process): Play waits for a sync, 20 seconds at most, and "Play now" doesn't wait. Then come the questions about its Conflicts; "Decide later and play" leaves all that remain. Without a connection nothing is asked, since no answer could be carried out. `SaveSyncService` does those that nobody waits for: after a game, when the game writes a save (its process watches the folder), and once the device is online again.
- **While the game runs, saves only go to Steam.** One that is newer there comes after the game has ended.
- `JavaSteamCloud` asks Steam's Cloud service itself, since JavaSteam's own handler leaves out Steam's result: a list that Steam refused would look like an empty cloud.

### The Dock

The Dock (`DockDrawer`) opens over the running game at the right: with Start + Select, with the on-screen options button, or with a swipe from the screen's right edge. It shows the game's FPS and frame time, then the device's numbers, and has four actions: Pause, Metrics (the Metrics display's options, in the same drawer), Options (all the others, "Options" above, there too) and Quit game. The Runtime's own menu can't be opened any more, by a keyboard's F1 either. The core's `Dock` decides what each button and touch does, and `DeviceMetrics` makes the lines out of what `DeviceReadings` reads, leaving out what the device doesn't give.

- **It is a window of its own.** NativeActivity hands the game window's keys, touches and drawing to native code, so a View there would be neither seen nor pressed. The Build's own hook (`game-hooks/dock.c`) sees the game's input first and asks `GameActivity` to open the Dock; closed, there is no window, no thread and nothing read.
- **While it is open, the game gets no buttons.** The hook sees to that, and to what is still held as it closes. Start or Select pressed alone reach the game 150 ms late, so that the first one of the pair does nothing there.
- **Pause lasts as long as the Dock is open.** The hook holds the game's main thread, its sound and its clocks where they are. Closing the Dock lets the game go on.
- **FPS and frame time are the last second's.** The Build's hook (`game-hooks/frames.c`) writes down when each frame came, by a clock that stands still during a pause: paused, the two lines keep what they said last (after Home and back, the few frames drawn for the new window are among them). "Worst" is the longest frame of that second.
- A game library Built without the hook has no Dock, and Start + Select opens the Runtime's menu as Upstream has it. One Built with `dock.c` but without `options.c` has the Dock, whose Options opens that menu, and one from before `frames.c` has no FPS and frame time in it.

### Turnip

With `XRC_VK_DRIVER=turnip`, the Runtime loads Vulkan through Mesa's Turnip driver, which it reads only from its APK's `assets/turnip`. The App's APK may not carry the **Bundle**'s files (ADR 0001), so the Build links in `game-hooks/turnip_assets.c`. That file answers the Runtime's requests for `turnip/...` from the Bundle's own copy on the device, and passes every other request to Android. The Bundle's folder is compiled into the hook, so it must stay where the Build found it. Without it, the game runs on the phone's own driver, and `ff13.log` says why.

## Building

You need a JDK 17 (`JAVA_HOME`) and an Android SDK (`ANDROID_HOME`). Gradle downloads the SDK packages it lacks, including the NDK version that `app/build.gradle` pins.

```sh
./gradlew test lintDebug assembleDebug    # what scripts/check.sh runs; the APK lands in app/build/outputs/apk/debug/
```

### A test App beside the real one

```sh
./gradlew assembleDebug -PtestApp         # app/build/outputs/apk/debug/test-app-debug.apk
```

With `-PtestApp` the debug APK is an App of its own: the ID `io.whiterecomp.android.test`, the name "WhiteRecomp test", and its own folders and settings. It is for pages with made-up data and for what the real App must not go through on a handheld, such as an uninstall. Without the property nothing changes.

- Gradle empties the APK's folder first, so the real APK is gone from there until the next build without the property.
- The scripts in `device-checks/` know only the real App's ID.
- Its files go under `Android/data/io.whiterecomp.android.test/files`. `adb push` can't make folders there: push to `/data/local/tmp`, then `adb shell cp`.
- The **Shared save folder** is the same for every App on the Runtime, so a game that runs in the test App would write its saves there too. The sync looks into it as well: give made-up saves numbers that it doesn't have, or they count as waiting for the next game.
- **A Steam of its own,** to look at the sync and its questions without an account: a folder `files/steam-stand-in` in the test App's private folder is Steam Cloud then, each file with its time as the date Steam has for it (`app/src/debug/java/io/whiterecomp/android/SteamStandIn.java`). `adb shell run-as io.whiterecomp.android.test` writes there, and also `files/steam-account.txt` (`account=test` and `token=test`, a line each), which signs the App in. While `files/steam-stand-in-offline` is there, that Steam can't be reached. Both have to be there before the App starts. A folder `depot` in it is the game that Steam has, for the download, the repair and the cutscenes: a few small files under the game's own names. No other build has this: the debug APK under the real ID ignores the folder, and the release APK doesn't contain it.

## Releases

A pushed tag publishes a release of the App (`.github/workflows/app-release.yml`), so pushing one is the owner's decision. The steps for making the signing key once are in ticket 21.

- **Tags:** `vX.Y.Z`, or `vX.Y.Z-beta.N` for the beta channel alone, on `main`, and newer than every release there is. `git tag -a v0.1.0 -m "..."` gives the release its notes: they open with the tag's message.
- **The version code** comes from the tag: X, three digits each for Y and Z, and two for the beta, 99 where there is none. `v0.1.0-beta.3` is 100003 and `v0.1.0` is 100099 (the core's `AppVersion`).
- **A draft, to try the App without publishing it:** `gh workflow run app-release.yml -f tag=v0.1.0-beta.1` builds, signs and checks `main` in the same way, but leaves a draft release. Only accounts with write access to the repo see it, and no tag is pushed. The run itself is public, without the APK. The App isn't offered a draft, and the draft uses up its version.
- **What is published:** `WhiteRecomp-v0.1.0.apk` with its size and SHA-256 in the notes, and the **Upstream** release and **Toolchain kit** it pins, with theirs.
- **What stops a release:** a missing key, another key than the one `app/release-certificate.txt` names, a failing core test, or `scripts/check-release-apk.sh`: too big, anything of the debug APK, or any file of a kind it doesn't know, the **Bundle**'s among them. A library that brings new kinds of files adds them there.
- **Code shrinking is off** (R8, `minifyEnabled`): the APK is 32 MB, nearly all of it the Steam libraries. It needs keep rules for JavaSteam and protobuf, and a sign-in and a download tried again.

The same build without a key, for a look at it (Android doesn't install an unsigned APK):

```sh
./gradlew assembleRelease && bash ../scripts/check-release-apk.sh app/build/outputs/apk/release/app-release-unsigned.apk --unsigned
```

## The Mod Sender (the PC's program)

`mod-sender/` is a small program for Windows that finds the Mods which Upstream's launcher finished (HD Textures, HD Models+, Body Sculpting), and the English cutscenes that its Convert Movies made smaller, and sends them to the App's "Receive from a PC" (Settings, Mods or Cutscenes). One command builds it, with the C# compiler that comes with Windows (nothing to install), into `mod-sender/build/`:

```bat
mod-sender\build.cmd
```

The exe runs on Windows 10 and 11 without an install or administrator rights. It is unsigned, so a downloaded copy makes SmartScreen say "Windows protected your PC": "More info", then "Run anyway". Its window is dark or light as Windows is (`Look.cs`). It only reads on the PC, and it only calls (it never listens), so Windows asks for no firewall exception. Publishing it is the owner's decision. Without its window it is driven by arguments (`mod-sender/Program.cs`), and `core`'s `PcSenderTest` and `PcSenderCutscenesTest` build it and send to the App's side over the loopback; what the two say to each other is told in `PcWire.java`.

## PC commands

`pc/` holds six commands. `UpstreamBundleCommand` drives the core's UpstreamFetch (`core/src/main/java/io/whiterecomp/android/core/upstream/`) against **Upstream**'s real release assets. Run it from this folder:

```sh
./gradlew -q :pc:run --args="fetch DIR"                         # download the pinned asset into DIR; refused unless its SHA-256 matches
./gradlew -q :pc:run --args="fetch DIR TAG ASSET SIZE SHA256"   # the same for any release asset
./gradlew -q :pc:run --args="list ASSET"                        # every file of the asset's Bundle
./gradlew -q :pc:run --args="report ASSET..."                   # per asset: its size, its Bundle's, and any Build part it lacks
./gradlew -q :pc:run --args="unpack ASSET DIR"                  # the Build's parts of the asset's Bundle, into DIR; deletes whatever else is in their folders there (gen/, runtime/, include/, ...)
```

`AppReleaseCommand` is what the release workflow asks for a tag's version and a release's notes: `./gradlew -q :pc:appRelease --args="..."`, with its commands in its header. `StarterListCommand` puts more into the starter list ("Shaders" above). `GameShadersCommand` reads every shader out of a copy of the game, which it only reads, and says how many there are: `./gradlew -q :pc:gameShaders --args="'PATH/FINAL FANTASY XIII'"`. It also lists the combinations of the game's models and effects, and with `--check LIST...` (recorded `vk_pipelist.bin` files) checks them against what handhelds recorded (its header). `RarCommand` unpacks a RAR archive with the core's reader and checks every file, into a folder outside the repo or nowhere: `./gradlew -q :pc:rar --args="'ARCHIVE' FOLDER"`. `ModFilesCommand` makes the App's changed set from a copy of the game and compares it, entry by entry unpacked and file by file, with one that Upstream's launcher made for the same choices: `./gradlew -q :pc:modFiles --args="make OUT --game 'PATH/FINAL FANTASY XIII' --airship --randomizer 0000ABCD standard"`, then `--args="compare OUT/changed-data THEIRS --game 'PATH/FINAL FANTASY XIII'"`. Both sets stay outside the repo.

An ASSET is a file on the PC: a launcher, or a `.tar.gz` or `.zip` holding one. Put DIR outside the repo: nothing unpacked from the Bundle may be committed (ADR 0001).

On each Upstream upgrade, `docs/agents/upstream-sync.md` says when to run which. On Windows, `unpack` loses 8 sysroot headers whose names differ only by case (`docs/android-constraints.md`); the device's storage keeps them. `device-checks/on-device-build.sh` runs `unpack` on the device for that reason. The core and `pc/` may call only the Java library Android 10 has: `scripts/check.sh` runs Animal Sniffer against Android 10's API (`core/build.gradle`).

## Device checks

Each script's header is its manual: what it checks, its options and environment variables, what it needs and what it leaves on the device. They run from this folder, one at a time per device, and print PASS or FAIL per check. The times are the Nova's.

| Script (`device-checks/`) | What it proves | Time |
|---|---|---|
| `run.sh` | Nothing by itself: it runs several of these in a row, closes the game between them, and sums up | 13 minutes for its own set |
| `home-check.sh` | The **Launcher**'s pages, by controller and by touch, and Home's states | 1 minute per half |
| `loader-check.sh` | The stub loader, and what Home says after each way a game can end, with a stand-in game library | half a minute per half |
| `game-end-check.sh` | The same for the real game's crash and quit, and the shared logs after them | 1 minute |
| `game-start-check.sh` | The real game starts in the App: files, options, graphics driver, and one copy only | 40 seconds; the first push of 19.7 GB about 20 minutes |
| `options-check.sh` | The Options tab and `ff13.cfg` say the same, options set in the App take effect in the game, and one changed in the Dock does at once and shows in the App | 1 minute per part |
| `buttons-check.sh` | The buttons' hook alone, the Buttons page by touch and by controller, and in the real game that a button does what it was given | seconds for the hook, half a minute to a minute for each other part |
| `dock-check.sh` | The Dock's hooks alone, and in the real game the Dock by controller and by touch: it opens, holds the game, changes an option and quits | seconds for the hook, about a minute for each other part |
| `turnip-hook-check.sh` | The Turnip hook alone, without a **Build** or the game | seconds |
| `toolchain-kit-check.sh` | A **Toolchain kit** runs on the device | not recorded |
| `in-app-build.sh` | The App Builds the game by itself, from its Builds page, and Android's rules allow it | half a minute; 6 minutes with `--full` or on a device without a Build |
| `on-device-build.sh` | The whole Build through `adb shell`, against Upstream's flags | 19 to 20 minutes for the Build; with `--hooks`, 10 seconds for a changed hook, into the App too |
| `frames-check.sh` | What a change costs in frames: two game libraries in turn, A B B A, standing in the field | 8 minutes |
| `display-cost.sh` | What the Metrics display costs in frames: off and Full in turn within one running game | 4 minutes |
| `play.sh` | Nothing by itself: it presses the running game's on-screen buttons or the Nova's controller, loads the newest save, opens the Dock, and takes screenshots | |
| `pages.sh` | Nothing by itself: it walks the App's own pages, by the D-pad or by touch, and takes screenshots | |
| `runtime-copy.sh` | Nothing by itself: the game with one changed file of the **Runtime**, for a measurement, without a Build | seconds |
| `shaders-walk.sh` | What pops in on a graphics driver that has compiled nothing yet: by how much the device's list of combinations grows, what came late, and a film | 1 minute; with the walk 1 and a half |
| `saves-state.sh` | The owner's Saves, Backups and options are the same after work on a device as before; it only reads | seconds |
| `cutscenes-check.sh` | Cutscenes play from their MP4s in the real game: names, index, which player comes first, every frame and the sound of a short one, pause, skip and the picture's options | a minute to a minute and a half for each of four parts |
| `cutscene.sh` | Nothing by itself: it puts cutscenes on the device or cuts originals down to stand-ins, and `back` leaves the game's movie folder as it was | as long as the push takes |

`scripts/check.sh` runs what needs no device: the manifest, the flags, the hooks' compile, and two of the scripts end to end against a fake device (`device-checks/test/`), which catches a script's own bugs in seconds.

A new device check sources `device-checks/adb.sh`, whose header lists the device and Git Bash problems each helper handles. One that presses or looks at fixed places calls `nova_only` first. Through it every script runs on the Nova and the Thor Max alone, and on another device only with `DEVICE_OK=1`, once the owner has agreed to that device. None opens the App while its automatic Sync is on: that would reach the owner's real Steam Cloud (`SYNC_OK=1` once they have agreed).
