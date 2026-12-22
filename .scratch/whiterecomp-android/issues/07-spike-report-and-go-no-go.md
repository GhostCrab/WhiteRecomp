# 07: Spike report and go/no-go

**What to build:** Milestone 0's conclusion. The findings from 04, 05 and 06 are written up in the fork's docs, the design records are brought up to date, and the fork owner gets a clear go/no-go for v1, with the v1 tickets ready to write.

**Blocked by:** 04 (On-device Build over adb), 05 (Device-built game starts in the App), 06 (The Toolchain kit runs inside the App)

**Status:** resolved (the two checks that need the owner's devices are ticket 09)

- [x] A milestone 0 report in the fork's docs, with:
  - Build time
  - peak RAM and temperature
  - which Upstream asset carries the Android cross files
  - `.wmp` playback
  - package-name independence
  - shared save folder behaviour
  - which way of running Clang in the App works
- [x] `docs/upstream-touchpoints.md` reflects everything the spike relied on
- [x] ADR 0003 is amended, or superseded by a new ADR, for how the Toolchain kit runs inside the App
- [x] The spec at `.scratch/whiterecomp-android/spec.md` is corrected where the spike disproved an assumption
- [ ] (moved to ticket 09) The owner's hands-on checks left open by ticket 08 (its Comments: Turnip in play with the controller, rumble felt, the icon) are done, or their failures ticketed
- [ ] (moved to ticket 09) `whiterecomp-android/device-checks/in-app-build.sh` is run on the Thor Max (ticket 06): the Nova's SELinux only logs what Android would refuse, so a device that enforces it is the last proof that the App can run the Toolchain kit. The run also shows whether the Thor Max enforces it, and `docs/android-constraints.md`'s **[to verify]** rows about it are updated
- [x] `whiterecomp-android/device-checks/loader-check.sh` and `game-start-check.sh` are run on the Nova with their SELinux check (ticket 06's retro), and each refusal it shows is looked at: fixed, or named as harmless in the script's call. Seen so far, probably the game's: reads of the `adaptive_haptics_prop`, `adbd_prop`, `apexd_config_prop` and `vendor_default_prop` system settings. `loader-check.sh` deletes the App's game library, so it runs first
- [x] A go/no-go is put to the owner, along with the v1 slices to ticket next:
  - setup flow and storage step with Home's state-driven button
  - Steam sign-in
  - depot download, repair and the cutscenes switch
  - Prepare (bundle and kit fetch in the App)
  - the Build service and builds page
  - Play from Home with crash handling
  - the options table (`.cfg` write and read-back)
  - cloud save sync
  - Dock v1 with the frame-stats hook
  - the updater with release source and token
  - readiness check and log sharing

## Comments

### 2026-12-22: built (ticket 07)

**Result.** `docs/milestone-0-report.md` recommends **go**. All of milestone 0 has run only on the Nova, which doesn't enforce Android's rules. The Thor Max wasn't available and the owner was away from the Nova, so those checks are now ticket 09. v1's Build service slice waits for its Thor Max half. Slices 1 to 4, 10 and 11 don't.

**What was built**

- **Docs:**
  - `docs/milestone-0-report.md`: the answers, what isn't proven, and v1 in 11 slices with what each needs. `CLAUDE.md` lists it.
  - Ticket 09: the Thor Max run and the owner's hands-on checks.
  - `docs/upstream-touchpoints.md`: two things the spike relied on had no row: the game's own save folder, and the on-screen button positions `play.sh` presses.
  - `docs/android-constraints.md`: refused system settings, the 6-hour limit on background transfers (Android 15 and newer), the notification permission (Android 13 and newer).
  - `spec.md`: milestone 0 told as done; 300 files instead of 230 objects; the cutscenes' size (43 GB, in story 22 too); 13 GB free on the Nova; the 1.2 GB a Build needs; Build time measured in the App.
  - ADR 0003: ticket 06 had already amended it. It now points at what is still unproven.
- **`game-start-check.sh`:** the refusals of system settings are accepted by driver, reads only; any other fails.

**Tests and their seams**

- **Seam 2, on the Nova:**
  - `loader-check.sh`: all passed, nothing refused.
  - `game-start-check.sh --no-push`: every check passed but the SELinux one, which showed `vendor_default_prop`. Run again with `DRIVER=system`, it showed `adaptive_haptics_prop` and `adbd_prop`.
- **Who reads them:** on Turnip, the refusal came straight after Turnip's library was loaded, on the thread that loads Vulkan. The phone's driver imports `property_list`, which goes through every setting; Turnip imports only the call that reads one by name.
- **After the change,** both drivers' runs passed on the Nova, but its log held no refusal then (a permissive device logs the same one only once for a while), so those passes don't prove the new rule. Two other things do: the lines captured before, run through the final rule, and the fake device.
- **`device-checks/test/game-start-test.sh`:** new cases, each red first: Turnip's setting accepted, the phone driver's accepted, a refused write to a setting fails, another file's refusal fails.

**Review fixes**

- **The rule** accepted any access to a setting; now only reads.
- **The report:** the Nova-only gap covers the whole App, not just the Build; slices 6 to 9 wait behind the Build service too; Turnip's frames are "about twice as many over 20 ms", not "a little" less even; cutscenes are 43 GB; the notification permission; the Build's accepted refusals; Android terms explained.
- **Ticket 09** gained `loader-check.sh` on the Thor Max.
- **Script header and README** say what is accepted now.
- **Left as it is:** the battery's 34 and 39 °C, which the review couldn't find in a ticket. They come from ticket 06's two Build logs on the PC (`@peak ... battery_c`).

**Release notes**

- Nothing reaches Players: no change to the App, its permissions, pinned versions, storage or network endpoints.
- New failures: none for Players. The device check fails closed.

**Open decisions**

1. **Go or no-go for v1 (owner).** The recommendation is go, with the Build service slice waiting for ticket 09's Thor Max check.
2. **The notification permission (owner).** From Android 13 on, the progress notifications of stories 20 and 29 show only if the Player allows them. When does the App ask?
3. **A download stopped after 6 hours (owner).** Android 15 and newer do that to a background download. What does the Player meet then?

**Decided without asking**

- **The open checks have a ticket of their own,** so ticket 07 could be resolved without calling them done.
- **The v1 order:** Steam comes early, as the largest part nothing has tested.
- **Every setting is accepted for the phone's driver,** since it goes through them all, and only the one seen for Turnip.
- **The game was closed on the Nova** after the checks. The library, `ff13.cfg` (Turnip) and the three saves are as ticket 08 left them.

### 2026-12-22: open decisions settled

**The owner decided**

1. **Go for v1** (open decision 1), with a new order: the Launcher, options in the Launcher and the game, and the metrics display first, since the owner is remote and signing in to Steam probably needs hands on the device. New work: tickets 10 to 23, written now; the order is in the spec and `docs/milestone-0-report.md`.
2. **The App asks for the notification permission once,** when the Player starts the first download, with a line saying it is for progress. Refused, the download and the Build still run, with their progress inside the App (open decision 2). New work: ticket 17 and the spec.
3. **A download that hits the 6-hour limit pauses** and keeps what it has, a notification asks the Player to open the App, and opening it continues with no other press (open decision 3). New work: ticket 17 and the spec.

**Decided without asking**

- **"In-game confirmations" was read as options in the game** (ticket 12). The Dock's quit also asks once more before it ends the game (ticket 13).
- **The Dock needs neither the Launcher's Home nor v1's Build service:** the Nova has a library Built over adb, and its hooks can be Built the same way. So tickets 10 and 13 can both start now.
- **App releases from CI is a ticket of its own** (21), which the ticket's list lacked: the updater has nothing to offer without it.
- **Pause is a risk, named in ticket 13:** the Runtime has none, and its menu doesn't stop the game.
- **The glossary and the ADRs:** no change. No new term came up, and none of these decisions is hard to reverse.
