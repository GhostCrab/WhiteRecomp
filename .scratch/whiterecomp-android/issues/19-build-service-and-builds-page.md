# 19: The Build service and the builds page

**What to build:** The game **Built** by the App itself: BuildPlanner and BuildRunner in the core, run by a foreground service in the `:build` process, with the Builds page (Now and History). It replaces the debug App's `KitCheckService` and does in Java what `game_build.sh` does, whose header lists every difference from Upstream.

**Stories:** 28, 29, 30, 31, 32, 33, 34, 35, 36, 37

**Blocked by:** 18 (Prepare), 09 (its item on an enforcing device: the App can run the Toolchain kit where Android's rules are enforced)

**Status:** ready-for-agent

- [ ] BuildPlanner gives the same units, flags and link as `game_build.sh`, and the check of Upstream's flags covers it too. Units, parallel jobs, staleness and the battery pause have JVM tests
- [ ] Builds in `files/build` (the core's `Prepare.FOLDER`), where ticket 18 unpacks the Bundle and the kit. Whatever it deletes of them after a Build, it clears from `prepared.txt` first, so that the next Build fetches it again; the Bundle's Turnip folder stays (ADR 0004)
- [ ] A rebuild for a newer pinned release runs Prepare first (`PrepareService`), and never while a Build runs
- [ ] Progress, time left and the log, on the page and in the notification; cancel; resume after a cancel, a crash and a reboot. A wake lock is held while it runs
- [ ] Pauses when the battery is low with no charger plugged in, and goes on by itself. Heat never pauses it
- [ ] A failed unit's compiler output is shown and can be shared
- [ ] Advanced: the optimization level and link-time optimization. As rows on Settings' Options tab they carry the core's `Option.needsRebuild`, which adds "Takes a new Build." to a row (ticket 12); no option has it yet, and these two don't live in `ff13.cfg`
- [ ] A successful Build writes its record beside the library (the core's `BuildRecord`, ticket 10, which Home already reads), after the library is in place
- [ ] A game Built with an older Upstream release, kit or options is marked out of date, with an offer to rebuild on the Builds page. Home keeps saying Play, with its line about the older release (the owner's decision, ticket 10); the line also has to cover an older kit or other options
- [ ] A new game library clears what Home says about the last game: a sentence like "this device can't load it" was about the old one (the marks in `files/last-game.txt`, ticket 11)
- [ ] On the Nova, or the Thor Max, which has more free memory (the owner, 2026-12-22): a clean Build of the whole game takes about as long as `in-app-build.sh --full` (5.4 minutes), and the game starts from it
