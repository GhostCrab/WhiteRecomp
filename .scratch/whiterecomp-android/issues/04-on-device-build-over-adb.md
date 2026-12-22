# 04: On-device Build over adb

**What to build:** Proof that FINAL FANTASY XIII can be **Built** on a handheld. A script pushes the unpacked **Bundle** (from 03) and the **Toolchain kit** (from 02) to the Nova and runs the full Build there through `adb shell`, mirroring Upstream's Android compile flags, defines, PGO profile and link line (libraries, NDK glue, the file-access wrap list). It produces the game library and measures what a player would live through. `adb shell` isn't bound by Android's rule against apps running programs from their own storage, so this measures the Build alone. Ticket 06 handles running inside the App.

**Blocked by:** 02 (Toolchain kit v0 in CI), 03 (Upstream bundle reader)

**Status:** resolved

- [x] The script runs end to end from the PC and leaves a game library on the Nova
- [x] The compile and link flags match Upstream's Android build as written in its Odin sources; any deviation is listed with its reason
- [x] Recorded: total Build time, time per phase (compile, link), peak RAM, parallel jobs used, and peak device temperature (with cooling notes)
- [x] A rerun after an interruption skips objects already built
- [x] Any Upstream flags or files relied on are added to `docs/upstream-touchpoints.md`
- [x] The Bundle comes from the pinned Upstream asset, unpacked with ticket 03's PC command (`whiterecomp-android/README.md`, "PC commands") on a case-sensitive file system, or on the device: a Windows unpack loses 8 sysroot headers whose names differ only by case
- [x] The two **[to verify]** rows ticket 03 added to `docs/android-constraints.md` are checked on the Nova and updated: the App's internal private folder keeps two file names that differ only by case, and the Java heap growth limit (`getprop dalvik.vm.heapgrowthlimit`) is above the unpack's need (the largest block's dictionary, 69 MB)
- [x] The Toolchain kit's Clang reads the Bundle's PGO profile (Upstream's `pgo_prepare` probe: `-fprofile-instr-use=pgo/ff13.profdata` on a small file), confirming or refuting ticket 02's assumption that LLVM 21 matches Upstream's; the touchpoints row "Upstream's Clang version" is updated either way

## Comments

### 2026-12-21: built (ticket 04)

**What was built**

- `whiterecomp-android/device-checks/on-device-build.sh [--clean] [--interrupt SECONDS]`, run from the PC:
  1. checks that the device script's flags hold every flag Upstream's Odin sources give an Android Build
  2. fetches the pinned Upstream asset with ticket 03's PC command (SHA-256 checked) and `toolchain-kit-v0` (its `.sha256` checked)
  3. converts the PC command to Android bytecode with the SDK's `d8`, pushes it with the asset, the kit and `game_build.sh` to `/data/local/tmp/whiterecomp-build` (a device copy is reused only when its SHA-256 matches), and has the device unpack the Bundle itself with `app_process`. It refuses to start while another Build runs in that folder
  4. runs the Build detached (`setsid nohup`), so a dropped wireless adb connection doesn't stop it, and follows it, reconnecting by address. `--interrupt` kills it that many seconds in and runs it again
  5. checks the game library, the PGO probe and the two platform rows, and prints the record. The log and the samples stay in `CACHE` on the PC
- `whiterecomp-android/device-checks/game_build.sh`, run by the device's mksh: Upstream's Android Build step for step (`build_game.odin` `build_task` and `pgo_prepare`; `options.odin`; `deps.odin`). Its header lists the deviations (below). It samples, every 2 s, the Build processes' summed RSS, `MemAvailable`, the hottest `cpu-*` thermal zone, the battery and `xo-therm`.
- `adb.sh` gains `kit_download` and `kit_matches`, now shared with `toolchain-kit-check.sh`.
- **The core no longer calls Java library methods Android 10 lacks.** Running the PC command on the Nova crashed: `Path.of` is missing on Android 13, and `HexFormat` arrived only in API 34. The core had the same problem (`transferTo`, `readNBytes`, `skipNBytes`, ranged `Arrays.equals`, `nullOutputStream`, `List.of`, `ByteBuffer.clear()`'s covariant return), so the App would have crashed on the Nova at its first SHA-256 check. Fixed with `Streams.java` and local helpers; `pc/` uses `Paths.get`. Android lint doesn't check plain Java modules (tried: `checkDependencies` analyses the core but applies no API levels), so Animal Sniffer now checks `core/` and `pc/` against Android 10's API (`net.sf.androidscents.signature:android-api-level-29:10_r5`), run by `scripts/check.sh`.
- Docs: `docs/upstream-touchpoints.md` (the flags row reworked, a new "Android Build steps" row, the Clang version row confirmed); `docs/android-constraints.md` (both **[to verify]** rows verified, new rows for the Java library and for `adb shell`'s 6 cores); `whiterecomp-android/README.md`; `scripts/check.sh`'s header.

**Tests and their seams**

- Seam 2 (the device, adb): `on-device-build.sh`'s checks. Each ticket item has one, plus the library's shape (AArch64 shared object, `ANativeActivity_onCreate` exported, Upstream's 7 libraries needed, 16 KB-aligned segments). The interrupt check was proven both ways: it fails when the Build ended before the kill (a folder already holding every object), and passes when a killed Build left work for the rerun.
- Added beyond the ticket's list: the flags check (on the PC, before anything is pushed). It anchors on Upstream's Odin lines and checks 79 flags. It was proven failing on a flag dropped from `game_build.sh`, on a flag added to Upstream's `options.odin`, and on moved anchors, which it names.
- Added beyond the ticket's list: Animal Sniffer (a build-time check over `core/` and `pc/`). It was red first (20 calls in the core, 8 in `pc/`), then green; the core's 25 JVM tests still pass.

**Record** (Retroid Pocket Nova, Android 13, over wireless adb; `-O2`, CPU `generic`, PGO on, no LTO)

| | Clean Build 1 | Clean Build 2 | Interrupted run |
|---|---|---|---|
| Total | 1,183.0 s (19.7 min) | 1,142.1 s (19.0 min) | killed 300 s in, with 72 objects; the rerun 875.8 s |
| Compile / link / PGO probe | 1,179.9 / 1.5 / 0.1 s | 1,139.1 / 2.5 / 0.1 s | 871.9 / 1.5 / 0.1 s |
| Parallel jobs | 6 | 6 | 6 |
| Peak RAM, the Build's processes summed | 1,375 MB | 1,412 MB | 1,416 MB |
| Lowest `MemAvailable` (of 7,191 MB) | 4,469 MB | 4,330 MB | 4,473 MB |
| Peak hottest CPU sensor | 94.7 C | 95.9 C | 95.1 C |
| Samples with a CPU sensor at 90 C or more | 11 of 217 | 25 of 218 | |
| Peak battery / board (`xo-therm`) | 32.0 / 49.9 C | 35.0 / 56.9 C | 36.0 / 54.3 C |

- The Bundle unpacks on the device in 6.9 s (1,984 files), and in 5.8 to 8.5 s when nothing changed. The PC pushes the 54 MB asset in about 3 s (17.5 MB/s).
- `libmain.so` is 69,523,816 bytes, SHA-256 `b646c8b1...e8aa958d`, identical across every link (more than 40). It is left on the Nova at `/data/local/tmp/whiterecomp-build/obj/libmain.so`, with the unpacked Bundle and the kit (the owner chose to keep the folder).
- **Cooling notes.** The Nova stayed as it was (the owner's choice): `fan_mode` 4 and `performance_mode` 1 (Retroid's settings; their meanings aren't known here). The battery read 80 % and "Discharging" for about two hours of compiling without moving (open decision 2). In steady compiling the CPU sensors sat at 63 to 75 C, with spikes to 95-96 C in 5-11 % of samples. Android's thermal status stayed 0, and its thermal HAL reported "not ready" to `dumpsys`. Clock throttling wasn't measured.
- **Platform**:
  - The heap growth limit is 256 MB (`dalvik.vm.heapsize` 512 MB).
  - The App's `files` folder keeps two names that differ only by case; `/sdcard/Download` keeps one.
  - `adb shell` programs run on cores 0-5 only (affinity `3f`), so the Build used 6 of the 8 cores.
- **PGO.** The kit's Clang (LLVM 21.1.8) reads v0.0.43's `pgo/ff13.profdata`. The probe's only output is `-Wprofile-instr-unprofiled` for the probe file itself. Ticket 02's assumption holds.

**Deviations from Upstream's Android Build** (each in `game_build.sh`'s header)

1. `-O2`, the spec's BuildPlanner default; Upstream's Options tab defaults to `-O1`.
2. `-Wl,--threads=1`. The kit's ld.lld, threaded, aborted in 2 of 26 links of the same objects: scudo's "Pointer tag for 0x... was truncated" in `realloc`, a corrupted heap pointer in an lld worker thread. Single-threaded, it linked 20 of 20 with the same bytes, in 1.7 s.
3. A kind's flag stamp is written before its objects are compiled (its stale objects deleted at once), so an interrupted first Build resumes. Upstream writes the stamp only once all are built, so its interrupted first Build compiles everything again.
4. `m_*` and the glue are stamped with the kind whose flags they extend. Upstream's pointer test stamps both with the pages.
5. Each unit's compiler output goes to its own `.err` file. A unit whose only output is the Clang driver's for a killed compiler ("unable to execute command: Killed") is retried later, as a silent one is. Upstream counts it as a failure.
6. Units are claimed with `mkdir`, since Android 13's toybox `xargs` has no `-P`.
7. `-I ffmpeg/include` is passed as Upstream passes it, though an Android Build unpacks no `ffmpeg/`.

**Review fixes**

- **The interrupt check:** it now requires a real kill and work left for the rerun.
- **Device copies:** the asset and kit on the device are compared by SHA-256, not size.
- **A second Build:** one running in the same folder is refused.
- **The flags check:**
  - Under `set -e`, a moved anchor no longer exits silently.
  - The anchor marker survives word-splitting, so a moved anchor is named.
- **Smaller fixes:**
  - A relative `KIT` works.
  - The PGO check parses `@pgo on` exactly, and is skipped with `PGO=0`.
  - The asset check's label is honest.
  - Out-of-memory output is retried as silent.
  - The case probe and the battery read are helpers.
- **Java and headers:**
  - `Streams` lost an unused parameter and an unused return value.
  - `hex` and `samePrefix` moved into the class that uses each.
  - The `pc/build.gradle` header says it runs on the device too.
- **Bugs found in the device runs:**
  - The detached launch hung `adb shell`: `a && b && c &` backgrounds the whole list.
  - The `d8` lookup failed on Windows.
  - The `readelf` machine name on the device is `arm64`.
  - The object-count helper was missing.

**Release notes**

- Nothing new reaches Players: no new permissions, storage layout or network endpoints.
- **The APK's core changes.** UpstreamFetch and Bundle now run on Android 10 to 13. Before, they would have crashed there (on Android 10-12 at the first unpack; on 13 at the first SHA-256 check). Their behaviour is unchanged, and the same tests pass.
- **No pinned versions change.** v0.0.43's tarball and `toolchain-kit-v0` are now proven on a device.
- New failures: none for Players. The device check fails closed: a SHA-256 mismatch, a Build already running, or a moved Upstream anchor stops it.
- **For the App's Build:**
  - RAM isn't a limit: 1.4 GB at 6 jobs, with 4.3 GB still free.
  - A Build takes about 19-20 min on 6 cores.
  - ld.lld must link on one thread. Ticket 06's in-process lld would otherwise sometimes abort the `:build` process.

**Open decisions**

1. **What a Player meets during a Build (owner).** It takes about 19-20 minutes, with CPU sensor spikes to 95-96 C. The spec's BuildPlanner pauses "too hot", with no threshold set. What temperature should pause a Build, if any?
2. **The battery reading (owner).** It stayed at 80 % "Discharging" for about two hours of compiling. Was the Nova on a charger with a charge limit or bypass charging? The cooling notes need the answer, and so does the spec's "battery low and not charging" pause, which would read this status.
3. **`fan_mode` 4 and `performance_mode` 1 (owner).** What are they in Retroid's settings? The cooling notes record the raw values.
4. **`adb shell` gets 6 of the 8 cores.** Ticket 06 measures what the App's `:build` process gets (the `foreground` and `top-app` cpusets hold all 8).
5. **The lld crash's cause isn't known.** It could be an LLVM bug in threaded lld under Android's tagged heap, or something in the kit's build. The workaround is one thread. Reporting it to LLVM is an outward action, the owner's call.
6. **`-O2` against Upstream's default `-O1`.** Whether the game runs correctly at `-O2` is unknown until ticket 05 starts it.
7. **Upstream's interrupted-first-Build behaviour** (deviation 3) could be offered to Upstream as an issue: the owner's call.
8. **Clock throttling wasn't sampled.** A later run, or the Dock's metrics (spec), can add CPU clocks to tell heat from throttling.

**Decided without asking**

- **Where the Bundle is unpacked:** on the device, by ticket 03's PC command through `d8` and `app_process`. This PC has no WSL distribution for a case-sensitive unpack, and this route exercises the App's own code on Android.
- **The Java fix:** the core's newer Java calls are replaced and checked with Animal Sniffer. Core library desugaring isn't used: it adds a library to the APK and doesn't cover `HexFormat`.
- **Records:** ignored by Animal Sniffer, since D8 turns them into plain classes.
- **How the Build runs:** detached, with the PC polling, so it survives adb drops (it did, once, when a PowerShell window holding the adb server closed).
- **Build settings:** `-O2`, CPU `generic`, PGO on, no LTO. Jobs follow Upstream's rule, with `nproc` (which respects the affinity) as the core count.
- **The link:** ld.lld runs on one thread (`-Wl,--threads=1`).
- **The flags check:** it tests that Upstream's flags are a subset of the script's; the deviations are listed by hand.
- **The sampler:** every 2 s, read by the shell itself (an `awk` per process made a round take 5 s).
- **Left as reviewed:**
  - The Animal Sniffer signature is declared in both `core/` and `pc/`, so each module says what it's checked against.
  - The kind-to-flags mapping stays in four places in a short script.
  - There are no platform rows for `app_process`, toybox `xargs` or toybox `readelf`: they're device-check tooling, not App design.

### 2026-12-21: open decisions settled

**The owner decided**

1. **Heat never pauses a Build** (open decision 1): Android throttles the chip itself. New work: the spec's BuildPlanner and story 30 no longer pause "too hot".
2. **The Nova was on its charger the whole time, held at an 80 % charge limit** (open decision 2). That is why the battery read 80 % and "Discharging". Cooling notes: plugged in, charge held at 80 %, `fan_mode` 4, `performance_mode` 1.
3. **The threaded lld crash isn't reported to LLVM now** (open decision 5). New work: ticket 06 keeps `-Wl,--threads=1`, and the owner decides again if the in-process lld aborts too.
4. **No issue goes to Upstream about the resumable first Build** (open decision 7). Confirmed: nothing to change.

**Decided without asking**

- **The battery pause:** it counts a plugged-in charger, not the charging status, since a phone held at a charge limit reports "Discharging" while plugged in. New work: the spec's BuildPlanner says so.
- **`fan_mode` 4 and `performance_mode` 1:** recorded as raw values. Their meanings aren't documented online ([Rocknix: Retroid Pocket 5](https://rocknix.org/devices/retroid/retroid-pocket-5/) lists no values), and nothing depends on them.
- **Open decision 4 (6 of 8 cores over `adb shell`):** new work, a checklist item on ticket 06, which records the cores the `:build` process may use.
- **Open decision 6 (`-O2`):** new work, a checklist item on ticket 05, which records whether the game runs correctly at `-O2` and checks a fault against an `-O1` Build.
- **Open decision 8 (clock throttling):** no new work. The Dock (spec) already reads CPU clocks, and since heat never pauses a Build, nothing waits on the answer.
- **The glossary:** no change, since no new term came up.
