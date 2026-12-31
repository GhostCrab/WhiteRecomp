# whiterecomp-android

The fork's Android **App** for FINAL FANTASY XIII (terms: `GLOSSARY.md`; decisions: `docs/adr/`; specs and tickets: `.scratch/`). No **Upstream** file is edited (ADR 0002), and nothing of Upstream's **Runtime** or translated code is ever put here (ADR 0001).

GPL, version 3 or later (`LICENSE`). Every source file opens with `SPDX-License-Identifier: GPL-3.0-or-later`; `scripts/check-no-sources.sh` refuses a C file without it. A part after someone else's code keeps that notice in its source and in `app/src/main/assets/licenses/`.

## Layout

| Path | What it is |
|---|---|
| `core/` | Plain Java without Android classes: the App's decisions, with JVM tests (seam 1) |
| `app/` | The Android shell, `io.whiterecomp.android`: Java 17, plain Views, arm64, Android 10 and newer. `src/debug/` is what only the debug APK carries, `src/main/jni/` the stub game loader |
| `game-hooks/` | The fork's C files that the **Build** links into the game with `-Wl,--wrap` |
| `device-checks/` | adb scripts for a connected handheld (seam 2) |
| `pc/` | Commands for the PC that drive the core against the real world, never in the APK |
| `mod-sender/` | The Windows program that sends Mods and smaller cutscenes to the App |

How a part works is told by its class's header. Where to begin:

| Part | Core | App |
|---|---|---|
| Home, Play, a game that ended badly | `LastGame`, `GameRun` | `GameActivity`, `GameProcess` |
| Setup, storage | `SetupFlow`, `StorageChoice`, `GameMove` | `SetupPage`, `StoragePane` |
| Steam sign-in, download | `SteamSignIn`, `GameDownload`, `DownloadBar` | `SteamPane`, `DownloadService`, `DownloadBarView` |
| Prepare, Build | `Prepare`, `GameBuild` | `PrepareService`, `BuildService` |
| Updates, logs | `UpdateCheck`, `LogReport` | `UpdatesPane`, `HelpPane` |
| Options, buttons | `OptionsTable`, `ButtonMap` | `OptionsPane`, `ButtonsPane` |
| Cutscenes | `Cutscenes`, `CutscenesPage`, `CutsceneConversion`, `PcCutscenes` | `CutscenesPane`, `ConversionService`, `SmallerService` |
| Mods | `Mods`, `mods/ModFiles`, `Randomizer` | `ModsPane`, `ModSection` |
| Shaders | `ShaderPack`, `ShaderTurn`, `ShaderList` | `Shaders` |
| Saves | `CloudSync`, `SaveBackups`, `SavesInSetup` | `SavesPane`, `SaveSync` |
| Dock, second screen | `Dock`, `Companion` | `DockDrawer` |

## Building

You need a JDK 17 (`JAVA_HOME`) and an Android SDK (`ANDROID_HOME`). Gradle downloads the SDK packages it lacks, the NDK among them.

```sh
./gradlew test lintDebug assembleDebug    # the APK lands in app/build/outputs/apk/debug/
```

Install it with `install_app` (`device-checks/adb.sh`), which refuses while a game runs.

### A test App beside the real one

```sh
./gradlew assembleDebug -PtestApp         # app/build/outputs/apk/debug/test-app-debug.apk
```

"WhiteRecomp test", `io.whiterecomp.android.test`, has folders and settings of its own. It is for made-up data and for what the real App must not go through on a handheld.

- Gradle empties the APK's folder first: the real APK is gone from there until the next build without the property.
- Its files go under `Android/data/io.whiterecomp.android.test/files`. `adb push` can't make folders there: push to `/data/local/tmp`, then `adb shell cp`.
- The **Shared save folder** is the same for every App on the Runtime: never run the game in the test App, and give made-up saves numbers that the folder doesn't have.
- **A Steam of its own:** the folder `files/steam-stand-in` in its private folder is Steam Cloud then, and `files/steam-account.txt` (`account=test` and `token=test`, a line each) signs it in. Both have to be there before it starts (`SteamStandIn.java`). A folder `depot` in it is Steam's copy of the game.
- **Earlier Backups hidden,** as after a new install: `files/earlier-files-hidden.txt` in the private folder (`EarlierFiles.java`).
- **An update that isn't released:** a stand-in for GitHub on the PC (`app/src/debug/java/io/whiterecomp/android/GitHub.java`), with `-PappVersionName=0.1.0`.

## Shaders

To bring more shader combinations with the next version of the App, copy the lists of handhelds that have been played on, put them in, and commit `starter-list.bin`:

```sh
adb pull /sdcard/Android/data/io.whiterecomp.android/files/vk_pipelist.bin nova.bin
./gradlew -q :pc:starterList --args="nova.bin thor.bin"    # says how many of each were new
```

When an Upstream release changes the lists' format, the starter list begins again from lists of that release.

## Releases

A pushed tag publishes a release (`.github/workflows/app-release.yml`), so pushing one is the owner's decision.

- **Tags:** `vX.Y.Z`, or `vX.Y.Z-beta.N` for the beta channel alone, on `main`, newer than every release there is. The notes open with the tag's message (`git tag -a v0.1.0 -m "..."`).
- **A draft, to try without publishing:** `gh workflow run app-release.yml -f tag=v0.1.0-beta.1`. Only accounts with write access see it. It uses up its version.
- **What stops a release:** a missing key, another key than `app/release-certificate.txt` names, a failing core test, or `scripts/check-release-apk.sh`. A library that brings new kinds of files adds them there.
- **Code shrinking is off** (`minifyEnabled`): it would need keep rules for JavaSteam and protobuf, and a sign-in and a download tried again.

The same build without a key, which Android doesn't install:

```sh
./gradlew assembleRelease && bash ../scripts/check-release-apk.sh app/build/outputs/apk/release/app-release-unsigned.apk --unsigned
```

## The Mod Sender (the PC's program)

`mod-sender\build.cmd` builds it with the C# compiler that comes with Windows, into `mod-sender/build/`. A release names its version: `build.cmd FOLDER 0.1.0-beta.3`. It is unsigned: a downloaded copy makes SmartScreen ask ("More info", then "Run anyway"). It never listens, and only reads the launcher's and the game's folders. The cutscenes that Convert Movies hasn't made smaller it can make itself, with the launcher's converter and its encoder (`mod-sender/Tools.cs` finds and runs both), in `%TEMP%\WhiteRecompModSender`. Its arguments are in `mod-sender/Program.cs`, what it says to the App in `PcWire.java`.

## PC commands

Each command's header has its arguments. All run from this folder:

```sh
./gradlew -q :pc:run --args="fetch DIR"                         # download the pinned Upstream asset; refused unless its SHA-256 matches
./gradlew -q :pc:run --args="fetch DIR TAG ASSET SIZE SHA256"   # the same for any release asset
./gradlew -q :pc:run --args="list ASSET"                        # every file of the asset's Bundle
./gradlew -q :pc:run --args="report ASSET..."                   # per asset: its size, its Bundle's, and any Build part it lacks
./gradlew -q :pc:run --args="unpack ASSET DIR"                  # the Build's parts, into DIR; deletes whatever else is in their folders there
./gradlew -q :pc:appRelease --args="..."                        # a tag's version, a release's notes (AppReleaseCommand)
./gradlew -q :pc:gameShaders --args="'PATH/FINAL FANTASY XIII'" # every shader and combination of a copy of the game (GameShadersCommand)
./gradlew -q :pc:rar --args="'ARCHIVE' FOLDER"                  # unpacks a RAR archive with the core's reader (RarCommand)
./gradlew -q :pc:modFiles --args="make OUT --game 'PATH' ..."   # the changed set, and "compare" with Upstream's (ModFilesCommand)
```

An ASSET is a launcher, or a `.tar.gz` or `.zip` holding one. Every folder lies outside the repo: nothing unpacked may be committed (ADR 0001). On Windows `unpack` loses 8 headers whose names differ only by case, so `on-device-build.sh` runs it on the device. The core and `pc/` may call only the Java library that Android 10 has (Animal Sniffer checks it).

## Device checks

Each script's header is its manual. They run from this folder, one at a time per device, and print PASS or FAIL per check. The times are the Nova's.

| Script (`device-checks/`) | What it is for | Time |
|---|---|---|
| `play.sh`, `pages.sh` | A try by hand: steps in the running game, steps through the App's pages, screenshots | |
| `saves-state.sh` | The owner's Saves, Backups and options are the same after work as before | seconds |
| `test-save.sh` | A test Save put on a device, and taken off again | seconds |
| `run.sh` | Several of the checks below in a row | 13 minutes for its own set |
| `home-check.sh` | The **Launcher**'s pages and Home's states | 1 minute per half |
| `loader-check.sh` | The stub loader, and each way a game can end | half a minute per half |
| `game-end-check.sh` | The real game's crash and quit, and their logs | 1 minute |
| `game-start-check.sh` | The real game starts in the App | 40 seconds; the first push of 19.7 GB 20 minutes |
| `options-check.sh`, `buttons-check.sh`, `dock-check.sh` | Those pages, and what they do in the game | about 1 minute per part |
| `game-state-check.sh`, `prepare-check.sh`, `turnip-hook-check.sh` | Those hooks alone | seconds |
| `toolchain-kit-check.sh` | A **Toolchain kit** runs on the device | not recorded |
| `in-app-build.sh` | The App Builds the game by itself | half a minute; 6 minutes with `--full` |
| `on-device-build.sh` | The whole Build through `adb shell` | 20 minutes; with `--hooks` 10 seconds |
| `frames-check.sh`, `display-cost.sh` | What a change costs in frames: two libraries, or the Metrics display | 8 and 4 minutes |
| `runtime-copy.sh` | The game with one changed Runtime file, without a Build | seconds |
| `cutscene.sh`, `cutscenes-check.sh` | Cutscenes put on a device by hand; how the game plays them | not recorded |
| `smaller-check.sh` | The hook that makes cutscenes smaller, alone | seconds |
| `shaders-walk.sh` | What pops in on a driver that has compiled nothing yet | 1 minute |

`scripts/check.sh` runs what needs no device, and three of the scripts against a fake one (`device-checks/test/`). A new check sources `device-checks/adb.sh`, whose header lists the helpers and what they refuse.
