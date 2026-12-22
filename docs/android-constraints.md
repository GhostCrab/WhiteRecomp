# Android constraints the App's design depends on

Platform rules that shape the **App**. Check a design against this list before writing an ADR or ticket, and add a rule when the design starts leaning on a new one. Rules marked **[to verify]** haven't been confirmed on a device yet.

| Rule | Consequence for the App |
|---|---|
| Since Android 10, an app targeting API 29+ can't `exec()` a program file in its own writable storage (W^X) | The downloaded **Toolchain kit** can't be run as a program. Either Clang and lld are called as in-process libraries in a `:build` process, or the App targets SDK 28 (ticket 06; amends ADR 0003). `adb shell` isn't bound by this, so spikes over adb don't prove it |
| Loading a shared library (`dlopen`) from the app's internal private folder is allowed, for an app targeting API 36 (verified on the Nova, Android 13: `whiterecomp-android/device-checks/loader-check.sh`) | The device-built game library is loaded from App storage by the stub loader |
| Shared storage, `Android/data/<package>` included, is mounted without execute rights (verified on the Nova: `/storage/emulated` is `noexec`) | The game library goes in the internal private folder (`files/game/libmain.so`), never beside the game's data |
| The App's internal private folder is case-sensitive (ext4 or f2fs); shared storage is case-insensitive **[to verify]** | The **Bundle**'s Build parts are unpacked into the internal private folder: its sysroot has header names that differ only by case (`docs/upstream-touchpoints.md`, Bundle layout). Unpacking them on Windows, also case-insensitive, loses 8 headers, so a PC unpack can't stand in for the device's |
| An app's Java heap is capped well below the device's RAM (the heap growth limit, commonly 256–512 MB) **[to verify]** | The **Bundle** is unpacked as a stream, so memory holds one block's LZMA dictionary (at most the block's size: 69 MB for v0.0.43's largest), never a whole block. The PC command runs in a 128 MB heap to prove it fits (`whiterecomp-android/pc/build.gradle`) |
| NativeActivity loads only the library named in the manifest, from the APK's native library folder | A small fork-owned stub library in the APK loads the device-built game library and hands NativeActivity's startup to it (`whiterecomp-android/app/src/main/jni/game_loader.c`) |
| Files under `Android/data/<package>/files` need no permission and are deleted on uninstall | That's the default storage; setup warns about the deletion |
| Arbitrary paths on shared storage or an SD card through plain POSIX file calls need "all files" access (`MANAGE_EXTERNAL_STORAGE`) on targets API 30+ | Ask only when the player picks an SD card or custom folder. If the App targets SDK 28 (see above), legacy storage rules apply instead **[to verify]** |
| Native libraries must be 16 KB page-aligned for 16 KB-page devices (Android 15+) | Link with `-z max-page-size=16384`, as upstream already does |
| Installing an APK needs `REQUEST_INSTALL_PACKAGES` and the user's per-app "install unknown apps" approval | The updater sends the player to that setting when it's off, and installs through PackageInstaller with user confirmation |
| Long work needs a foreground service with a notification (type `dataSync` for downloads and the Build) | The download and the Build run in foreground services |
| Android 15+ refuses to install apps targeting below API 24 | Targeting SDK 28 stays installable when sideloaded |
