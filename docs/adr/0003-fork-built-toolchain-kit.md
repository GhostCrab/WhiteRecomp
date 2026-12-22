# The on-device Build uses a fork-built Toolchain kit

**Building** on the device needs a Clang and linker that run on Android. The **Bundle** already brings the Android sysroot. The fork builds its own self-contained LLVM (clang + lld) for Android hosts and publishes it as the **Toolchain kit** on the fork's releases. The **App** downloads it once at setup, checks its SHA-256, and keeps it out of the APK.

## How the App runs it (ticket 06)

Android refuses to start a program file from an app's own storage, for any app targeting API 29 or newer, and the kit lives there. The App starts Android's own loader instead, `/system/bin/linker64`, which loads the kit's `clang` or `ld.lld` from that storage and runs it. The kit stays as it is (two plain programs), every compile is a process of its own that can be killed without harming the App, and the App keeps targeting the current SDK. The details that follow from it are in `docs/android-constraints.md`. What is still unproven about it is in `docs/milestone-0-report.md`. The kit's one risk is that Android closes this route in a later version; the shared-library form below is then the way out.

- **Clang and lld as shared libraries, called inside the App's process.** Set aside: a second kit form to build, Clang isn't made to compile several files at once in one process, a crash or a full memory takes the whole `:build` process down, and a running compile can't be cancelled.
- **Targeting SDK 28**, where Android still allows it. Set aside: the whole App would run under Android 9's rules, for storage too, and newer versions warn about such an app, to solve a problem of the Build alone.

## Considered Options

- **Termux's clang packages.** They're built for Termux's own prefix (`/data/data/com.termux/files/usr`), so relocating them into the App is fragile and ties us to Termux's package versions.
- **Clang inside the APK.** It adds hundreds of MB, against the goal of a lightweight App, and it's re-downloaded with every App update.
