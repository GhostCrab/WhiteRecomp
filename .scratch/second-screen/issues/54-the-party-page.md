# 54: The party page, read from the running game

**What to build:** The Companion shows the party of the game being played: play time, gil, and for each character their CP, roles with levels, and equipment. It is the first page that reads the game's memory, so the safe way to do that comes with it.

**Stories:** 15, 16, 26 to 30, 46, 47

**Blocked by:** 52 (The Companion, with turbo and speed)

**Blocks:** 55 (The battle page with the party)

**Status:** resolved

- [x] The page shows play time, gil, and a card for each character with name, CP, and the roles they have with their levels, as the game's own menu does at the same moment (Thor Max, 2026-12-24: play time and gil against the main menu, CP and HP too; Lightning's roles and levels against the Crystarium, the others' not compared)
- [x] Only characters the game has marked as present are shown (Thor Max, 2026-12-24: three in one Save, Sazh and Vanille alone in the other)
- [x] Equipment is shown by name. If names of items can't be had safely, that is said here, equipment becomes a ticket of its own, and the page goes on without it (Thor Max, 2026-12-24: Lightning's three against the Equipment screen, in its order; a change of equipment was not made)
- [x] Names are the game's own, in the language it runs in. Each is asked for once and kept (Thor Max, 2026-12-24: the hook's lines read out of the running game hold the game's names for characters, items and roles, the roles as "COM", "RAV"; asked once: hook test case `names_once`. English alone was seen)
- [x] At the title menu, and until a Save is loaded, the page says that no game is loaded. After another Save is loaded it shows that one (Thor Max, 2026-12-24: at the first title, again after Quit to the title menu with the list of saves open, then another Save shown with its own party)
- [x] **The hook** reads on the game's own thread at a point once a frame, follows no pointer it hasn't checked, writes nothing, and leaves a snapshot that the App asks for ten times a second, for the page that is up alone. With the Companion hidden it reads nothing (Thor Max, 2026-12-24: the game came through title, loads, field, menus, battles, Retry and Home with no crash; what it writes and reads with nothing asking: the hook's own test)
- [x] It compares a few places of the game's code with the pinned Upstream release first. If they differ, the page says that it isn't available in this Build, and the game plays on (by read-only data, as the code isn't in the game's memory: hook test case `release`, JVM `anotherReleaseOfTheGame`; not seen in a game)
- [x] The hook's own test, in seconds, against a made-up memory: good data, a pointer to nowhere, a record that is half there, another release (`game-state-check.sh --hook`, all nine cases passed on the Nova, 2026-12-23)
- [x] JVM tests for the page: characters not met, a missing name, no game loaded (`PartyPageTest`; who counts as not met is the hook's choice, its case `good`)
- [x] Every address and function used is in the touchpoints ledger, with what to check on a new release (row "Companion: what it reads of the running game")
- [x] The owner gets a screenshot (`54-thor-party.png`, `54-thor-equipment.png`, `54-thor-no-game.png`, `54-thor-another-save.png`)

## Comments

### 2026-12-23: the logic, with a plain look

The ticket stays open: the hook has not run in a game. The try on the Thor Max comes later, once for several tickets.

**Built**

- Hook `game-hooks/game_state.c`, started by `dock.c`, linked with `-Wl,--wrap=xrc_translation_of` (game_build.sh, BuildPlanner). Seam 2: `device-checks/game_state_hook_test.c`, run by `game-state-check.sh --hook`; `scripts/check.sh` compiles it.
- Core `GameState` (the hook's lines taken apart), `PartyPage` (what the page shows, and the tap that shows one character alone), `GameText` (the game's characters, taken out of `SaveDescription`). Seam 1: `PartyPageTest`.
- App `PartyPageView`, `GameActivity.readGame`; the debug preview has the page with a made-up game.

**Set aside:** the research's equipment and record layout is used as it is; ticket 51's "no name call for characters" is solved by the game's own 0090a200, found in the translated code and the program's name table (`$pc_000` and so on), and roles by 0090a1c0 (`$role_NN`). Item names come from the items' table as the Equipment screen reads it. All three are unseen in a game.

**Seen on the Nova** (the test App's preview, 2026-12-23): two and six characters, one alone with equipment, no game; a tap shows a character alone and another goes back.

**For tickets 55 and 56**

- `read_if_wanted` is the one place: add the battle's lines beside `party_lines`; the core's `GameState` passes over lines it doesn't know. The queue of actions belongs in `frame_update`.
- Reuse `take`, `word`, `follow`, `text_at` for every read, `name_ask` and `name_at` for any name (paradigms: 0090a130).
- `GameActivity.readGame()` is one ask: two pages that ask share it, and the hook reads at most once between two asks.

**Try on the Thor Max** (a new Build is needed)

1. At the title menu the Party page says "No game is loaded." Load a copy of a later Save.
2. Play time against the main menu's (menu 015:55:54, page 15:55:54). It must agree with a Save of more than 4 hours: that shows the high word at +2584.
3. Gil against the main menu's.
4. The cards against the main menu: the same characters, no one else, by their names.
5. Each card's CP and roles with levels against the Crystarium.
6. Tap a card: its equipment against the Equipment screen, weapon first. Change one piece there and see the page follow. Tap again for all.
7. Open the Dock: the page keeps its numbers. Hide and show the Companion: the page fills again.
8. If a way to the title is at hand (a game over), the page says "No game is loaded.", also with the title's list of Saves open. Load another Save: the page shows that one.
9. `adb logcat -s whiterecomp` has "state: at the game's update" and no "not the pinned release"; `ff13.log` has no crash.

**Release notes**: no new permission, Upstream release, kit, storage layout or endpoint. A new Build is needed for the page; without it the page says so. The Build links with one more `--wrap`. A bad address or another release fails closed: empty fields or an empty page, the game goes on.

**Open decisions (owner)**

- Equipment is behind a tap on a character's card, not on the card, for want of room.
- The words: "Play time 12:18:14", "620 gil", "CP 10918", "Commando 1", "No game is loaded.", "Not available in this Build.", "Needs a new Build."

**Decided without asking**

- The characters shown are the party's members, as the game's menus show them; in a split party the others are not there.
- Where the game gives no name, a character has its English name and a role a short word (SEN, COM, ...); an item without a name is left out.
- A game counts as loaded when the title menu hasn't been up for half a second and the party has a member.
- A name is asked for at most five times, a second apart.
- The character shown alone stays through a change of page and Home, and goes back to all when that character leaves the party or the title is reached.


### 2026-12-23: the look

Judged on made-up pictures at 1240x1080 from the Nova's preview (`54-look-*.png`), with a tap on a card and back; not seen on the Thor Max.

- **The cards share the whole page.** Five or six: two columns, three rows, the roles in two lines. Four: two rows, larger. Two or three: tall cards side by side. One: across the page.
- **Up to three characters have their equipment on the card,** where all of it fits on every card. Otherwise "Tap for equipment" stands between play time and gil, and with one shown alone "Tap for the whole party".
- **Long words** get narrower letters, down to 80 %, before they end in "…" (`CompanionParts.Fitted`). Six German roles and equipment names of 35 letters fit. The German words are typed in, not read from the game.
- An item without a name is left out, as the core has it, with no gap in the list.
- CP and gil have commas in threes: 1,402,620.
- "No game is loaded." and "Not available in this Build." have a second, quieter line: "Load a Save or begin a new game.", "The game plays on without this page."

**Open decisions (owner)**: equipment without a tap for up to three characters, and those words.

### 2026-12-24: tried on the Thor Max

Chapter 7, the copy of `steam/ff13-01.dat` and the Thor's own Save Data 03 (loaded, not written). Play time's high word is right (11:51, more than two wraps of the low word). After a battle at 1.5x the play time once read four hours more, which is Upstream's speed booster (ticket 52).

### 2026-12-24: after the review

- With all 192 places for names taken, a new name has the one used longest ago; before, later names stayed empty (hook test case `names_full`, all cases passed on the Nova).
- The party's and the battle's notices are in one place (`GameState.notice`).
