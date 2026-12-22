# whiterecomp-android

The fork's Android **App** for FINAL FANTASY XIII (`GLOSSARY.md` at the repo root has the terms). The design is in `.scratch/whiterecomp-android/spec.md`, and the decisions on record are in `docs/adr/`. This folder is the fork's own: no **Upstream** file is edited (ADR 0002), and nothing of Upstream's **Runtime** or translated code is ever put here (ADR 0001).

Licensed under the GNU General Public License, version 3 or later (`LICENSE`). Every source file opens with `SPDX-License-Identifier: GPL-3.0-or-later`. For C files, `scripts/check-no-sources.sh` requires that line as the first line, because it refuses every other C file in the repo.

## Layout

| Path | What it is |
|---|---|
| `core/` | Plain Java with no Android classes. It makes the App's decisions, and its JVM tests run on the PC (the spec's seam 1). |
| `app/` | The Android shell: the APK `io.whiterecomp.android`, labelled "WhiteRecomp". Java 17, plain Views, arm64-v8a, Android 10 (API 29) and newer. |
| `app/src/debug/` | What only the debug APK carries: the service that `device-checks/in-app-build.sh` drives. |
| `app/src/main/jni/` | The stub game loader, the APK's only native library (built with ndk-build). |
| `game-hooks/` | The fork's own C files that the **Build** compiles into the game and links in with `-Wl,--wrap` (ADR 0002). Now one: the Turnip hook (ADR 0004). |
| `device-checks/` | adb scripts that check the App on a connected handheld (the spec's seam 2). |
| `pc/` | Commands run on the PC that drive the core against the real world. Never part of the APK. |

## How the game starts

1. The App's icon opens `LauncherActivity` in the main process, on Home. The core's `Home` decides what Home's one big button does, from what is on the device:

   | Button | When |
   |---|---|
   | Set up | there is no `FINAL FANTASY XIII` folder in the App's folder on shared storage, or that storage can't be reached |
   | Download | the folder is there, but the game's program isn't in it |
   | Build | the game's files are there, but no game library is in the App's private folder (`files/game/libmain.so`) |
   | Play | both are there |

2. Set up, Download and Build lead to a page saying that they come in a later version, until their tickets fill them in.
3. Play starts `GameActivity` in a separate `:game` process, so a game crash leaves the main process alive. The Launcher stays open underneath, so a game that ends comes back to Home, also after a crash (`UnderGameActivity` lies between the two, because Android closes the screen below a crashed one). Before the start, the Launcher fills in what `ff13.cfg` lacks (the core's `OptionsTable`): for now `XRC_VK_DRIVER=turnip`, unless the file already names a driver. `XRC_VK_DRIVER=system` there goes back to the phone's own driver.
4. `GameActivity` is a `NativeActivity`, Android's built-in Activity for apps written in C. NativeActivity loads only a library packaged in the APK, so it loads the stub `libgameloader.so`. The stub asks `GameActivity` for the game library's path, loads that library and passes NativeActivity's startup call on to it. It is `singleTask`, and a Launcher opened while the game runs brings that game forward (`GameProcess`), so there is never a second copy. The `:game` process ends with the game's Activity, also when the library can't be loaded.
5. After a game that ended badly, Home says how in a sentence, in place of "Ready to play.", and shows the last lines of the game's log or the loader's reason. The core's `LastGame` decides it from the marks the game leaves in the App's private folder (`files/last-game.txt`, the core's `GameRun`) and Android's own record of the process (Android 11 and newer). It stays there until Play is pressed, or the App is closed completely and opened again. A quit shows nothing. A game that Android closed in the background isn't started again by itself: the App opens on Home, which says so.

The game library must sit in the App's internal private folder. Shared storage, `Android/data` included, doesn't allow running code from it.

Everything else the game uses is in the App's folder on shared storage, `Android/data/io.whiterecomp.android/files`. The Launcher has Android make that folder on its first start. Upstream's **Runtime** finds the folder by itself: it reads the game from `FINAL FANTASY XIII` there and its options from `ff13.cfg`, and it writes `ff13.log`, its saves (`cdrive/`) and its shader cache there. It also copies saves to and from the **Shared save folder** (`docs/upstream-touchpoints.md` has the details).

### Turnip

With `XRC_VK_DRIVER=turnip`, the Runtime loads Vulkan through Mesa's Turnip driver, which it reads only from its APK's `assets/turnip`. The App's APK may not carry the **Bundle**'s files (ADR 0001), so the Build links in `game-hooks/turnip_assets.c`. That file answers the Runtime's requests for `turnip/...` from the Bundle's own copy on the device, and passes every other request to Android. The Bundle's folder is compiled into the hook, so it must stay where the Build found it. Without it, the game runs on the phone's own driver, and `ff13.log` says why.

## Building

You need a JDK 17 (`JAVA_HOME`) and an Android SDK (`ANDROID_HOME`). Gradle downloads the SDK packages it lacks, including the NDK version that `app/build.gradle` pins.

```sh
./gradlew test lintDebug assembleDebug    # what scripts/check.sh runs; the APK lands in app/build/outputs/apk/debug/
```

## PC commands

`pc/` holds `UpstreamBundleCommand`, which drives the core's UpstreamFetch (`core/src/main/java/io/whiterecomp/android/core/upstream/`) against **Upstream**'s real release assets. Run it from this folder:

```sh
./gradlew -q :pc:run --args="fetch DIR"                    # download the pinned asset into DIR; refused unless its SHA-256 matches
./gradlew -q :pc:run --args="fetch DIR TAG ASSET SHA256"   # the same for any release asset
./gradlew -q :pc:run --args="list ASSET"                   # every file of the asset's Bundle
./gradlew -q :pc:run --args="report ASSET..."              # per asset: its size, its Bundle's, and any Build part it lacks
./gradlew -q :pc:run --args="unpack ASSET DIR"             # the Build's parts of the asset's Bundle, into DIR
```

An ASSET is a file on the PC: a launcher, or a `.tar.gz` or `.zip` holding one. Put DIR outside the repo: nothing unpacked from the Bundle may be committed (ADR 0001).

On each Upstream upgrade, download every asset of the new release (`gh release download <tag> -R ps4star/WhiteRecomp`) and run `report` on all of them. Pin the smallest asset with no missing Build parts in `UpstreamRelease.PINNED`. On Windows, `unpack` loses 8 sysroot headers whose names differ only by case (`docs/android-constraints.md`); the device's storage keeps them. `device-checks/on-device-build.sh` runs `unpack` on the device for that reason. The core and `pc/` may call only the Java library Android 10 has: `scripts/check.sh` runs Animal Sniffer against Android 10's API (`core/build.gradle`).

## Device checks

`device-checks/home-check.sh [--pages | --states]` checks the **Launcher** on the connected device (ticket 10), which must have the game files and a game library. With injected controller keys and taps, it goes through Home, Builds and Settings, and checks that the focus goes where it should and is whole on the screen. It also shows Home's other states, by moving the game library and renaming the game folder for a moment, and the narrow layout, by raising the display density. Everything is put back at the end. It saves a screenshot of each page to `CACHE`. All of it takes about 90 seconds; `--pages` and `--states` each run half.

`device-checks/loader-check.sh [--loading | --endings]` installs the debug APK on the connected device and checks, with `--loading` (about half a minute):

- With no game library, Home's next action is Build.
- With a library that can't be loaded, Play comes back to Home, which shows the loader's reason, and leaves no `:game` process behind.
- A stand-in game library (`device-checks/test_game_library.c`) copied into App storage is started by Play, through the stub, in the `:game` process. After it quits, Home says nothing about it.

and with `--endings` (about as long), what Home says after the stand-in library crashes twice, ends with an error, or is killed in the background, with the Launcher's process still the same one. With neither, it does both.

It fails too when Android's log shows something refused to the App (SELinux), which the Nova only logs and another device would enforce. The script then puts back the device's own game library, which it had only moved aside, and leaves the App installed. It copies files into the App's private folder with `run-as`, which works only for a debuggable APK (the debug build is one).

`device-checks/game-end-check.sh` does the same with the real game on the Nova, in about 45 seconds: it crashes the game on purpose with a key of the Runtime's own, reads the log on Home by controller, starts the game again and quits it from the Runtime's menu. It loads and writes no save, and puts the device's `ff13.cfg` back.

`device-checks/toolchain-kit-check.sh [kit.zip]` checks the **Toolchain kit** that `.github/workflows/toolchain-kit.yml` builds. With no zip, it downloads the kit from the fork's release with `gh`. It doesn't touch the App. Through `adb shell`, in `/data/local/tmp/whiterecomp-kit-check`, it checks that:

- the kit's `clang` and `ld.lld` run on the device
- the kit compiles and links `device-checks/toolchain_kit_test.c` against an Android sysroot (the pinned NDK's, laid out like the **Bundle**'s): once as a shared library with Upstream's link flags for `libmain.so`, once as a program that uses it
- the program prints the same line as the NDK's Clang build of the same file

At the end it prints the kit's `KIT.txt` and its size, then removes the scratch folder.

`device-checks/turnip-hook-check.sh [--compile-only]` tests the Turnip hook on the device in seconds, without a Build or the game: it compiles the hook and `device-checks/turnip_hook_test.c` with the NDK, linked with the Build's own `--wrap` flags, and runs the test through `adb shell`. `--compile-only` stops before the device; `scripts/check.sh` runs that.

`device-checks/on-device-build.sh [--clean] [--interrupt SECONDS]` runs the game's whole **Build** on the device through `adb shell`, in `/data/local/tmp/whiterecomp-build` (ticket 04). It doesn't touch the App, except for one look into its private folder with `run-as`. It:

- checks that the device script's compile and link flags include every flag Upstream's Odin sources give an Android Build
- fetches the pinned **Upstream** asset with the PC command, and the **Toolchain kit** from the fork's release, checking each SHA-256
- converts the PC command to Android bytecode with the SDK's `d8`, and has the device unpack the **Bundle** itself (`app_process`), so the sysroot's case-only header names all survive
- checks that the Runtime makes no AssetManager call the Turnip hook doesn't know
- runs `device-checks/game_build.sh` there: Upstream's Android Build, step for step (the PGO probe, every unit compiled in parallel, `libmain.so` linked), with the fork's `game-hooks/` linked in. Its header lists where it differs from Upstream
- checks the game library it leaves at `obj/libmain.so` in that folder, and prints the Build's time per phase, parallel jobs, peak RAM and peak temperatures

`--clean` starts from no objects. `--interrupt SECONDS` kills the Build that many seconds in and runs it again: the rerun must skip every object already built. `--flags-only` runs the flags check alone, with no device. `scripts/check.sh` runs that on every commit, and also `device-checks/test/on-device-build-test.sh`, which runs both scripts end to end against a fake device (`device-checks/test/fake-adb.sh`, with stubs for the device-only programs). That catches the scripts' own bugs in seconds, before a device run. The log and the 2-second samples stay in `CACHE` on the PC (by default `$TMPDIR/whiterecomp-device-build`). Needs `JAVA_HOME`, `ANDROID_HOME` (for `d8`) and `gh`.

`device-checks/in-app-build.sh [--full] [--keep]` proves that the App itself can run the **Toolchain kit** (ticket 06), in its `:build` process: adb only puts the files there and starts each step. The debug APK carries a service for this, `KitCheckService` (`app/src/debug/`); a release APK doesn't. It:

- installs the debug APK, and puts the pinned **Upstream** asset and the kit where the App can read them, in place of the App's own download
- has the App unpack both into its private folder, compile one translated page and one Runtime source there, and link a test library, every program through Android's loader (ADR 0003)
- checks that this device's SELinux policy allows it, from the policy and the log, and not just that it ran. The Nova only logs what Android would refuse, so a run that works there isn't proof enough
- with `--full`, has the App Build the whole game (about 6 minutes on the Nova, where `on-device-build.sh` takes 19 to 20: `adb shell` programs run slower there), and prints its time per phase, parallel jobs and peak RAM
- deletes its test folder at the end, unless `--keep` is given. The game, its library and the saves aren't touched

Close the game first: the script stops when it's running. `scripts/check.sh` runs `device-checks/test/in-app-build-test.sh`, which runs the script end to end against the fake device. Needs `JAVA_HOME`, `ANDROID_HOME` and `gh`.

`device-checks/game-start-check.sh [--no-push | --judge | --manifest-only]` starts the game Built by `on-device-build.sh` inside the App, and judges it by the Runtime's `ff13.log` (tickets 05 and 08). It:

- checks the debug APK's manifest with the SDK's `aapt2`: Vulkan 1.1 required, the App marked as a game, VIBRATE declared, no storage permission, one copy of the game Activity. `scripts/check.sh` runs this part alone with `--manifest-only`
- installs the APK and opens it once, so the Launcher makes the App's folder
- pushes the game files from the PC's Steam install (`GAME`) into that folder's `FINAL FANTASY XIII`, skipping files already there. Of the cutscenes, the ones named in `WHOLE_MOVIES` go whole (by default the opening movie, `z000`, about 550 MB), and every other `.wmp` goes as its first 4 KB, Upstream's stand-in. MP4s are never pushed. All this is about 19.7 GB, about 20 minutes over wireless adb
- copies the game library from the Build folder (`BUILD`) into the App's private folder, writes `ff13.cfg` (`XRC_MOVIES=bink`), opens the App the way its icon does, checks that no game starts by itself, and presses Home's Play button
- waits for the Runtime's swap chain. It then checks that the log shows the App's own folder, the game found there, the game executable loaded with its translated function count, a swap chain, options from `ff13.cfg` rather than an APK, and the game drawing on the driver `ff13.cfg` names. It prints the lines a person records (the driver, the Shared save folder, controllers, rumble, cutscenes, frame rate) and saves a screenshot to `CACHE`
- fails when Android's log shows something refused to the App (SELinux): the Nova only logs it, another device would refuse it. The system settings a graphics driver reads as it loads are accepted, by driver (`docs/android-constraints.md`)
- goes Home and opens the App again, as its icon does and as a game frontend does: the same game must come back, with no second copy

`DRIVER=system` runs the game on the phone's own driver instead of Turnip.

`--no-push` skips the push but still checks the game files. `--judge` only judges the current `ff13.log`, so you can rerun it after playing (a cutscene, a save). The game files, the library and the App stay on the device. `scripts/check.sh` also runs `device-checks/test/game-start-test.sh`, which runs the script end to end against the fake device. Needs `JAVA_HOME` and `ANDROID_HOME`.

`device-checks/play.sh STEP...` plays the game already running on the Nova with nobody at it: it presses the Runtime's on-screen buttons and stick, joins its screenshots into one small picture, and reads the GPU load and frame rate. Its header lists the steps.

A new device check sources `device-checks/adb.sh` for its adb wrapper, PASS/FAIL reporting, the open, press, log, screen and crash helpers, and the Toolchain kit's download. Its header lists the device and Git Bash problems each helper handles.
