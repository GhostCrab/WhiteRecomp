# 58: The Mods page, with Hard Mode

**What to build:** Settings gets a page for **Mods**. Its first one needs no files: the Player chooses what HARD on the game's title changes, with ready-made choices or one by one.

**Stories:** 1, 2, 12, 13, 19 to 21

**Blocked by:** None (can start immediately)

**Blocks:** 59 (Better Button Icons), 61 (Seventh Ark fixes)

**Status:** resolved

- [x] The Mods page is in Settings, with a row for Hard Mode that says in a sentence what it does. Rows for later Mods come with their tickets *(Nova: the tab between Shaders and Help, the row and its sentence; `ModsTest.theModsOfTheAppAreHardModeSoFar`)*
- [x] The seven changes of Upstream's launcher with their strengths, and its ready-made choices (Harder Normal, Easy Hard, Hard, Everything). Changing one by hand shows Custom *(`HardModeTest`: names, strengths, the four choices, Custom after a change by hand; Nova: picked Everything, the stagger gauge toggled, Custom shown)*
- [x] Untouched, it shows "Hard", which is what the **Runtime** does without any setting, and nothing is written. All changes off isn't offered as a choice of its own, since the Runtime takes that for "Hard" *(`untouchedItShowsHardAndWritesNothing`, `hardIsWrittenAsNoLineAtAll`, `theLastChangeTurnedOffLeavesHardAsTheRuntimeDoes`; Nova: after "Hard" `ff13.cfg` had the SHA-1 it had before the first choice)*
- [x] The page says that HARD is picked with a new game on the title, that such a game's Saves stay HARD, and that changes count from the next start of the game *(Nova: the two sentences under the heading, seen on the screen)*
- [x] On a handheld: HARD is on the title, a new game begins with it, and the game's log or its numbers show the chosen changes *(Nova: HARD MODE on the title, a new game begun with it; the log: "hard: the new game marked HARD", "battle tables made hard (361 enemies changed; options 2,1,2,2,1,1,1)" with "Everything" picked. The first battle itself was not reached)*
- [x] A core module knows the Mods, whether each is ready and on, and what it needs; later ones are added there *(`Mods`, `Mod`, `HardMode`)*
- [x] The options' note that Hard Mode needs files made on a PC is corrected; the ledger has its row *(`OptionsTable`'s header and the ledger's row "Hard Mode: `XRC_HARD`")*
- [x] JVM tests: the ready-made choices, the line written and read back, an unknown value *(`HardModeTest`, `ModsTest`)*
- [x] The page works by controller and by touch. The owner gets a screenshot *(Nova: a walk by keys (tab, row, list, pick, B, toggle, up and down through all rows) and by taps; screenshots `58-mods-page.png` and `58-hard-mode-page.png` in the run's folder)*

**Care:** Trying a new game on a handheld must not save over the owner's Saves.

## Comments

**For the tickets that build on this**

- A Mod is a class in the core that implements `Mod` (`name`, `summary`, `needs`, `on`, `keys`, `lines`), a class in the App that implements `ModSection` (its row's state and its page), and one line each in `Mods.of` and `ModsPane.section`. The page's order is that of `Mods.of`.
- Lines of `ff13.cfg`: a Mod names its keys in `keys()` and gives key and value in `lines()` while it is on. `Mods.writeLines` puts them in and takes out every named key that no Mod has a line for, so a shared folder (`XRC_HD_DIR`, `XRC_MOD_DIR`) is safe: two Mods give the same value. It writes nothing while a game runs or when nothing differs. `RuntimeConfig.remove` is new.
- Play runs `Mods.writeLines` in `LauncherActivity.prepareOptions`, after the shaders. The spec's order is Conflict, Sync, Mods, shaders, game: ticket 61 adds its making step before `lookThenPlay`, not here.
- `Ui.chain(controls)` makes up and down go from row to row. Android's own search took a sidebar tab for nearer than the next row where text stood between two rows (seen on the Nova). A Mod's page with headings should use it.
- A Mod's page has no Back of its own: B, Android's back gesture, or a tap on the "Mods" tab return to the list.
- Hard Mode's page writes into `ff13.cfg` itself (`HardMode`), so it has no `keys()`.

**Claims for the review**

- "Switched off or removed, a Mod leaves the game's settings exactly as they were": `ModsTest.aModSwitchedOnAndOffLeavesTheFileExactlyAsItWas`, `aKeyThatTwoModsShareStaysWhileOneOfThemIsOn`, `HardModeTest.hardIsWrittenAsNoLineAtAll`. Byte for byte for a file whose last line has its end; one without gets that end. A hand-written line of a key that a Mod owns is taken out at Play.
- "Nothing is written beside a game": `nothingIsWrittenWhileAGameRuns` in both test files.
- "Nothing large is read on the screen's thread": the page and Play read `ff13.cfg` alone; `screen_not_held_up` passed on the Nova after the Mods page. Play itself: unchecked.
- "An old Build with the new App, and a new Build with an older App": unchecked. `XRC_HARD` is read by the Runtime of the pinned release in every Build, and an older App keeps lines it doesn't know.

**Seen beyond the ticket**

- The sidebar has eight tabs now and is taller than the Nova's screen: "Help" is half under the edge until the page is scrolled (by controller the focus scrolls it in). `game-end-check.sh` scrolls before it taps Help, and `home-check.sh` counts five presses from Steam to Help. Neither script was run; the tap and the count were tried by hand.

**Decided without asking**

- The Mods tab stands before Help, so no other tab's place changed.
- "Hard" is written as no line at all, so choosing it again leaves the file as it was.
- Turning the last change off shows "Hard" and writes nothing; the page says so under "What HARD changes".
- Hard Mode has no switch: HARD is on the title whatever is chosen.
- Two-strength changes toggle at a press; the others open a list, as the options do.

**Open decisions (owner)**

- The page's words and layout are plain, from the App's own parts; the design round may change them.
- The place of the Mods tab, and whether eight tabs in the sidebar are too many for the Nova.

### From the review of the branch (2026-12-24)

**Taken from Upstream's sources, for ticket 41:** the names of Hard Mode's changes, their strengths and the ready-made choices follow `launcher_src/mods.odin` (`HARD_MODS`, `HARD_PRESETS`); the page's words paraphrase its tips.

**Claims that were broken, each with its test**

- "`mods.txt` keeps what was chosen": two changes at once could lose one; one lock now (`ModsRecordTest.changesFromSeveralThreadsAllStay`). A record that is there and can't be read counted as empty (`ModsRecordTest.aRecordThatIsThereAndCantBeReadIsNotEmpty`).
- A switch flipped while a Mod was added or the set made now waits, as the packs' did. Unchecked (it is in the View).
