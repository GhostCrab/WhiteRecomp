# 27: The Saves page lists each Save

**What to build:** Settings' Saves page shows every Save on the device: the game's own name for it ("Save Data 03"), chapter with its title, place, play time and date. It works without a Steam sign-in. The Sync's switch and the list of replaced Saves stay on the page as they are.

**Stories:** 1, 2, 4, 5, 6, and 3 for Saves written on this device

**Blocked by:** None (can start immediately)

**Blocks:** 28 (Backups)

**Status:** resolved

- [x] Each Save is listed with its name, chapter, place, play time and date, and the list is right after a game has written a new one
- [x] The description comes from the Save's own bytes and is shown as the game wrote it, in any language. Its characters are those of the game's text, as Upstream's launcher sources describe them (the header of `ztr.odin`): ASCII, Shift-JIS, and `85 xx` for the upper half of Windows-1252, so `85 57` is a dash and accented letters come the same way
- [x] A Save whose description can't be read, or whose play time has an unknown shape, is still listed, with what is known. A file of the wrong size is not taken for a Save
- [x] The replaced Saves already on the page show their chapter, place and play time too
- [x] The core reads a description from bytes alone, so that the later tickets use the same one for a Save here, on Steam and in a Backup
- [x] JVM tests with made-up Saves only, none of the owner's
- [x] The page works with the controller and by touch. The owner gets a screenshot of it

## Comments

### 2026-12-23: built

**Built**

- The core's `SaveDescription` reads chapter, place and play time from a Save's bytes alone, or from the first 256 bytes of a file. Each part that can't be read is left out by itself; without an end to the text, or with nothing readable, it says nothing
- The core's `Save` is a Save as the Player tells it from others: number, description, date. It decides for the whole App what counts as one (name and 300,600 bytes; moved here from `CloudSync`). `CloudSync.saves()` lists those on the device, with nobody signed in too, and `SaveBackups.Backup` has its Save's description
- The Saves tab is made of sections: `SaveSyncSection` (as it was), `SaveListSection` (new) and `ReplacedSavesSection` (as it was, with chapter, place and play time). It is read anew each time it is shown and when the App comes forward
- `-PtestApp` builds the debug App as "WhiteRecomp test", ID `io.whiterecomp.android.test`, beside the real one (`whiterecomp-android/README.md`)

**Tests** (seam 1): `SaveDescriptionTest`, `SaveTest`, three more in `CloudSyncTest`, and `LauncherPageTest`. `MadeUpSave` lays out a Save as the real ones are. By hand the reader read all eight of the owner's Saves on the PC, each part right.

**On the Thor Max** (Android 13): the test App with made-up Saves in English, French and Japanese, one that can't be read, one with a play time of another shape and one of the wrong size, which wasn't listed. By touch and by controller, down to the last row, with one put back. A Save replaced over adb while the App was away showed when it came forward; no game was played for this. Then the real App with the owner's own Save, read only. The device was the same as the baseline afterwards, and the test App is uninstalled. Not seen: the page on the Nova's smaller screen.

**Release notes:** no new permission, download or address, and nothing on the storage changes. A Save that can't be read is listed as such (fails closed).

**For later tickets**

- A Save has its number, chapter and play time a second time from byte 264 on, in UTF-16. Nothing reads it (`docs/upstream-touchpoints.md`)
- `adb push` can't make folders under `Android/data/<ID>` on the Thor Max: push to `/data/local/tmp`, then `adb shell cp`

**Open decisions (owner)**

- The list stands between the Sync's switch and the replaced saves, under "On this device", by number and not by date
- The play time reads "Play time 4:12:09" in the App's English whatever the game's language; the chapter and the place stay as the game wrote them
- A Save's row can be reached with the controller but not pressed: there is nothing to do with it before ticket 28

**Decided without asking**

- What came of putting a save back now stands at the top of the page, where it is seen; it used to stand above the replaced saves, now further down
- In Traditional Chinese and Korean the characters may come out wrong: the header of `ztr.odin` doesn't say how the game writes them there, and no such Save was at hand
- The game's codes in a text (a button's picture, emphasis) are left out
