# 09: The checks that need the owner's devices

**What to build:** Nothing new: the last proofs of milestone 0, which ticket 07 couldn't get because the Thor Max wasn't available and the owner was away from the Nova (2026-12-22). A failure becomes a ticket of its own. The two halves don't depend on each other.

**Blocked by:** nothing. It needs the owner to connect the Thor Max, and to play on the Nova.

**Blocks:** 19 (The Build service and the builds page), by the Thor Max half only

**Status:** ready-for-human

The Thor Max (an agent runs it, once the owner has connected it by USB and accepted "Allow USB debugging" on its screen, and has agreed to the debug App being installed and Building there). The scripts refuse any device but the Nova until `DEVICE_OK=1` says that the owner agreed:

- [ ] `whiterecomp-android/device-checks/in-app-build.sh` passes. It shows whether the Thor Max enforces Android's rules ("SELinux enforcing" or "permissive"). If it is permissive too, the proof is still missing, and the owner is told
- [ ] `whiterecomp-android/device-checks/loader-check.sh` passes: an enforcing device loads a game library from the App's storage
- [ ] With the owner's agreement, `in-app-build.sh --full`: a second handheld's Build time, memory and heat for the report
- [ ] `docs/android-constraints.md`'s **[to verify]** rows about the Thor Max are updated: SELinux, the temperature sensors, and what it does with an App marked as a game. So is `docs/milestone-0-report.md`
- [ ] The game itself on the Thor Max (Turnip, the Shared save folder) is the owner's choice: now, with `on-device-build.sh` and `game-start-check.sh` (about 45 minutes and 20 GB), or later with v1's first Build

The Nova (the owner, by hand; `device-checks/game-start-check.sh --no-push` or the App's icon starts the game):

- [ ] Play on Turnip with the real controller for a while: the picture looks right, the controls work, nothing stutters
- [ ] Feel the rumble in a battle
- [ ] Press Home and tap the App's icon: the same game comes back where it was
- [ ] The game starts and plays with the Nova's Wi-Fi off (moved here from ticket 11: wireless adb drops with it)
- [ ] An achievement's pop-up at the top of the screen is seen once, while playing (moved here from ticket 11). The game's log then has a line "xrc: achievements: … unlocked", and `xrc_achievements.txt` lies in the folder above the game's own saves
- [ ] The boosters that need a battle won, set under Settings, Options (moved here from ticket 12, where the game took all seven): with CP multiplier 4x, a battle gives four times the CP; with Item drops on "Always common", every enemy that has an item leaves it; with Max CP, every character shows 999,999 CP in the Crystarium. Chapter 1 has no CP, so this needs a later save. **Don't save with Max CP or Max gil on**: the save keeps them
- [ ] The buttons, by hand (ticket 24): under Settings, Options, Buttons, press the Nova's real extra buttons for Turbo accept and Game speed on and off, and see that each shows a number of its own (98 and 101 are expected; the checks only pressed them over adb). Then hold turbo in a battle and switch the speed
- [ ] Look whether the Nova lists WhiteRecomp among its games, now that it is marked as one (`docs/android-constraints.md`)
- [ ] Delete "Save Data 03" (chapter 1, 3:08:23) if unwanted: ticket 08's test save, in the game and as `ff13-02.dat` in `WhiteRecomp Saves`
