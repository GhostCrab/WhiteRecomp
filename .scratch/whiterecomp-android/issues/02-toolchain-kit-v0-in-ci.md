# 02: Toolchain kit v0 in CI

**What to build:** A GitHub Actions workflow on the fork builds the first **Toolchain kit**: a self-contained Clang and lld that run on Android ARM64 devices, targeting `aarch64-linux-android29`. It publishes the kit as a fork release asset with its SHA-256 (ADR 0003). Proof is on the Nova: through `adb shell`, from a scratch folder there, the kit compiles a small C program and links it against an Android sysroot. The kit must also be buildable in the shared-library form ticket 06 may need (Clang and lld callable in-process), or the workflow must say how that form will be produced.

**Blocked by:** None (can start immediately)

**Status:** resolved

- [x] A workflow, started by hand, builds the kit on GitHub's Linux runners and attaches it to a release with its SHA-256
- [x] The kit runs on the Nova under `adb shell` (`clang --version`, `ld.lld --version`)
- [x] The kit compiles and links a test C program for `aarch64-linux-android29` on the Nova, and the program runs
- [x] The kit's size is recorded, along with the LLVM version and build options
- [x] The workflow's CI minutes per run are recorded (relevant once the repo goes private)

## Comments

### 2026-12-22: built (ticket 02)

**What was built**

- `.github/workflows/toolchain-kit.yml` ("Toolchain kit", started by hand: `gh workflow run toolchain-kit.yml -f tag=<new tag>`). On `ubuntu-24.04` it:
  - downloads `llvm-project-21.1.8.src.tar.xz` and checks its pinned SHA-256
  - installs the NDK that `whiterecomp-android/app/build.gradle` pins (r29, 29.0.14206865) with `sdkmanager`
  - cross-compiles clang and lld for Android ARM64 with the NDK's CMake toolchain file. LLVM builds its own tablegen programs for the runner first.
  - lays out the kit and checks it off the device
  - zips it, writes the `.sha256`, and publishes both as a release (not marked latest), or keeps them as a 7-day workflow artifact when `release` is off
  - refuses a tag that already exists, as a release or as a bare tag: a published kit is never replaced, since the App pins its SHA-256
- **The kit** (one zip, no wrapper folder):
  - `bin/clang` and `bin/ld.lld`: plain files, no symlinks, with the NDK's libc++ linked in statically
  - `lib/clang/21/include`: Clang's own headers
  - `KIT.txt`: version, source SHA-256, NDK, CMake options, commit, run
  - `LICENSE.TXT`: LLVM's license
  - No sysroot and no compiler-rt builtins: the Bundle brings both, and the Build names the builtins outright, as Upstream's link line does.
- **The shared-library form** (ticket 06's option (a)) isn't built. The workflow header says how it will be produced from the same configuration:
  - The static libraries are position-independent (`LLVM_ENABLE_PIC`).
  - Ticket 06 adds a fork-owned C++ entry file. A new step compiles it with Clang's driver sources (`clang_main`, `cc1_main`, `cc1as_main`) and links it with the build tree's Clang, lld (`lld::lldMain`) and LLVM archives into one shared library.
  - The build tree isn't kept, so that form means a new run, a new tag and a new SHA-256.
- **Tests**
  - Seam: the workflow's "Check the kit" step (added beyond the ticket's list; off the device, in CI). `bin/` must hold exactly `clang` and `ld.lld`, as plain files. Each must be an AArch64 ELF that starts through `/system/bin/linker64` and needs only libraries that every Android device has (libc, libm, libdl, libz, liblog). Clang's headers must be present. Result: both programs need only `libc.so libdl.so libm.so libz.so`.
  - Seam 2: `whiterecomp-android/device-checks/toolchain-kit-check.sh [kit.zip]` with `toolchain_kit_test.c`. It checks the zip's SHA-256 and pushes the kit, the test file and a sysroot laid out like the Bundle's (from the pinned NDK) to `/data/local/tmp/whiterecomp-kit-check`. It then unzips the kit with the device's `unzip` and checks:
    - `clang --version` (including the default target `aarch64-unknown-linux-android29`) and `ld.lld --version`
    - the test file compiles and links as a shared library with Upstream's libmain.so link flags. Its header lists what it leaves out: `-u ANativeActivity_onCreate`, the `--wrap` list, and the libraries only the Runtime calls.
    - the test file also builds as a program with the kit's defaults (no `--target`, no linker named)
    - the program runs and prints the same line as the NDK's Clang build of the same file. That line exercises libc, libm and the builtins' `__udivti3`.
  - **Results on the Nova** (Android 13): all checks passed on the test run's artifact, run 50922410575 (SHA-256 `91d2819d…a291f45`), in 15 s. They passed again on the published release, downloaded by the script with `gh` (run 50932475081, SHA-256 `567ee4a1…dcd9292a`).
- **Record**

  | | |
  |---|---|
  | LLVM | 21.1.8 (clang + lld), AArch64 target only, default target `aarch64-unknown-linux-android29`, default linker lld |
  | Runs on | Android 10 (API 29)+, ARM64 |
  | Zipped | 54,824,512 bytes (52 MB) |
  | Unpacked | 149,994,895 bytes (143 MB), 288 files: `bin/clang` 80,070,240, `bin/ld.lld` 55,180,824, the rest Clang's headers |
  | Build options | `KIT.txt` and the release notes list every CMake option: Release, `ANDROID_PLATFORM=android-29`, `ANDROID_STL=c++_static`, `LLVM_ENABLE_PROJECTS=clang;lld`, `LLVM_TARGETS_TO_BUILD=AArch64`, `CLANG_DEFAULT_LINKER=lld`, `LLVM_ENABLE_PIC=ON`, zlib on (Android's libz), zstd/libxml2/libedit/libpfm off, tests/examples/benchmarks/docs off, static analyzer, ObjC rewriter and plugins off |
  | CI minutes per run | 57.5 min wall time (run 50922410575: 56 min of it the LLVM build). Billable today: 0, the repo is public. Private, it bills as 58 Linux minutes per run, out of GitHub Free's 2,000 a month |
  | Release | [`toolchain-kit-v0`](https://github.com/GhostCrab/WhiteRecomp/releases/tag/toolchain-kit-v0), commit `2728f20`: `toolchain-kit-llvm21.1.8-android-arm64.zip`, SHA-256 `567ee4a149106abd7c698398d3a8f0aec64ad9c5fc814fa8b8598a39dcd9292a`, with its `.sha256`. Release run: 56.8 min wall time |

- **Repo**
  - `adb.sh` gains `host_path` (Git Bash paths for the Windows adb, whose path rewriting `adb()` turns off) and `ndk_prebuilt` (the pinned NDK, shared with `loader-check.sh`).
  - Docs:
    - CLAUDE.md lists the new workflow as fork-owned.
    - `docs/upstream-touchpoints.md` has an "Upstream's Clang version" row.
    - `whiterecomp-android/README.md` describes the new check.
- **Review fixes**
  - `adb push` of `/tmp/...` and `/c/...` paths (unreadable to the Windows adb).
  - A bare existing tag is now refused too.
  - `inputs.tag` is passed through `env:`.
  - Whole-job minutes are now in the summary.
  - The shared-form and LLVM 21 wording no longer overclaims.
  - Missing `|| true` on the NDK Clang lookup.

**Release notes**

- Nothing reaches Players yet: the App doesn't download the kit (ToolchainKitFetch is later work). No permissions, storage or App behaviour change.
- **New Toolchain kit:** `toolchain-kit-v0` (LLVM 21.1.8), the first one an App release can pin (tag, asset name and SHA-256). When the App fetches it, the new network endpoints are the fork's GitHub release download (github.com, and GitHub's asset host behind it).
- New failures: none for Players. The workflow fails closed: a wrong source SHA-256, an existing tag, a program needing a library beyond Android's own, or a wrong layout stops the run before anything is published.

**Open decisions**

1. **Download size (owner: what gets downloaded).** The kit is 52 MB zipped and 143 MB unpacked in App storage, on top of the game. A zip was chosen so the App unpacks it with `java.util.zip`; xz would be about a third smaller but needs a decoder in the App.
2. **The shared-library form isn't built yet.** If ticket 06 picks option (a), the kit becomes a new release (new tag, new SHA-256), and v0 is only for adb spikes (ticket 04).
3. **LLVM 21 is an assumption.** Upstream's build machine uses LLVM 21 tools, which doesn't prove which LLVM wrote the Bundle's PGO profile. Ticket 04 should confirm the kit's Clang reads `pgo/ff13.profdata` (Upstream's `pgo_prepare` probe), and whether the game's objects match Upstream's flags.
4. **The check's sysroot is NDK r29's**, while the Bundle's is r30's. Ticket 04 swaps in the Bundle's own; the layout is the same.
5. **The kit's release on the fork's Releases page.** It was published with `--latest=false`, yet GitHub's `releases/latest` returns `toolchain-kit-v0`, because it's the fork's only release. UpdateCheck (spec) must therefore list the releases and read only `vX.Y.Z` tags, never `releases/latest`.
6. **Kit reproducibility.** The test run and the release run, from the same commit, gave zips of the same size (54,824,512 bytes) but different SHA-256s (`91d2819d…` and `567ee4a1…`), so the kit isn't byte-for-byte reproducible. Story 70 asks for a kit "built reproducibly in CI". The process is pinned (sources, NDK and options), but the bytes aren't. The difference may be only the zip's timestamps, or something in the binaries. Making the bytes match is later work, if wanted.
7. **Two commits in this step.** The workflow had to be on GitHub's main before it could be started, so the code was committed and pushed (with the owner's go-ahead) before this entry.

**Decided without asking**

- LLVM 21.1.8, the last 21.x release, to match Upstream's build machine (open decision 3).
- The kit is built with the App's pinned NDK (r29), read from `app/build.gradle`, so the fork has one NDK.
- The kit runs on API 29+, the App's minSdk, with libc++ linked in statically, so it needs only Android's own system libraries.
- One AArch64 target, not all of LLVM's: smaller, and the Build only ever targets the device.
- `CLANG_DEFAULT_LINKER=lld` and default target `aarch64-unknown-linux-android29`, so a bare `clang` call builds for the device with the kit's own linker.
- zlib on (Android's own `libz.so`); zstd and libxml2 off (not on Android).
- No compiler-rt builtins in the kit: the Bundle has them and the Build names them, as Upstream does.
- Layout: plain files `bin/clang` and `bin/ld.lld` (no symlinks; lld picks its ELF linker from the name), with the C++/MSVC/other-linker names dropped.
- The archive is a zip with no wrapper folder, and asset `toolchain-kit-llvm21.1.8-android-arm64.zip` beside its `.sha256`.
- Release tag `toolchain-kit-v0`. Kit releases are never marked latest, and a used tag is refused.
- A `release` switch on the workflow: off keeps the kit as a 7-day artifact, so a kit can be proven on a device before it's published (it was, this time).
- The device check compares the kit-built program's output with the NDK-built one rather than with a hard-coded line.

### 2026-12-22: open decisions settled

**The owner decided**

1. **Players download the 52 MB zip.** No switch to xz; the App unpacks it with `java.util.zip`. Confirmed: `toolchain-kit-v0` is already a zip. Recorded in the spec's ToolchainKitFetch, with the sizes and the file-mode step.

**Decided without asking**

- Open decision 2 (shared-library form): new work, a checklist item on ticket 06. If option (a) works, the workflow produces the shared library and it ships as a new kit release; v0 stays for adb spikes.
- Open decision 3 (LLVM 21 assumption): new work, a checklist item on ticket 04, which probes the Bundle's PGO profile with the kit's Clang and updates the touchpoints row.
- Open decision 4 (the check's NDK r29 sysroot): no change. Ticket 04 already Builds against the unpacked Bundle's own sysroot.
- Open decision 5 (`releases/latest` answers with a kit): new work in the spec's UpdateCheck, which lists the releases and reads only `vX.Y.Z` tags.
- Open decision 6 (kit bytes not reproducible): not pursued. The spec's Releases section now says the kit's inputs are pinned and the App trusts the SHA-256 of the one release it pins; byte-identical rebuilds aren't required.
- Open decision 7 (two commits in step 2): left to the retro, as a possible workflow note for tickets whose CI must run on GitHub before they can be resolved.
