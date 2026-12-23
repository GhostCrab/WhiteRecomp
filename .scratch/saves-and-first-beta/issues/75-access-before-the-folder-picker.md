# 75: "All files" access is asked for before the folder picker

**What to build:** Whoever presses "Another folder" on the Storage page is asked for Android's "All files" access first, and picks the folder afterwards. Today the picker opens first, and the access is asked for only once a folder has been picked.

**From:** the owner, 2026-12-23, after picking a folder on the Thor Max: "Usually apps request file access permissions earlier on the process. In this case it waited until I had already picked an output folder"

**Blocked by:** None (can start immediately)

**Status:** resolved

- [x] "Another folder" without the access: the question about it comes first, then Android's settings, then the folder picker opens by itself on the way back
- [x] When the access was not given, the page says so, no picker opens and nothing is changed
- [x] With the access already there, the picker opens at once, as now
- [x] An SD card asks as now, before anything else: it has no picker. App storage still asks for nothing (v1's spec, story 9)
- [x] The Launcher ended by Android while its settings are open goes on in the same way when it is back
- [x] Works by controller and by touch, in setup and in Settings

**Found:** `PlacePicker.pickFolder` opens the picker, and `picked` then asks for the access, since only the picked place says whether it needs it (`Place.needsAccess`). A folder inside the App's own needs none, and nobody picks that one here. `DeviceStorage.allFilesAccess` says whether it is there already. What waits for the access is kept as a folder's path (`waiting`, in the Launcher's saved state); "the picker is next" has to be kept the same way.

**Reading of the request:** earlier means before the picker, not at the App's first start: with the game in App storage the access is never needed.

## Comments

### 2026-12-23: built, and tried on the Thor Max

- **Built:** `PlacePicker.pickFolder` asks for the access first when it isn't there, and the way back from Android's settings opens the picker. "The picker is next" is kept in `waiting` as an empty path, so it is in the Launcher's saved state like a waiting folder. The question names "a folder of yours" and says to come back to pick it. The README's sentence on when the access is asked for follows
- **No new test:** the core decides nothing new here. The App asks Android whether it has the access, and the rest is Android's screens
- **Release notes:** no new permission, only an earlier question. Refused, it fails closed: nothing is changed

**Tried on the Thor Max**, with a freshly installed test App (`-PtestApp`), in setup's Storage step. No folder was chosen in any picker, and the test App was removed afterwards

- By touch: the question comes before anything else, and Cancel leaves the page as it was. Back from Android's settings without the access, the page says "Android didn't give the access, so nothing was changed." and no picker opens. With the access switched on, the picker opens by itself on the way back, and at once at the next press
- By controller: from "Another folder" through the question and Android's switch to the picker
- The SD card asks first, as before. App storage was not pressed: its code is untouched

**To do at the end of the spec** (the two items left open above)

- The Launcher ended by Android while its settings are open: held by reading the code only, not seen on a device
- Settings' Storage tab: not opened. It is the same pane and the same `PlacePicker` as in setup

**Decided without asking**

- Cancel on the question leaves the page as it is and says nothing, as with an SD card. The sentence that nothing was changed comes after Android's settings
- The question after the picker stays for one case: the access taken away while the picker was open

### 2026-12-23: fixes after the review of the whole branch


`docs/android-constraints.md` still said that the access is asked for once a folder is picked. It says now that it comes before the picker.

### 2026-12-23: the two items left for the end of the spec

On the Nova, with the test App at `35a2f21`, in Settings' Storage tab and by touch: the question comes first there too. With Android's settings open, the App's process was ended (`am kill`), then the access was given: on the way back the App started anew, and the folder picker opened by itself. No folder was picked. By controller it was tried in setup only (above); the pane is the same one.
