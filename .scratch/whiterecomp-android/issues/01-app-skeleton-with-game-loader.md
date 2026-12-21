# 01: App skeleton with a game loader

**What to build:** I install an APK labelled "WhiteRecomp" (package `io.whiterecomp.android`) on the Retroid Pocket Nova and open it. Its game Activity runs in a separate `:game` process and is a Java subclass of NativeActivity. It starts through a small fork-owned stub native library that loads a game library from the **App**'s own storage and hands Android's NativeActivity startup over to it. With no game library present, the App shows "no game built yet" instead of crashing. This is milestone 0's base, and the start of the real App project (Java 17, plain Views, arm64-v8a, minimum API 29, GPL-3.0-or-later). See the spec, `.scratch/whiterecomp-android/spec.md`.

**Blocked by:** None (can start immediately)

**Status:** resolved

- [x] The App's project lives in its own top-level folder beside the untouched **Upstream** files (ADR 0002), with a GPL-3.0-or-later license in it
- [x] JDK 17 and the Android command-line SDK and NDK are installed on the PC through winget, after asking the owner first; the APK builds from the command line
- [x] `JAVA_HOME` points at JDK 17 and it comes before `C:\WINDOWS\system32` on PATH (a Java 1.6 there would otherwise win); `java -version` in a new shell shows 17
- [x] The APK installs on the Nova over adb and appears as "WhiteRecomp"; it installs beside Upstream's `com.whiterecomp.ff13` without conflict
- [x] The game Activity runs in the `:game` process; the stub library loads a test library placed in App storage over adb, and that test library's startup entry runs (proved by a log line)
- [x] With no game library in App storage, the App shows "no game built yet" and doesn't crash
- [x] The Gradle build runs from `scripts/check.sh`, so the CI checks workflow covers it

## Comments

### 2026-12-21: built (ticket 01)

**What was built**

- `whiterecomp-android/` is a Gradle project (Gradle 9.9.4 wrapper with its SHA-256 pinned, AGP 9.5.3, Groovy build scripts, no Kotlin or AndroidX). `LICENSE` holds the GPL-3.0 text, and every source file opens with an SPDX line.
  - `core/` is plain Java 17. `GameLibrary` decides whether a game library is in the App's internal private folder (`files/game/libmain.so`), and gives its absolute path. It reaches the folder through its port, `GameLibrary.PrivateFolder`.
  - `app/` is the APK `io.whiterecomp.android`, labelled "WhiteRecomp": minSdk 29, target 36, arm64-v8a, version 0.1.0-dev, with the fork's XIII icon as an adaptive icon.
    - `LauncherActivity` runs in the main process. It shows "no game built yet", or starts the game and closes.
    - `GameActivity` (`:game` process, subclass of `NativeActivity`) names the stub `libgameloader.so`.
    - `game_loader.c` (built with ndk-build) asks `GameActivity.gameLibraryPath()` for the game library over JNI, `dlopen`s it, and calls its `ANativeActivity_onCreate` with NativeActivity's arguments. Every failure logs and closes the game Activity.
- **Tests**
  - Seam 1 (added beyond the ticket's list): `GameLibraryTest`, JVM tests through a fake `PrivateFolder`. No library means nothing to start; a library gives its absolute path; an empty file is no game.
  - Seam 2: `device-checks/loader-check.sh` with `test_game_library.c`. It installs the APK, then checks that "no game built yet" is on screen with the process alive and no crash. Next it copies the test library into App storage with `run-as` and checks that the stub starts it, and that its entry logs from `io.whiterecomp.android:game`. Finally it removes the test library. All checks passed on the Nova (Android 13), also after the review fixes. Upstream's `com.whiterecomp.ff13` is still installed beside it.
- **Repo**
  - `scripts/check.sh` step 5 runs `./gradlew test lintDebug assembleDebug`. With `--staged`, it runs only when `whiterecomp-android/` changed.
  - CI's Checks step passes `JAVA_HOME_17_X64`.
  - `scripts/check-no-sources.sh` lets C/C++ files under `whiterecomp-android/` through only when their first line is `// SPDX-License-Identifier: GPL-3.0-or-later`. `bundle.bin` and `page_*` files are still refused there. `.gitignore` un-ignores the App's `.c` and `.h` files and ignores Gradle outputs.
  - Docs: `docs/android-constraints.md` (dlopen from the private folder verified; shared storage is `noexec`, verified), a "Game library entry" row in `docs/upstream-touchpoints.md`, CLAUDE.md (checks and the no-sources exception), and `whiterecomp-android/README.md`.
- **PC setup**
  - `Microsoft.OpenJDK.17` via winget. `JAVA_HOME` is machine-wide, and its `bin` comes first in the system PATH, ahead of `system32`. `java -version` in a fresh environment shows 17.0.21.
  - winget has no SDK command-line tools or NDK package. So winget installed Google's Android CLI (`Google.AndroidCLI`), and `android --no-metrics sdk install` added platform 36, build-tools 37, NDK r29 (29.0.14206865) and cmdline-tools under `%LOCALAPPDATA%\Android\Sdk`. Gradle then added build-tools 36 and platform-tools there by itself.
  - `ANDROID_HOME` is a user variable.
- **Review fixes**
  - The device check's `adb` wrapper no longer calls itself when `ADB` is unset.
  - Its greps read captured output, so `pipefail` can't turn a match into a failure or hide a crash.
  - The stub clears a pending OutOfMemoryError when `GetStringUTFChars` fails.
  - A keep rule (`app/proguard-rules.pro`) protects `gameLibraryPath()` in case code shrinking is ever turned on.

**Release notes**

- No Android permissions. Nothing is downloaded and there are no network endpoints. No Upstream release or Toolchain kit is pinned yet.
- New storage layout: the App looks for the game library at `files/game/libmain.so` in its internal private folder. Nothing writes it yet.
- New failures, all failing closed:
  - A missing or empty library shows "no game built yet".
  - A library that won't load, or has no entry, logs to logcat (tag `WhiteRecomp`) and closes the game Activity. The game process doesn't crash, and the Launcher's process is never touched, since no native code loads in the main process.
- The debug APK is debuggable, which lets `run-as` read and write the App's private folder. Release APKs aren't built yet.

**Open decisions**

1. **Backup (owner: save sync).** `android:allowBackup="false"` keeps Android's own app-data backup (Google's cloud backup, device-to-device transfer) away from the App's data, including future saves and multi-GB game files. The spec plans Steam Cloud as the save path. Confirm, or allow backup of some files.
2. **Game orientation (owner: what a Player sees).** The game Activity is `sensorLandscape` (landscape either way up). Lint notes that Android 16+ ignores fixed orientation on large screens.
3. **Launcher after starting the game.** The Launcher closes once the game starts, and the icon goes straight into the game when a library is present (ticket 05: "starts from the App's icon"). So a library that's present but won't load drops the Player back at the home screen with no message. Story 40 ("a game crash … show what happened") will need the Launcher to stay, or to come back with the reason.
4. **Ticket 05 needs the APK assets Upstream's Runtime reads.** Upstream's APK carries `assets/WhiteRecomp.cfg` and, with Turnip on, `assets/turnip/*` (`launcher_src/apk.odin`). The Runtime reads them through the APK's AssetManager. This APK has neither, and the `.cfg` can't come from the APK if options change on the device. Ticket 05 must find out whether the Runtime also takes the app folder's `ff13.cfg` alone (the touchpoints ledger says it overrides), and how Turnip would be supplied.
5. **"Vulkan required" (spec, Shape)** isn't declared yet (`<uses-feature android:name="android.hardware.vulkan.version" …>`). It has no effect on sideloaded installs, so it fits with the Readiness check later, or with ticket 05.
6. **`targetSdk = 36` is provisional.** Ticket 06 decides between 29+ (in-process Toolchain kit) and 28, and the dlopen row in `docs/android-constraints.md` is scoped to target 36.
7. **The no-sources guard now trusts an SPDX first line** under `whiterecomp-android/`. Anyone can add that line to a copied Runtime file, so for the App's C files ADR 0001's protection now depends on review. This may be worth a sentence in ADR 0001.

**Decided without asking**

- The SDK and NDK came through Google's Android CLI, which winget installed, because winget has no SDK or NDK package (the ticket said "through winget").
- The JDK is Microsoft's build of OpenJDK 17, installed with JAVA_HOME and PATH set machine-wide by its MSI, which is how it got ahead of `system32`.
- Gradle uses the Groovy DSL (the spec says "no Kotlin"). JUnit is 6.1.3. NDK r29 is pinned in `app/build.gradle`.
- The stub is built with ndk-build rather than CMake, so it needs no CMake SDK package.
- The stub gets the library path from Java (`GameActivity.gameLibraryPath()`, decided by the core) rather than hard-coding it in C, so the path lives in one place.
- The game library lives at `files/game/libmain.so` in internal storage. Shared storage is `noexec`.
- The Launcher re-checks for the library on every resume, so a library copied in while it's open is picked up when the App comes forward.
- "no game built yet" is shown exactly as the ticket writes it (lowercase), centred, 24 sp, on the device's default theme. The icon is the fork's XIII mark on a white adaptive-icon background.
- The App's C files are allowed past `check-no-sources.sh` by their SPDX first line.
- Lint runs in `scripts/check.sh` (about 11 s; warnings don't fail it).
- The device check wakes the screen and dismisses a swipe lock. With a PIN lock it says so and fails the on-screen check.

### 2026-12-21: open decisions settled

**The owner decided**

1. **Backup stays off.** `allowBackup="false"` is kept. Saves reach the cloud only through the App's Steam Cloud sync. Confirmed: the code already does this. Added to the spec's Shape.
2. **The game is `sensorLandscape`.** Landscape either way up. Confirmed: the code already does this. Added to the spec's Shape.
3. **The icon goes straight into the game for milestone 0.** A library that fails to load still drops the Player at the home screen, with the reason only in logcat. What the Launcher shows then is left to story 40, which now names "a game library that fails to load" beside a crash.

**Decided without asking**

- Open decision 4 (APK assets) and 5 (Vulkan `uses-feature`) are now checklist items on ticket 05, the first ticket that runs the Runtime.
- Open decision 6 (`targetSdk`) needs no change: ticket 06 already records the target SDK as one of its consequences.
- Open decision 7: ADR 0001 now says that under `whiterecomp-android/` the no-sources guard trusts the SPDX line and relies on review.
