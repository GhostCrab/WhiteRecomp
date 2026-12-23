# 33: Each Save's state on Steam, and Syncs the Player starts

**What to build:** The Saves page says how each Save stands with Steam, and lets the Player act on it: "Sync now" for all, "Send to Steam" and "Get from Steam" for one, also with the automatic Sync switched off. Home has a line when the Sync needs the Player.

**Stories:** 38 to 48

**Blocked by:** 31 (A Conflict is asked about)

**Blocks:** 34 (The first real Sync)

**Status:** ready-for-agent

- [x] Each Save says whether it is in step, only on this device, only on Steam, changed here, changed on Steam, in Conflict, or waiting for the game to take in a newer one
- [x] Saves that are only on Steam are listed with their chapter, place, play time and date
- [ ] Opening the page asks Steam for its list if the Player is signed in and online, and changes nothing. The page says when Steam was last looked at, and when it can't be reached now
- [x] "Sync now" brings all into step and then asks about Conflicts
- [x] "Send to Steam" and "Get from Steam" say what they will replace before they do it, back that up first, and don't ask about the Conflict they settle
- [x] "Get from Steam" is refused while the game runs, with a sentence why; "Send to Steam" isn't
- [x] All three work with the automatic Sync off. With it off, nothing but the Player's visit to the page or press there connects to Steam's cloud, and a test holds that
- [x] What was last in step is remembered for the Steam account, by both kinds of Sync, whatever the switch says
- [ ] Home's line shows, with the automatic Sync on, that Steam ended the sign-in, a Conflict waits, the storage is full, or Steam keeps the Saves in a way the App doesn't know. It leads to where that can be fixed. Being offline shows nothing
- [ ] JVM tests for each state, each press and each of Home's reasons. The owner gets screenshots

**Care:** On both handhelds the real App is signed in to the owner's account, so opening the finished page in it is the first real call to their Steam Cloud, though it only reads. So no agent opens the page there: its first real call is the owner's, in ticket 34. The three buttons aren't pressed on a real account before that either. Until then the page is looked at in the test App alone, with ticket 31's stand-in for Steam.

## Comments

### 2026-12-23: built, the device part is to come

The core and the App's screens are written, and `:core:test :app:assembleDebug` passes on top of ticket 32. **No screen of it has been seen running yet.** Ticked is what the JVM tests hold. Open: the third item (the page's line about Steam), Home's line and the screenshots, which a device has to show.

**Built**

- The core's `Standing` is public now, with the sentence the Player reads. `SaveState` is one number on the page: the Save here, the one on Steam, how they stand, and whether it can be sent or fetched. `CloudSync.states()` works them out from this device as it is now and Steam's list as it was at `lookedAt()`
- `CloudSync.look()` is the visit: it asks for the list, fetches once each Save that differs, to describe it, and replaces none. `syncNow()`, `send(shown)` and `get(shown)` are the presses. `sync()` stays the automatic one, and is the only one that asks for the switch
- A press goes through ticket 31's `take` and `send`, so the Backup comes first there too. It counts only for the two Saves that were shown, as an answer does
- The record keeps Steam's last list (`steam.` lines, in place of ticket 32's `onsteam`) and one set of lines for each Steam account: another account's visit costs the first one neither what was in step nor its switch
- `SyncNeed` and `CloudSync.need()` are Home's line, each reason with its sentence and its page. A full storage is kept in memory too, since the record can't be written then
- A decision to keep both that was cut short (ticket 32) stands as `KEPT_BOTH`: it says that the next Sync finishes it, and offers neither button
- The page is drawn anew in place when Steam has answered, so the focus and the last message stay

**Tests** (seam 1): `CloudSyncTest`, "the Saves page" and "Home's line", and `HomeTest`. The rule about the switch is `withTheSwitchOffOnlyThePlayersVisitOrPressReachesSteam`: after each visit and press, everything that calls by itself is called, on the running App and on one started anew, and Steam isn't connected to. It holds the core's half. That the App's automatic callers use `sync()` alone was read in the code (`SaveSync.run`, called by `LauncherActivity` and `SaveSyncService`). Two older tests changed with the rule: a Conflict can be decided with the switch off, and the cuts of ticket 32 count one more write of the record

**Release notes:** `files/save-sync.txt` has new lines (`looked`, `steam.`, `stuck`, `of.`); an older one is read as it is. No new permission, download or address. **New: opening the Saves page asks Steam for its list, also with the automatic Sync off.** New failures, all closed: a press that can't be carried out leaves both Saves as they are and says why.

**To do on a handheld** (about 5 minutes, the test App alone, with the stand-in for Steam and made-up Saves under numbers the Shared save folder doesn't have):

1. The page with the switch off: one Save in each state, the line about Steam, a Save that only Steam has
2. "Open" on a changed Save: whether four buttons fit; "Send to Steam", then its Backup in the list; "Get from Steam" on the one only Steam has
3. "Sync now", and the question about the Conflict after it
4. The switch on, back to Home: the line about the Conflict, and where it leads
5. The stand-in's files in a folder of its own: Home's other sentence. By controller throughout: does the focus stay when Steam answers

**Open decisions (owner)**

- The wording of the states, and of Home's four sentences (`Standing`, `SyncNeed`)
- The row that was "Sync with Steam Cloud" is "Automatic sync with Steam Cloud", since the page now syncs with it off too
- A full storage leads to the Storage tab. An unknown way of keeping the Saves leads to the Saves tab, though nothing there fixes it

**Decided without asking**

- Coming back to the App with the Saves page open counts as a visit
- Steam's Save is fetched to describe it whenever it differs from the one here, not only for a Conflict or one that only Steam has: otherwise "Send to Steam" couldn't say what it replaces
- Where nothing is replaced, "Get from Steam" acts at the press. Otherwise the question shows both Saves first
- "Send to Steam" and "Get from Steam" are both offered for a Save that changed on one side only, also against the direction a Sync would take
- What a press on a Conflict replaces is kept as a Conflict's Backup, which stays; what it replaces otherwise is one of the App's own 10
- "Sync now" without a connection isn't made up for later while the switch is off
- After "Sync now" the questions come only if the Player is still on the page. Otherwise the Conflicts wait in its list
- A look that finds the same Save on both sides notes it as in step
