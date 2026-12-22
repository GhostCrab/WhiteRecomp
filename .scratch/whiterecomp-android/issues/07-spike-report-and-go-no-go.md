# 07: Spike report and go/no-go

**What to build:** Milestone 0's conclusion. The findings from 04, 05 and 06 are written up in the fork's docs, the design records are brought up to date, and the fork owner gets a clear go/no-go for v1, with the v1 tickets ready to write.

**Blocked by:** 04 (On-device Build over adb), 05 (Device-built game starts in the App), 06 (The Toolchain kit runs inside the App)

**Status:** ready-for-agent

- [ ] A milestone 0 report in the fork's docs, with:
  - Build time
  - peak RAM and temperature
  - which Upstream asset carries the Android cross files
  - `.wmp` playback
  - package-name independence
  - shared save folder behaviour
  - which way of running Clang in the App works
- [ ] `docs/upstream-touchpoints.md` reflects everything the spike relied on
- [ ] ADR 0003 is amended, or superseded by a new ADR, for how the Toolchain kit runs inside the App
- [ ] The spec at `.scratch/whiterecomp-android/spec.md` is corrected where the spike disproved an assumption
- [ ] The owner's hands-on checks left open by ticket 08 (its Comments: Turnip in play with the controller, rumble felt, the icon) are done, or their failures ticketed
- [ ] `whiterecomp-android/device-checks/in-app-build.sh` is run on the Thor Max (ticket 06): the Nova's SELinux only logs what Android would refuse, so a device that enforces it is the last proof that the App can run the Toolchain kit. The run also shows whether the Thor Max enforces it, and `docs/android-constraints.md`'s **[to verify]** rows about it are updated
- [ ] `whiterecomp-android/device-checks/loader-check.sh` and `game-start-check.sh` are run on the Nova with their SELinux check (ticket 06's retro), and each refusal it shows is looked at: fixed, or named as harmless in the script's call. Seen so far, probably the game's: reads of the `adaptive_haptics_prop`, `adbd_prop`, `apexd_config_prop` and `vendor_default_prop` system settings. `loader-check.sh` deletes the App's game library, so it runs first
- [ ] A go/no-go is put to the owner, along with the v1 slices to ticket next:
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
