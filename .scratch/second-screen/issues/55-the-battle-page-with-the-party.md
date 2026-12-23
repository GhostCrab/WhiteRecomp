# 55: The battle page with the party

**What to build:** When a battle begins, the Companion changes to a battle page with each member's HP and role, and back when it ends. Any page can be pinned.

**Stories:** 12 to 14, 23 to 25

**Blocked by:** 54 (The party page, read from the running game)

**Blocks:** 56 (Paradigms at a tap)

**Status:** ready-for-agent

- [ ] The battle page is up within half a second of the battle's display, and gives way to the party page when that is gone
- [ ] Each member has their name, HP as a number and a bar, highest HP, and present role once the game has roles. The numbers are those of the game's display
- [ ] Below a third the HP changes its color; a member at 0 is marked as down
- [ ] The members are the ones in this battle, guests included, also after a change of the party
- [ ] A pinned page stays through battles and is kept for the next game. A page picked by hand in a battle stays until that battle ends
- [ ] Before the game has paradigms, there is the party alone and no empty place for them
- [ ] Reading the units keeps to the hook's rules from ticket 54, and stops at once when the battle does
- [ ] JVM tests: a battle's beginning and end, the pin, a page picked by hand, HP at its limits, one to three members
- [ ] Tried on the Thor Max in a battle, with Retry, and with the game left by Home in the middle. The ledger has its rows. The owner gets a screenshot
