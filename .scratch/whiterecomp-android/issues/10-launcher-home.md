# 10: The Launcher's Home

**What to build:** The **Launcher**'s first real screen. The App's icon opens Home instead of going straight into the game: a game card with one big button that always shows the next action (Set up, Download, Build, Play), and ways to Settings and Builds. The core decides the button's state from what is on the device. **Play** works from the start, on a device with the game files and a game library, as the Nova has. The other three states show what is missing and lead to a screen saying it comes later, until their tickets fill them. Look and layout follow peanuts-native, in WhiteRecomp's own colours, icon and name (the spec's Launcher UI).

**Stories:** 4, 5, 38, 39

**Blocked by:** nothing (the game files and a library on the Nova come from tickets 04 and 05)

**Status:** ready-for-agent

- [ ] The core decides Home's state from the storage, the game files, the library and the last Build's record, with JVM tests for each state and for the odd ones: a library without game files, game files without a library
- [ ] Home's button starts the game (the options step of ticket 08 still runs first). The game no longer starts by itself when the App opens
- [ ] With the game running, the App's icon still goes back to that game, never a second copy
- [ ] Every screen works with the controller (D-pad, A, B, L1/R1 for tabs) and by touch: the focused control is always visible, and B goes back. Checked over adb with injected keys (these reach the Launcher's Views, though not the game), with screenshots at the Nova's 1280x960
- [ ] Settings has a sidebar on screens 600dp wide and more, and tabs below that. Its sections stay empty until their tickets
- [ ] `device-checks/game-start-check.sh` and `loader-check.sh`, which expect the icon to start the game, go through Home's button; their fake-device tests too
- [ ] The owner is shown screenshots before the look is settled
