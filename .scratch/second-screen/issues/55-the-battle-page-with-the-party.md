# 55: The battle page with the party

**What to build:** When a battle begins, the Companion changes to a battle page with each member's HP and role, and back when it ends. Any page can be pinned.

**Stories:** 12 to 14, 23 to 25

**Blocked by:** 54 (The party page, read from the running game)

**Blocks:** 56 (Paradigms at a tap)

**Status:** resolved (a member down, a guest and a game before paradigms are the owner's to see in play)

- [x] The battle page is up within half a second of the battle's display, and gives way to the party page when that is gone (Thor Max, 2026-12-24: two screen recordings started together: the page changed in the flash that opens the encounter, before the battle display had faded in; the Party page was up on the results screen)
- [x] Each member has their name, HP as a number and a bar, highest HP, and present role once the game has roles. The numbers are those of the game's display (Thor Max, 2026-12-24: names, HP, highest HP and roles against the game's display, also after a shift by controller and as HP fell)
- [ ] Below a third the HP changes its color; a member at 0 is marked as down (Thor Max, 2026-12-24: low seen (235 of 825, yellow, "Low"); a member down was not reached, JVM and hook tests alone)
- [ ] The members are the ones in this battle, guests included, also after a change of the party (Thor Max, 2026-12-24: three, and with Odin summoned the leader alone without a card for him; a guest and a changed party in battle were not reached)
- [x] A pinned page stays through battles and is kept for the next game. A page picked by hand in a battle stays until that battle ends (JVM `CompanionTest`, the cases under "battles and the pin", `OptionsTableTest` for the line in `ff13.cfg`; seen on the Thor Max, 2026-12-24: Metrics pinned stayed through a battle and was pinned in the next game; a tab picked in a battle stayed)
- [ ] Before the game has paradigms, there is the party alone and no empty place for them (the Saves at hand are of chapter 7 and 8: JVM and hook tests alone)
- [x] Reading the units keeps to the hook's rules from ticket 54, and stops at once when the battle does (Thor Max, 2026-12-24: Retry put the Party page up within a second, the next battle showed its own numbers)
- [x] JVM tests: a battle's beginning and end, the pin, a page picked by hand, HP at its limits, one to three members (`CompanionTest`, `BattlePageTest`)
- [x] Tried on the Thor Max in a battle, with Retry, and with the game left by Home in the middle. The ledger has its rows. The owner gets a screenshot (Thor Max, 2026-12-24: battle, Retry, Home in the middle and back; `55-thor-battle.png`, `55-thor-low-hp.png`, `55-thor-eidolon.png`, `55-thor-pin-kept.png`)

## Comments

### 2026-12-23: the logic, with a plain look

The ticket stays open: nothing of it has been seen in a battle or on a second screen.

**Built**

- Hook `game-hooks/game_state.c`: a second ask (`companionFight`) with the battle's lines (the Player's side: place, HP, highest HP, present role, name), apart from the party page's; `companionBattle`, the Runtime's sign that a battle is on, which reads nothing. Seam 2: `game_state_hook_test.c`, five new cases; all 14 passed on the Nova (2026-12-23).
- Core `BattlePage` (what the page shows; low below a third, down at 0), `GameState.units`, `Companion` (which page is up, the pin), `OptionsTable.companionPin` (the line `WHITERECOMP_COMPANION_PIN` of `ff13.cfg`). Seam 1: `BattlePageTest`, `CompanionTest`, `OptionsTableTest`.
- App `BattlePageView`, the pin at the end of the tabs, the debug preview (`--ez battle true`, `down`, `early`, `pinned`). No picture was taken of it: the Nova was with another agent.

**For ticket 56**

- The deck's lines go behind the units in `battle_lines` (deck `[028337b4]+d78`; its count and active entry are already read in `unit_line`); names need 0090a130, cached by `name_at`.
- `BattlePageView.update` has one row: the deck goes left of the members' column.
- The queue of taps belongs in `frame_update`, with `xrc_gui_battle_up()` looked at right before the call.

**Try on the Thor Max** (a new Build is needed)

1. Load the Save with many fights. In the field the Party page is up. Walk into a fight: within half a second the Battle page is up, also from the Actions and Metrics tabs.
2. Names, HP and highest HP against the game's display, the leader on top; the roles against the game's paradigm box. Shift by the controller: the roles follow.
3. Let a member fall below a third: yellow and "Low". At 0: red and "Down".
4. An Eidolon summoned: the page shows the leader alone, and no card for the Eidolon.
5. Watch for the page leaving in the middle of a battle (summon scenes, tutorials, the pause): the sign is the battle's HUD.
6. Win: the Party page is up on the results screen. In the next battle tap the Actions tab: it stays until that battle ends.
7. Pin Metrics, fight: Metrics stays. Quit and Play again: still pinned. Unpin.
8. Lose or Retry: the Battle page shows the new battle's numbers, nothing old. Home in the middle of a battle and back: the same.
9. `adb logcat -s whiterecomp` and `ff13.log`: no "not the pinned release", no crash.

**Release notes**: no new permission, Upstream release, kit or network endpoint. `ff13.cfg` may gain the line `WHITERECOMP_COMPANION_PIN`. A new Build is needed for the page; without it the page says so. A bad address fails closed: empty fields or an empty page.

**Open decisions (owner)**

- A tab tapped while a page is pinned moves the pin to that page.
- After a battle the Party page comes up, also when another page was up before it (the pin keeps one).
- Outside a battle the Battle tab says "No battle."
- The words: "Low", "Down", "Guest", "No battle.", "Pin", "Pinned".

**Decided without asking**

- An Eidolon has no card: the page is the party's and its guests'.
- A guest has a card with the name "Guest", behind the party, without a role. No name for one has been found in the game's memory; unseen whether guests are in the units' list at all.
- A role is shown only when the deck has 1 to 8 entries and the member has a level in that role. That a game before chapter 3 meets this is unseen: the Saves at hand are of chapters 7 and 8.
- A role stands without its level.
- A member whose HP can't be read keeps their card, without numbers and calm.
- Taking the pin off leaves the page up until a battle begins or ends.

### 2026-12-24: tried on the Thor Max

A Build of this branch, a chapter 7 battle. Nothing needed a fix. Summoning an Eidolon keeps the battle's display up: the page stayed. The game's pause keeps it up too. The pin is a line of `ff13.cfg`, so `play.sh quit`, which puts the device's own file back, takes away a pin made during its run.

### 2026-12-23: the look

Judged on made-up pictures at 1240x1080 from the Nova's preview (`55-look-*.png`); not seen on the Thor Max, nor in a fight.

- **Who needs help is a card, not a number.** Below a third: yellow edge, ground, number, bar and "Low". Down: the whole card full red with "Down" in place of the number, the only full red on the Companion.
- **HP** is the largest thing on a card (28, the highest beside it in 16), so six digits and "Low" fit on one line beside the deck. The role is the game's word in its color.
- **Before paradigms** the party has the whole page: name and HP on one line over a bar as wide as the page, for one, two, three or four members, larger the fewer they are.
- **Beside the deck** one or two members have cards of the size of three, so that a card stays where it is when an Eidolon takes the others' place. A fourth, a guest, makes all of them lower; from five on the column scrolls (not looked at).
- **The pin** has a pushpin over "Pin page". While it holds, it says "Pinned" with the strong edge, and the pushpin stands before the name of the pinned page's tab too, where it moves along when another tab is tapped.
- **No battle:** "No battle. The party and its paradigms are here while you fight." The other notices are the party page's (`CompanionParts.notice`).
- **The preview** drew an empty battle page into its file, since the page is empty until its first tenth of a second: fixed there. New: `--ei members`, `--ei refusedms`, `--ez dock true`, and `long` for the battle.

**Open decisions (owner)**: the full red card, and the words "Pin page" and the line under "No battle."
