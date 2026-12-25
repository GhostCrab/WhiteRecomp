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
