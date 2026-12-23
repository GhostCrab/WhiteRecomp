# 51: The paradigm shift, tried out

**What to build:** Nothing that stays: a throwaway trial on the Thor Max. Can a hook of ours read the paradigm deck in a battle and shift straight to a chosen one by the game's own function, and what happens at awkward moments?

**Stories:** 44

**Blocked by:** 26 (PC Saves and moved Saves, tried on the Nova): it needs a Save from after chapter 3 that loads on a handheld

**Blocks:** 56 (Paradigms at a tap)

**Status:** ready-for-agent

**The owner starts it,** by naming this ticket or by running `/implement-spec` on this spec (their word, 2026-12-23). It isn't begun from any other conversation.

- [ ] In a battle, the log shows the deck's count, the active entry, each entry's roles and its name in the game's language, and they are what the game's own list shows
- [ ] A call of the game's function with another entry's number shifts to it, with the usual scene and sound, or what happened instead
- [ ] Afterwards the game's list, its display and the snapshot agree, and shifting by the controller works as before
- [ ] What happens in each of these, one line each: during a shift, during an attack, two calls in a row, the number of the active one, a member down, an Eidolon in the battle, a tutorial if one can be reached. And when the two flags stand that make the function refuse
- [ ] If the function doesn't hold up, the same is tried by pressing the buttons for the Player
- [ ] The answer is in Comments and in ticket 56: shift by the function, by buttons, or not at all. "Not at all" goes to the owner before 56 is begun
- [ ] The trial's code is on a branch of its own, marked as a prototype and named here. Nothing of it is on `main`
- [ ] Afterwards the Thor Max has the App and the game library of `main` again, the test Save is gone from the game's folder and the Shared save folder, and the owner's Saves have the SHA-1 they had before

**Care:** A copy of a Steam Save only, under a number nobody uses, the automatic Sync off, and no saving in the game: ticket 26 says which file the game would write.

**From ticket 26:** a Steam Save from chapter 8 loads and plays on a handheld. If the game does save, it writes to the file it was loaded from.
