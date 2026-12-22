# 06: The Toolchain kit runs inside the App

**What to build:** Proof that the **App** itself can run the **Toolchain kit**. Since Android 10, an app targeting API 29 or newer can't run program files from its own writable storage, and the kit lives there (ADR 0003). The App gets a dedicated `:build` process that compiles one translated page from the unpacked **Bundle** and links a test library, entirely inside the App, with no adb involved. Try first (a): Clang and lld as shared libraries, loaded and called in-process (Clang's in-process compile, lld's library entry point). Fall back to (b): targeting SDK 28. Record which works and what it costs.

**Blocked by:** 01 (App skeleton with a game loader), 02 (Toolchain kit v0 in CI), 03 (Upstream bundle reader)

**Status:** ready-for-agent

- [ ] Inside the App, the `:build` process compiles one translated page and one Runtime source to objects and links a test shared library
- [ ] The approach that works is recorded, (a) in-process libraries or (b) target SDK 28, with the reason the other one failed or was set aside
- [ ] For the chosen approach, compile time and RAM are compared with 04's `adb shell` figures, and the CPU cores the `:build` process may use are recorded (`adb shell` got 6 of the Nova's 8: affinity `3f`, ticket 04)
- [ ] The link runs ld.lld on one thread (`-Wl,--threads=1`), as ticket 04's does: threaded, the kit's lld aborted in 2 of 26 links on the Nova. If the in-process lld also aborts threaded, the owner decides again whether to report it to LLVM (ticket 04, open decisions settled)
- [ ] If (a) works, the shared library is produced by `.github/workflows/toolchain-kit.yml` as its header describes, and published as a new kit release (new tag, new SHA-256); `toolchain-kit-v0` stays for adb spikes
- [ ] Consequences are recorded for the rest of v1: kit form, target SDK, storage permissions under that target, and any conflict with ADR 0003
