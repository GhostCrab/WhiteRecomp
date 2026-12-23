# 29: Backups outlive an uninstall

**What to build:** Backups lie in a folder on shared storage that stays when the App is uninstalled. After installing it again, the Player finds the earlier Backups in the list, at most after pointing at the folder once.

**Stories:** 16, 17

**Blocked by:** 28 (Backups the Player makes, names, restores and deletes)

**Status:** resolved

- [x] First the fact, with its source: where an app may write without a permission, what outlives an uninstall, and what the App can read there after it was installed again, on Android 10, 11 and newer. It goes into the Android constraints. Expected, not checked: a folder in `Documents` from Android 11 on, whose old files need the folder picker once after a new install; Android 10 has rules of its own
- [x] New Backups go there. Those there are now move there, and being cut short in the middle loses none
- [x] After a new install the earlier Backups are listed by themselves where Android lets the App read them. Where it doesn't, the page offers to point at the folder in Android's folder picker, once, and then lists them
- [x] No permission is asked for, "All files" access included
- [x] When the folder can't be written to, Backups go into App storage as now, and the page says that those go with the App
- [x] Shown on the Nova with a real uninstall and install, once by a build with an ID of its own
- [x] JVM tests for the choice of the folder, the move, and a folder that can't be read or written

**Care:** Never uninstall `io.whiterecomp.android` on a handheld for this: its game, its Build and the owner's Saves go with it. A test build with another ID has nothing to lose. Neither handheld runs Android 10 or 11, so what those do stays marked as not seen.

## Comments

### 2026-12-23: built, the device part is to come

The core and the App's page are written, and the JVM tests of what changed pass. **Nothing of it has been seen on a handheld yet:** the folder, the real uninstall and install, the picker and the page's sentences come with a second commit. The acceptance items are ticked then.

**Built**

- **The fact** is in `docs/android-constraints.md`, three rows with their sources: where an app may write without a permission, what an uninstall leaves and hides, and what the folder picker gives back
- **The folder:** `Documents/WhiteRecomp Backups` (`BackupsFolder`; the test App has `WhiteRecomp test Backups`, so that it never gets at the real one's). The core's `SaveBackups` has two folders now, the lasting one (`SaveBackups.Lasting`) and the App's own. It tries the lasting one by writing to it, reading back, renaming and deleting. Where that fails, also later on, new Backups go into App storage, the page says so, and the next start tries again
- **The move:** the first time the page is opened, each Backup in App storage is copied, compared and only then deleted. Cut short, one is there twice until the next time. A damaged one stays where it is and stops no other
- **Earlier Backups:** Android leaves them out of a listing without an error, so before it first writes there the App tries to delete the folder, which works only for an empty one. If that fails and it can read no Backup there, it notes that there are earlier ones. A new Player, and one who had deleted them all, get no offer
- **"Find earlier backups"** opens Android's picker at that folder. `SaveBackups.bringIn` makes each Backup a file of the App's own with all that its label says, and deletes the old one only when its copy is whole and in the lasting folder. Another folder picked changes nothing. No access is kept afterwards
- `PickedTree` is a picked folder for the core's `PickedFolder`, which ticket 30 wrote and uses too. A section of the Saves page gets the answer in `picked`
- The debug APK can pretend that Android hides an earlier installation's files (`EarlierFiles`), since the Nova has let more through than Android's rules say. `scripts/check-release-apk.sh` checks that a release can't

**Tests** (seam 1): `LastingBackupsTest`, 19 of them: the choice of the folder, the move whole and cut short, a folder that can't be written to, earlier Backups shown, hidden, brought in, cut short, damaged and there already. One more in `CloudSyncTest`

**Release notes**

- Storage: Backups move from the App's folder to `Documents/WhiteRecomp Backups` when the Saves page is first opened. An older App doesn't list those any more; the files stay
- No new permission and no new address on the network
- Each new failure fails closed: what can't be copied whole isn't deleted, and nothing is replaced without its Backup

**Open decisions (owner)**

- The offer to find earlier Backups stays on the page until the folder has been picked once. It has no "don't show again"
- The Backups lie in Documents, where the Player and other apps with file access can see and delete them. That is what makes them outlive an uninstall

**Decided without asking**

- On Android 10 Backups stay in App storage. Another way of writing would work there, but neither handheld could show it
- What the game itself put aside stays in the Runtime's folder and goes with the App, as the spec has it. The page says so when there are any
- A file in a Save's place that isn't a whole Save is put aside in App storage, not in the lasting folder: it is no Backup
- When the same Save is there already without a name, it takes the name of the one that comes in
- An old Backup that can't be deleted after it was brought in stays there, unseen

### 2026-12-23: seen on the Nova

With the test App (`io.whiterecomp.android.test`), made-up Saves and "All files" access never given:

- **The move:** an old copy in App storage was a Backup in Documents after the page was opened, and gone from App storage. A Backup made and named on the page went there at once
- **A real uninstall:** both files stayed, SHA-1 the same
- **Installed again, the Nova lists and reads them by itself,** and a new name replaced an old file. That is laxer than Android's rules, so it proves nothing about other devices
- **The strict way, forced** with `earlier-files-hidden.txt` after a second uninstall and install: the page offered "Find earlier backups", the picker opened at the folder, and after "Use this folder" and "Allow" both were in the list with name, reason and dates. Their bytes were the same under new file names, the old files were gone, and the offer too
- **A file in the folder's place:** the page says that new Backups are deleted with the App
- **By controller** the picker is no use here: with files listed, the D-pad doesn't get to "Use this folder". The page now says "tap". That word, and "None yet" left out beside the offer, came after the try and weren't seen running

**Not seen:** Android 10 and 11, and a device that hides the files by itself. A damaged Backup and a move cut short are proved by JVM tests alone. The sentence for a device without a folder picker is neither seen nor tested
