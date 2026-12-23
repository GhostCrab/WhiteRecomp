# 32: Keep both Saves of a Conflict

**What to build:** The question about a Conflict gets a third answer, "Keep both". Steam's Save keeps its number, this device's moves to a free one, and both are then on both sides.

**Stories:** 30

**Blocked by:** 26 (PC Saves and moved Saves, tried on the Nova), 31 (A Conflict is asked about)

**Blocks:** 34 (The first real Sync)

**Status:** ready-for-agent

- [ ] Ticket 26's answer is read first. If the game writes a moved Save to its inner number, playing on could overwrite the other one: then the owner decides before anything is built
- [ ] This device's Save gets the lowest number that is free here, on Steam and in the Shared save folder. The question says which name it will have in the game's list
- [ ] With no free number, the answer isn't offered
- [ ] Cut short after any step, the next Sync finishes it, with no second copy and nothing lost
- [ ] It counts, like the other answers, only for the two Saves that were shown
- [ ] Afterwards the two are ordinary Saves: no question about either until something changes
- [ ] JVM tests for each of these. On the Nova: the game lists and loads both

**From ticket 26:** nothing for the owner to decide here. Saving over a moved Save writes to the file it was loaded from, never to the inner number, so playing on from the moved one can't touch the other.

- The free number is looked for in 00 to 98. The game doesn't know 99
- The game's list goes by the name inside the file. So the moved Save shows there under its **old** name, the same as the one that kept the number, until the Player saves over it. "Which name it will have in the game's list" is therefore the old one at first: the question can only tell the two apart by chapter, play time and date, or say that the name follows with the next save
