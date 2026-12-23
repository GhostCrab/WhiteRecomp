# 28: Backups the Player makes, names, restores and deletes

**What to build:** The Saves page gets Backups. The Player makes one of a Save, or of all with "Back up all", gives it a name then or later, restores it, and deletes it after being asked once. The list of replaced Saves becomes part of it: each Backup says what is in it and why it was made.

**Stories:** 7 to 15, 18, 24

**Blocked by:** 27 (The Saves page lists each Save)

**Blocks:** 29 (Backups outlive an uninstall), 30 (Export and import), 31 (A Conflict is asked about), 63 (The Randomizer)

**Status:** ready-for-agent

- [ ] A Backup of one Save, and "Back up all", are one press each. A name can be given then, changed later, or left out
- [ ] Each Backup shows its name if it has one, its Save's number, chapter, place, play time and date, when it was made, and why: by the Player, from a Conflict, by the App before it replaced a Save, imported, or put aside by the game itself
- [ ] Restoring makes it the game's Save again, under its own number. The one it replaces is backed up first; when that can't be written, nothing is replaced
- [ ] No restore while the game runs, and the page says why
- [ ] Deleting asks once. Only Backups can be deleted, never a Save
- [ ] The Player's, a Conflict's and imported ones stay until the Player deletes them. Of the App's own, the newest 10 for each Save stay
- [ ] The Saves that the App has put aside so far are in the list: those that had lost to the other side count as a Conflict's and stay, those that were in step count as the App's own. Being cut short in the middle of that loses none
- [ ] The Runtime's own copies are listed and can be restored, as now
- [ ] JVM tests for each of these. The owner gets a screenshot
