# 63: The Randomizer: the Crystarium and enemies

**What to build:** The Player switches on the Randomizer, gets a seed or types one, and chooses among its first parts: those of the Crystarium and of the enemies. Their Saves are backed up before, and the automatic Sync pauses while it is on.

**Stories:** 22 (switch and seed), 24, 27 to 30

**Blocked by:** 28 (Backups the Player makes, names, restores and deletes), 31 (A Conflict is asked about), 61 (The Seventh Ark fixes)

**Blocks:** 64 (Randomizer: everything else)

**Status:** resolved

- [x] A switch, the seed in eight characters (0 to 9, A to F) with New, Copy and typing one in, and a switch with its strengths for each of these parts: the four of the Crystarium, enemies' HP, Strength and Magic, stagger and chain, and the three of their resistances *(Thor: the seed typed, the switch on and off; "New seed" and "Copy seed" not pressed. `RandomizerModTest.aSeedIsReadAsItIsTypedOrPasted`, `theChoicesReadBackAsWritten`)*
- [x] The same seed and choices always give the same game, and the one that Upstream's launcher makes *(36 sets and two combined ones byte for byte Upstream's; `theSameSeedAndChoicesGiveTheSameGameAndAnotherSeedAnother`)*
- [x] What must not change doesn't: each character's first nodes and role levels, scripted enemies, a boss's immunity to Death *(`RandomizerTest.theStatsTradeWithinTheirStageAndNothingElseMoves`, `theSlotsAndSegments...`, `theEnemiesNumbersStayInRangeAndScriptedOnesStay`, `aBossStaysImmuneToDeathAndNoOneBecomesSo`, `theElements...`)*
- [x] Each change of the switch, the seed or a part first runs "Back up all", with the reason "before the Randomizer". If that fails, nothing changes and the page says so. Several changes in one visit to the page make one Backup *(Thor: one Backup of each Save for the typed seed and the switching on; `CloudSyncTest.aChangeComesOnlyOnceEverySaveIsBackedUp`, `severalChangesInOneVisitMakeOneBackupAlsoWithQuickPresses`, `aBackupThatFailsChangesNothing`, `RandomizerModTest.everyChangeGoesThroughTheBackup...`)*
- [x] While it is on, the automatic Sync pauses, Play asks about no Conflict, and the Saves page says why. "Sync now", "Send to Steam" and "Get from Steam" work, once they are there, and say what they are about to do *(`CloudSyncTest.whileTheRandomizerIsOnNothingIsSyncedByItself`, `whatThePlayerPressesWorksWhileTheRandomizerIsOn`; the Saves page in the test App with made-up Saves and the stand-in, which got nothing (`63-01-saves-page-while-on-test-app.png`))*
- [x] The page says to begin a new game with it. When the changed set can't be made, Play says that the present Saves may belong to the randomized game, and asks *(the page on the Thor; `RandomizerTest.thePlayerIsWarnedOfTheSaves`; the question with those words has not been seen on a handheld)*
- [x] It works together with a translation pack and the Seventh Ark fixes *(the set with a pack, the Ark and all eleven parts is byte for byte Upstream's (PC))*
- [x] **Against Upstream's launcher on the owner's PC:** each part alone and all of them together, with three seeds, every changed table the same byte for byte once unpacked *(each part alone and all eleven together, seeds 0000ABCD, 1F2E3D4C and FFFFFFFF, each strength by turns, both voice languages: the same entries, the same bytes, and the sets' files the same)*
- [x] JVM tests on made-up tables for each part, the seed's writing, and Backups and Sync around it *(`RandomizerTest`, `RandomizerModTest`, `CloudSyncTest`)*
- [x] On a handheld: a new game that begins, and an enemy or a node that is as the PC module says. The ledger has its rows *(Thor: a new game to its first battle; with a test Save, the Ravager's next node read "Magic +6, CP cost 278", which the set has and the game's table has not; rows in `docs/upstream-touchpoints.md`)*

**Care:** Trying it must not save over the owner's Saves. The automatic Sync stays off on both handhelds.

## Comments

**One visit.** Every change first backs up every Save, and `SaveBackups` keeps no second Backup of the same bytes while one that stays is there. So changes between which no Save changed make one Backup, quick presses included; a Save that changed, or a Backup the Player deleted, is backed up again. No record of a visit is kept.

**The try on the Thor Max** (2026-12-24, `ticket-63` with `mods`)

- The page: the seed typed (0000ABCD), then "Use it". The one real "Back up all": `ff13-00-20261224-175312-f9944366.backup` to `ff13-07-20261224-175312-f873e975.backup` in `Documents/WhiteRecomp Backups`, one for each Save, left there.
- The set was made in 476 ms; pulled from the Thor, byte for byte Upstream's for the same choices.
- Play: "2 archives changed", both `white_img` "with its mods". A new game (Normal) to its first battle. The Companion shows no enemy numbers, so the node below is the witness.
- A test copy of a chapter 7 Save (`test-save.sh put`, `back`: "as it was"): in Lightning's Ravager Crystarium the next node is Magic +6 at 278 CP (`cr_ltbl04010000`; in the game's own table it is HP +10 at 230 CP). Screenshots `63-02`, `63-03`.
- The Saves page in a test App installed for this and uninstalled after. On this handheld the test App could read the Shared save folder, so its "Back up all" made copies of the owner's eight Saves there; they were removed by name with its folder.
- Left: Randomizer off, its record in `files/mods.txt` taken out again, `ff13.cfg` as before, no set.
- Unseen: the question when the set can't be made with the Randomizer on, the line on Home, "Play asks about no Conflict" (no account on the handheld with a real one).

**Claims for the review**

- "No change of the Randomizer happens without a whole Backup before it, also with quick presses": the four tests named above; `CloudSync.backUpThen` holds the lock a Sync holds, and `RandomizerMod` has no other way to write. The review broke one case: a game started while the saves were being backed up (`CloudSyncTest.aGameThatStartsWhileTheSavesAreBackedUpIsNotChangedUnder`); Play now waits for a change (`aChangeUnderWayIsToldAndASyncComesAfterIt` for the sync; Play's wait is unchecked).
- "While it is on, no path syncs by itself": `whileTheRandomizerIsOnNothingIsSyncedByItself`. Every automatic path is `CloudSync.sync()` with `due()` and `need()` (Play's wait, the sync after a game, the App's start, the job that waits for a connection, the watcher of the game's Saves); a record that can't be read counts as on (`anUnreadableRecordCountsAsOn`; the App's record didn't throw until the review: `ModsRecordTest.aRecordThatIsThereAndCantBeReadIsNotEmpty`). The App's two early returns (`syncBeforePlay`, `SaveSyncService.watch`) have no test of their own.
- A sync under way when the switch goes on: an automatic one is cut short, one the Player pressed is waited for. Unchecked by a test.

**For the tickets that build on this (64)**

- A part is a `RandoPart` in its step's file (`mods/rando`), one line in `Randomizer.PARTS` (the page) and its step one line in `STEPS` (the generator's order). `Wpd` reads the tables, `Rng` draws as Upstream does.
- Encounters and music point entries at other entries' data: `RandoStep` needs a second method for that, and `Randomizer.changes` must call `Changes.point`.
- The list of what moved has no way into the set yet. The choices hold no rules version of a run yet.
- `:pc:modFiles make ... --randomizer SEED key=mode,...` and `compare`.

**Taken from Upstream's sources, for ticket 41**

The parts' keys and strengths, "Standard" as the first choices, the names of the random streams and the generator (splitmix64 with FNV-1a), the Crystarium's field list, the enemies' byte offsets and the weights of the draws (`rando.odin`). The page's sentences about the parts follow Upstream's tips closely.

**Decided without asking**

- The first switching on takes "Standard" as far as the eleven parts go, and a new seed unless one was typed.
- "Back up all" here also backs up what lies in the Shared save folder: a randomized game writes over those.
- A file of a Save's name that is no whole Save is put aside and doesn't stop the change.
- The new reason "before the Randomizer" stays until the Player deletes it.
- The automatic sync's switch stays as it was; the sync pauses.

**Open decisions (owner)**

- **Once the Randomizer is switched off, the automatic sync goes on and takes the Saves made with it to Steam.** That is what "pauses" says, and the page says it. What each replaces on Steam is backed up first. Holding those Saves back would be a new rule. Settled on 2026-12-25 (ticket 64): the question offers to switch the sync off as well.
- The words and layout of the page are plain; the design round may change them.

### From the review of the branch (2026-12-24)

- Story 17, "no failure at Play starts a randomized game without asking": it did when the record couldn't be read, when `ff13.cfg` couldn't be written, and the question left out the warning about the saves where no one Mod failed. `PlayFailureTest`; the App's two questions are unchecked.

**Taken from Upstream's sources, for ticket 41** (also): the reader of the game's `WPD` tables and how fields are packed in them (`mods/rando/Wpd`), and the words of the saved choices' line (`RandoChoices`).
