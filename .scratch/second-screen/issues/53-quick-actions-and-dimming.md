# 53: Quick actions, and dimming in cutscenes

**What to build:** The Companion's first page: pick the speed its switch uses, switch each booster, pause the game, and open the options. During cutscenes the whole second screen dims.

**Stories:** 7, 14 (tabs), 38 to 41

**Blocked by:** 52 (The Companion, with turbo and speed)

**Status:** resolved (a booster switched by its button was not tried in a game)

- [x] A row of tabs for the pages there are, and the page "Actions" under it. Turbo and speed stay in sight (Thor Max, 2026-12-24)
- [x] The speed can be picked among those the options have. While a faster speed is on, a new pick counts at once (Thor Max, 2026-12-24: 2x picked while 1.5x was on, the switch showed 2x at once)
- [ ] Each booster of the options page is a switch that shows its state, also after a change by a button or in the Dock, and changes it at once and for the next game (Thor Max, 2026-12-24: One-hit kills on and off shows its state and is written to ff13.cfg at once. A change by a button or in the Dock was not tried there)
- [x] "Pause" holds the game, picture and sound, and says that it is held. It lasts until it is taken back here, or until the Dock was opened and closed. Turbo waits meanwhile (Thor Max, 2026-12-24: the picture stood still, the page said "Game paused", the Dock showed Resume, and after the Dock was closed the game ran and the pause was gone. The sound: the owner's hands-on test, 2026-12-24. Turbo waiting: see Comments)
- [x] "Options" opens the Dock's options page on the main screen (Thor Max, 2026-12-24)
- [x] During film cutscenes everything on the second screen is dimmed, turbo and speed too. A tap wakes it and does nothing else; it dims again after a few seconds while the film goes on (Thor Max, 2026-12-24: the opening film behind the title dimmed everything; a tap on a tab woke it and left the page as it was; five seconds later it was dim again)
- [x] For scenes of the game's own engine, a dependable sign is looked for, within an hour. Found, they dim too; not found, Comments say what was looked at, and it stays lit there (none found in about ten minutes of reading: see Comments)
- [x] JVM tests for the page, the pause with the Dock coming in between, and dimming and waking (`QuickActionsTest`, `CompanionTest`, `DockTest`, `PlayingOptionsTest`)
- [x] The owner gets a screenshot (`53-thor-actions.png`, `53-thor-paused.png`, `53-thor-dimmed.png`)

## Comments

### 2026-12-23: the logic, with a plain look

The ticket stays open: nothing of it has run on a device. The look is a later step.

**Built**

- Core `Companion`: the pages and which one is up (`Page`, `pick`, `page`, `shows`; else Party, else the first), Pause (the Dock's own hold), Options, dimming and waking. Core `QuickActions`: what is on "Actions" and what a tap does. `PlayingOptions.pickSwitchSpeed`: the speed saved as the options save it, without switching a faster one on. `Dock`: asks the game whether it is held, so that it says "Resume" over the Companion's Pause and takes it back as it closes; `toOptions`. Seam 1: `QuickActionsTest`, and new cases in `CompanionTest`, `DockTest`, `PlayingOptionsTest`.
- App: `ActionsPage`, the tabs in `CompanionView`, `GameActivity`, `DockDrawer.showOptions`. Dimming is `CompanionParts.dim`; with ticket 57, a dimmed metrics page counts as not there, so the Metrics display is back over the game.
- Hooks: `companion.c` (the film's sign, the picked speed), `buttons.c` (`whiterecomp_use_speed`), `dock.c` (the App asks for the Dock, for "Options"). Seam 2: `buttons-check.sh --hook` has the cases `speed_use` and `film`; passed on the Nova on 2026-12-23, with all the other cases, on the code merged with ticket 54.
- A film is the Runtime's own `xrc_movie_frame_us` within the last half second, which both movie players set.
- The preview (`CompanionPreviewActivity`): `--es page actions`, `--ez film true`, `--ez paused true`. The page was seen in it on the Nova on 2026-12-23; `film` and `paused` not.

**The engine's own scenes: no dependable sign found.** Looked at: the Runtime's own guess for its HUD scaling (`hle_d3d9.c`: no field, battle or menu update), which is true on the title, loading and other full screens too; the cutscene depth of field and blur clips (`ovr_game.c`), which only the scenes that use them run; the field's "idle" state (0080d100), which stays idle through action scenes; the research report, which names no single flag. They stay lit.

**Unseen, for the Thor Max** (every unticked item)

- That the screen dims in a film and nowhere else: the title menu and in-world video screens may play a movie too. That it stays dimmed through a film's own pause.
- Pause from the second screen: picture and sound held, buttons pressed meanwhile bring no "not responding", Start + Select still opens the Dock (it says "Resume"), Home and back.
- "Options" with the Dock closed and open; boosters and the speed in a running game, also with "Boosters" off.
- The page's fit in 596x344 dp, and the screenshot for the owner.

**Release notes**: no new permission, Upstream release, kit, storage layout or endpoint. A new Build is needed; without it the page says so. A speed or booster picked here is written to `ff13.cfg` as the options write it (and turns "Boosters" on there, as they do).

**Open decisions (owner)**

- The speed picked here is the option "Game speed". Without a button for the speed, the next game therefore starts at that speed, as after picking it in the options. The other way is a speed of the switch's own.
- The words, for the look step and you: "Actions", "Speed of the speed switch", "Pause", "Game paused, Tap to go on", "Options".

**Decided without asking**

- The page has no switch for "Boosters" itself: it has one for each booster below it. CP multiplier and Item drops go to their next value at each tap.
- The speeds: a step of 0.25x at a time, and 1.5x, 2x, 3x, 4x, 6x and 8x at one tap. 1x isn't offered, since the switch would then do nothing; with 1x in the options, 2x is shown.
- Hiding the Companion, its screen going and the option off take its Pause back; Home leaves the game paused. Turbo waits while the game is held.
- A tap keeps a dimmed screen lit for 4 seconds from the last one.
- A game library with ticket 52's hooks and not these counts as a Build from before.

### 2026-12-23: the look

Judged on made-up pictures at 1240x1080 from the Nova's preview (`53-look-*.png`), with a few taps on the page there; not seen on the Thor Max.

- **The speed:** "Game speed, for the switch below". Six common ones, and beside them any other between − and +. Exactly one thing has the edge of what is picked: a button, or that last block for a speed such as 2.5x.
- **The boosters:** the name, and what it stands at below, lit while on. One with more than two values has a dash for each of them, the present one full.
- **Pause** is the largest thing on the page. While the game is held it is white with "Game paused, Tap to resume" (the Dock's word), the only white block on the Companion, so that it isn't taken for one more booster.
- Everything to tap is 60 high at least, the narrowest (− and +) 54 wide.
- **Dimmed** is as it was (black at 78 %). In the pictures a lit switch and the white Pause are the brightest things left, a dark grey. Whether a dark room bears that is the owner's to say; it is one number, `CompanionStyle.DIM`.
- With a game Built before this: "Needs a new Build. In the Launcher, open Builds and pick “Build again”."

**Open decisions (owner)**: those words, in place of the ones listed above. That a held game wasn't told on the other pages is changed since the review (below).

### 2026-12-24: tried on the Thor Max

In a battle of chapter 7 and at the title. What the ticks above name was seen. Game-engine scenes (the arrival at Nautilus) stay lit, as expected. Unseen: a booster changed by its button or in the Dock, turbo while paused, the sound while paused.

### 2026-12-24: after the review, a held game is told on every page

Judged on made-up pictures at 1240x1080 from the Nova's preview; neither is seen over a running game.

**Open decisions (owner)**, as a Player sees it now:

- While the game is held, by the Companion's Pause or the Dock's, the bar under every page but Actions has one white block, "Game paused / Tap to resume", where the switches for turbo and speed stand. A tap goes on. "Hide" stays. The switches come back as they were: a turbo that was on is on again (`53-look-held-other-page.png`; JVM `CompanionTest`).
- Party and Battle keep what they showed when the hold began. A page that wasn't being read then, as after a change of tab while held, says "The game is paused." and "It is shown when the game goes on." (`54-look-held.png`; JVM `PartyPageTest`, `BattlePageTest`; that the hook keeps the last read while no frame runs is by its code).

### 2026-12-24: the last round on the Thor Max

- A booster changed in the Dock's options (One-hit kills) showed on the Actions page at once. A change by its button is still untried there, so the item stays unticked.
- Turbo on, the main menu opened: turbo pressed on into Paradigms. "Pause": two pictures 2 s apart were the same and the Dock's log says the game is held; after "Resume" turbo pressed on again. That no press is counted while held rests on the JVM tests, a held game showing none. The sound is still the owner's to hear.
- Pictures: `final-thor-actions.png`, `final-thor-party.png`, `final-thor-dock.png` (all five items).

### 2026-12-24: the owner's hands-on test

"hands on test all work" (the owner, on the Thor Max), to the four things they were asked to try: a fight with shifts by tap and their sound, the sound under Pause, the dimming in the dark, the metrics at arm's length. So the sound stops under Pause, and the dimming stays at 78 % black.
