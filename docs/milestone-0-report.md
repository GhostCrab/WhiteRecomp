# Milestone 0 report: can the App be built?

Milestone 0 asked whether a handheld can **Build** FINAL FANTASY XIII by itself and run it inside the fork's own **App**, before any time goes into the App's real screens. This report gives the answers, what is still unproven, and the slices of v1 to ticket next. The full records are in the Comments of tickets 01 to 08 (`.scratch/whiterecomp-android/issues/`).

## Recommendation: go

A Retroid Pocket Nova Builds the whole game inside the App in 5.4 minutes, and the game starts from the App's icon and plays at 59 to 60 fps. No **Upstream** file was edited, and nothing of Upstream's code is in the APK (the file that installs the App).

An AYN Thor Max Builds it in 5.4 minutes too (ticket 09, 2026-12-22).

One proof is missing: **neither handheld enforces Android's security rules.** Both log what Android would refuse an app, and let it happen. Their rulebooks allow what the App does, and their logs show nothing refused that the App needs, but nobody has seen it run where the rules are enforced. The Build is the part with the most at stake, because it relies on a special way of starting programs. `in-app-build.sh` checks it with the App's own Build on a device that enforces them (ticket 09).

The owner decided **go** on 2026-12-22. Of the v1 tickets below, only the Build service (19) waits for that proof.

The largest part of v1 that milestone 0 didn't touch is Steam: signing in, downloading the game and syncing saves. Working code to start from exists in ff9-recomp-android.

## The answers

| Question | Answer | Ticket |
|---|---|---|
| How long does a Build take? | 5.4 minutes in the App: 300 files compiled, 6 at a time, then joined into the game library in under a second. With 8 at a time it took 6.0 minutes, but started on a hotter device. The Thor Max, with 8 at a time, took 5.4 minutes too. Started from the PC instead (`adb shell`, a command line on the handheld), the same Build takes 19 to 20 minutes, because the Nova runs such programs slower. Only times measured in the App count | 04, 06 |
| Peak memory? | 1.3 GB for the Build's programs with 6 files at a time, 1.8 GB with 8. At least 4.3 GB of the Nova's 7 GB stayed available, and 8.5 GB of the Thor Max's 15 GB (8 files at a time, 1.8 GB) | 06, 09 |
| Peak temperature? | The hottest processor sensor peaked at 96 °C and averaged 94 °C over a Build. The sensor on the main circuit board reached 65 °C (72 °C in a second Build straight after), and the battery 34 °C (39 °C). On the Thor Max: 96 °C, 63 °C and 28 °C. The owner decided that heat never pauses a Build: Android slows the chip itself | 04, 06 |
| Which Upstream asset carries the Android files? | All of them carry the same ones. The App uses the smallest, `WhiteRecomp-v0.0.43-linux-arm64.tar.gz` (54 MB) | 03 |
| Do whole `.wmp` cutscenes play? | Yes, through the game's own video player, once the options file `ff13.cfg` says `XRC_MOVIES=bink`. Only the opening movie was tried: the full set is 43 GB, more than the Nova has free | 05 |
| Does the game depend on Upstream's package name (Android's identifier for an app)? | No. The **Runtime** finds the App's own folder by itself | 05 |
| What happens with the **Shared save folder**? | The App's game took in the two saves that Upstream's app had left there, and copied a new save out to it. It asks for no storage permission. Overwriting a save another app wrote there wasn't tried | 05, 08 |
| How does the App run Clang, the compiler? | Through Android's own program loader, `/system/bin/linker64`. Android stops an app from starting a program it downloaded, but lets the loader load and run it. The **Toolchain kit** stays as published, and the App keeps targeting the current Android version (ADR 0003) | 06 |
| Which graphics driver? | Mesa's Turnip by default (ADR 0004), with the phone's own as the way back. At the one spot measured, both held the game's 60 fps cap: Turnip at 59.8 to 59.9 fps, the phone's at 59.5. Turnip's frames were less even: about twice as many took over 20 ms | 08 |

**Space on the device.** A Build uses about 1.2 GB of the App's private folder at its peak, adding up the two downloads (54 and 52 MB), the unpacked **Bundle** (665 MB) and kit (144 MB), the compiled files (184 MB) and the game library (67 MB). Playing needs only the library and the Turnip files (about 100 MB). The game itself is about 19 GB without cutscenes and 62 GB with them.

## What isn't proven

- **Anything on a device that enforces Android's rules:** the Build first of all, and also loading the game library, Turnip and the Shared save folder. The Thor Max turned out not to enforce them either (ticket 09).
- **The game itself on the Thor Max.** Only the Build and a stand-in game library ran there.
- **The owner's own play on Turnip:** the real controller in play, rumble felt, the icon tapped mid-game (ticket 09). With touches sent from the PC, the game played for about 5 minutes with no fault seen, and the log shows rumble sent to the controller.
- **A long session or a heavy scene.** Every frame rate is from light spots early in the game.
- **Any Android version but 13,** and any chip but the Snapdragon 8 Gen 2.
- **A full set of whole cutscenes.** This needs a device with about 65 GB free, or the SD card.
- **Steam sign-in, the download and cloud saves.** Nothing was tried.

## What Android would refuse the App

The Nova's log shows what an enforcing device would refuse. Each refusal seen was looked at, and none is of something the App needs. The device checks accept these and fail on any other.

- **The Launcher and loading the game library:** nothing.
- **The Build:** two system folders that Android's loader looks into when it starts any program, and the battery's temperature, which only the test script reads.
- **The game:** system settings that its graphics driver reads as it loads. A refused setting reads as empty, the same as one that isn't set; this comes from Android's source code, since the Nova can't show it.
  - Turnip asks for settings by name, in one group an app may not read (Android's label for it is `vendor_default_prop`). The Nova has no Mesa setting set, so there is nothing for Turnip to miss.
  - The phone's own driver goes through every setting on the device, so it touches many groups an app may not read. Two were seen in ticket 07 (`adaptive_haptics_prop`, `adbd_prop`). A third (`apexd_config_prop`) was seen earlier without the driver being noted. If Turnip ever causes that one, the check fails and says so.

## v1, in tickets

The owner's order: first what can be built and checked remotely on the Nova, which already holds the game and a Built library (10 to 14). Steam comes later, because signing in needs the owner at the device. The tickets are in `.scratch/whiterecomp-android/issues/`.

| Ticket | What it gives | Needs | What milestone 0 adds to it |
|---|---|---|---|
| 10 | The **Launcher**'s Home, with its state-driven button | – | The game starts only once its files and library are in place, so the Runtime's own storage prompt never shows |
| 11 | Play from Home, with crash handling | 10 | The game runs in a separate process, so a crash leaves the App running. A library that fails to load still says so only in Android's log |
| 12 | Options in the Launcher and the game | 10 | `ff13.cfg` in the App's folder is enough to carry the options. The App already writes the driver line |
| 13 | The **Dock**, with the device's metrics | – | The battery's numbers come from Android's own service, since an app may not read the maker's files. The SoC temperature is left out where it can't be read |
| 14 | FPS and frame time in the Dock | 13 | A hook (the fork's own code, placed between the game and one of Upstream's functions during the Build) works: Turnip already uses one |
| 15 | The setup flow and the storage step | 10 | The Build needs 1.2 GB of internal space even when the game goes on an SD card |
| 16 | Steam sign-in | 15 | Untested. Starts from ff9-recomp-android's code |
| 17 | The game's download, repair and the cutscenes switch | 16 | Cutscenes left out become 4 KB stand-ins. The owner decided when to ask for notifications, and what happens at Android 15's 6-hour limit |
| 18 | Prepare: the Bundle and the Toolchain kit fetched by the App | 15 | The App's own code unpacks the Bundle in about 7 seconds and the kit in 1.3. Both go in the App's private folder |
| 19 | The Build service and the builds page | 18, and ticket 09's proof on an enforcing device | Every step works today in a test service inside the debug App, driven by a script. This ticket turns that into the App's own code. It needs three permissions Android grants without asking |
| 20 | Steam Cloud save sync | 11, 16 | The game's own save folder is known (`docs/upstream-touchpoints.md`) |
| 21 | App releases from CI | 10 | Not in ticket 07's list, but the updater has nothing to offer without it |
| 22 | The updater, with release source and token | 21 | The fork is public today and holds the Toolchain kit's release. The token matters only once the repo is private |
| 23 | The readiness check and log sharing | 10 | Android installs the App even on a device without Vulkan 1.1, the graphics system the game needs, so this check has to say that it won't run |
| 24 | Button mapping, turbo and the handheld's extra buttons (asked for on 2026-12-22; comes before 13) | 12 | Like the frame statistics it needs a hook, and so a new Build |
| 25 | The App's options while playing, from the Dock (asked for on 2026-12-22; comes before 14) | 13 | Like the Dock it needs a hook, and so a new Build |
