# 82: Original or None, by language

**What to build:** A Cutscenes page in Settings where the Player picks Original or None, for the language they hear, and can change their mind. English alone is 21 GB in place of 43, and None gives the space back.

**Stories:** 1, 3, 4, 7, 8, 32, 34, 35, 39

**Blocked by:** None (can start immediately)

**Blocks:** 83 (Make smaller), 87 (The PC program sends finished cutscenes)

**Status:** resolved

**Goes with** ticket 89 (`.scratch/faster-setup/`), which changes the same Download step: there the cutscenes come after everything else, and setup goes on meanwhile. Whichever is built second keeps what the first one did.

- [x] Settings has a Cutscenes page with Original and None. Each says how much is downloaded and how much space it takes. "Include cutscenes" is gone from the Steam tab, and setup's Download step asks the same as the page
- [x] Original gets the cutscenes of the language set under Voices. The other language can be added, with its size
- [x] None deletes what is there, after a question that names the space, and leaves the game's stand-ins, so that each cutscene is skipped cleanly. It needs no connection where the originals are whole
- [x] The voices option says when that language's cutscenes aren't there, and leads to the page. After getting them, the page asks whether the other language's can go, with their size
- [x] Until they are there, cutscenes in that language are skipped. The game goes on
- [x] Too little space is said before anything begins, by the sizes of the choice. The question about mobile data has the right amount too
- [x] **An update does nothing by itself.** A record of today reads as before: with cutscenes is Original in both languages, without is None. Nothing is deleted or downloaded without a press
- [x] Repair follows the choice: it doesn't fetch a language that wasn't asked for, and leaves whole originals of it alone
- [x] Nothing is deleted while the game runs
- [x] The edition with Japanese voices only: the page offers what there is
- [x] There is a place for Smaller, but the page doesn't show it yet
- [x] JVM tests for each change from one choice to another in each language, for the old records, and for a change that is cut short
- [x] On one handheld: None and back with one short cutscene, and a change of voices. The owner gets screenshots of the page and the questions

## Comments

### 2026-12-28: the code, before any handheld

Every ticked item is proved by JVM tests or by the built APK alone: of its pages only the first two pictures below have been seen on a device. Open: that the Runtime skips cleanly in the new voices, and the rest of the try with its screenshots.

**What was built**

- **`Cutscenes`** (core): the 36 originals by language, number and size on Steam, what stands in the place of each in the game's folder (original, stand-in, missing), and `putStandIn`, the one way an original goes.
- **`CutsceneChoice`** (core): the languages whose originals are wanted, and its word in the download's record. `yes` and `no` of the App before this mean both languages and none.
- **`CutscenesPage`** (core): every row, sentence and question about cutscenes, and the `Change` that each press asks for.
- **`GameDownload.change`**: another choice over a whole game. What goes is deleted first, without Steam; then only the cutscenes are planned, and one that has its size isn't read again.
- **The App:** `CutscenesPane` (Settings, Cutscenes), `CutsceneRows` (the same rows in setup's Download step), `DeviceCutscenes` (this device's facts and the questions). "Include cutscenes" is gone; the Steam tab names the choice in a line.
- **A Steam of the test App's own now has a game to download:** a folder `depot` in `files/steam-stand-in` (debug APK alone, README). Setup, repair and this page can be walked with small made-up files.

**Tests**, all at seam 1 with real files: `CutsceneChangeTest`, `CutscenesPageTest`, and the changed ones in `GameDownloadTest`, `StorageChoiceTest`, `ReadinessTest`, `LauncherPageTest`. The made-up originals have the container of real ones, read from `z020_us` and `z016_us` of the owner's copy on 2026-12-28; the sizes were summed over that copy.

**Claims, each with the test that tries to break it**

- An update deletes and downloads nothing without a press, and a record of today reads as before: `anOlderRecordMeansWhatItDid`, `anOlderDownloadThatIsNotOverGoesOnAsItWasBegun`, `aNoToAnOlderRepairGoesBackToWhatItSays`
- Nothing half made or half downloaded is taken for whole, and no original goes that wasn't to: `aChangeThatIsCutShortAnywhereGoesOnAndTakesNothingHalfForWhole` ends the process before every file operation, line of a record and piece from Steam, for each of the 12 changes
- Nothing is deleted or downloaded while the game runs: `nothingIsDeletedWhileTheGameRuns`, `aGameThatStartsMeanwhileKeepsTheRest`, `nothingIsDownloadedWhileTheGameRuns`, `aGameThatStartsDuringACutsceneStopsItsDownloadThere`. That Play itself waits for nothing here is read in the code, not tested: at most for one stand-in being put in place
- Repair fetches no language that wasn't asked for: `aRepairFetchesNoLanguageThatWasNotAskedFor`, `aRepairLeavesOriginalsAloneThatWereNotAskedFor`, `aDamagedCutsceneStaysAsItIsWhereNoneAreWanted`
- None needs no connection where the originals are whole: `noneTakesNoConnectionWhereTheOriginalsAreWhole`

**For tickets 83 to 87: helpers to use**

- `Cutscenes.putStandIn(original)` for an original whose smaller ones are checked. Call it inside `unlessGameRuns`. The index has to be written before it
- `Cutscenes.ALL`, `Original.name()` and `in(game)`: the only names that anything from a PC may land under
- `Cutscenes.State` gets a value for a smaller one, and `CutsceneChoice` a second component for its level. `CutscenesPage.choices()` is a list of rows, which the page and setup draw as they come: Smaller is one row more
- `DepotPlan.Wanted`: with Smaller, English isn't among the languages whose originals are wanted, so that a repair leaves its stand-ins as they are already
- `DeviceCutscenes.ask` for the space, the sign-in and the question before any change
- Tests: `DownloadDevice` (a device with real files), `MadeUpCutscenes` (originals of one or several cutscenes), `FakeDepot.withJapanese`, `CutsceneChangeTest.cutOffAt`

**For ticket 89:** a preparing of shaders counts as a running game for the download (`DownloadService.Device.gameRuns`), and since this ticket that holds up cutscenes too. 89 has to tell the two apart there. The line that has the game play originals (`cutscenesAreThere`) is still written at the end of a download, and before the first deletion of a change.

**Release notes**

- No new permission, network address or folder. `files/game-download.txt` has new words; an older App would read a single language as none, but Android installs no older App over a newer one
- Players with cutscenes keep both languages until they press something
- **While a game runs, cutscenes are no longer downloaded.** They were before
- New failures end closed: a change that can't go on leaves each cutscene whole or as its stand-in, and says why on the page

**Decided without asking**

- A damaged original of a language that isn't wanted stays as it is: a repair neither fetches its damaged part, as it did before, nor deletes it
- None is one press and one question, also with both languages there
- The question about the language before comes once, on the Cutscenes page. "Keep both" or B ends it, and the row for the second language deletes it at any time
- With None chosen, the voices' option says nothing about cutscenes
- An original that was put there by hand and is whole for its language counts as chosen on the page
- An original whose first bytes are damaged gets its stand-in from Steam, so that deleting that one takes a connection
- In setup nothing is done before "Download" or "Continue"; in Settings a press leads to the question at once
- Settings' tabs are 36 dp high in place of 40, so that nine fit without scrolling. Seen on the Thor Max, not on the Nova

**Open decisions (owner)**

- None is left: the wording is settled (below)

**The try on a handheld,** one script in this ticket's worktree (`.tmp/try-82.sh`, not in git; its header says more). `pages` was begun once (below), `game` never:

- `build`, then `pages`: about 4 minutes on either handheld in the test App, with a made-up game. The page, each question, the change of voices, setup's step, and the files after each
- `game`: about 5 minutes on the Nova, the real App. The opening from its original, None and skipped, back again, Japanese voices, and all as before. It takes `z000`, which a new game plays at once, in place of the shorter `z020`, which is far into the story. The opening is only peeked at, for 12 seconds. "Back" copies the originals from the PC, by the orchestrator's word, and downloads nothing from Steam. Each is compared by SHA-256 with the PC's copy before anything is deleted and once it is back, also when the run is cut short

### 2026-12-28: `pages` begun on the Thor Max, and stopped by a question of Android's

- **Seen,** in the test App over a made-up game: with a record of today (none) nothing went on by itself. The page has Original and None with their sizes and None picked, nine tabs without scrolling, and a press of Original asks before the download, with 21 GB. The question was never answered: nothing was downloaded there
- **Then Android asked "Allow wireless debugging on this network?" over the App,** 11 seconds after the screen woke, and again every 13. It takes the taps and hides the page from the script. Who asks isn't in Android's log; Shizuku is on the device, an app of the owner's that starts over wireless debugging, and is the likeliest. The answer is the owner's: neither Allow nor Cancel was pressed, and no app of theirs was stopped
- The test App and its files are off the device again, the Saves as they were (`saves-state.sh compare`), the screen off as it was found
- **Still unseen:** the download's progress, None and its question, the change of voices, the question about the other language, the Steam tab, setup's step

### 2026-12-28: open decisions settled

- **The wording on the Cutscenes page is fine** (the owner, from `82-page-none.png` and `82-question-before-download.png`): confirmed for those two screens, whose words stay as they are. The other screens stay open until the owner has their pictures
- **The other four screens look good** (the owner, later the same day): the question before None, the voices' option, the question about the other language, and setup's Download step. Confirmed, with nothing to change. The Cutscenes page after the voices were changed (`82-page-other-voices.png`) wasn't among them: it says what the voices' option says, with a button

### 2026-12-28: every stand-in has its index

Ticket 80 found on the Nova that a stand-in alone isn't skipped cleanly but for its file's first cutscene. So this ticket's "skipped cleanly" was wrong for 88 of the 106, and for every App before it.

- **`CutsceneIndex`** (core) has place, frames and rate of all 212 cutscenes in a table, and writes `NAME.wmp.heads`. A script read the headers of the 36 originals on the owner's PC and compared them with what the core writes: 36 files, none differs; `z016_us`'s is ticket 80's to the byte
- **The index comes before the stand-in,** wherever one is made: None, another language (`Cutscenes.putStandIn`), and Steam's download and repair (`DepotDownloader`). Beside a whole original it stays: the Runtime takes one only when it lists more cutscenes than the file has
- **A folder of today** gets the missing ones whenever the Launcher comes forward, on a thread of its own, without a download, and also at the end of each download. No cutscene changes. Play waits for it; a game that runs, or a move of the files, leaves it to the next time
- **For 83, 84 and 87:** `CutsceneIndex.put(game, file)` before a stand-in, `scenes(file)` for places, frames and how many there are, `completeAll(game)` for a whole folder. `putStandIn(game, file)` does it by itself
- Tests: the kills of `aChangeThatIsCutShortAnywhere...` look for the index too; `aFirstDownloadCutShortAnywhereLeavesNoStandInWithoutItsIndex`, `anOlderFolderGetsItsIndexesWithoutADownload`, `aRepairGivesTheIndexesToo`, `anIndexThatIsThereStaysWhenItIsWhole`, `theIndexHasTheOriginalsNumbers`
- An edition with other files than Steam's 292122 would get numbers that don't fit, and stand on black as before. None is known here

### 2026-12-28: the handhelds

**The Thor Max, the test App over a made-up game with a Steam of its own:** the whole walk, all checks passed (files counted after each step). No, None, Original, the voices to Japanese, the question afterwards with both answers, the Steam tab, setup. Its pictures showed two faults, mended and walked again:

- The question about the other language said that the game goes on where those cutscenes would be. It doesn't: those of the voices play. It now says that they play with their own voices alone
- In setup, None over originals that no record knew promised their space and didn't delete them

Found by a test on the way: the download could still be writing for a moment after a defect had ended it (`DepotDownloader.together`). It waits for all now.

**The Nova, the real game,** `XRC_MOVIES=bink` as the App writes it. A new game's first cutscene is `z016`'s second (216 s):

| | |
|---|---|
| The App before, no index | still black with subtitles after 18 s, when the look ended |
| This App opened once over the same folder | "34 stand-ins had no index, and have one now", no cutscene changed; over after 0.1 s |
| None by the page (0.5 GB: `z000` in both languages) | the opening and the first cutscene over after 0.1 s each |
| The English opening put back, its index beside it | plays from its original (a peek of 5 s) |
| Japanese voices, Japanese stand-ins | the opening and the first cutscene over after 0.1 s each |

- "Back" came from the PC, not over Steam: that way was only seen with the made-up Steam. The opening stood in for a short cutscene, since a new start plays it at once, and was never played through
- Nine tabs, the page and the question before None fit the Nova's screen
- Afterwards: both originals compared with the PC's by SHA-256 before None and after they were back, the options as they were, the Saves "as it was". What stays there: this ticket's App and the 36 indexes
- Both scripts (`.tmp/try-82.sh`, `.tmp/nova-82.sh`) are in this ticket's worktree, not in git

**Release notes, added:** without cutscenes, or without those of the voices, a new game no longer begins with up to 3.6 minutes of black. The App writes up to 36 small files into the game's movie folder, by itself, after an update.
