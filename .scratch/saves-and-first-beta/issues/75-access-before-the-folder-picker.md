# 75: "All files" access is asked for before the folder picker

**What to build:** Whoever presses "Another folder" on the Storage page is asked for Android's "All files" access first, and picks the folder afterwards. Today the picker opens first, and the access is asked for only once a folder has been picked.

**From:** the owner, 2026-12-23, after picking a folder on the Thor Max: "Usually apps request file access permissions earlier on the process. In this case it waited until I had already picked an output folder"

**Blocked by:** None (can start immediately)

**Status:** ready-for-agent

- [ ] "Another folder" without the access: the question about it comes first, then Android's settings, then the folder picker opens by itself on the way back
- [ ] When the access was not given, the page says so, no picker opens and nothing is changed
- [ ] With the access already there, the picker opens at once, as now
- [ ] An SD card asks as now, before anything else: it has no picker. App storage still asks for nothing (v1's spec, story 9)
- [ ] The Launcher ended by Android while its settings are open goes on in the same way when it is back
- [ ] Works by controller and by touch, in setup and in Settings

**Found:** `PlacePicker.pickFolder` opens the picker, and `picked` then asks for the access, since only the picked place says whether it needs it (`Place.needsAccess`). A folder inside the App's own needs none, and nobody picks that one here. `DeviceStorage.allFilesAccess` says whether it is there already. What waits for the access is kept as a folder's path (`waiting`, in the Launcher's saved state); "the picker is next" has to be kept the same way.

**Reading of the request:** earlier means before the picker, not at the App's first start: with the game in App storage the access is never needed.
