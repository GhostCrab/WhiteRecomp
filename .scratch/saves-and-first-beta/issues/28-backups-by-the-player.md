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

## Comments

### 2026-12-23: built, the device part is to come

The core and the App's page are written, and the JVM tests pass. **No screen of it has been seen running yet:** the test App with made-up Saves, the move of old copies on a device, the controller, the keyboard for a name, the screenshots, and the real App with the owner's Save come with a second commit. The acceptance items are ticked then.

**Built**

- The core's `SaveBackups` owns the Backups: `make`, `makeOfAll`, `name`, `delete`, `list`, `newest`, `read`, and inside the core `keep` (before a Save is replaced) and `thinOut` (after)
- Restoring is `CloudSync.restore`, since it replaces a Save. `whyNoRestore` gives the page its sentence. The restored Backup is read and checked first, the Save there now is backed up, then it is replaced, and only then are old ones thinned out
- `BackupsSection` takes the place of the list of replaced Saves. `SaveListSection` has "Back up" for each Save and "Back up all"; the page then offers "Give it a name". `ConfirmDialog` can show more than two answers, and ask for a line of text

**The format** (`BackupFile`): one file, `<anything>.backup`. The Save's 300,600 bytes as they were, then a text label: `save`, `why` (player, conflict, app, imported, game), `made` and `written` (milliseconds since 1970; `written=0` when nobody knows), `sha1` of the Save, `name`, and `end` as the last line. A file cut short has no `end` and is no Backup. The file's name says nothing, and has a random part. A reason that an App doesn't know counts as the Player's, so it is never thrown away

**The Saves put aside so far** become Backups when the page is first opened, and before anything is thinned out: from here or Steam a Conflict's, in step the App's own. Each old copy is deleted only once its Backup is whole. Where that fails, for a full storage say, the list shows the old copies as they are

**A fault that was there before:** with the Sync off, `CloudSync.gameStarts` did nothing, so a Save could have been put back in the moment between Play and Android listing the game's process. It now holds off a restore whatever the switch says

**Tests** (seam 1): `BackupFileTest`, `SaveBackupsTest`, and six new ones in `CloudSyncTest`, whose old ones follow the new names and reasons

**For later tickets**

- 29: `SaveBackups` gets its folder in the constructor (`CloudSync.backups`), and writes and renames only inside it. What replaces a Save is no longer written there first but beside the game's save folder, so the Backups can lie on another volume. The page's two sentences that Backups go with the App are in `BackupsSection`
- 30: `BackupFile.read` takes a file or its bytes. `Why.IMPORTED` is there and stays like the Player's; nothing makes one yet. `SaveBackups.keep` with its own number, dates and name (private now) is what an import needs
- 31: `keep(Why.CONFLICT, ...)` with the date the Save was written. A Save that came from Steam, or was restored, has the time it came here as its file's date, so its Backup shows that one unless the same Save is among the Backups already
- 63: `makeOfAll`, then `name` for each

**Open decisions (owner)**

- A Backup with a name stays, also one that the App made by itself
- The App's own Backup of a Save that a restore replaced is one of the newest 10, so it goes after ten more. Until now such copies stayed for good
- What the game itself put aside can be deleted from the list, but takes no name
- The list shows every Backup that stays and the newest 20 of the others, and "Show all" below them

**Decided without asking**

- The same Save for the same number isn't kept twice: backing up one that a kept Backup has already gives that one, and one of the App's own becomes the Player's
- A file in a Save's place that isn't a whole Save can be no Backup. It is put aside in the Backups' folder as it is, and not listed, as before
- Backups are made on a thread of their own, so they don't wait for a Sync. A restore does
