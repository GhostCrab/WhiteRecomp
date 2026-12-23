# 26: PC Saves and moved Saves, tried on the Nova

**What to build:** Nothing new: three facts that later tickets stand on. Does a Save of the PC game load on a handheld? Which file does the game write when the Player saves over one whose number inside differs from its file's? How many numbers does the game know?

**Blocked by:** None (can start immediately)

**Blocks:** 32 (Keep both), 34 (The first real Sync), 40 (What only a later Save shows), 51 (The paradigm shift, tried out)

**Status:** ready-for-agent

- [ ] A copy of one of the owner's Steam Saves loads on the Nova, and the game can be walked around in; or it doesn't, with what the game's log and screen say
- [ ] Saving over a copy whose number inside differs from its file's shows which file changed: the one it was loaded from, or that of the inner number. Both files' SHA-1 before and after are in Comments, and so is what the game's list calls the Save afterwards
- [ ] How many numbers the game knows is found, in the Runtime's code or in the game's own list
- [ ] The facts are in the touchpoints ledger, beside the rows on the game's own save folder
- [ ] What they mean for the later tickets is written into those: a Save that doesn't load ends the plan for syncing with a PC, and one that writes to its inner number changes "keep both". Either goes back to the owner before 31 to 34 are built further
- [ ] The test Saves are gone from the game's folder and from the Shared save folder, and the owner's own have the SHA-1 they had before

**Care:** The game may write to the inner number, so the copy used for the second fact must have one that is free on the Nova. The Steam Save `ff13-03.dat` calls itself "Save Data 04", and the Nova has 00 to 02. Put it there under a number above 03. The automatic Sync stays off.
