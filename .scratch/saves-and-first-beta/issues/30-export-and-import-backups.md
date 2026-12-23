# 30: Backups exported to a folder and imported from one

**What to build:** The Player exports one Backup, or all of them, to a folder they pick, and imports Backups from a folder: an earlier export, or Save files taken straight from a PC.

**Stories:** 19 to 23

**Blocked by:** 28 (Backups the Player makes, names, restores and deletes)

**Status:** ready-for-agent

- [ ] One Backup or all are exported to a folder picked in Android's folder picker, with no permission asked for
- [ ] Importing an export gives the same Backups again: number, reason, name and dates
- [ ] A plain Save file of the PC game is imported too, under the number in its name
- [ ] An import only ever makes Backups. It never replaces a Save
- [ ] The same Save for the same number isn't kept twice
- [ ] Files that aren't whole Saves are passed over, and the Player is told how many came in and how many didn't
- [ ] A folder that is full, gone or read-only gives a sentence saying so, and an export cut short leaves no file that looks whole
- [ ] JVM tests for the round trip, a PC file, foreign and broken files, and doubles. Tried once on the Nova with a folder on its SD card
