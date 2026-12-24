# 51: The paradigm shift, tried out

**What to build:** Nothing that stays: a throwaway trial on the Thor Max. Can a hook of ours read the paradigm deck in a battle and shift straight to a chosen one by the game's own function, and what happens at awkward moments?

**Stories:** 44

**Blocked by:** 26 (PC Saves and moved Saves, tried on the Nova): it needs a Save from after chapter 3 that loads on a handheld

**Blocks:** 56 (Paradigms at a tap)

**Status:** resolved (what a member alone down and a tutorial do is unseen, and goes into ticket 56's check on the Thor Max)

**The owner starts it,** by naming this ticket or by running `/implement-spec` on this spec (their word, 2026-12-23). It isn't begun from any other conversation.

- [x] In a battle, the log shows the deck's count, the active entry, each entry's roles and its name in the game's language, and they are what the game's own list shows. Proved on the Thor Max: all six of a chapter 7 deck
- [x] A call of the game's function with another entry's number shifts to it, with the usual scene and sound, or what happened instead. Proved by screenshots: the scene, the banner with the name, the new roles. Sound: not checked, the owner's to hear
- [x] Afterwards the game's list, its display and the snapshot agree, and shifting by the controller works as before. Proved: a controller shift after shifts by the hook
- [ ] What happens in each of these, one line each: during a shift, during an attack, two calls in a row, the number of the active one, a member down, an Eidolon in the battle, a tutorial if one can be reached. And when the two flags stand that make the function refuse. All in Comments but two: a member down while the battle goes on, and a tutorial (none reached)
- [x] If the function doesn't hold up, the same is tried by pressing the buttons for the Player. It holds up: buttons not tried
- [x] The answer is in Comments and in ticket 56: shift by the function, by buttons, or not at all. "Not at all" goes to the owner before 56 is begun
- [x] The trial's code is on a branch of its own, marked as a prototype and named here. Nothing of it is on `main`. Branch `ticket-51-prototype`, commit 9ec46b4
- [x] Afterwards the Thor Max has the App and the game library of `main` again, the test Save is gone from the game's folder and the Shared save folder, and the owner's Saves have the SHA-1 they had before. Proved: the library's SHA-256 as before, the APK never touched, the copies 12 to 15 removed by name from both folders, `saves-state.sh compare`: "as it was"

**Care:** A copy of a Steam Save only, under a number nobody uses, the automatic Sync off, and no saving in the game: ticket 26 says which file the game would write.

**From ticket 26:** a Steam Save from chapter 8 loads and plays on a handheld. If the game does save, it writes to the file it was loaded from.

## Comments

### 2026-12-23: the trial on the Thor Max

**Answer: shift by the game's function.** 004e38d0 on the battle manager, called once a frame's worth of checks allow it, shifts with the game's own scene, banner and HUD, and shifting by the controller works as before. No crash in the trial. The exact sequence is at the top of ticket 56.

**How it was tried:** a chapter 7 Save (Palumpolum, the Estheim residence; three members, six paradigms), with the hook on branch `ticket-51-prototype`. The owner walked the game there with their own Save of that place; nothing was saved. Every call returned 1 but the last one below.

**The awkward moments**

| Moment | What happened |
|---|---|
| During a shift (40 frames after another) | Accepted; the last one stands, one list and HUD agree |
| During an attack | Accepted at once; the attack being carried out is cut, the queue starts over |
| Two calls in the same frame | Both return 1; the second stands, one scene |
| The number of the active one | Accepted, with the whole scene again: the Companion has to drop it itself |
| While the game's own paradigm list is open | Accepted; the list closes |
| During the battle's opening camera | Accepted |
| While the game is paused (Start) | **Accepted, though the game is paused:** the active entry changes at once, the scene plays after Resume. The Companion has to refuse this itself |
| A member down, the battle going on | Unseen |
| A member at 27 HP | Accepted |
| Game over, the results screen | Not called: the battle HUD is down, though manager and deck pointers stay |
| While an Eidolon is summoned | Accepted (the summon menu closes when a shift comes before it is confirmed) |
| An Eidolon beside the leader | Accepted |
| An Eidolon's transformation into gestalt mode | Accepted |
| Gestalt mode | **Flag 0f stands** and the game shows no paradigm shift: not called, as the game's own message handler does |
| A tutorial | None reached |

**The flags that refuse.** 004e38d0 returns 0 for two: flag 34 (manager+3c bit 20), silently, and flag 4b (manager+40 bit 11), with an assert whose text is "a paradigm change during a time-stop technique was ignored". Neither stood at any moment of the trial, so what 34 stands for is unknown; 34 is not the Start pause, which left it clear. 4b is set from a unit's flag 71 (read in code, not seen). A third, flag 0f (manager+38 bit 15), is checked by the game's message handler before the call, not by the function: it stood in gestalt mode.

**What the reading proved** (deck, units, HP, names, CP, gil, play time, records) is what tickets 54 and 55 build on; ticket 56's section below has the battle's part. For the party page:

- Progress block G = [0282b230]: gil +2578, Crystarium stage +258c, play time +2580 in 1/300000 s and wider than 32 bits (the menu's 15:55:54 is the low word plus 4 x 2^32; read it as 64 bits and compare with the menu, the high word's address wasn't read)
- Party: block = G+3c+1fc x [G+bc0]; members at block+2c (6 numbers), battle members at block+44 (3), -1 for none
- Records: G+8be0+n x f30. Lightning 13, Snow 16, Sazh 14, Fang 9, Vanille 17, Hope 11 (their spec id at [[record+db0]+40] is pc000 to pc005). CP +c80, CP earned +c84 (both rose by 160 after a battle), max HP at +db8. Role levels +c40, equipment +d88 (8 item numbers, ffffffff none): read, not compared with menus
- **Not as the research has it:** +c6c bit 0 is set on enemies' and guests' records too, so it doesn't say who is in the party. The saved deck's count is not at block+78. The image's code isn't in guest memory (it reads as zeros), so the pinned release can't be told by a function's bytes
- No name of a character or an item as text was found: unseen

**The hook point ticket 54 needs:** `-Wl,--wrap=xrc_translation_of`; when Upstream's override asks for 00e8b910, hand back our function, which calls the original and, where the return address is 00e8a657 (the main loop's logic call, once a frame), does ours. Save the whole XCtx first and put it back after. It also runs while the game's own pause is up. The same flag goes into `game_build.sh` and `BuildPlanner.java`.

**Decided without asking:** the trial wrote one word of the game's memory, the pending entry at manager+4dc, as the game's message handler does just before it calls the function; a shift by controller was seen to leave its entry there. The call without that write was not tried.

**Seen beyond the ticket:** none.

**Release notes:** nothing; the code is a prototype and stays off `main`.
