# 11: Play from Home, with crash handling

**What to build:** A game that ends badly leaves the **Player** on Home with an explanation, not on their device's home screen with nothing. The App notices how the last game ended: quit, crashed, stopped by Android, or a library that failed to load (today that reason is only in Android's log). Home then says what happened in a sentence, with **Try again** and the log's last lines to read.

**Stories:** 39, 40, 41, 43

**Blocked by:** 10 (The Launcher's Home)

**Status:** resolved

- [x] A library that fails to load brings Home back with the loader's reason (proved with a broken library over adb)
- [x] A game crash leaves the Launcher's process alive, and Home says so (proved with a test library that crashes on purpose, like `device-checks/test_game_library.c`)
- [x] A normal quit from the Runtime's menu shows no message
- [x] Android ending the game (low memory) is told apart from a crash where Android says so (`ApplicationExitInfo`, Android 11 and newer; without it, Android 10 gets the general message)
- [x] The core decides which message fits which ending, with JVM tests
- [ ] The game starts and plays with the Nova's Wi-Fi off. (Wireless adb drops with it, so the owner tries this by hand) Moved to ticket 09
- [x] An achievement's in-game pop-up is seen, or the Runtime's log line for one is recorded, with where it keeps them. Moved to ticket 09, and seen there
- [x] The crash checks put the Nova's own game library back afterwards

## Comments

### 2026-12-22: built (ticket 11)

**What was built**

- **The core:** `LastGame` decides how the last game ended and gives a sentence and the log lines for it. It reads the marks the game leaves (`GameRun`, in `files/last-game.txt`) together with Android's record of the ended process. `Home` shows both
- **The Launcher:** Home shows the sentence in place of "Ready to play." and the last 60 lines of `ff13.log`, or the loader's reason, in a box under the button. The D-pad scrolls the box, B leaves it. The button stays Play
- **`UnderGameActivity`:** an invisible Activity between the Launcher and the game. Without it a crash took the Launcher's screen down too: Android closes the Activity right below a crashed one
- **`GameActivity`** starts a game only when Play asked for one. A game that Android closed in the background no longer starts over by itself when the App is opened (ticket 10's "not covered")

| Ending | Home says |
|---|---|
| Quit, or the App closed by the Player | Ready to play. |
| The library can't be loaded | The game couldn't start: this device can't load it. |
| Crash | The game crashed. |
| The Runtime ended itself with an error | The game stopped because of an error. |
| No answer (ANR) | The game stopped responding, so Android closed it. |
| Low memory, as Android records it | Android closed the game to free up memory. |
| Killed outright | Android closed the game, probably to free up memory. |
| Another reason of Android's | Android closed the game. |
| Nobody says why (Android 10, lost power) | The game ended unexpectedly. |

**A better approach than the ticket's:** `ApplicationExitInfo` alone, which the ticket names, can't tell a library that failed to load from a kill by Android, and Android 10 has none. Hence the marks. Nothing the ticket named was left untried

**Tests and their seams**

- **Seam 1:** `LastGameTest` (19), `GameRunTest` (6), three more in `HomeTest`
- **Seam 2, on the Nova (all passed):**
  - `loader-check.sh`, now in two halves: `--loading`, and `--endings` with a stand-in library that crashes twice, ends with an error, or is killed in the background
  - `game-end-check.sh`, new: the real game crashed on purpose (`XRC_CRASH_TEST`), the log read by controller, then quit from the Runtime's menu
  - `home-check.sh` and `game-start-check.sh --no-push` again

**Record** (Retroid Pocket Nova, Android 13)

- **The real game's crash is no crash to Android:** the Runtime's handler catches it and the process exits with code 3 (`docs/upstream-touchpoints.md`)
- `loader-check.sh` takes 23 to 42 s a half, `game-end-check.sh` 42 to 44 s
- Android's log dropped a line of the test library in 1 of 18 starts, though the library ran. The library now writes it three times. This is what ticket 10 saw once
- The Nova's log put two refusals of its maker's own performance service (`pservice`, a root program that sets clock speeds) down to the App, which failed `loader-check.sh` once. The checks now count only refusals under an app's SELinux label
- Android keeps the last 16 records of ended processes for the App

**Not proved**

- **A real low-memory kill:** it can't be brought about safely. The Nova got a SIGKILL in the background instead, and the core's tests cover Android's own low-memory record
- **Wi-Fi off, and an achievement's pop-up:** moved to ticket 09. For the pop-up, chapter 1 was played over adb from ticket 08's test save, with boosters, to the end of Snow's part; none came by then and the owner ended it. Nothing was saved, and the saves are unchanged (same SHA-256). What the Runtime does with achievements is in `docs/upstream-touchpoints.md`, read from its code

**Review fixes**

- **Spec:** a crash while quitting would have shown "The game crashed."; Play pressed while a brought-back game was closing did nothing; an older game's record under the same process number could have been taken for this one's; the focus jumped to Play when the ending became known; the looks stopped after 10 s even if the game's process was still there
- **Standards:** `game-end-check.sh` could have passed on an earlier game's log, and left its own log behind; missing ledger and constraints entries; headers
- **Left as they are:** `screen_has` and `screen_shows` (one exact, one part of a text) stay two helpers, and so do `touch_at` and `play.sh`'s `press`

**Release notes**

- **Players see why a game ended,** and the log's last lines. A game that Android closed in the background opens on Home instead of starting over
- **No new permission or network endpoint. The pinned Upstream release and the Toolchain kit are unchanged.** One small new file in the App's private folder
- **New failures:** marks that can't be written (a full disk) never stop a game; Home then says less, or nothing. The log shown on Home can hold file paths on the device, and nothing leaves the device

**Open decisions (owner)**

1. **How long the sentence stays:** until the game is started again, also after the App is closed and opened

**Decided without asking**

- **The sentences** above
- **A crash after the Player quit** shows nothing: they had already left the game
- **On Android 10,** an error the Runtime ends in an orderly way reads as a quit
- **While Android's record isn't there yet,** Home shows "Ready to play.", usually for less than a second and at most 10 s
- **Play pressed while the last game is still ending** waits for it, 5 s at the most

**The owner decided while this was built:** the button stays Play after a bad ending (it was "Try again", as this ticket had it), with the reason shown and everything else as usual

### 2026-12-22: open decisions settled

**The owner decided**

1. **The reason stays on Home until Play is pressed.** Confirmed. **An App closed completely and opened again starts clean.** New work, done in this step: Home notes when it has shown an ending, and an App opened afresh forgets one that was shown
2. **The button after a bad ending is Play,** decided while step 2 was built. Confirmed

**Decided without asking**

- **An ending the Player hasn't seen yet** is shown once, also by an App opened afresh: a game that Android closed while they were away
- **Going to the device's home screen and back** isn't closing the App: the reason stays. Nor is a rotation
- **No ADR, and no new glossary term**

Checked on the Nova with `loader-check.sh`, both halves

### 2026-12-22: retro

- **What only play shows is the owner's** (`docs/agents/ticket-workflow.md`): such an item goes to ticket 09 when a ticket starts
- **The owner sees a changed screen** as soon as it works, before the reviews (same file)
- **Each device check is described once,** in its own header; the App's README has one line for each
- **Device checks are tight** (`CODING_STANDARDS.md`): parts of about a minute, and `need` in `adb.sh` ends a run where the rest can no longer pass
- **`scripts/check.sh` ends with the names of the steps that failed**
- **A hook for Claude Code** (`.claude/`) refuses a `cd` that would carry over to later commands
