# 01: App skeleton with a game loader

**What to build:** I install an APK labelled "WhiteRecomp" (package `io.whiterecomp.android`) on the Retroid Pocket Nova and open it. Its game Activity runs in a separate `:game` process and is a Java subclass of NativeActivity. It starts through a small fork-owned stub native library that loads a game library from the **App**'s own storage and hands Android's NativeActivity startup over to it. With no game library present, the App shows "no game built yet" instead of crashing. This is milestone 0's base, and the start of the real App project (Java 17, plain Views, arm64-v8a, minimum API 29, GPL-3.0-or-later). See the spec, `.scratch/whiterecomp-android/spec.md`.

**Blocked by:** None (can start immediately)

**Status:** ready-for-agent

- [ ] The App's project lives in its own top-level folder beside the untouched **Upstream** files (ADR 0002), with a GPL-3.0-or-later license in it
- [ ] JDK 17 and the Android command-line SDK and NDK are installed on the PC through winget, after asking the owner first; the APK builds from the command line
- [ ] `JAVA_HOME` points at JDK 17 and it comes before `C:\WINDOWS\system32` on PATH (a Java 1.6 there would otherwise win); `java -version` in a new shell shows 17
- [ ] The APK installs on the Nova over adb and appears as "WhiteRecomp"; it installs beside Upstream's `com.whiterecomp.ff13` without conflict
- [ ] The game Activity runs in the `:game` process; the stub library loads a test library placed in App storage over adb, and that test library's startup entry runs (proved by a log line)
- [ ] With no game library in App storage, the App shows "no game built yet" and doesn't crash
- [ ] The Gradle build runs from `scripts/check.sh`, so the CI checks workflow covers it
