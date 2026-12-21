# 02: Toolchain kit v0 in CI

**What to build:** A GitHub Actions workflow on the fork builds the first **Toolchain kit**: a self-contained Clang and lld that run on Android ARM64 devices, targeting `aarch64-linux-android29`. It publishes the kit as a fork release asset with its SHA-256 (ADR 0003). Proof is on the Nova: through `adb shell`, from a scratch folder there, the kit compiles a small C program and links it against an Android sysroot. The kit must also be buildable in the shared-library form ticket 06 may need (Clang and lld callable in-process), or the workflow must say how that form will be produced.

**Blocked by:** None (can start immediately)

**Status:** ready-for-agent

- [ ] A workflow, started by hand, builds the kit on GitHub's Linux runners and attaches it to a release with its SHA-256
- [ ] The kit runs on the Nova under `adb shell` (`clang --version`, `ld.lld --version`)
- [ ] The kit compiles and links a test C program for `aarch64-linux-android29` on the Nova, and the program runs
- [ ] The kit's size is recorded, along with the LLVM version and build options
- [ ] The workflow's CI minutes per run are recorded (relevant once the repo goes private)
