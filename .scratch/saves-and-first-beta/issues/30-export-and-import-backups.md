# 30: Backups exported to a folder and imported from one

**What to build:** The Player exports one Backup, or all of them, to a folder they pick, and imports Backups from a folder: an earlier export, or Save files taken straight from a PC.

**Stories:** 19 to 23

**Blocked by:** 28 (Backups the Player makes, names, restores and deletes)

**Status:** resolved

- [x] One Backup or all are exported to a folder picked in Android's folder picker, with no permission asked for
- [x] Importing an export gives the same Backups again: number, reason, name and dates
- [x] A plain Save file of the PC game is imported too, under the number in its name
- [x] An import only ever makes Backups. It never replaces a Save
- [x] The same Save for the same number isn't kept twice
- [x] Files that aren't whole Saves are passed over, and the Player is told how many came in and how many didn't
- [x] A folder that is full, gone or read-only gives a sentence saying so, and an export cut short leaves no file that looks whole (JVM tests; not seen on a device, see Comments)
- [x] JVM tests for the round trip, a PC file, foreign and broken files, and doubles. Tried once on the Nova with a folder on its SD card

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

### 2026-12-23: on the Nova

With the test App (`-PtestApp`), made-up Saves and a folder in `Documents` on the Nova's SD card. The game wasn't started.

- **Export:** three Backups, one named and one put aside by the game, were in the folder after "Export all", the App's own two with the same SHA-1 as the files here. Android asked only whether the App may use that folder; "All files" access stayed as it was, not given
- **Import:** with those Backups deleted here, and a PC Save, a cut-off Save, a cut-off Backup and a text file put beside the exported ones: "4 backups were imported. 3 files aren't whole saves and were passed over." Number, reason, name and dates were the same again, and the two Saves had the same SHA-1 as before. A second import brought in nothing
- **One Backup** was exported from its own question, whose five buttons fit on the 1280x960 screen
- The Nova was the same as the baseline afterwards; the test App, its Backups and the folder on the card are gone

**Two faults found there and fixed**

- What the page says right after the picker closes was wiped before it could be read, since the Launcher draws the page anew as it comes forward. The answer now waits for that (`SavesPane.onActivityResult`), for ticket 29's "That is another folder" too. Seen fixed with "Your backups are in that folder already"
- An imported Backup that was exported to the same folder again was written a second time, because its label said when it had been imported. An export leaves that line out now. Proven by a JVM test, not tried again on the Nova

**Not seen on a device**

- The sentences for a full, a read-only and a missing folder, and whether Android's errors lead to the right one of them (`PickedTree`): the card in the Nova is the owner's, so it was neither filled nor locked nor taken out
- An export that is cut short, and Android ending the App while the picker is open
- The way through the picker's folders with the controller: that was done by touch, and only the last "Allow" with the D-pad and A
- The Thor Max, and a cloud's folder

### 2026-12-23: fixes after the review of the whole branch


A Save that only the Runtime's own copy holds is imported now. It was passed over as being there already, and an uninstall would have taken that copy. Before an import, Backups that still lie in the App's own folder are moved to the lasting one, so that what counts as being there stays. Where there is no lasting folder, those in the App's own count as before. JVM tests; not tried on a device.
