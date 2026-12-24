# 56: Paradigms at a tap

**What to build:** The battle page shows the Player's paradigm deck, with the active one marked. One tap shifts to another.

**Stories:** 18 to 22, 45

**Blocked by:** 51 (The paradigm shift, tried out), 55 (The battle page with the party)

**Status:** resolved (a member down and a tutorial were not seen in a game)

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

**The call:** `004be3d0(index)`, the game's own post of a shift, not 004e38d0 (changed while building; why is in Comments). The game's handler then writes manager+4dc and calls 004e38d0, so we write nothing. The mark follows D+3c when the game has shifted, a frame or so later.

**Greyed out** while 3, 4 or 5 doesn't hold. Nothing else was found that the game refuses: a shift, an attack, an Eidolon, its summoning and the battle's opening all take one.

**Still to see in this ticket's check:** a member down while the battle goes on, a tutorial, the pause once more.

**To a test battle** (Thor Max, one command each, nobody looking; proved 2026-12-23): push the copy of `steam/ff13-01.dat` (chapter 7, Estheim residence) to the Shared save folder as `ff13-12.dat`, `adb shell touch` it (the newest comes first in the game's list; push keeps the PC's time), then from `whiterecomp-android/`:

    device-checks/play.sh start:XRC_BOOST_SPEED=1.5 load:12 fight

`load:12` refuses when another Save is the newest. `fight` walks `stick:-70,-70,1.5 stick:0,-100,1.5` into the soldiers in front, then L1, D-pad down 5, A: paradigm "Solidarity" (COM, SEN, MED). Lightning is not commanded, so nobody does damage and the battle stands; the other five paradigms of the deck attack. Afterwards: `play.sh quit`, remove `ff13-12.dat` from both folders by name, and put the achievements file back. The save station in that room answers to A.

**How long it takes:** by hand, press by press with screenshots, about 95 s from the App's start to the field. By `start` and `load`, about 31 s: `start` 5 s (to the game taking input), logos and movie to the title about 11 s (Start skips), title to the list 1.5 s, list to "Data loaded" and the chapter page 3 s, the game's loading 7 s, fade to the field 3 s; `fight` 13 s more. At game speed 8x from title to field was 10 s instead of 14: not used, since it would have to be switched back by a tap on the second screen. The Nova's `load` is unchanged and was not run.

**Ticket 51's answer is read first.** It says whether the shift goes by the game's function, by pressed buttons, or not at all. The items below are written for the first; in the other cases they are gone over before anything is built.

- [x] The whole deck, up to as many as the game allows, in its order, each with its name and roles, large enough for a thumb (Thor Max 2026-12-24: all six of the chapter 7 deck, in the order and with the names and roles of the game's list; seven and eight on made-up pictures alone)
- [x] The active one is marked from the game's own state, also after a shift by the controller, and never before the game has shifted (Thor Max: after every shift by tap and by controller the mark was on the entry the game had)
- [x] A tap on another shifts at once, with no question, and with the game's own scene and sound. A tap on the active one does nothing (Thor Max: at once, with the game's scene and banner; a tap on the active one did nothing. The sound: the owner's hands-on test, 2026-12-24)
- [x] While the game wouldn't allow a shift, all are greyed out and a tap does nothing (Thor Max: greyed and no shift under the game's pause, in gestalt mode and under the Dock's Pause; under the Companion's Pause the page says that the game is paused. A time-stop technique: unseen)
- [x] A tap that can't be carried out within half a second is dropped, and so is one whose deck or battle has changed since. Nothing is tried again (hook test cases `shift_late`, `shift_deck`, `shift_battle`, JVM `aTapThatComesTooLateIsDropped`; not seen in a game)
- [x] The call is made on the game's own thread, after the game's own conditions were looked at once more (at the once-a-frame point; hook test cases `shift`, `shift_refused`; not seen in a game)
- [x] JVM tests: decks of none to eight, allowed and not, taps that come too late, the active one after a shift by controller. The hook's own test has an old action and another release (`BattlePageTest`; `game_state_hook_test.c`: `shift_late`, `shift_release`)
- [x] On the Thor Max, with a copy of a later Save: twenty shifts in a row, by tap and by controller in turn, over several battles, with no wrong one and no crash; and the awkward moments of ticket 51 (2026-12-24, see Comments; a member down and a tutorial are unseen)
- [x] **What it costs:** the battle page up against the Companion switched off, by the frames check there is, within what two runs without it differ by. The figures are in Comments (Thor Max, 2026-12-24)
- [x] The ledger has its rows. The owner gets a screenshot, and is asked to fight with it: that is theirs to judge (ledger row and screenshots are there; the owner fought with it on 2026-12-24)

**Care:** The rules for test Saves, as in ticket 51.

## Comments

### 2026-12-23: the logic, with a plain look

The ticket stays open: nothing of it has been seen in a game, on a second screen, or as a picture.

**Built**

- Hook `game-hooks/game_state.c`: the battle's lines now have the deck (`deck`, `paradigm`), and the App's `companionShift` puts a shift in a queue of one that the frame's point empties. It looks at everything again and asks the game for the shift (004be3d0), or drops the tap and logs why. "Allowed" in the picture and before the call is one function, `shift_allowed`.
- "The same battle" is the number of times the battle's display has come up, with the leader's handle (manager+14c). "The same deck" is a hash of its count and roles.
- Core `BattlePage`: the deck, the active mark from the game, `tap`. `GameState.Deck`.
- App `BattlePageView`: the deck in two columns left of the members, built again only when its entries change; more than six have their names on one line. `GameActivity.shiftParadigm`. The debug preview takes `--ei deck 0..8` and `--ez refused true`, and shifts its made-up deck at a tap.
- Seam 1 `BattlePageTest`, seam 2 `game-state-check.sh --hook` (23 cases, all passed on the Nova, 2026-12-23). `:app:assembleDebug -PtestApp` builds.

**How the shift is asked, and why not by 004e38d0** (read in the translated code; unseen in the game)

- Manager+4dc is written by the game's handler 004c5f10 for its message 10 and read again for its message 12, which shifts to the stored entry without looking at flags 34 and 4b. A call of 004e38d0 past the handler would leave an old entry there for message 12 to go back to.
- The game has a function that posts message 10: 004be3d0(entry), called by its GUI (00c13c90). The hook calls that. The game builds the message in its own pool, its pump runs the handler a frame or so later, and the handler writes +4dc and calls 004e38d0. We build no message and write nothing. (Calling the handler with a block of ours was not an option: it frees the message into the game's pool.)
- Message 12: 004be4f0 posts it and has no direct caller in the translated code; some posts take their id from data. With +4dc kept by the game, it shifts to the entry that is already active.
- Not greyed for flag 6 (manager+38 bit 6), without which the post returns 0: it was never looked at in the game. The log then says "the game took no message".

**Try on the Thor Max** (a new Build is needed; `adb logcat -s whiterecomp` running beside it)

1. Load the copy of the later Save and walk into a fight. The Battle page has the whole deck in the order of the game's list, names and roles as there, the active one marked.
2. Tap another: the game's scene, banner and sound; the game's HUD shows the new roles; the mark moves; the members' roles follow. The log has "shift from A to B ... posted to the game".
3. Tap the active one: nothing, no log line.
4. Twenty shifts over several battles, by tap and by the controller in turn. After each, wait out the next ATB action or two: no shift back by itself. Do the game's list and its quick shift start from the right entry afterwards?
5. Press Start: the deck greys within a tick, a tap does nothing. Resume: it comes back, and no shift follows the dropped tap.
6. Gestalt mode: greyed. Summoning an Eidolon, the battle's opening, during an attack, two quick taps: the last one stands.
7. A time-stop technique if one is at hand: greyed. After it ends, watch for a shift by itself.
8. A member down while the battle goes on: the shift still works. A tutorial, if one is reached: look at what the page does.
9. Open the Dock in a battle, close it, tap: it shifts. Tap, then open the Dock at once: no shift later than half a second after.
10. Retry from the pause menu, then tap at once: the new battle's deck, no stale shift. Win, and check the next battle with the same deck.
11. No "another battle" or "another deck" drop in the log for a plain tap: either would mean that the battle's sign moves within a battle (summon scenes, tutorials).

**Release notes**: no new permission, Upstream release, kit, storage or endpoint. A new Build is needed for the deck; without it the page is as before, without one. A bad address fails closed: no deck, or a dropped tap.

**Open decisions (owner)**

- The words "Paradigm 1", ... where the game gives no name.
- Roles in the deck are the short words (SEN, COM, ...), in their colors; the members' cards have the game's words.

**Decided without asking**

- The queue holds one shift: of two taps before the game's thread gets there, the last alone is called.
- A tap's time is when the finger left the card, by Android's uptime, which is the clock the hook reads.
- The deck shows once a member in the battle has a level in their present role, the same sign as for the roles on the cards: before paradigms there is none. Unseen before chapter 3.
- A deck with a role number that is none of the six, or a count outside 1 to 8, is not shown.
- Eight entries fill four rows; one to six have three rows.

### 2026-12-23: the look

Judged on made-up pictures at 1240x1080 from the Nova's preview (`56-look-*.png`), with a tap on a paradigm there; not seen on the Thor Max, nor in a fight.

- **A paradigm is three colored blocks under its name,** the leader's first, each in the same place on every card. The active one's blocks are full with dark words, on the blue ground with the strong ice blue edge; the others' are colored words on a faint ground.
- **One to three paradigms** have a row each, as wide as the deck; four to six two columns of three; seven and eight four rows, 78 high.
- **Names** are on one line on every deck, narrower down to 80 % and then with "…" (a German name of 30 letters is cut).
- **Greyed out** goes slowly: the deck pales 0.2 s after the game stops allowing a shift, over a quarter of a second, and comes back in 0.12 s. In a recording of the preview a moment of 0.15 s isn't seen at all, one of a second as one soft change. The tap goes by the game's word at once, so within those 0.2 s a tap does nothing though the deck still looks lit.
- **The roles' colors are the game's own now** for all six, read from the battle display in ticket 51's pictures: Sentinel yellow, Commando red, Ravager blue, Synergist violet, Saboteur silver, Medic green, a little stronger. Before, Saboteur was pink. The party page has them too.
- The deck and the members are still built apart; a shift only colors the cards anew, so a finger on one isn't lost.

**Open decisions (owner)**: the short words on the blocks are English in every language (SEN, COM, ...), as before.

### 2026-12-24: after the review

- While the game is held the deck is greyed and a tap queues nothing (JVM `BattlePageTest`; unseen in a game).
- `display-cost.sh companion` asks both save folders for the test copy's name and removes only what it put there, and its presses in the Dock wait for the log to say that it is open (both against stand-ins for adb and logcat on the PC; not run on the Thor Max).

### 2026-12-24: tried on the Thor Max

A Build of `second-screen-integration` (last c2b4c4b), the chapter 7 copy as `ff13-12.dat`, game speed 1.5x. **No shift by tap went wrong, none came back by itself, the game never refused the message ("took no message": no line), no crash.**

- 39 shifts by tap, each posted 3 to 33 ms after the finger left, and the game had that entry within about 0.1 s. With the controller in turn: twenty in a row without a wrong one, over two battles, and more before and after.
- **Awkward moments:** the battle's opening, during a shift, during attacks, two quick taps (the last stands), a tap with the Dock opened at once after it: whole. An Eidolon summoned (Odin): a tap during the summoning and one beside Odin shifted; one during the transformation into gestalt mode was taken too; in gestalt mode all greyed and a tap did nothing. The game's pause and the Dock's Pause: greyed, nothing on resume. Retry goes back to the field before the fight; the next battle with the same deck took a tap at once. A member down and a tutorial: unseen.
- **Flag 6** (manager+38 bit 6) stood in every moment looked at, so `shift_allowed` doesn't take it in.
- The Dock open without its Pause holds nothing: the battle goes on and a tap shifts.
- After the review's fixes: under the Companion's Pause the Battle and Party tabs say "The game is paused." with the white block in the bar, under the Dock's Pause the deck is greyed (Party: the sentence), and resuming brings nothing late.
- How it was seen: a line in the log on each change of the deck's active entry, "allowed" and flag 6, in a Build of the worktree alone. It is not in the code, and the last Build on the Thor Max is without it.
- The check scripts on the Thor Max: `play.sh load` says "the field doesn't come up" in this dark room although it has (two of three tries), and `fight` sometimes ends on another paradigm than Solidarity (a D-pad press lost). A D-pad press held 0.15 s steps the paradigm list twice; 0.04 s steps it once.
- Unseen: the sound; a dropped tap inside the game (every refusal here was the page's greying, so the hook's own "dropped" never ran in a game: its test has those).
- Screenshots: `56-thor-battle-page`, `56-thor-shift-beside-main`, `56-thor-gestalt-greyed`, `56-thor-held-by-dock`, and `56-thor-deck-beside-game-list` (with the look before the redesign).

### 2026-12-24: what it costs in frames

`display-cost.sh companion` on the Thor Max, final code (c2b4c4b), once: a standing battle of chapter 7 at 4608x2592, where the graphics chip is at 99 %, speed 1.5x, stretches of 20 s in turn within one game, the battle page with a deck of six up, or the Companion hidden by the Dock.

| Stretch | Without it | With it |
|---|---|---|
| 1 | 50.82 fps | 49.20 fps |
| 2 | 48.75 fps | 48.93 fps |
| 3 | 47.97 fps | 48.27 fps |

- The Companion has 0.38 fps less on average, and the stretches without it differ by 2.86 among themselves: no cost that this can tell. The battle's own effects move the figure by a frame or two, so a cost below about 1 fps would not be seen.
- The App's threads in the game's process take 8.7 % of one core with it, 0.2 % without.

### 2026-12-24: open decisions settled

- **Loading a Save for a check** (the owner, watching the Thor: too many pauses, "could probably be 3x faster"): new work, done in `play.sh load`, which now knows the Thor Max: 31 s from the App to the field, 95 before.
- The words and looks listed above stay as built until the owner says otherwise.

### 2026-12-24: the owner's hands-on test

"hands on test all work" (the owner, on the Thor Max), to the four things they were asked to try: a fight with shifts by tap and their sound, the sound under Pause, the dimming in the dark, the metrics at arm's length. So the shift by tap is quick enough and sounds as it should.
