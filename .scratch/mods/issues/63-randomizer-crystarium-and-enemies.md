# 63: The Randomizer: the Crystarium and enemies

**What to build:** The Player switches on the Randomizer, gets a seed or types one, and chooses among its first parts: those of the Crystarium and of the enemies. Their Saves are backed up before, and the automatic Sync pauses while it is on.

**Stories:** 22 (switch and seed), 24, 27 to 30

**Blocked by:** 28 (Backups the Player makes, names, restores and deletes), 31 (A Conflict is asked about), 61 (The Seventh Ark fixes)

**Blocks:** 64 (Randomizer: everything else)

**Status:** ready-for-agent

- [ ] A switch, the seed in eight characters (0 to 9, A to F) with New, Copy and typing one in, and a switch with its strengths for each of these parts: the four of the Crystarium, enemies' HP, Strength and Magic, stagger and chain, and the three of their resistances
- [ ] The same seed and choices always give the same game, and the one that Upstream's launcher makes
- [ ] What must not change doesn't: each character's first nodes and role levels, scripted enemies, a boss's immunity to Death
- [ ] Each change of the switch, the seed or a part first runs "Back up all", with the reason "before the Randomizer". If that fails, nothing changes and the page says so. Several changes in one visit to the page make one Backup
- [ ] While it is on, the automatic Sync pauses, Play asks about no Conflict, and the Saves page says why. "Sync now", "Send to Steam" and "Get from Steam" work, once they are there, and say what they are about to do
- [ ] The page says to begin a new game with it. When the changed set can't be made, Play says that the present Saves may belong to the randomized game, and asks
- [ ] It works together with a translation pack and the Seventh Ark fixes
- [ ] **Against Upstream's launcher on the owner's PC:** each part alone and all of them together, with three seeds, every changed table the same byte for byte once unpacked
- [ ] JVM tests on made-up tables for each part, the seed's writing, and Backups and Sync around it
- [ ] On a handheld: a new game that begins, and an enemy or a node that is as the PC module says. The ledger has its rows

**Care:** Trying it must not save over the owner's Saves. The automatic Sync stays off on both handhelds.
