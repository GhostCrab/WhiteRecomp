# 39: The Build and the game under Android's strict rules

**What to build:** Nothing new: the proof that the App works where Android enforces its security rules (SELinux "enforcing"), as most phones do. Both handhelds only log what those rules would refuse. The Nova is switched to enforce them for this, and back afterwards. It ends the open proof of v1's ticket 09.

**Stories:** 64

**Blocked by:** None (can start immediately)

**Blocks:** 44 (The first normal release)

**Status:** ready-for-agent

- [ ] The maker's own switch is found in the Nova's settings, and what it does is written down before it is used. No other way of forcing the rules is tried
- [ ] With the rules enforced, and checked to be: the App opens, a whole Build runs in it, and the game starts and plays from it
- [ ] There too: the Dock with its numbers, the Shared save folder, "All files" access for a game on the SD card, and sharing a log
- [ ] Whatever Android refused the App is listed, with what it cost. What a Player would notice becomes a ticket of its own
- [ ] The Android constraints lose their "to verify" marks where this settled them
- [ ] The switch is back where it was, and the Nova starts and is reachable over adb as before
- [ ] If the Nova has no such switch on the screen, or it doesn't work, the owner is told and decides what device to use

**Care:** Wireless adb may be gone after a restart, and the owner then has to plug the Nova in once. Say so before anything that restarts it, and don't do it while they are away.
