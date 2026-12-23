# 31: A Conflict is asked about

**What to build:** When a Save differs here and on Steam and neither is simply the later one, the App asks instead of picking. It shows both sides' chapter, place, play time and date. The Player keeps this device's or Steam's, and the other becomes a Backup that stays; or decides later and plays. "Steam's copy wins on the first Sync" and "the newer one wins" are gone.

**Stories:** 3, 25 to 29, 31 to 37, 49

**Blocked by:** 28 (Backups the Player makes, names, restores and deletes)

**Blocks:** 32 (Keep both), 33 (Steam on the Saves page), 42 (The signing key and the first beta), 63 (The Randomizer)

**Status:** resolved

- [x] No question when both sides hold the same Save, when only one side changed since the last Sync, or when only one side has it. Everything else is a Conflict, on the first Sync as on any later one
- [x] The question shows both sides. A Save that came from Steam shows the date Steam has for it, not when it arrived here
- [x] Keeping one gives it to both sides; the other is a Conflict's Backup first
- [x] An answer counts only for the two Saves that were shown. If either has changed meanwhile, nothing is replaced and the question comes again
- [x] With the automatic Sync on, Play syncs first and then asks about the Conflicts one after the other. "Decide later and play" leaves all that remain and starts the game. They are asked about again before the next Play
- [x] A Conflict that waits is left alone on both sides, the other Saves are synced, and the Saves page names it and lets the Player decide there
- [x] During play nothing is asked and nothing here is replaced. A Save written then goes to Steam if only this device changed; otherwise it is a Conflict for the Launcher
- [x] A newer Save in the Shared save folder, one the game will take in next, holds its number back as now: no question and no Sync for it until a game has run
- [x] The page's and the switch's sentences no longer say that Steam's or the newer one wins
- [x] JVM tests for every branch above. The old tests of "Steam's wins" and "the newer one wins" are replaced by their opposite; those that guard the Saves (nothing deleted, nothing replaced under a running game or by a damaged download, a Sync cut short anywhere) stay as they are
- [x] The owner gets screenshots of the question

**Care:** The scripted cloud only. No Sync with the real Steam Cloud before ticket 34; on both handhelds the switch stays off. Show the screens on a device with made-up data.

**From ticket 26:** a Save of the PC game loads on the handheld, so the plan for the Sync stands.

## Comments

### 2026-12-23: built, the device part is to come

The core and the App's screens are written, and the JVM tests pass. **No screen of it has been seen running yet.**

**Built**

- The core's `CloudSync` compares each Save once (`Standing`): in step, only here, only on Steam, changed here, changed on Steam, Conflict, held back by the Shared save folder. The dates decide nothing any more, and there is no special first Sync
- `CloudSync.sync` returns the Conflicts as data (`Conflict`: both sides' SHA-1, description and date). `CloudSync.settle` takes the answers, compares both SHA-1s again, and touches no other Save. `CloudSync.conflicts` says what waits without asking Steam
- Three methods alone replace a Save: `take` and `restore` here, `send` on Steam. Each makes the Backup first and then looks once more whether that Save is still the one it backed up. For Steam that means asking for its list again right before each upload, which is new: until now a Save that another device had sent since the Sync began would have been replaced without a Backup
- The record (`SaveSyncRecord`) keeps the waiting Conflicts, what Steam's Saves say of themselves, by SHA-1 so that each is fetched once, and when a Save from Steam was written. The list, the question and the Backups show that date
- Before Play: `LauncherActivity` syncs, asks one after the other (`ConflictQuestions`, `ConflictQuestion`), then carries all the answers out together. On the Saves tab each waiting Conflict is a row with "Decide"
- For looking at it without Steam: in the test App a folder stands in for Steam Cloud (`SteamStandIn`, `app/src/debug/`). The release APK doesn't contain it, and the debug APK under the real ID ignores it

**Tests** (seam 1): `CloudSyncTest` and `ConflictQuestionsTest`. Every branch of the comparison; both answers; an answer that has gone stale on either side; several at once; later; one found during play; an answer cut short after each step (the list, the download, the upload, each write of the record, a Backup that can't be written), with both Saves whole somewhere each time. The old tests of "Steam's wins" and "the newer one wins" now hold the opposite

**Release notes:** `files/save-sync.txt` has new lines; an older one is read as it is. No new permission, download or address. New failures, all closed: an answer that can't be carried out leaves both Saves as they are, and the question comes again.

**Not proved:** that Steam's list shows an upload at once. If it lagged, the next Sync could take the older Save back; the newer one would be a Backup. As before this ticket; to watch in ticket 34

**For later tickets**

- 32: a third value of `Conflict.Keep`, and its branch in `CloudSync.Run.answered`, which has the Save here, the one on Steam and all the names. The question's buttons are in `ConflictQuestion`
- 33: `Standing` is what each Save's state on the page is. `take` and `send` are what "Get from Steam" and "Send to Steam" need, with the reason for the Backup. `SaveSyncRecord.describe` keeps the description of any Save on Steam. `settle` and `conflicts` ask `on()`, which has to loosen for Syncs by press

**Open decisions (owner)**

- Without a connection Play asks nothing and starts, also when a Conflict waits: no answer could be carried out. The same after the 20 seconds that Play waits for a Sync at most
- "Decide later" has the focus, so pressing A without reading changes nothing
- B at a question before Play goes back to Home without starting the game. What was answered until then is still carried out
- When an answer can't be carried out, the game doesn't start by itself: the App says why and offers "Play anyway"
- While a game runs, no Conflict can be decided on the Saves tab

**Decided without asking**

- Restoring the Backup that both sides had last isn't undone by the next Sync: when Steam's has changed too, it is a Conflict. By the plain rule only Steam's would have changed, and it would have replaced what the Player had just chosen
- A restored Save shows the date it was written, not when it was restored
- A Conflict whose Save on Steam can't be fetched to describe it is asked about all the same, and says that it can't be read
- With a Conflict waiting, "Last synced" stays as it was

### 2026-12-23: tried on the Thor Max

With the test App, made-up Saves 40 to 42 and the folder that stands in for Steam. Each step was done once, judged by the screen, the log and the SHA-1 of every file on both sides.

- **First Sync with two Conflicts:** the Save that only Steam had came here, the two that differ stayed as they were on both sides, and the page named both
- **On the Saves tab:** "Decide", then "Keep Steam's" by controller. Steam's was here, and this device's among the Backups with the date it was written
- **Before Play:** the wait, the question, B back to Home without a game, then A on "Decide later and play": the game was started, nothing was replaced, and the next Play asked again. "Keep this device's": Steam had it, its old one was a Backup, and the game was started after that. The game is a stand-in that can't load, so Home said so
- **Ticket 32's fourth button** is in the same question: all four fit in a row at 1920x1080, and the text fits the height

**Changed after seeing it:** several Conflicts are one sentence ("2 saves differ here and on Steam: they wait for your decision."), since each also has its row; the line no longer begins with "Not synced yet." when something has just been synced; a Conflict's Backup says "From a conflict: the other side's was kept". The JVM tests cover the first; none of the three was looked at on a device again.

**Not seen on a device:** the question on the Nova's smaller screen (with ticket 33); a Conflict found during play, an answer that has gone stale, one that fails, and "Play anyway" (all but the last by JVM tests); two questions in a row before Play; anything with the real Steam (ticket 34).

The device was the same as the baseline afterwards. The test App, its Backups and its folder in Documents are gone.

### 2026-12-23: fixes after the review of the whole branch


- **Steam's list may be late.** After "Keep this device's" (or any upload) a list that still names the replaced Save made it look changed on Steam, and the next Sync brought it back. The record now keeps the SHA-1 that an upload replaced. While Steam lists exactly that one, the number is left alone: nothing sent, replaced or asked. It ends once Steam lists anything else. If an hour after the upload it is still listed, the Player is asked as in a Conflict, since another device may really have put it back. Whether Steam is ever late isn't known (ticket 34)
- **"Your choice wasn't carried out"** comes up by itself, so "Cancel" has the focus now, not "Play anyway"

JVM tests hold the first; neither was looked at on a device.

**Decided without asking:** the hour; the page's line "The last one sent isn't on Steam's list yet: this number is left alone until it is"; the Sync stays due meanwhile, so that opening the App looks again.
