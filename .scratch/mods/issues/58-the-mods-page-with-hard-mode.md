# 58: The Mods page, with Hard Mode

**What to build:** Settings gets a page for **Mods**. Its first one needs no files: the Player chooses what HARD on the game's title changes, with ready-made choices or one by one.

**Stories:** 1, 2, 12, 13, 19 to 21

**Blocked by:** None (can start immediately)

**Blocks:** 59 (Better Button Icons), 61 (Seventh Ark fixes)

**Status:** ready-for-agent

- [ ] The Mods page is in Settings, with a row for Hard Mode that says in a sentence what it does. Rows for later Mods come with their tickets
- [ ] The seven changes of Upstream's launcher with their strengths, and its ready-made choices (Harder Normal, Easy Hard, Hard, Everything). Changing one by hand shows Custom
- [ ] Untouched, it shows "Hard", which is what the **Runtime** does without any setting, and nothing is written. All changes off isn't offered as a choice of its own, since the Runtime takes that for "Hard"
- [ ] The page says that HARD is picked with a new game on the title, that such a game's Saves stay HARD, and that changes count from the next start of the game
- [ ] On a handheld: HARD is on the title, a new game begins with it, and the game's log or its numbers show the chosen changes
- [ ] A core module knows the Mods, whether each is ready and on, and what it needs; later ones are added there
- [ ] The options' note that Hard Mode needs files made on a PC is corrected; the ledger has its row
- [ ] JVM tests: the ready-made choices, the line written and read back, an unknown value
- [ ] The page works by controller and by touch. The owner gets a screenshot

**Care:** Trying a new game on a handheld must not save over the owner's Saves.
