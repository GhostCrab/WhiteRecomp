# 64: The Randomizer: everything else

**What to build:** The other parts of the Randomizer, its ready-made choices, and the list of what moved where.

**Stories:** 15 (all data Mods together), 22 (a sensible choice), 23, 25, 26, 31

**Blocked by:** 63 (The Randomizer: the Crystarium and enemies)

**Status:** resolved

- [x] All 24 parts of Upstream's launcher: also drops, shrouds, encounters, treasures, shops and their passes, prices, equipment, upgrades, passives, accessories, synthesis and music *(`mods/rando`, a file for each step; `RandomizerRestTest.theReadyMadeChoicesAreToldApart...` counts 24)*
- [x] Light, Standard and Chaos as Upstream has them. Switched on for the first time it is Standard; a change by hand shows Custom *(the sets of each are byte for byte Upstream's; `theReadyMadeChoicesAreToldApartAndAChangeByHandIsCustom`, `RandomizerModTest.theFirstTimeItIsStandard...`)*
- [x] What must not change doesn't: key items, the tutorial's Phoenix Down, the story's fixed rewards, bosses' formations, chapters 1 and 2's battles, the fanfare *(`keyItemsThePhoenixDownAndChainedBoxesStayAndTheRestTrade`, `dropsTradeByKindAndKeyItemsStay`, `onlyTheShroudsTradeAndAStorysRewardStays`, `bossesScriptedBattlesMissionsAndTheFirstChaptersKeepTheirFormations`, `theMusicTradesAndTheFanfareAndJinglesStay`)*
- [x] The list of what moved is a page of its own behind a question, can be shared as a file, and says the same as Upstream's *(byte for byte Upstream's in every comparison; the page, the question and the share sheet seen on the Thor; `theListHasTheSeedThePartsAndWhatMoved`, `ModFilesTest.aSourcesOwnFileIsPartOfTheSet`, `aSourcesFileCannotLeadOutOfTheSet`)*
- [x] The version of the rules is kept with a run. When a later App has newer rules, a run that was begun keeps its own, or the page says that it can't and leaves the choice to the Player *(`RandomizerModTest.aRunKeepsItsRulesUntilItEnds`, `anAppWithoutARunsRulesSaysSoAndLeavesItToThePlayer`, `aRunBegunBeforeRulesWereNotedGoesByTheFirst`; `RandomizerRestTest.aRunKeepsTheRulesItBeganWith...`, `aRunWhoseRulesTheAppHasNotIsNotMadeByOthers` (made-up versions))*
- [x] **Against Upstream's launcher on the owner's PC:** each ready-made choice with five seeds, every changed table the same byte for byte once unpacked, and the same lists *(54 sets: Light, Standard and Chaos with seeds 0000ABCD, 1F2E3D4C, FFFFFFFF, 00000001, 7A7A7A7A, and each of the 13 new parts alone with three, both voice languages; changed entries, files and lists all the same byte for byte. Also Chaos with the Ark and a translation pack)*
- [x] JVM tests on made-up tables for each part and each thing that must stay *(`RandomizerRestTest`, `RandomizerTest`, `RandomizerModTest`, `ModFilesTest`)*
- [ ] On a handheld: a new game with Standard, up to its first treasure and battle, both as the list says. How it plays is the owner's to say *(left to the owner for the treasure: a new game with Standard reached its first battle on the Thor Max, with the set in place; no treasure was reached, see Comments)*
- [x] The ledger has its rows. The owner gets screenshots of the page *(the Randomizer's row in `docs/upstream-touchpoints.md`; `64-00-randomizer-page.png`, `64-01-what-moved-where.png`, `64-02-new-game-standard-first-battle.png`)*

## Comments

**A run** is what is played with one seed: it begins at switching on or at a new seed, and ends at switching off or at another seed. It notes the version of the rules (`randomizer.rules` in the Mods' record; Upstream's `RANDO_VERSION`, 2 today) and keeps it while its parts change. A run that noted none, as ticket 63's, goes by 2. An App that no longer has a run's rules says so on the page, offers to start it over (backed up first) and doesn't make the set; Play then asks whether to play without the Randomizer. Only version 2 exists, so the other cases are made up in tests.

**The list of what moved** is `randomizer_spoiler.txt` in the changed set, the same bytes as Upstream's spoiler log. It is made with the set and gone with it, read off the screen's thread, and shared as `WhiteRecomp-randomizer.txt` through the logs' share provider.

**Claims for the review**

- The Backup before a change holds for the ready-made choice and "start over" by the same `CloudSync.backUpThen`: `theFirstTimeItIsStandardAndAReadyMadeChoiceGoesThroughTheBackupToo`, `anAppWithoutARunsRulesSaysSoAndLeavesItToThePlayer`.
- Remaps give way to every claim: `ModFilesTest.theFirstModThatChangesAnEntryHasItAndAPointerGivesWay`.

**Taken from Upstream's sources, for ticket 41**

The ready-made choices' table (`RANDO_PRESETS`), the field lists (`TREASURE_FIELDS`, `ITEM_FIELDS`, `WEAPON_FIELDS`, `MISSION_FIELDS`, the shops' labels), the words of `bt_scene` and the byte offsets used, the kept music tracks' names, what stays in each part, and the lines of the spoiler log word for word (`rando.odin`). The parts' sentences on the page follow Upstream's tips closely.

**Decided without asking**

- The parts keep Upstream's order, under headings Upstream's window doesn't have: Crystarium, Enemies, Battles, Treasures and shops, Equipment, Music.
- "What moved where" shows only while it is on, behind a question, in a box the D-pad scrolls.
- A part switched off keeps its strength, also through a ready-made choice.

**For the design round**

- The page is one long column: 24 parts under six headings, after the switch, the seed's three rows and the ready-made choice. Controller users scroll through all of it.
- "What moved where" is some 2800 lines with Standard, in a small box (260 dp) of monospaced text with codes such as `it_potion`, not the game's names.
- The warning for a run of unknown rules, and the words on the page and in the question, are plain.

**The try on the Thor Max** (2026-12-24, `ticket-64`, with design round 1)

- Switched on for the first time there: Standard and a new seed (9178398B), the set and its list made in 1.1 s; "Back up all" added nothing, no Save having changed since ticket 63's. The set pulled from the Thor is byte for byte Upstream's for Standard and that seed (362 entries in each `white_img`, 6 of 6 files).
- "What moved where": the question with Cancel focused, the list in its box, "Share the list" opened Android's share sheet with `WhiteRecomp-randomizer.txt`, whose bytes are the set's list; nothing was picked.
- A new game (Normal) with "2 archives changed" and both `white_img` "with its mods", into the battle with the first boss. The list has no formation changed for a battle of chapters 1 or 2 (the first is in chapter 3), and the battle shows nothing else that the list names.
- **For the owner:** the first treasure, and that it holds what the list says (`tre_...` lines). The run got no further than the first boss: its second tutorial insists on one command that the script's presses didn't get past in the time.
- Mended from reading the page as design round 1 left it: a change that ended after the Player had left the page drew it over the list of Mods (and left a page opened again at "Backing up your saves"); and the question before the list opened with "Show it" focused, right after a press of A.
- Left: Randomizer off, its record taken out, `ff13.cfg` as before, no set.

### The look, round 2

2026-12-24, for the Randomizer (63, 64) and the translation packs (62). The pattern is ticket 60's "The look, round 1". Before and after are in the run's screenshots as `look2-NN-what.png`, all from the Nova, with the test App and made-up Saves.

**What was settled**

- **To start at once:** the switch is the first row and the seed the second. The six groups of parts are a row each ("All 8", "3 of 4") under the ready-made choice, and the parts are behind them. Music, a group of one, is switched right there.
- **The switch asks first, both ways,** with the focus on Cancel, so a double press of A on the Randomizer's row changes nothing. On: begin a new game with it, and the saves are backed up first. Off, with the automatic Sync on: the randomized saves then go to Steam and the PC, and how to keep them here. Off, with it off: load an older save for the normal game.
- **Another seed and "Start the run over" ask too** while a run goes on, since the saves of the run don't fit the new one. Changes of parts don't ask.
- **A seed is typed on sixteen keys of the page's own,** which the D-pad reaches, with Delete and Paste.
- **Before the first choice the page shows Standard,** which is what switching on brings. A part changed then leaves the others at Standard; before, it left them off (`RandomizerModTest.aPartChangedBeforeTheFirstSwitchingOnLeavesTheOthersAtStandardAsThePageShowsThem`).
- **"Backing up your saves"** takes the place of the page's second line. A change that wasn't made says why over the row that was pressed; if the Player is on a list by then, once they are back on a page with choices.
- **The list of what moved** opens on its sections with their number of lines, and "Find a word" looks through all of them (`MovedList`, `MovedListTest`). The codes stay the game's own: names for them would be new logic. "Share the list" stands below the sections.
- **The Saves page** says "Paused" where the automatic Sync's switch is, and why, and that the buttons still send randomized saves.
- **When the set can't be made,** the question names the mod and gives the reason alone. "Check and repair" is named only where the game's files couldn't be read (`ModFiles.reason`). With the Randomizer: don't go on in a randomized game's saves without it.
- **Translation packs:** a row for each with its language, author and version, and a page behind it with "Use this pack", "Remove" and the lines that can't be shown. The locked Text option is quiet.
- `PageStack` holds the pages behind each other, for the next Mod with several.
- Ticket 64's two mends are kept: a change that ends draws only a page with choices that is still shown, on the newest section, and the question before the list has its focus on Cancel.

**The sets are Upstream's still:** the parts' sentences were rewritten in every file of `core/mods/rando`, so Standard and Chaos with seed 0000ABCD were compared again after the merge: 372 of 372 entries in each `white_img`, 6 of 6 files, and both lists, byte for byte.

**Seen on the Nova, in the test App:** every page above, a failed Backup (a folder under a Save's name), a run of unknown rules (its number changed by hand), the question at Play (a made-up list of files), two made-up packs added, one switched and removed, the switch pressed and the page left at once. The list's text was a real one of Upstream's launcher. The stand-in for Steam got nothing. The test App copied the owner's three Saves out of the Shared save folder into its own Backups; those five Backups and all else it made were removed by name, and the Saves are as they were. **Unseen:** the question before "Start over" being answered, the share sheet from the new page, Android's keyboard over "Find a word" (the word was typed through adb), and the Thor Max.

**Open decisions (owner)**

- Switching off with the automatic Sync on: settled on 2026-12-25, below.
- "Find a word" needs Android's keyboard; the sections can be read by controller alone.

**Seen beyond it:** leaving the Randomizer's page at the moment of a change leaves the list of Mods with the old "Off" until it is drawn again.

### 2026-12-25: open decisions settled

- **Switching the Randomizer off offers to switch the automatic Sync off too** (the owner: "ya sure"; new work, built): with that Sync on, the question has "Switch both off" beside "Switch off". Both are done behind the same Backup, the Sync first, so no moment has the Randomizer off and the Sync on: `RandomizerMod.switchOffAfter`, `RandomizerModTest.switchedOffAfterSomethingElseThatComesFirst`, `CloudSyncTest.switchedOffWithTheRandomizerNoRandomizedSaveGoesToSteam`. Seen on the Nova in the test App with a stand-in for Steam: Backups made, both off, nothing sent
- **Decided without asking:** the Sync stays off until the Player switches it on again on the Saves page, and then takes the randomized Saves along, which the question says. "Switch off" alone does what it did
