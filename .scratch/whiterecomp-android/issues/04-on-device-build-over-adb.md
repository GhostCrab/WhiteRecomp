# 04: On-device Build over adb

**What to build:** Proof that FINAL FANTASY XIII can be **Built** on a handheld. A script pushes the unpacked **Bundle** (from 03) and the **Toolchain kit** (from 02) to the Nova and runs the full Build there through `adb shell`, mirroring Upstream's Android compile flags, defines, PGO profile and link line (libraries, NDK glue, the file-access wrap list). It produces the game library and measures what a player would live through. `adb shell` isn't bound by Android's rule against apps running programs from their own storage, so this measures the Build alone. Ticket 06 handles running inside the App.

**Blocked by:** 02 (Toolchain kit v0 in CI), 03 (Upstream bundle reader)

**Status:** ready-for-agent

- [ ] The script runs end to end from the PC and leaves a game library on the Nova
- [ ] The compile and link flags match Upstream's Android build as written in its Odin sources; any deviation is listed with its reason
- [ ] Recorded: total Build time, time per phase (compile, link), peak RAM, parallel jobs used, and peak device temperature (with cooling notes)
- [ ] A rerun after an interruption skips objects already built
- [ ] Any Upstream flags or files relied on are added to `docs/upstream-touchpoints.md`
- [ ] The Bundle comes from the pinned Upstream asset, unpacked with ticket 03's PC command (`whiterecomp-android/README.md`, "PC commands") on a case-sensitive file system, or on the device: a Windows unpack loses 8 sysroot headers whose names differ only by case
- [ ] The two **[to verify]** rows ticket 03 added to `docs/android-constraints.md` are checked on the Nova and updated: the App's internal private folder keeps two file names that differ only by case, and the Java heap growth limit (`getprop dalvik.vm.heapgrowthlimit`) is above the unpack's need (the largest block's dictionary, 69 MB)
- [ ] The Toolchain kit's Clang reads the Bundle's PGO profile (Upstream's `pgo_prepare` probe: `-fprofile-instr-use=pgo/ff13.profdata` on a small file), confirming or refuting ticket 02's assumption that LLVM 21 matches Upstream's; the touchpoints row "Upstream's Clang version" is updated either way
