# 68: The starter list

**What to build:** The App brings a list of every shader combination known so far, and the **Runtime** compiles those of an area while it loads, so less pops in the first time. The Player can choose whether something that isn't ready pops in or makes the game wait.

**Stories:** 2 (as far as the list goes), 35, 42

**Blocked by:** None (can start immediately)

**Blocks:** 71 (Prepare now, on a Shaders page)

**Status:** ready-for-agent

**Order:** ahead of the metrics' and the second screen's tickets (the owner, 2026-12-23), after the Saves'.

- [ ] The lists of both handhelds, the App's and those of Upstream's own app, are put together without doubles into one starter list that comes with the App. It holds hashes and drawing settings alone: a look at its format says that nothing of the game's or Upstream's code is in it, and the check for forbidden files knows it
- [ ] The Runtime is given it as its second, read-only list, and says in its log how many it took. What the device learns goes on into its own list, as now
- [ ] A command puts new lists from handhelds into the starter list, so that each version of the App can bring more. The README says how
- [ ] The options have "Something that isn't ready": appears when it is (as now, the default), or the game waits, up to a tenth of a second for a frame. It takes effect at the next start, or at once if the Runtime allows it
- [ ] **The walk:** a fixed way through chapter 1 with a copy of a Save, with the device's own list and cache put aside. Without the starter list the device's list grows by some number, with it by nearly none. Both numbers are in Comments, and so is how it looks
- [ ] The same walk shows whether the combinations are ready before they are seen, or come too late although they were listed
- [ ] A shared log says how many combinations were known at the start and how many came new
- [ ] A list of another version of the Runtime's format is left out without harm
- [ ] JVM tests: lists put together, a broken record, another version, the option's lines. The ledger has its rows
- [ ] The device's own list and cache are back in place afterwards

**Care:** Putting the lists aside on a handheld means moving them, not deleting them: they are what the owner's play has collected.
