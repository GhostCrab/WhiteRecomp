# 102: The game's own save backups

**What to build:** The copies that the game keeps of each **Save** it writes over show up among the **Backups**, to restore, name or delete. From ticket 93, whose features the owner took in whole on 2026-12-25.

**Blocked by:** None (can start immediately)

**Blocks:** None. It changes the same page as 97: not both at once

**Status:** ready-for-agent

- [ ] The Saves page lists them with the other Backups, told apart as the game's own, with the Save's description and the time
- [ ] Restoring one works as for any Backup: what it replaces is backed up first, and not while the game runs
- [ ] One that has the same bytes as a Backup already listed isn't shown twice
- [ ] One can be deleted, and named: a named one is no longer among those the game clears away
- [ ] Up to 20 for each Save don't bury the Player's own Backups: they stand together and closed at first
- [ ] Times are right: the game writes them in UTC
- [ ] The Sync still never takes one for a Save
- [ ] JVM tests over files made up for them; tried on the Nova with a test copy, the owner's Saves the same before and after

**Found (2026-12-25, read in v0.0.44's Runtime; nothing of it tried)**

- They lie in a folder inside the save folder, named after the Save with the time behind it, and a number where two fall into one second. The file's own time is that of the Save it was
- The game keeps the newest 20 of each Save, 300 KB each, and none when the bytes are the same
- The App already lists two kinds of bare copies beside its own Backups, one of them the Runtime's older kind from the Shared save folder
