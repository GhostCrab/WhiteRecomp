# 34: The first real Sync, with the owner

**What to build:** Nothing new: the Sync runs for the first time against the real Steam Cloud, with the owner there and both sides copied before. It ends v1's ticket 20.

**Stories:** 70

**Blocked by:** 26 (PC Saves and moved Saves, tried on the Nova), 32 (Keep both), 33 (Steam on the Saves page)

**Blocks:** 44 (The first normal release)

**Status:** ready-for-human

**The last item** (whether the Sync stays off for new Players) goes on in ticket 91 (`.scratch/faster-setup/`): off, and setup asks.

- [ ] Before anything else, the agent copies the owner's Saves anew from Steam and from both handhelds to the owner's PC, outside the repo, and checks the copies by SHA-1
- [ ] The Saves page on the Thor Max lists Steam's four Saves and its own as they are, with the Conflict at 00
- [ ] The owner answers the Conflicts. Both sides then have what they chose, and what lost is among the Backups
- [x] A Save from the PC is loaded on the handheld and played on from
- [ ] A Save made on the handheld is seen in the PC game afterwards (it is in Steam's folder on the PC, byte for byte; not yet looked at in the game)
- [x] A Save written during play is on Steam within a minute
- [ ] Played with Wi-Fi off, nothing is said, and the Sync happens once Wi-Fi is back
- [ ] With shaders still to be prepared, Play brings the Conflict's question first, then the Sync, then the shaders, and the game last (from ticket 73; seen only with the Sync on)
- [ ] The Nova then does the same with its three
- [x] What Steam names the Saves and where it keeps them is noted in the touchpoints ledger, whose row has never been seen (seen with the owner's own first Sync, below)
- [ ] The owner decides whether the automatic Sync stays off for new Players from the start

**From ticket 26:** the way from the PC to the handheld is shown to work, with a copy of Steam's `ff13-03.dat`: loaded, walked around in, saved over. The way back, a Save written on the handheld and loaded by the PC game, is still untried: this ticket is the first to show it. The Nova is signed in to Steam too now.

## Comments

### 2026-12-23: the owner's own first Sync, on the Thor Max

At 11:48 the owner switched the automatic Sync on in the real App, a build with ticket 28 but without 31, so by the old rules ("Steam's wins the first time"). Steam's four Saves came. The Thor's own `ff13-00.dat` became a Backup, and nothing was sent. At the game's start at 11:49 the Runtime put the Shared save folder's old one aside. The owner played for two minutes, and no Save was written. The Sync is still on there.

**Settled by it**

- The App reaches the real Steam Cloud: its list and its downloads work
- Steam has the four under their plain names, `ff13-00.dat` to `ff13-03.dat`, with no folder, and they came whole (SHA-1 equal to the PC's copies)

**Still open**

- Everything that sends: no upload to the real Steam has happened, so neither has a Save from the handheld been seen in the PC game
- The Conflict's question with the real Steam: by the old rules nobody was asked. The four count as in step now
- That a Save from the PC was loaded and played on from: the game ran, but which Save was loaded wasn't noted, and none was written
- A Save on Steam within a minute of being written, playing with Wi-Fi off, the Nova, and the owner's decision about new Players

**To watch** (from the review of the whole branch)

- Whether Steam's list still names the old Save right after an upload. The App waits for up to an hour then (ticket 31's Comments); the log line of the Sync says so
- Not fixed: when another device uploads the same Save in the moment between the App's last look at the list and its own upload, the App replaces that one without a Backup of it

### 2026-12-23: the first upload, by the owner on the Thor Max

With the finished build of this spec (`f54b737`), the automatic Sync on. The owner: "I was able to make a new save on the thor and it sync'd to the pc automatically."

**Settled by it**

- **A Save written during play was on Steam 6 seconds later:** written at 14:38:43 into a new number, `ff13-04.dat`; the App's log said "1 save went to Steam" at 14:38:49. Steam's list had it by 14:39:16 at the latest
- **It reached the PC by itself:** Steam's folder there has the five Saves, each with the SHA-1 it has on the Thor Max
- **A Save from the PC was loaded and played on from:** the new one is in chapter 8 at 12:17:42 of play time, half a minute after Steam's `ff13-02.dat`
- The record that the older build had left was taken over: nothing was asked, and the four from before stayed as they were
- The Backup of the Thor's own first Save moved to `Documents/WhiteRecomp Backups`, unchanged

**Seen on the way:** the sync before Play ended with "The last sync was cut short. The next one does the rest", and the next one did. By the log, "Play now" was pressed 0.8 seconds after Play, which starts the game without waiting for the Sync. That works as built; ticket 77 has the question it raises.

**Still open:** the new Save in the PC game's own list; an upload over a Save that Steam has already (this one replaced nothing, so it says nothing about a late list); a Conflict's question with the real Steam; Wi-Fi off; the Nova; the owner's decision about new Players.
