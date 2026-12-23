# 50: A button that steps through the levels

**What to build:** A new **Operation** on the Buttons page, "Metrics on screen", that the Player can give to a button. Each press goes one on: off, Minimal, Normal, Full, off.

**Stories:** 24 to 26, 36 (the button's part)

**Blocked by:** 46 (The levels Normal and Full)

**Status:** ready-for-agent

- [ ] The Buttons page has the Operation in a group of the App's own, with no button at first. It can go on any button, the handhelds' extra ones too
- [ ] A press changes the display at once, in the style, place and size picked. One press is one step, however long it is held
- [ ] The new level is kept as if it was picked on the options page, which shows it
- [ ] From Custom, a press goes to off, and the next to Minimal. The Player's own items stay as they were, for when Custom is picked again
- [ ] A press while the Dock is open does nothing, and none is left over for the game when it closes
- [ ] With a game Built before this, the button does nothing, and Home says that the Build is out of date
- [ ] JVM tests for the steps from every level; the buttons' hook has its press in its own test, and the ledger its row
- [ ] Tried on the Nova with one of its two extra buttons
