# 04: On-device Build over adb

**What to build:** Proof that FINAL FANTASY XIII can be **Built** on a handheld. A script pushes the unpacked **Bundle** (from 03) and the **Toolchain kit** (from 02) to the Nova and runs the full Build there through `adb shell`, mirroring Upstream's Android compile flags, defines, PGO profile and link line (libraries, NDK glue, the file-access wrap list). It produces the game library and measures what a player would live through. `adb shell` isn't bound by Android's rule against apps running programs from their own storage, so this measures the Build alone. Ticket 06 handles running inside the App.

**Blocked by:** 02 (Toolchain kit v0 in CI), 03 (Upstream bundle reader)

**Status:** ready-for-agent

- [ ] The script runs end to end from the PC and leaves a game library on the Nova
- [ ] The compile and link flags match Upstream's Android build as written in its Odin sources; any deviation is listed with its reason
- [ ] Recorded: total Build time, time per phase (compile, link), peak RAM, parallel jobs used, and peak device temperature (with cooling notes)
- [ ] A rerun after an interruption skips objects already built
- [ ] Any Upstream flags or files relied on are added to `docs/upstream-touchpoints.md`
