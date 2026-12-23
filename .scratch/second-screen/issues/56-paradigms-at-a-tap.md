# 56: Paradigms at a tap

**What to build:** The battle page shows the Player's paradigm deck, with the active one marked. One tap shifts to another.

**Stories:** 18 to 22, 45

**Blocked by:** 51 (The paradigm shift, tried out), 55 (The battle page with the party)

**Status:** ready-for-agent

**Ticket 51's answer is read first.** It says whether the shift goes by the game's function, by pressed buttons, or not at all. The items below are written for the first; in the other cases they are gone over before anything is built.

- [ ] The whole deck, up to as many as the game allows, in its order, each with its name and roles, large enough for a thumb
- [ ] The active one is marked from the game's own state, also after a shift by the controller, and never before the game has shifted
- [ ] A tap on another shifts at once, with no question, and with the game's own scene and sound. A tap on the active one does nothing
- [ ] While the game wouldn't allow a shift, all are greyed out and a tap does nothing
- [ ] A tap that can't be carried out within half a second is dropped, and so is one whose deck or battle has changed since. Nothing is tried again
- [ ] The call is made on the game's own thread, after the game's own conditions were looked at once more
- [ ] JVM tests: decks of none to eight, allowed and not, taps that come too late, the active one after a shift by controller. The hook's own test has an old action and another release
- [ ] On the Thor Max, with a copy of a later Save: twenty shifts in a row, by tap and by controller in turn, over several battles, with no wrong one and no crash; and the awkward moments of ticket 51
- [ ] **What it costs:** the battle page up against the Companion switched off, by the frames check there is, within what two runs without it differ by. The figures are in Comments
- [ ] The ledger has its rows. The owner gets a screenshot, and is asked to fight with it: that is theirs to judge

**Care:** The rules for test Saves, as in ticket 51.
