# 03: Upstream bundle reader

**What to build:** The core's UpstreamFetch module, the first plain-Java core module. Given a pinned **Upstream** release (tag, asset name, SHA-256), it downloads the asset, refuses it if the SHA-256 differs, finds the embedded **Bundle** inside the release launcher, and lists or unpacks the Bundle's parts. It's a Java port of Upstream's Bundle format and LZMA decoder, with Upstream's Odin reader as the reference. A command run on the PC exercises it against real Upstream releases, and answers which release asset's Bundle carries the Android cross files (sysroot, NDK glue, APK template).

**Blocked by:** 01 (App skeleton with a game loader)

**Status:** resolved

- [x] JVM unit tests (seam 1) build small synthetic Bundles and check listing, unpacking, a corrupt Bundle being rejected, and a SHA-256 mismatch being refused; they run from `scripts/check.sh`
- [x] The PC command lists the Bundle of Upstream's current release launchers and unpacks the parts the Build needs (translated code, Runtime, headers, PGO profile, Android cross files)
- [x] The answer is recorded for each release asset: does its Bundle carry the Android cross files, and how big is it? Then the smallest suitable asset is chosen
- [x] New reliance on Upstream internals (Bundle format, layout, asset name) is added to `docs/upstream-touchpoints.md`

## Comments

### 2026-12-21: built (ticket 03)

**What was built**

- **The core's UpstreamFetch module**, `whiterecomp-android/core/src/main/java/io/whiterecomp/android/core/upstream/`, the first module under its own package:
  - `UpstreamRelease`: a pinned release asset (tag, asset name, SHA-256) and its GitHub download URL. Names must be plain file names that don't start with a dot. `PINNED` is v0.0.43's `WhiteRecomp-v0.0.43-linux-arm64.tar.gz`.
  - `UpstreamFetch`:
    - `download(dir)` fetches the asset through its port, `HttpPort` (a GET that follows redirects). The bytes go to a `.part` file, which takes the asset's name only once its SHA-256 matches. A mismatch or a cut-off download leaves nothing behind, and an intact earlier download isn't fetched again.
    - `unpackBuildParts(asset, workDir, dir)` refuses a Bundle that lacks any of `BUILD_PARTS` before writing anything. The parts are `gen/`, `runtime/`, `include/`, `vulkan/`, `pgo/` and `cross/android_arm64/`: what Upstream's launcher unpacks for a cross Build, less `ffmpeg/` and `sdl2/`, which an Android Build doesn't use.
  - `Bundle`, a reader of the `FFBUNDL2` format written fresh from the format, with `bundle.odin` as the reference:
    - **Finding the Bundle.** It is found by its magic anywhere in a launcher, or in a `.tar.gz` or `.zip` holding one. An archive's files are unpacked back to back into one temporary file, which holds the launcher's bytes in one run, so no tar parser is needed. A stray magic that doesn't parse is skipped.
    - **Checking the index.** The index is checked against the file: counts, block bounds, each file inside its block. A path that could leave the unpack folder (`..`, absolute, `\`, `:`, empty segments) is refused.
    - **Unpacking.** Blocks are decoded with xz-java (`org.tukaani:xz:1.13`, 0BSD), as a stream with a dictionary capped at the block's size. Files are copied out in offset order, so memory never holds a whole block.
    - **Unchanged files.** A file already there with the same bytes is left alone (its time kept, as Upstream does). A changed file is written to `.part` and renamed over the old one, and programs are made runnable.
  - `UpstreamException`, whose reason is one of `CHECKSUM_MISMATCH`, `NO_BUNDLE`, `CORRUPT_BUNDLE` or `MISSING_BUILD_PARTS`.
- **The PC command**, `whiterecomp-android/pc/` (a new Gradle module, `application` plugin, never in the APK): `./gradlew -q :pc:run --args="fetch|list|report|unpack ..."`. It runs in a 128 MB heap, to show the unpack fits an Android app's heap. `whiterecomp-android/README.md` ("PC commands") says how to use it on each Upstream upgrade.
- **Tests, all at seam 1** (JVM, run by `scripts/check.sh` through `./gradlew test`; 25 new tests, 1 skipped on Windows):
  - `SyntheticBundle`, a fixture that writes small `FFBUNDL2` Bundles the way Upstream does (`.lzma` blocks with size `-1` and an end marker). It wraps them in a launcher, a `.tar.gz` or a `.zip`.
  - `BundleTest`:
    - listing (paths, sizes, program flag) and the Bundle's size
    - unpacking only chosen prefixes
    - programs runnable, and a lost mode restored (POSIX only, so it runs in CI)
    - unpacking again rewrites only changed files
    - the Bundle found in a `.tar.gz` and in a `.zip`
    - a stray magic skipped
    - refused: no Bundle; a Bundle cut short; a file past its block; five unsafe paths; a block that doesn't decode
  - `UpstreamFetchTest` (a fake `HttpPort`):
    - the asset is downloaded from its release URL and kept on a matching SHA-256
    - a SHA-256 mismatch is refused and nothing is kept
    - a cut-off download leaves nothing
    - an intact earlier download isn't fetched again, and a damaged one is replaced
    - only the Build parts are unpacked
    - a Bundle without `cross/android_arm64/` is refused before anything is written
  - `UpstreamReleaseTest` (added beyond the ticket's list; same seam): the pinned URL and SHA-256, and names and SHA-256s refused. It was added after the PC command found a static-initialisation bug that left `PINNED` unloadable.
- **Results against Upstream's real v0.0.43** (released 2026-12-21). `report` on every asset:

  | Asset | Asset size | Bundle | Files | Build parts, unpacked | Android cross files | Missing Build parts |
  |---|---|---|---|---|---|---|
  | `WhiteRecomp-v0.0.43-linux-arm64.tar.gz` | 56,654,107 B (54.0 MB) | 52,903,547 B | 3437 | 691,074,183 B (659.1 MB) | yes, 28,849,051 B (27.5 MB) | none |
  | `WhiteRecompLauncher_linux_arm64` | 61,434,672 B (58.6 MB) | 52,903,547 B | 3437 | 691,074,183 B | yes, 27.5 MB | none |
  | `WhiteRecomp-v0.0.43-linux-x64.tar.gz` | 84,077,808 B (80.2 MB) | 80,143,248 B | 3440 | 691,074,183 B | yes, 27.5 MB | none |
  | `WhiteRecompLauncher_linux` | 89,360,040 B (85.2 MB) | 80,143,248 B | 3440 | 691,074,183 B | yes, 27.5 MB | none |
  | `WhiteRecomp-v0.0.43-windows-x64.zip` | 87,451,165 B (83.4 MB) | 83,259,481 B | 3442 | 691,074,183 B | yes, 27.5 MB | none |
  | `WhiteRecompLauncher_windows.exe` | 92,828,672 B (88.5 MB) | 83,259,481 B | 3442 | 691,074,183 B | yes, 27.5 MB | none |
  | `WhiteRecompLauncher_macos.zip` | 315,881,830 B (301.2 MB) | 84,954,154 B | 3445 | 691,074,183 B | yes, 27.5 MB | none |

  - **Every asset carries the Android cross files.** The Build parts unpacked from the ARM64 tarball, the x86-64 launcher and the Windows launcher are byte-identical (SHA-256 manifests of all 1,976 files compared). The Bundles differ only in what a desktop Build adds (FFmpeg libraries, tools).
  - **Chosen: `WhiteRecomp-v0.0.43-linux-arm64.tar.gz`**, the smallest, 4.6 MB under the raw ARM64 launcher. Its Build parts are 1,984 files: `gen/` 258, `runtime/` 247, `include/` 1, `vulkan/` 14, `pgo/` 1 (`ff13.profdata`, 69 MB), and `cross/android_arm64/` 1,463 (`sysroot`, `apk`, `turnip`).
  - **Fetch.** A real `fetch` of the pin took 4.6 s and its SHA-256 matched. A deliberate mismatch (the raw launcher under the tarball's SHA-256) was refused, with nothing left behind.
  - **Unpack.** The Build parts unpacked in 5.7 s, within a 128 MB heap. Before the streaming fix, the same run ran out of memory: Upstream's `.lzma` headers ask for a 96 MiB dictionary, and the largest block is 69 MB.
  - **Case collisions.** The Bundle's sysroot has 8 header pairs whose names differ only by case (`linux/netfilter/xt_connmark.h` and `xt_CONNMARK.h`, …). On Windows one of each pair overwrites the other, so a PC unpack has 1,976 files and rewrites those 16 on every run. The App's internal storage is case-sensitive and keeps all 1,984.
- **Docs**
  - `docs/upstream-touchpoints.md`: the release asset row (now answered), the Bundle format row (magic search, index fields, `.lzma` blocks) and the Bundle layout row (`BUILD_PARTS`, the case-only names).
  - `docs/android-constraints.md`: rows for case-sensitive internal storage and the Java heap cap, both **[to verify]**.
  - The spec: UpstreamFetch names the chosen asset and xz-java, and milestone 0's asset question is marked answered.
  - `whiterecomp-android/README.md`: `pc/` and "PC commands". `scripts/check.sh`'s header: `pc/` is compiled.
- **Review fixes**
  - Unpacking streams each block with a capped dictionary instead of holding the block: 165 MB peak down to the 69 MB dictionary, proven in the 128 MB heap.
  - Files are written through `.part` and a rename.
  - A lost program mode is restored.
  - A damaged-Bundle message names every candidate, since a stray magic can't be told from a damaged Bundle.
  - A tag of `.` or `..` is refused.
  - The PC command prints a message for bad arguments, not a stack trace.
  - One SHA-256 helper; one "path under prefix" check (`Bundle.Entry.isUnder`).
  - Clearer names; full cross-reference paths; a stale javadoc example.

**Release notes**

- **Nothing reaches Players yet.** No shell code calls UpstreamFetch, so no download happens, and there are no new permissions and no storage changes.
- **The APK gains xz-java** (a 169 KB jar, not shrunk in debug builds).
- **New pinned Upstream release:** v0.0.43, `WhiteRecomp-v0.0.43-linux-arm64.tar.gz`, SHA-256 `24ae59c4b4b66241d6d8d6e215bc3f5250f927b27e0d38275c8c790f092deb08`. It is not yet tested on a device (ticket 04 Builds from it).
- **New network endpoint, once the shell uses it:** `github.com/ps4star/WhiteRecomp/releases/download/…`, which redirects to GitHub's asset host.
- **New failures, all failing closed:**
  - A SHA-256 mismatch or a cut-off download keeps nothing.
  - A missing, damaged or unsafe Bundle is refused.
  - A Bundle lacking a Build part is refused before anything is written.
  - A cut-off unpack leaves only `.part` files, never a half-written file under its real name.
  - LZMA has no checksum, so flipped bits inside a block could decode silently. The asset's SHA-256 is the integrity check, and it runs before any unpack.

**Open decisions**

1. **The download (owner: what gets downloaded).** The App would download the 54 MB tarball. On the device the unpack also needs 59 MB of temporary space (the launcher, unpacked from the gzip, deleted afterwards), then 659 MB of Build parts in App storage. The raw ARM64 launcher (58.6 MB) needs no temporary space. Both carry identical Build parts.
2. **Which Upstream release is pinned (owner).** The spec has each App release pin one that the owner tested. v0.0.43 is pinned as Upstream's newest, before any device test; ticket 04's on-device Build is its first.
3. **No pruning.** Upstream's `bundle_prune` deletes files an older Bundle left that the new one doesn't have. `unpack` doesn't, so after an Upstream upgrade into the same folder, stale translated pages would stay. That matters once BuildPlanner compiles every page in a folder.
4. **The tail of a block isn't decoded** when no chosen file sits there, so a block's end isn't checked for damage in that case. The SHA-256 covers it.
5. **Two [to verify] platform rows**: case-sensitive internal storage and the heap cap. Ticket 04 or 05 can check both on the Nova (`getprop dalvik.vm.heapgrowthlimit`; a case-only file pair in `files/`).

**Decided without asking**

- **xz-java decodes the blocks**, not a line-by-line Java port of Upstream's `lzma.odin`. Upstream's blocks are standard `.lzma` (`xz --format=lzma`), its decoder says it follows the public-domain LZMA SDK, and Upstream's code has no license. A 0BSD decoder of the same format avoids porting unlicensed code. The `FFBUNDL2` reader is written fresh from the format.
- **The decoder's dictionary is capped at the block's size**, below the 96 MiB in Upstream's headers. A match can't reach past the bytes already decoded.
- **The module lives in its own package** (`core.upstream`), and works on `java.nio.file.Path`s rather than a FileStore port: Path is plain Java, and FileStore (storage roots) is later work.
- **`HttpPort` is a single GET** that follows redirects, with no Range resume yet: the ticket asks only for download and refusal.
- **`.tar.gz` and `.zip` assets are unpacked to one flat file** and searched, with no tar parsing.
- **`BUILD_PARTS` includes `vulkan/`**, as Upstream's Build unpacks it, and leaves out `ffmpeg/` and `sdl2/`, which an Android Build doesn't use (`cross.odin`).
- **A Bundle lacking a Build part is refused** (`MISSING_BUILD_PARTS`) rather than half-unpacked.
- **Files whose bytes are unchanged are left alone** on a re-unpack, as Upstream does. Changed files go through `.part` and a rename.
- **The PC command reads local files** for `list`, `report` and `unpack`; downloading a whole release is `gh release download`. Only `fetch` goes through the core's download.
- **The PC command runs in a 128 MB heap**, tighter than an Android app's, as a standing check that the unpack fits.

### 2026-12-21: open decisions settled

**The owner decided**

1. **Players download the Linux ARM64 tarball** (`WhiteRecomp-v0.0.43-linux-arm64.tar.gz`, 54 MB), accepting 59 MB of temporary space during the unpack. Confirmed: `UpstreamRelease.PINNED` already names it, and the spec's UpstreamFetch says so.
2. **v0.0.43 is pinned now**, before a device test; ticket 04's on-device Build is its first. Confirmed: the code already pins it.

**Decided without asking**

- Open decision 3 (no pruning): new work in the spec's UpstreamFetch. Unpacking over an older Bundle's files deletes the Build-part files the new Bundle lacks, as Upstream's `bundle_prune` does. It's needed once the App upgrades its pinned Upstream release; milestone 0 always unpacks fresh.
- Open decision 4 (a block's tail isn't decoded): no change. The asset's SHA-256, checked before any unpack, covers every byte.
- Open decision 5 (two **[to verify]** platform rows): new work, a checklist item on ticket 04, which already runs on the Nova. The Bundle's case-only sysroot names also became a ticket 04 item: unpack on a case-sensitive file system or on the device.
- No new glossary term: "the Build parts" stays a plain phrase (`UpstreamFetch.BUILD_PARTS` in code), with no meaning beyond its words.

