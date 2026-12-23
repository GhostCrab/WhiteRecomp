# 33: Each Save's state on Steam, and Syncs the Player starts

**What to build:** The Saves page says how each Save stands with Steam, and lets the Player act on it: "Sync now" for all, "Send to Steam" and "Get from Steam" for one, also with the automatic Sync switched off. Home has a line when the Sync needs the Player.

**Stories:** 38 to 48

**Blocked by:** 31 (A Conflict is asked about)

**Blocks:** 34 (The first real Sync)

**Status:** resolved

- [x] Each Save says whether it is in step, only on this device, only on Steam, changed here, changed on Steam, in Conflict, or waiting for the game to take in a newer one
- [x] Saves that are only on Steam are listed with their chapter, place, play time and date
- [x] Opening the page asks Steam for its list if the Player is signed in and online, and changes nothing. The page says when Steam was last looked at, and when it can't be reached now
- [x] "Sync now" brings all into step and then asks about Conflicts
- [x] "Send to Steam" and "Get from Steam" say what they will replace before they do it, back that up first, and don't ask about the Conflict they settle
- [x] "Get from Steam" is refused while the game runs, with a sentence why; "Send to Steam" isn't
- [x] All three work with the automatic Sync off. With it off, nothing but the Player's visit to the page or press there connects to Steam's cloud, and a test holds that
- [x] What was last in step is remembered for the Steam account, by both kinds of Sync, whatever the switch says
- [x] Home's line shows, with the automatic Sync on, that Steam ended the sign-in, a Conflict waits, the storage is full, or Steam keeps the Saves in a way the App doesn't know. It leads to where that can be fixed. Being offline shows nothing
- [x] JVM tests for each state, each press and each of Home's reasons. The owner gets screenshots

**Care:** On both handhelds the real App is signed in to the owner's account, so opening the finished page in it is the first real call to their Steam Cloud, though it only reads. So no agent opens the page there: its first real call is the owner's, in ticket 34. (On the Thor Max the owner switched the automatic Sync on themselves on 2026-12-23, with an older build. It stays on.) The three buttons aren't pressed on a real account before that either. Until then the page is looked at in the test App alone, with ticket 31's stand-in for Steam.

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

### 2026-12-23: tried on the Nova

With the test App, seven made-up Saves (03 and 40 to 45) and the folder that stands in for Steam, at 1280x960 (640x480 dp), about five minutes, by controller but for one tap. Both sides were compared by SHA-1 after each press.

- **The page, switch off:** six states at once, each with its sentence; "Asking Steam for its list", then when it was last looked at. A row that had the focus while Steam was asked kept it, in the same place
- **"Send to Steam":** the question shows both Saves, its four buttons fit in a row. Steam had this device's, its old one was a Backup, and no other Save moved
- **"Get from Steam"** on one that only Steam had: it came at the press, and nothing else moved
- **"Sync now":** the one changed on Steam came, the one only here went, and then the question about the Conflict
- **Home, switch on:** the line about the Conflict led to the Saves tab, the one about an ended sign-in to the Steam tab
- **"Keep both"** of that question: in ticket 32's Comments

**Found and changed:** on this screen the Conflict's question had its buttons one below the other, and "Keep both" was cut off below the edge, where nobody could see it. Now a question's buttons stand in one row where they fit, else in pairs or one below the other, by their measured width, and a question higher than the screen scrolls (`ConfirmDialog`). Seen afterwards with the usual text and with Android's text size at 1.3, which gives pairs and the scrolling. The pairs are what "Decide later and play" should get here before Play; that question itself wasn't looked at on this screen.

**The record of the owner's Thor Max,** whose first real Sync was made with an older build: `theRecordOfAnOlderAppIsTakenOverAsItIs` (JVM) has the same lines with made-up Saves. The switch stays on, the four count as in step, nothing is a Conflict, and neither a look nor a Sync sends or fetches anything. No fix was needed.

**Not seen on a device:** the page without a connection, the lines about a full storage and an unknown way, "Get from Steam" refused under a game, a number that waits for the game (all by JVM tests); anything with the real Steam (ticket 34).

The device was the same as the baseline afterwards. The test App, its Backups and its folder in Documents are gone.

### 2026-12-23: fixes after the review of the whole branch


- With another account signed in, a restore before the first look at Steam wrote a record that belonged to no account, and the first account's (its switch, what was in step) wasn't found again. It is now, also in a file that was already written so. JVM test
- What tells the test App from the real one stands in one place, `TestApp`, for its Backups' folder and its stand-in for Steam
- A new state of a Save, "sent, but not on Steam's list yet": ticket 31's Comments
