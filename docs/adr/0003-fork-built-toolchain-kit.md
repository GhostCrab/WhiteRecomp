# The on-device Build uses a fork-built Toolchain kit

**Building** on the device needs a Clang and linker that run on Android. The **Bundle** already brings the Android sysroot. The fork builds its own self-contained LLVM (clang + lld) for Android hosts and publishes it as the **Toolchain kit** on the fork's releases. The **App** downloads it once at setup, checks its SHA-256, and keeps it out of the APK.

## Considered Options

- **Termux's clang packages.** They're built for Termux's own prefix (`/data/data/com.termux/files/usr`), so relocating them into the App is fragile and ties us to Termux's package versions.
- **Clang inside the APK.** It adds hundreds of MB, against the goal of a lightweight App, and it's re-downloaded with every App update.
