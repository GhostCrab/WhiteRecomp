# 34: The first real Sync, with the owner

**What to build:** Nothing new: the Sync runs for the first time against the real Steam Cloud, with the owner there and both sides copied before. It ends v1's ticket 20.

**Stories:** 70

**Blocked by:** 26 (PC Saves and moved Saves, tried on the Nova), 32 (Keep both), 33 (Steam on the Saves page)

**Blocks:** 44 (The first normal release)

**Status:** ready-for-human

- [ ] Before anything else, the agent copies the owner's Saves anew from Steam and from both handhelds to the owner's PC, outside the repo, and checks the copies by SHA-1
- [ ] The Saves page on the Thor Max lists Steam's four Saves and its own as they are, with the Conflict at 00
- [ ] The owner answers the Conflicts. Both sides then have what they chose, and what lost is among the Backups
- [ ] A Save from the PC is loaded on the handheld and played on from
- [ ] A Save made on the handheld is seen in the PC game afterwards
- [ ] A Save written during play is on Steam within a minute
- [ ] Played with Wi-Fi off, nothing is said, and the Sync happens once Wi-Fi is back
- [ ] The Nova then does the same with its three
- [ ] What Steam names the Saves and where it keeps them is noted in the touchpoints ledger, whose row has never been seen
- [ ] The owner decides whether the automatic Sync stays off for new Players from the start
