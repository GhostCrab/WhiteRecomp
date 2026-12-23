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

## Comments

### 2026-12-23: built, the device part is to come

The core and the App's page are written, and the JVM tests pass. **Nothing of it has been seen on a device yet:** Android's picker, a real folder, the SD card, the controller and the two rows on the page.

**Built**

- The core's `BackupExchange`: `exportTo(folder, backups)` and `importFrom(folder)`. Each gives its counts and the sentence that the Player reads
- `PickedFolder` is its port: the documents right in a picked folder, read, made, renamed and deleted. `PickedTree` (built with ticket 29) is the App's side of it
- `BackupExchangeRows`: "Import from a folder" and "Export all to a folder" above the list of Backups, and "Export" for one Backup
- An exported file is the Backup's own (`BackupFile`), called after its number, its date and the beginning of its SHA-1. It is written as `....backup.part`, read back, and only then renamed. An export that was cut short leaves a `.part`, which the next export of that Backup removes
- The label has a line more for an imported one, `imported=<milliseconds>`. An App without this ticket passes it over

**Tests** (seam 1): `BackupExchangeTest`, over a made-up folder that does what Android's does (a taken name gives another, nothing is replaced), and one more in `BackupFileTest`

**Release notes:** no new permission, no endpoint. An export or import that fails leaves Saves and Backups as they were, and says why

**Open decisions (owner)**

- Every imported Backup stays until the Player deletes it, also one that the App had made by itself on the other device. Its reason is kept, and the page adds when it was imported
- "Export all" takes the copies that the game itself put aside too. Once imported they are ordinary Backups that take a name
- Only files right in the picked folder count, not those in folders inside it

**Decided without asking**

- Nothing in the picked folder is ever replaced. A Backup that is there already, the same to the last byte, isn't written again; one that got another name since is written beside the earlier file, and an import takes the later of the two
- When a Backup of the same Save is here already, that one stays as it is, and takes the name of the imported one if it has none. Only one that the App may throw away by itself gives way to the imported one
- A PC file's Backup has the date of the file as the Save's date, and the moment of the import as its own
- An export into the Backups' own folder is refused: they are there already
- The export stops at the first Backup that the folder doesn't take, and says how many are there. A damaged Backup stays here and is counted
- Android doesn't always say that a storage is full. Then the sentence says that the folder can't be written to and that its storage may be full
