# 56: Paradigms at a tap

**What to build:** The battle page shows the Player's paradigm deck, with the active one marked. One tap shifts to another.

**Stories:** 18 to 22, 45

**Blocked by:** 51 (The paradigm shift, tried out), 55 (The battle page with the party)

**Status:** ready-for-agent

## Ticket 51's answer: by the game's function (2026-12-23)

The items below stand as written. Proved on the Thor Max; ticket 51's Comments have each awkward moment.

**Where it runs.** Once a frame on the game's thread: `-Wl,--wrap=xrc_translation_of` hands Upstream's override of 00e8b910 our function, which calls the original and then, when the return address is 00e8a657, does ours. The whole XCtx is saved before and put back after. Prototype: `whiterecomp-android/game-hooks/paradigm51.c` on branch `ticket-51-prototype`.

**The pinned release** is told by data, since guest memory has no code: the bytes at 010a4b50 are `C:\project\tredi-white\white\src\app\common\battle\BattleMain.cpp` with its NUL.

**Reading** (plain reads, every pointer checked):

- In a battle: `xrc_gui_battle_up()`. Manager and deck pointers stay set after a battle, so they don't tell
- Manager M = [027fd20c]; battle B = [028337b4]; deck D = B+d78
- Active entry D+3c, count D+40 (1 to 8), entry i's role in place s at D+44+c x i+4 x s: 0 SEN, 1 COM, 2 RAV, 3 SYN, 4 SAB, 5 MED, -1 none
- Names (calls, so on the game's thread, once per entry and then cached: the second leaks a few bytes): 0090a130(buf16, r0, r1, r2) puts "$opt_.." into buf, then 008f6dc0(buf) with ecx = [02826a4c] returns the text
- Members (calls): 004aa0e0(it, 0, 4), then 004aa390(it, 0), with ecx = it, a 32-byte guest block; the unit is at it+8 until it is no pointer. HP unit+290, max +6c8; side = (int)(u32 at +270 << 16) >> 28: 0 party, 1 enemy, 3 Eidolon; place = (int)(u32 at +270 << 24) >> 28. Place 0 to 2 is the index into an entry's roles and into the party's battle members

**Allowed to shift** only when all of these hold, looked at again right before the call:

1. The release check passed, the battle HUD is up, M and B are pointers
2. 0 <= index < count, and index isn't the active entry (the game would play the whole scene again)
3. Flag 0f clear: u32 at M+38, bit 15 (seen standing in gestalt mode)
4. Flags 34 and 4b clear: M+3c bit 20 and M+40 bit 11 (the function itself refuses these; never seen standing)
5. The game isn't paused: M+3c bit 8 clear. **The function doesn't refuse this.** Seen once; look at it again in this ticket's check
6. The deck and the battle are the ones the tap was made on, and the tap is at most 0.5 s old by the wall clock: a game held by the Dock runs no frames, so a queued tap would wait through the pause

**The call:** `xrc_call_guest(ctx, 0x004e38d0, 1, &index)` with ctx->ecx = M. The prototype first wrote the index at M+4dc itself, as the game's message handler 004c5f10 does. **We don't:** the owner's rule is that only the game's own functions write to the game's data. Try the call without that write first (untried in ticket 51). If the shift then isn't whole, have the game's handler do both, with its message built in memory of our own; if that doesn't hold up either, stop and write down what was seen. It returns 1, or 0 when refused. D+3c holds the new index at once, so the active mark follows the game's own state.

**Greyed out** while 3, 4 or 5 doesn't hold. Nothing else was found that the game refuses: a shift, an attack, an Eidolon, its summoning and the battle's opening all take one.

**Still to see in this ticket's check:** a member down while the battle goes on, a tutorial, the pause once more.

**To a test battle** (Thor Max, one command each, nobody looking; proved 2026-12-23): push the copy of `steam/ff13-01.dat` (chapter 7, Estheim residence) to the Shared save folder as `ff13-12.dat`, `adb shell touch` it (the newest comes first in the game's list; push keeps the PC's time), then from `whiterecomp-android/`:

    device-checks/play.sh start:XRC_BOOST_SPEED=1.5 load:12 fight

`load:12` refuses when another Save is the newest. `fight` walks `stick:-70,-70,1.5 stick:0,-100,1.5` into the soldiers in front, then L1, D-pad down 5, A: paradigm "Solidarity" (COM, SEN, MED). Lightning is not commanded, so nobody does damage and the battle stands; the other five paradigms of the deck attack. Afterwards: `play.sh quit`, remove `ff13-12.dat` from both folders by name, and put the achievements file back. The save station in that room answers to A.

**How long it takes:** by hand, press by press with screenshots, about 95 s from the App's start to the field. By `start` and `load`, about 31 s: `start` 5 s (to the game taking input), logos and movie to the title about 11 s (Start skips), title to the list 1.5 s, list to "Data loaded" and the chapter page 3 s, the game's loading 7 s, fade to the field 3 s; `fight` 13 s more. At game speed 8x from title to field was 10 s instead of 14: not used, since it would have to be switched back by a tap on the second screen. The Nova's `load` is unchanged and was not run.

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
