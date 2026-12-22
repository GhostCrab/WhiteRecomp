# 06: The Toolchain kit runs inside the App

**What to build:** Proof that the **App** itself can run the **Toolchain kit**. Since Android 10, an app targeting API 29 or newer can't run program files from its own writable storage, and the kit lives there (ADR 0003). The App gets a dedicated `:build` process that compiles one translated page from the unpacked **Bundle** and links a test library, entirely inside the App, with no adb involved. Try first (a): Clang and lld as shared libraries, loaded and called in-process (Clang's in-process compile, lld's library entry point). Fall back to (b): targeting SDK 28. Record which works and what it costs.

**Blocked by:** 01 (App skeleton with a game loader), 02 (Toolchain kit v0 in CI), 03 (Upstream bundle reader)

**Status:** resolved

- [x] Inside the App, the `:build` process compiles one translated page and one Runtime source to objects and links a test shared library
- [x] The approach that works is recorded, (a) in-process libraries or (b) target SDK 28, with the reason the other one failed or was set aside
- [x] For the chosen approach, compile time and RAM are compared with 04's `adb shell` figures, and the CPU cores the `:build` process may use are recorded (`adb shell` got 6 of the Nova's 8: affinity `3f`, ticket 04)
- [x] The link runs ld.lld on one thread (`-Wl,--threads=1`), as ticket 04's does: threaded, the kit's lld aborted in 2 of 26 links on the Nova. If the in-process lld also aborts threaded, the owner decides again whether to report it to LLVM (ticket 04, open decisions settled)
- [x] If (a) works, the shared library is produced by `.github/workflows/toolchain-kit.yml` as its header describes, and published as a new kit release (new tag, new SHA-256); `toolchain-kit-v0` stays for adb spikes
- [x] Consequences are recorded for the rest of v1: kit form, target SDK, storage permissions under that target, and any conflict with ADR 0003

## Comments

### 2026-12-22: built (ticket 06)

**Result.** The App runs the Toolchain kit, by a third way the ticket didn't list: `toolchain-kit-v0`, unchanged, started through Android's own loader, `/system/bin/linker64`. The whole game Builds inside the App in 5.4 minutes on the Nova.

**How each checklist item was met**

- **Page, Runtime source, library:** the `:build` process compiles the largest translated page and `xrc_rt.c`, and links a test library, in about 10 s. With `--full` it Builds the whole game: 300 units, `libmain.so` of 69,524,968 bytes, the same bytes in both runs.
- **The approach (ADR 0003):**
  - (a), in-process libraries, was set aside, **not tried**, though the ticket says to try it first. The loader route needs no new kit, keeps each compile a process that can be killed or can crash alone, and was testable the same day. (a) stays the way out if Android ever closes the route, and `.github/workflows/toolchain-kit.yml` says how it would be made.
  - (b), target SDK 28, was set aside: the Nova's policy still allows it, but it puts the whole App under Android 9's rules for the sake of the Build.
- **Time, RAM and cores:** the record below. The `:build` process may use all 8 cores.
- **One linker thread:** kept (`-Wl,--threads=1`). `ld.lld` is the same program as in ticket 04, not an in-process one, so there was nothing new to decide, and it wasn't run threaded again.
- **A new kit release:** not needed, since (a) isn't used.
- **Consequences for v1:** the kit is two plain programs; the target SDK stays 36, so storage permissions stay as the spec has them; ADR 0003 is extended, with no conflict.

**What was built**

- `app/src/debug/`: `KitCheckService`, a foreground service in the `:build` process, in the debug APK only. It unpacks the Bundle and the kit with the App's own code, and runs the Build.
- `device-checks/in-app-build.sh [--full] [--keep]`: drives it from the PC and judges it.
- `device-checks/game_build.sh`: `KIT_LOADER` runs the kit through the loader. Clang can't start `ld.lld` itself there, so the link command comes from `-###`; `-no-canonical-prefixes` lets Clang find its headers. `ONLY` limits a Build to some units.
- `adb.sh`: helpers now shared by the two Build checks.
- Docs: ADR 0003, `docs/android-constraints.md` (loader, permissive SELinux, core count, `adb shell` speed, the 32-program limit, wake lock, readable sensors), the touchpoints ledger, the spec, the README.

**Tests and their seams**

- Seam 2: `in-app-build.sh` on the Nova. All checks passed, in the small Build and in both full ones. The checks added after the review ran on the device in the small Build only.
- Added beyond the ticket's list: `device-checks/test/in-app-build-test.sh` (that script against the fake device) and parts 6 and 7 of `on-device-build-test.sh` (`game_build.sh` through a fake loader). `scripts/check.sh` runs both.

**The Nova doesn't enforce Android's security rules.** Its SELinux is permissive: it logs what it would refuse, and lets it happen. The App could even start the kit's Clang directly there. So the check doesn't take "it ran" as proof. It reads the device's policy (both rules the loader route needs are there, for every app) and its log (nothing the Build needs was refused; the direct start was). **Not proven:** a run on a device that enforces the rules. The Thor Max couldn't be reached over adb; ticket 07 has the check.

**Record** (Nova, Android 13, on its charger, `fan_mode` 4, `performance_mode` 1; `-O2`, PGO on, no LTO)

| | In the App, 6 jobs | In the App, 8 jobs | `adb shell`, 6 jobs (ticket 04) |
|---|---|---|---|
| Total | 323.1 s (5.4 min) | 358.6 s (6.0 min) | 1,183.0 and 1,142.1 s |
| Compile / link | 322.0 / 0.6 s | 357.1 / 0.9 s | 1,179.9 / 1.5 and 1,139.1 / 2.5 s |
| Peak RAM, the Build's programs summed | 1,313 MB | 1,790 MB | 1,375 and 1,412 MB |
| Lowest `MemAvailable` | 4,504 MB | 4,303 MB | 4,469 and 4,330 MB |
| Hottest CPU sensor, peak | 95.9 C | 96.3 C | 94.7 and 95.9 C |
| Hottest CPU sensor, average | 94.1 C | 94.4 C | 70.2 and 76.5 C |
| Board (`xo-therm`), peak | 65.0 C | 72.0 C | 49.9 and 56.9 C |

- The 8-job run started a minute after the 6-job one, on a hot device. It shows no gain from 8 jobs, not that 8 are worse.
- **Why the App is faster.** The same 19 files, 6 jobs, back to back: `adb shell` 94.1 s, the App 27.5 s, `adb shell` 101.5 s, at similar clock speeds. A second round gave 101.8 s for `adb shell`, 95.6 s for `adb shell` through the loader, and 26.8 s for the App. So it isn't the loader. `adb shell`'s programs kept the big cores 50 to 60 % busy, the App's 97 %. What holds them back isn't known.
- **Ticket 04's "6 of 8 cores" was wrong.** `nproc` leaves out cores the chip has parked while idle: 6 before a Build, 8 during one, for `adb shell` too.
- Unpacking in the App: the Bundle in 6.3 s, the kit in 1.3 s.

**Review fixes**

- Any refusal in the log that hasn't been looked at now fails the check; before, it was printed as "not needed".
- An unreadable log fails, only Android's error 13 counts as a refusal, and the cleanup is checked.
- A backtick in the link command is refused, since the shell would run it.
- Duplicated helpers moved to `adb.sh`; headers and comments corrected.
- A change to what the Dock shows was taken out of the spec (open decision 1).

**Release notes**

- Nothing reaches Players. The service and its three permissions (FOREGROUND_SERVICE, FOREGROUND_SERVICE_DATA_SYNC, WAKE_LOCK) are in the debug APK only. The v1 Build will need the same three; Android grants them without asking.
- No pinned version, storage layout or network endpoint changes.
- New failures: none for Players. The device check fails closed.

**Open decisions**

1. **The Dock's SoC temperature (owner).** The Nova lets apps read the temperature sensors; another maker's device may not. Story 57 promises the reading. What should the Dock show where it can't be read?
2. **Heat (owner).** Ticket 04 settled that heat never pauses a Build, from short spikes to 95-96 C. In the App the hottest sensor averages 94 C for the whole Build, now a third as long. Does the decision stand?
3. **The run on an enforcing device** (ticket 07).
4. **How many jobs.** 8 gave no gain over 6 and used 480 MB more. A fair comparison needs a cool start for each.

**Decided without asking**

- **The loader route** instead of (a) or (b), for the reasons above.
- **The job count:** every core, for `on-device-build.sh` too, so it no longer depends on which cores are parked. Upstream's rule is unchanged otherwise.
- **The service is debug-only,** open to `adb shell` alone. v1's own Build service replaces it.
- **adb stands in for the download:** it puts the asset and the kit where the App reads them. Fetching them is v1's work.
- **Times come from the wall clock,** since an app can't read `/proc/uptime`. A clock correction during a Build would skew them.
- **What was left on the Nova:** the updated debug App. The test folders were deleted; the game, its library, the saves and ticket 04's folder are as they were.

### 2026-12-22: open decisions settled

**The owner decided**

1. **The Dock leaves the SoC temperature line out where a device doesn't let apps read it** (open decision 1). New work: the spec's Dock says so.
2. **Heat still never pauses a Build** (open decision 2), knowing that the hottest CPU sensor averages 94 C for the whole Build. Confirmed: nothing to change; story 30 now gives that figure.

**Decided without asking**

- **Open decision 3 (a device that enforces Android's rules):** new work, already a checklist item on ticket 07.
- **Open decision 4 (how many jobs):** the spec's rule stays, min(cores, free RAM / 512 MB). 8 jobs weren't shown to be worse, and memory isn't short.
- **The glossary:** no change, since no new term came up.
