# 09: The checks that need the owner's devices

**What to build:** Nothing new: the last proofs of milestone 0, which ticket 07 couldn't get because the Thor Max wasn't available and the owner was away from the Nova (2026-12-22). A failure becomes a ticket of its own. The two halves don't depend on each other.

**Blocked by:** nothing. It needs the owner to connect the Thor Max, and to play on the Nova.

**Blocks:** 19 (The Build service and the builds page), by the item on an enforcing device only

**Status:** ready-for-human

The Thor Max (an agent runs it, over wireless adb or by USB; it is free to use for testing, the owner, 2026-12-22):

- [x] `whiterecomp-android/device-checks/in-app-build.sh` passes. It shows whether the Thor Max enforces Android's rules ("SELinux enforcing" or "permissive"). If it is permissive too, the proof is still missing, and the owner is told. **It is permissive too**
- [ ] The proof itself, on a device that enforces Android's rules: `in-app-build.sh` says "SELinux enforcing" and passes, and so does `loader-check.sh`. (Since ticket 19 it drives the App's own Build, so on a device without one it is the whole Build, and needs internet for the 111 MB before it. It needs no game files.) Which device is the owner's choice (Comments)
- [x] `whiterecomp-android/device-checks/loader-check.sh` passes on the Thor Max: it loads a game library from the App's storage
- [x] With the owner's agreement, `in-app-build.sh --full`: a second handheld's Build time, memory and heat for the report
- [x] `docs/android-constraints.md`'s **[to verify]** rows about the Thor Max are updated: SELinux, the temperature sensors, and what it does with an App marked as a game. So is `docs/milestone-0-report.md`
- [ ] The game itself on the Thor Max (Turnip, the Shared save folder) is the owner's choice: now, with `on-device-build.sh` and `game-start-check.sh` (about 45 minutes and 20 GB), or later with v1's first Build

The Nova (the owner, by hand; `device-checks/game-start-check.sh --no-push` or the App's icon starts the game):

- [ ] Play on Turnip with the real controller for a while: the picture looks right, the controls work, nothing stutters
- [x] Feel the rumble in a battle (the owner, 2026-12-22, while trying the Dock)
- [x] Press Home and tap the App's icon: the same game comes back where it was (ticket 40 of the next spec, over adb with what the icon sends: the same process, the same place)
- [ ] The game starts and plays with the Nova's Wi-Fi off (moved here from ticket 11: wireless adb drops with it)
- [x] An achievement's pop-up at the top of the screen is seen once, while playing (moved here from ticket 11). **Seen by the owner on the Thor Max too, 2026-12-23.** The game's log then has a line "xrc: achievements: … unlocked", and `xrc_achievements.txt` lies in the folder above the game's own saves
- [x] The boosters that need a battle won, set under Settings, Options (moved here from ticket 12, where the game took all seven): with CP multiplier 4x, a battle gives four times the CP; with Item drops on "Always common", every enemy that has an item leaves it; with Max CP, every character shows 999,999 CP in the Crystarium. Chapter 1 has no CP, so this needs a later save. **Don't save with Max CP or Max gil on**: the save keeps them
- [x] The buttons, by hand (ticket 24): under Settings, Options, Buttons, press the Nova's real extra buttons for Turbo accept and Game speed on and off, and see that each shows a number of its own (98 and 101 are expected; the checks only pressed them over adb). The owner tried the options, the buttons, turbo and the speed switch: all worked as expected. `ff13.cfg` holds 98 and 101
- [ ] With the game on an SD card (ticket 15): start a move back to App storage and pull the card out. The Storage tab says that the files can't be reached; with the card back in, "Continue the move" goes on
- [x] Hold turbo in a battle and switch the speed there (ticket 40 of the next spec, with the buttons pressed over adb: the commands filled up, and the log has 3x and 1x)
- [ ] The Dock by hand (moved here from ticket 13): Start + Select with real thumbs opens it and does nothing in the game; the swipe from the right edge; and Pause with sound, in a battle and in a cutscene: it stops at once and goes on without a crackle or a jump
- [ ] The Dock's Power line with the charger out, on the Nova and on the Thor Max (moved here from ticket 13): both were only seen plugged in, where it says so instead of a number. A few watts are expected
- [ ] Options changed in the Dock that only play shows (moved here from ticket 25). The page calls each of them at once, as the game's code looks at them again after a change: Vibration, Effects resolution and HUD size in a battle (HUD size changed nothing in the main menu); Camera damping; Controller search, with a controller switched on later; HUD layout on a very wide screen, which neither handheld has; Touch camera speed; Cutscene blur in a scene of the game's own engine; Cutscene colors, whose difference is small; Accessorize on the Equipment screen; and, with a later save, Quick paradigm shift, Hardcore mode, and Airship with Return to Orphan's Cradle after the ending. One that doesn't count at once is a line in `OptionsTable` to change. **Done in ticket 40 of the next spec, each at once: Vibration, Effects resolution, HUD size, Camera damping, HUD layout (at 2400x1080 on the Nova), Touch camera speed, Accessorize, Quick paradigm shift. Hardcore mode too, with "One of the party falls". Left here: Controller search; Airship with Return to Orphan's Cradle; and the two cutscene options, which ticket 40 switched without a picture to compare:**
  - **Cutscene blur:** New Game, and in the first scene with people in it open the Dock, Options, Advanced, and switch it off and on. Far things should turn sharp, then soft again
  - **Cutscene colors:** the same page while a movie runs, the one before the title for example: Original is a little harsher than Corrected
- [ ] Look whether the Nova lists WhiteRecomp among its games, now that it is marked as one (`docs/android-constraints.md`)
- [x] "Save Data 03", once ticket 08's test save, stays: the owner played on from it and saved over it (2026-12-22, 3:10:53). It is theirs, and no check may write or delete it

## Comments

### 2026-12-22: the Thor Max's checks, and the owner's try of the buttons

**The Thor Max** (AYN Thor, Android 13, Snapdragon 8 Gen 2, 15 GB of memory), over wireless adb. The owner agreed to the App being installed and to a full Build. The App stays installed; the owner's own WhiteRecomp and its save weren't touched.

- **`loader-check.sh`:** all passed. An earlier run was stopped (see the second screen below)
- **`in-app-build.sh --full`:** all passed. 302 files, 8 at a time, 5.4 minutes. Peaks: 1.8 GB for the Build's programs, 96 °C processor, 63 °C board, 28 °C battery (27 °C at the start). At least 8.5 GB of memory stayed free. An earlier run was cut short: `scripts/check.sh`, run beside it, took all of the PC's processor, and adb timed out
- **Its SELinux is permissive, like the Nova's.** So this doesn't prove the Build on a device that enforces Android's rules. Its policy holds both rules the App's way of starting the compiler needs, and its log shows only the refusals already known to be harmless
- **Temperature sensors:** open to the App. **Marked as a game:** Android's game service lists the App on both handhelds
- **A second screen.** A Settings page left open on it changed twice a second, and Android's screen reader, which waits until nothing changes, failed after 12 s each time. `adb.sh`'s `open_app` now shows every other screen's home page first (`other_screens_home`). Tests: `game-start-test.sh --screens` on the fake device, and tried on the Thor Max with Settings open

**The Nova:** the owner's try of the options, the buttons, turbo and the speed switch passed. The last game's log has 8 presses of the speed switch; that game was too short to have reached a battle.

**Release notes:** nothing reaches Players. Only the device checks, their tests and the docs changed.

**Open decision (owner)**

1. **Where the proof on an enforcing device comes from.** It blocks ticket 19, which also waits for 18.

**Decided without asking**

- **The proof is an item of its own,** so the Thor Max's checks can be ticked without calling it done.

### 2026-12-23: Saves for the checks that need a later one

The owner offered copies of their Steam Saves (chapters 7 and 8) for testing. So the agent can try the boosters that need CP, the paradigms and the Dock's options in a battle: ticket P of the draft in `.scratch/whiterecomp-android/decisions-2026-12-23.md`, which has the rules for these copies.

### 2026-12-23: goes on in the next spec

Under `.scratch/saves-and-first-beta/`: the proof under Android's strict rules is now ticket 39, and what only a later Save shows is ticket 40. What needs the owner's hands stays here.
