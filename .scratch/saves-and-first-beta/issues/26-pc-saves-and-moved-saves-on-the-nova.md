# 26: PC Saves and moved Saves, tried on the Nova

**What to build:** Nothing new: three facts that later tickets stand on. Does a Save of the PC game load on a handheld? Which file does the game write when the Player saves over one whose number inside differs from its file's? How many numbers does the game know?

**Blocked by:** None (can start immediately)

**Blocks:** 32 (Keep both), 34 (The first real Sync), 40 (What only a later Save shows), 51 (The paradigm shift, tried out)

**Status:** resolved

- [x] A copy of one of the owner's Steam Saves loads on the Nova, and the game can be walked around in; or it doesn't, with what the game's log and screen say
- [x] Saving over a copy whose number inside differs from its file's shows which file changed: the one it was loaded from, or that of the inner number. Both files' SHA-1 before and after are in Comments, and so is what the game's list calls the Save afterwards
- [x] How many numbers the game knows is found, in the Runtime's code or in the game's own list
- [x] The facts are in the touchpoints ledger, beside the rows on the game's own save folder
- [x] What they mean for the later tickets is written into those: a Save that doesn't load ends the plan for syncing with a PC, and one that writes to its inner number changes "keep both". Either goes back to the owner before 31 to 34 are built further
- [x] The test Saves are gone from the game's folder and from the Shared save folder, and the owner's own have the SHA-1 they had before

**Care:** The game may write to the inner number, so the copy used for the second fact must have one that is free on the Nova. The Steam Save `ff13-03.dat` calls itself "Save Data 04", and the Nova has 00 to 02. Put it there under a number above 03. The automatic Sync stays off.

## Comments

### 2026-12-23: the three facts

1. **A Save of the PC game loads.** Steam's `ff13-03.dat` (chapter 8, 12 h 18 min) as a copy on the Nova: "Data loaded.", the chapter's summary, then Nautilus Station, where Sazh walked about, used the save station and opened the menu
2. **Saving over a moved Save writes to the file it was loaded from,** not to the number inside. That number is then corrected: the list called the copy under 10 "Save Data 04" before and "Save Data 11" after
3. **The game knows 99 numbers, 00 to 98.** Read in the translated code, not tried: its table of free numbers is filled up to 98, a new Save takes the lowest free one, and its list stops at 99 files

SHA-1 for the second fact. The same Steam Save lay under both numbers, so that a write to either would show:

| File | Before | After |
|---|---|---|
| `ff13-10.dat`, loaded and saved over | `c6e3b4902c77fedca0a2020b2fd061c2492fa7cc` | `1b01860fef2398d551fe058413faed8a6581d72f` |
| `ff13-03.dat`, the inner number | `c6e3b4902c77fedca0a2020b2fd061c2492fa7cc` | the same |

The inner number was read from the copy's bytes before anything was saved: plain text from byte 0x108 on. In all eight of the owner's Saves it is the file's number plus one.

**What it means for later tickets** is written into 31 to 34, 40 and 51 and into the spec. Nothing goes back to the owner: the Sync with a PC has its point, and "keep both" is safe. One thing changes for 32: the game's list shows a moved Save under its old name until it is saved over.

**Afterwards** the test Saves were removed by name from the game's folder, the Shared save folder and `save_cloud_backup`, where the Runtime had put the replaced copy. The owner's three have the SHA-1 and the dates they had before, in both folders. The automatic Sync was off throughout.

**Found on the way:** the App on the Nova was signed in to Steam at 08:47 that day, two minutes before this ticket's first look at it, and after the run's baseline was taken. Not by this ticket, and left as it is. Ticket 33's Care counted on the Nova not being signed in and is corrected.

**Release notes:** nothing; no code changed.

**Decided without asking:** the copy lay under 03 as well as under 10, so that the file of the inner number could be compared before and after.
