# 20: Steam Cloud save sync

**What to build:** CloudSync in the core and its triggers: before launch, after the game ends, on a save written during play, and "Sync now". It works on the game's own save folder (`docs/upstream-touchpoints.md`), never the **Shared save folder**. It touches the owner's real saves, so the last checks need the owner.

**Stories:** 48, 49, 50, 51, 52, 53, 54

**Blocked by:** 11 (Play from Home, with crash handling), 16 (Steam sign-in)

**Status:** ready-for-human

- [x] Every branch of the three-way comparison has a JVM test: one side changed, both changed, first sync, offline, a sync cut short
- [x] Every file about to be replaced is backed up first, and a backup can be put back from the App
- [ ] A save written during play is uploaded within a minute; offline is quiet, and the sync happens once online
- [x] The Runtime taking a save in from the Shared save folder counts as a local change, never as a conflict of its own
- [ ] The first run against the real Steam Cloud is with the owner, after a copy of both sides

## Comments

### 2026-12-23: built; nothing has touched the real Steam Cloud, and the first run is the owner's

**The sync is off until it is switched on in Settings, Saves.** Until then no trigger connects to Steam or writes a save, also on the Thor Max, which is signed in to the owner's account. Every trigger goes through `CloudSync.sync()`, the only code that asks a connection for a cloud, and that looks at the switch first (`nothingAsksSteamForAnythingUntilThePlayerSwitchesItOn`).

**What was built**

- **The core's `CloudSync`:** the three-way comparison, the switch, and what holds a sync back once a game starts; `SaveSyncRecord` (what is kept between syncs) and `SaveBackups` (the saves put aside)
- **`SteamPort.Cloud`** and its adapter `JavaSteamCloud`, from ff9-recomp-android's `SteamFiles.java`
- **`SaveSync` and `SaveSyncService`:** before Play, after a game, on a save written during play, and once online again
- **Settings' Saves tab** (`SavesPane`): the switch, when it was last synced and how that went, "Sync now", and the replaced saves, each with "Put back"

**Two hazards in the obvious way of doing it, both avoided**

- **The Runtime would have undone a sync.** Before each game it copies a save of the **Shared save folder** over the game's own when it arrived there later than the time of the game's own. ff9-recomp-android gives a downloaded save Steam's time; here, an older save that won the first sync would have been replaced by the shared copy at the next Play, and that one sent over Steam's. A save from Steam gets the time it came here (read in the Runtime's code; `aSaveFromSteamIsNewerHereThanAnythingInTheSharedSaveFolder`)
- **A list that Steam refuses would have looked like an empty cloud.** JavaSteam's own cloud handler, which ff9-recomp-android uses, drops Steam's result (seen in its bytecode, 1.8.0): every save here would have gone over Steam's without a copy put aside. `JavaSteamCloud` asks the service itself and checks each result

**Tests and their seams**

- **Seam 1:** `CloudSyncTest` (39), over a real folder with a scripted Steam and cloud (`ScriptedCloud`). No seam was added
- **Seam 2:** nothing. No device was used, and there is no screenshot of the Saves tab yet
- **The code review skill wasn't run** (it needs agents of its own, which this session doesn't start): the diff was read once more by its author

**Not proved**

- **Anything of `JavaSteamCloud` against Steam:** the list, a download, an upload, and that the game's files are there under their names alone (from the Runtime's code). A list with the saves in a folder ends the sync with nothing changed
- **The watcher, the service and the job on a device:** that a save written during play goes up within a minute, and that a sync that found no connection is made up for
- **Play's wait and the Saves tab** on a screen, with a controller
- **Two handhelds that sync at the same moment.** The App signs in with one fixed number, and Steam ends the older of two sessions with the same; the one that loses its connection tries again by itself

**The unmet items, and what each needs**

- **A save written during play is uploaded within a minute; offline is quiet, and the sync happens once online:** the decisions are tested; the timing needs a device and a sync that is switched on, so it comes with the first run (steps 6 and 7)
- **The first run:** the owner, below

### The owner's first run

About 20 minutes, with the PC's Steam signed in to the same account. Until step 4 nothing here writes anywhere but into the folder of copies.

1. **Steam's side, copied.** On the PC, start Steam, wait until the game's page says that the cloud is up to date, and don't start the game. Then copy the folder `C:\Program Files (x86)\Steam\userdata\<a number>\292120\remote` to a new folder `saves-before\steam` outside the repo. Check it against Steam itself: on `store.steampowered.com/account/remotestorage`, FINAL FANTASY XIII lists each file with its date, and each can be downloaded there. **Note the names it shows.** `ff13-00.dat` and the like are what the App expects; a name with a folder in front makes the App stop with "Steam keeps this game's saves in a way that WhiteRecomp doesn't know"
2. **The handheld's side, copied** (`adb` is the PC's program that reads files off the device). With the game closed, in PowerShell from `saves-before`:

   ```
   adb pull "/sdcard/Android/data/io.whiterecomp.android/files/cdrive/Users/Player/AppData/Local/SquareEnix/FinalFantasyXIII" app
   adb pull "/sdcard/WhiteRecomp Saves" shared
   ```

   The first has the App's saves (`save`) and what the Runtime put aside (`save_cloud_backup`). Your own WhiteRecomp shares the second folder: a save that the App brings from Steam reaches it at that app's next start, by way of the Runtime. To keep its save apart too: `adb pull "/sdcard/Android/data/com.whiterecomp.ff13/files/cdrive/Users/Player/AppData/Local/SquareEnix/FinalFantasyXIII" own`
3. **Look at what is there.** For each `ff13-NN.dat`, compare the dates and decide which of the two you want. The first sync takes Steam's wherever the two differ. All files are 300,600 bytes
4. **Switch it on:** Settings, Saves, "Sync with Steam Cloud". This alone syncs nothing. Then press "Sync now"
5. **Check it.** The line under the switch says what went where. `adb logcat -d -s WhiteRecomp` has the list of Steam's files and a line "save sync: …". Under "Replaced saves" is every save of the handheld's that Steam's replaced; "Put back" makes one the game's again, and the next sync sends it to Steam. Start the game and look at the load screen: the same saves must be there as on the PC, also after a second start
6. **A save during play:** save into a new slot, wait a minute, and look at the Steam page of step 1: the new file is there. On the PC, the game finds it once Steam has synced
7. **Offline:** airplane mode on, Play (it starts at once), save, quit. The Saves tab says that Steam can't be reached. Airplane mode off: the save is on Steam within a few minutes, without opening anything
8. **If anything looks wrong:** switch the sync off, which ends one under way. The handheld's copies go back with `adb push app\save\ff13-00.dat "/sdcard/Android/data/io.whiterecomp.android/files/cdrive/Users/Player/AppData/Local/SquareEnix/FinalFantasyXIII/save/"`, game closed. Steam's go back by copying them into the PC's `remote` folder with the game closed and starting it once from Steam

**Release notes**

- **Off by default.** Nothing changes for a Player who doesn't switch it on
- **New Android permission:** ACCESS_NETWORK_STATE (whether there is a connection), which Android grants without asking
- **New network endpoints,** only with the sync on: Steam's cloud servers, over HTTPS, at the addresses Steam gives for each file
- **Storage:** `files/save-sync.txt` in the App's private folder (with the account's name), and `save-backups` in its folder on shared storage, 300 KB for each save. Uninstalling the App deletes both, like the saves themselves
- **No new library. The pinned Upstream release and the Toolchain kit are unchanged**
- **New failures, all closed:** a sync that fails or is cut short leaves each save whole on both sides, and the next one goes on. A failed sync never keeps the game from starting

**Open decisions (owner)**

1. **Is the sync on by default later?** Now: off, and a question explains it when it is switched on. Others: on for everyone who signs in; or asked once at the end of setup. Where: `SaveSyncRecord.on`, and a question in `SetupPage`
2. **What switching on does.** Now: nothing until "Sync now" or Play. Other: a sync at once. Where: `SavesPane.flip`
3. **Play waits for the sync,** at most 20 seconds, with "Play now" beside it; a sync that failed doesn't stop the game, which starts without a word. Others: no wait; a longer one; a question when it failed. Where: `LauncherActivity.syncBeforePlay` and `SYNC_MILLIS`
4. **When both sides changed,** the newer save wins without a question, as the spec has it, and the Saves tab says so. Other: the Player is asked which. Where: `CloudSync.oneSave`
5. **Playing before the first sync has happened** (switched on, then played offline or with "Play now"). Now: as the spec has it, Steam's save wins that first sync, so what was just played is put aside and has to be put back from the list. Other: the newer one wins once a game was played since the switch. Where: `CloudSync.oneSave`, `first`
6. **Who is told of a problem.** Now: only the Saves tab, also when Steam has ended the sign-in. Other: a line on Home. Where: `Home`, `SaveSync.last`
7. **How long replaced saves are kept.** Now: every save that lost to the other side for good; of the ordinary "the one before" the newest 10 for each save. Where: `SaveBackups.IN_STEP_KEPT`. They lie in the App's folder, so they go when it is uninstalled
8. **The wording** of the Saves tab, its two questions and Play's wait

**Decided without asking**

- **A save that is missing on one side comes back from the other:** deleting one, here or on Steam, isn't carried over
- **While the game runs, no save here is replaced,** from the moment Play is pressed. A newer one on Steam comes once the game has ended
- **A save here is replaced only if it is still the one that was put aside:** when the game wrote it meanwhile, the sync stops and the next one looks again
- **A file that doesn't have a save's size** never goes to Steam and never replaces a save; one on Steam is left alone
- **The switch belongs to the Steam account.** After signing in to another one, the sync is off, and once switched on its first sync is a first sync again. The same account signed in again finds it on
- **A new save slot made on both sides** after the first sync goes by the newer one, not to Steam by itself
- **Once online:** Android starts the sync by itself, also with the App closed; after a restart of the device, the App does it when it is opened
- **What the Runtime puts aside is in the same list,** so that a save of the **Shared save folder** that lost to Steam's can be put back too

### 2026-12-23: review fixes

The findings of the review of `v1-integration` that belong here.

- **An older save on Steam no longer beats a newer one in the Shared save folder.** The sync before Play saw only Steam's change, and stored that save with the time it arrived; the Runtime then took the shared one for older and put Steam's over it. The sync now looks into that folder, reading only, by the Runtime's own rule. A save there that the next game takes in is left alone on both sides; the Saves tab says "1 newer save is in the shared save folder: the next game takes it in, and it is synced after that."; and the sync after that game settles it like any change made here
- **On the very first sync Steam's save still wins over it,** which goes beyond the review's wording. Steam's wins that sync whatever its age, so waiting would change nothing but one thing: the Player would play a game from the older save first, and lose that game's progress to Steam's. The Runtime puts the shared one aside in `save_cloud_backup`, and the Saves tab lists it
- **Every connection has a number of its own** (ticket 16), so two handhelds that sync at the same moment no longer end each other's session. That replaces the line about one fixed number under "Not proved" above
- **Tests (seam 1):** 5 in `CloudSyncTest`

**On the Nova** (Android 13, without "All files" access): the App's own process listed the Shared save folder, read all three saves of Upstream's app in it, and saw both their times. A throwaway line in the log showed it; it isn't in the code

**Not proved**

- **Other Android versions and the Thor Max:** where Android doesn't let the App see into the folder, or shows it only its own files there, the sync goes on as before, and an older save on Steam can win
- **A sync with a save waiting there,** on a device
- **Saves put at the top of the internal storage or in `Download`:** the Runtime takes those in by the same rule, and the sync doesn't look there

**Open decisions (owner)**

9. **A newer save in the Shared save folder** waits for the next game. Others: Steam's wins, as before; or the App takes it in itself. Where: `CloudSync.isTakenInNext`

**Decided without asking**

- **Such a sync doesn't count as "everything in step",** so the time of the last sync stays as it was. It isn't due again either: only a game changes anything about it

### 2026-12-23: open decisions settled

The owner answered them all in one interview: `.scratch/whiterecomp-android/decisions-2026-12-23.md`. What isn't named there stays as built and is confirmed. What changes comes with the next spec's tickets.

### 2026-12-23: goes on in the next spec

Under `.scratch/saves-and-first-beta/`: the first real Sync with the owner is now ticket 34, after tickets 26 to 33 have changed what the Sync decides. The switch stays off until then.
