# 97: Quick saves on the Saves page

**What to build:** The **Player** sees the quick saves among their Saves, deletes what they don't want, and still has them after reinstalling the **App**.

**Blocked by:** 95 (Quick Save in the Dock)

**Blocks:** None. It changes the same page as 102: not both at once

**Status:** ready-for-agent

- [ ] The Saves page lists the used slots with place and time, apart from the Saves and the Backups, and says that they stay on this device
- [ ] **They never go to Steam** (the owner, 2026-12-25): neither the automatic **Sync** nor one by hand takes them, and a test holds that
- [ ] One can be deleted, and all of them, after a question; never while the game runs
- [ ] They are kept through an uninstall in the place the **Backups** are, and come back with a new installation
- [ ] Quick saves of a randomized game and of an ordinary one don't mix: switching the Randomizer puts the ones of the other aside and brings them back when it is switched again
- [ ] A file that is damaged or of another version is said to be so, and is left as it is
- [ ] JVM tests over files made up for them; tried on the Nova with a test copy, the owner's Saves the same before and after

**Found (2026-12-25, read in v0.0.44's Runtime; nothing of it tried)**

- The file has a head with a version, then ten slots of four copies, each with its own head: place, time, size and a checksum. An empty copy has no mark in its head
- The game writes it on a thread of its own, so the App may only change it when no game runs
- The Sync takes files by the Saves' names alone, so it passes this one over already
