# 95: Quick Save in the Dock

**What to build:** The **Player** opens the **Dock** almost anywhere, picks one of ten slots, and saves or loads there and then. From ticket 93, whose features the owner took in whole on 2026-12-25.

**Blocked by:** None (can start immediately)

**Blocks:** 96 (Quick Save on a button and the second screen), 97 (Quick saves on the Saves page)

**Status:** ready-for-agent

- [ ] The Dock has "Quick save", with the ten slots: each says where it was made and when, or that it is empty
- [ ] Saving goes into the picked slot and keeps the slot's three saves before it; the Player can pick one of those four to load
- [ ] A load asks first, with what is lost by it: what was played since the last save
- [ ] The result is said in the game, in the Runtime's own words, also when it is refused (a cutscene, a conversation) or a copy is damaged
- [ ] The Game Over screen: a quick save can be loaded from the Dock there
- [ ] The page says that these are the device's alone: they never go to Steam, and save stations are still to be used
- [ ] In a game Built before this, the row says that a new Build is needed; nothing else changes there
- [ ] The App stops switching the Runtime's Quick Save off, and only then does its file come to be
- [ ] The glossary has the word for a quick save, apart from a **Save** and a **Backup**
- [ ] A hook test for asking, refusing and reading the slots; JVM tests for what the page says of each
- [ ] On the Nova with a test copy of a Save: saved and loaded in the field and in the menu, with a screenshot for the owner. A battle and the Game Over screen are the owner's to try (ticket 09)

**Found (2026-12-25, read in v0.0.44's Runtime; nothing of it tried)**

- The Runtime does the whole work. It offers calls to pick a slot, to ask for a save or a load at the next frame, and to describe a slot and its four copies
- A quick save in a battle is the moment before the battle. Upstream tried it in seven areas
- All of them are in one file of 15 MB beside the Saves, made whole at the first start with the feature on
- The App switches it off in the game's environment today, not in the options file, so no Player has a line to clean up
- Its toast for a damaged copy names "Rotation Index in F1", which the App doesn't have
