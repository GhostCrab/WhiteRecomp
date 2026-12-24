# 52: The Companion, with turbo and speed

**What to build:** While the game runs on the main screen, the Thor Max's lower screen shows the **Companion**, with two switches: turbo and the game speed. It can be hidden there, shown again from the **Dock**, and switched off in the options. The controller and the sound stay with the game.

**Stories:** 1 to 6, 8 to 11, 17, 31 to 37

**Blocked by:** None (can start immediately)

**Blocks:** 53 (Quick actions and dimming), 54 (The party page), 57 (The metrics page)

**Status:** resolved

- [x] The Companion comes up by itself on the device's own second screen once the game draws, laid out for 1240x1080 and thumbs. TVs and cast displays get none (Thor Max; TVs and cast displays by `CompanionTest` alone, none at hand)
- [x] It takes touches and never the focus: after taps, the controller still plays the game, with no press lost or added. The game's sound is as loud as without it (Thor Max: focus stayed on the game, the D-pad moved the title menu after taps, sound going on and the music volume unchanged)
- [x] Gone on Home and when the game ends, back with the game as it was. A second screen that goes away and comes back takes nothing from the game (Thor Max: Home, quitting, screen locked and opened; a screen going and coming only on the Nova's simulated one)
- [x] "Hide" gives the screen back to Android. The Dock's first page then has "Show second screen", and "Hide" while it is up; it has neither on a device with one screen or with the option off. The next game begins with it shown (Thor Max; the next game's start by `CompanionTest`, the Dock with the option off by `DockTest`)
- [x] The options page has "Second screen", on by default, only where there is one (Thor Max and Nova)
- [x] With the App opened on the lower screen, Play starts the game on the upper one while the option is on, and leaves things as they are now while it is off (Thor Max, with the option on and off)
- [x] **Turbo:** a tap has Accept pressed 10 times a second until the next tap. Clearly lit while on. It waits while the Dock is open, and is off at a game's start, after Home, and when the Companion is hidden or gone. The turbo button works by itself as before (Thor Max: its Accept loaded a save, lit; stayed lit with the Dock open, off after Hide and Home. The rate, the waiting and the button by the hook's own test)
- [x] **Speed:** a tap goes between normal and the picked speed, 2x if none was. The switch shows the speed the game runs at, also after a change by a button or in the Dock. With "Boosters" off it works too, and no other booster goes on (Thor Max: 2x with "Boosters" off and none on; then 4x by the speed's button and 2x from the Dock, both shown by the switch)
- [x] With a game Built before this, the switches say that a new Build is needed, and Home says that the Build is out of date (Thor Max, with the Build that was there; Home says it on both)
- [x] The core decides what is shown and what a tap does; JVM tests for turbo's and the speed's every way on and off, hiding, the display coming and going, and one screen (JVM tests: `CompanionTest`, and new cases in `DockTest`, `OptionsTableTest`, `PlayingOptionsTest`)
- [x] The hooks' own tests have turbo held from outside and the speed switched with "Boosters" off; the ledger has its rows and the Android constraints what the second display does (`buttons-check.sh --hook` passed on the Nova, cases `turbo_outside`, `speed_outside`, `speed_outside_early`; ledger row "Companion: turbo and the game speed"; three rows in the Android constraints)
- [x] On the Nova nothing of it is seen. The owner gets a screenshot of the lower screen (Nova; `52-thor-*.png`)

## Comments

### 2026-12-23: the logic, with a plain look

The ticket stays open: what only the Thor Max can show is unseen, and the look is a later step.

**Built**

- Core `Companion`: whether it is up, the bar (turbo, speed), the taps, the Dock's entry, which display is the second one. Seam 1: `CompanionTest`.
- Core `Dock`: the item between Metrics and Options. `OptionsTable`: the option "Second screen" (`WHITERECOMP_SECOND_SCREEN`), in the table of a device with a second screen alone. `PlayingOptions`: a change of it goes to the App, not to the game.
- App: `CompanionScreen` (the Presentation, the displays, ten refreshes a second), `CompanionView` (page above, bar below), `CompanionStyle`, `CompanionPageView`, `CompanionPages`; `GameActivity`, `DockDrawer`, `LauncherActivity` (Play from the lower screen).
- Hooks: `companion.c` (new), turbo held from outside and the speed switch in `buttons.c`, started by `dock.c`. Seam 2: `buttons-check.sh --hook`.
- Debug APK: `CompanionPreviewActivity`, the Companion with a made-up game, on the screen, as a 1240x1080 picture, or in a window on a second display (its header has the commands).

**Seen on the Nova** (Android 13, one screen)

- Home says "This Build is from an older WhiteRecomp." with the Build from before. A new Build from the App took under a minute and links; the game starts with it, 60 FPS in the opening, the Dock has Pause, Metrics, Options, Quit game, and Settings' Options has no "Second screen" row (between "Size" and "Controls"). No crash in the log.
- With the test App on a simulated second display (`overlay_display_devices` 1240x1080/320, removed again): the window comes up there, taps switch turbo and speed, the focus stays on the first display, the window goes with the display (turbo off) and comes back with it, "Hide" takes it away. A simulated display stands in for the Thor Max's only so far: the preview takes it although it isn't built in.

**Unseen, for the Thor Max** (every unticked item)

- That `Display.getType()` answers built in for "Screen-2"; if not there is no Companion at all. Its density (`dumpsys display`): the preview assumes 320.
- In the real game: turbo pressing, the speed switch with "Boosters" off, the controller and the sound after taps, Home, screen lock, Hide and Show from the Dock, a game Built before this.
- The Launcher on the lower screen: Play with `setLaunchDisplayId(0)`. The game shares the Launcher's task (`singleTask`), and whether Android moves that task to the upper screen has not been seen.
- The Dock with five items on the upper screen.

**For the later tickets**

- A page: a core class that decides what is on it, a `CompanionPageView` in its own file (`view`, `update` ten times a second, `shown`), and one line in `CompanionPages.of(game)`.
- `CompanionStyle`: every measure, color and type size.
- `CompanionView` owns the page that is up (`up`, now the first): 53's tabs go there, and the choice of page goes into the core `Companion`, which 55's pin and 57's "hide the Metrics display" need.
- `Companion.up()` is "something is on the second screen": nothing is read for it otherwise. `CompanionScreen.sync()` is to be called after any change of the core's state from outside; `GameActivity` passes such changes on (`companionOption`, `showCompanion`, `dockOpen`).
- 53: the boosters and the speed pick go through `GameActivity.playing()` (`PlayingOptions.choose`), pause through the hook's `hold`; turbo must wait then, as it does for the Dock (`Companion.dock`).
- 54: a hook file of its own beside `companion.c`, started from `whiterecomp_companion_start` or from `dock.c`; a game Built without it shows as `UnsatisfiedLinkError`, as `GameActivity.speed()` handles it.
- 57: `MetricsFeed`, `MetricsView` and `GameActivity.metricsFeed` are what the Metrics display uses.

**Release notes**: no new permission, Upstream release, kit, storage layout or endpoint. `ff13.cfg` gets the line `WHITERECOMP_SECOND_SCREEN` once the option is changed. A new Build is needed for the switches. A failure leaves the second screen empty and the game playing.

**Open decisions (owner)**

- The words, for the look step and you: "TURBO", "On", "Off", "SPEED", "Hide", "Needs a new Build", the option's line "Turbo and the game speed on the other screen while you play." (to be widened when pages come).

**Decided without asking**

- "Second screen" is on the options' first page, under "Screen", not behind Advanced.
- Switching the option off and on again shows the Companion, also after "Hide".
- The Dock stays open after "Show second screen" or "Hide second screen".
- Turbo stays lit while it waits for the Dock.
- The second screen stays awake while the Companion is on it.
- The speed switch shows the Runtime's note at the top left of the game, as the speed's button does.
- Where Android doesn't say that a display is built in, or refuses the window, there is no Companion.
- From the lower screen, going back to a running game also goes to the upper one.

### 2026-12-23: the look

Judged on made-up pictures from the Nova (1240x1080, the preview); no eye or thumb has been on the Thor Max's lower screen yet. The ticket stays open for that try.

**What it is**

- **The bar:** a switch that is on is a full ice blue block with dark words, the only such block on the screen. Off is a dark card with quiet words. "Needs a new Build" has only an edge, no ground. 92 of 540 high, about 11 mm on the Thor.
- **The measures** are for a screen of 620 by 540, whatever density Android gives it (`CompanionStyle.on`), so the unproven density no longer matters. Made at 320 and at 420 dpi the picture is the same to the pixel; in the real window on a simulated 1240x1080 display at 420 dpi it was laid out right, turbo and a tab took their taps, and the focus stayed on the first display.
- **One is two pixels there, 0.12 mm:** what is tapped on a page is 60 high at least (7 mm), and the smallest type is 16, which looks like 12 on a phone.
- **The tabs** are words, the page that is up on a soft ground in ice blue, like the Launcher's. The pin (55) stands at the right end, 88 wide: "Pin" with an edge, "Pinned" while it holds.
- **`CompanionStyle`** has the measures, type and colors for all pages, **`CompanionParts`** the shared Views: `look(View, Look)` for every ground, `heading`, `body`, `label`, `number`, `role`, `empty`, `card`, `button` with `pick`, `usable`, `row`, `ends`, `SwitchRow`, `tab`, `pin`, `Bar` for HP, `dim`. Yellow and red are the Metrics display's: `colors.xml` has them for the Companion, `MetricsView` its own, and the two are to stay the same.

**What fits,** tried with made-up pages. A page has 596 by 344 between the tabs and the bar.

- **Battle:** the deck in two columns at the left (62 parts), the members at the right (38 parts), three rows each. A paradigm is about 21 by 13 mm. "Relentless Assault" fits on one line, a name of two lines too, and HP of five digits.
- **A deck of eight** (ticket 56's most) fits as four rows, 78 high (9 mm). A name on two lines then pushes its roles out: with more than six, one line that ends in "…".
- **Six in one column** would be 49 high each, below the 60: two columns it is.
- **Party:** six cards in two rows, with CP and up to two lines of roles, are full. There is no room for equipment in the same view: ticket 54 needs a second view, or fewer characters at a time.
- **Actions:** four booster rows beside six speeds, "Pause" and "Options". **Metrics:** ticket 57's page came while this was made. It has its own layout and measures and hasn't been looked at with this style yet.

**Unseen:** the size and brightness in the hand, and whether a thumb finds the bar without a look. The roles' colors: Commando's red and Ravager's blue are after the game's own (ticket 51's picture), the other four were chosen and not compared with it.

**Open decisions (owner)**

- The words are now "Turbo", "Game speed" (as in the options), "On", "Off", "Hide", "Needs a new Build", and for later "Pin", "Pinned", "Down".

**Decided without asking**

- Android's setting for larger letters has no effect on the Companion: its room is fixed, and larger ones would push something out.
- A member below a third gets a yellow card, one who is down a red one with "Down" in place of the number: the whole card, to be noticed from the corner of the eye.
- What can't be tapped is paler, not gone. Dimmed is black over everything, with a lit switch still to be made out.

### 2026-12-23: tried on the Thor Max

With the App and a Build from 99dbed3 (the look and the metrics page, before 53 and 54 came in). The Build took under a minute.

- Screen-2: `Display.getType()` answers built in, 1240x1080 at 369 dpi, marked for presentations. The look lays out as made.
- The session played a copy of `steam/ff13-01.dat` as number 12 (the same bytes as the Thor's own `ff13-01.dat`), put into the Shared save folder, since adb may not write into the game's save folder. Removed afterwards from both (`run-as` for the game's folder). Saves, achievements file and `ff13.cfg` as before.
- `quit_from_dock` (`device-checks/adb.sh`) went three presses down to "Quit game", which is the fifth item now: fixed, four.

**Seen, not changed**

- The Dock with five items: "Quit game" is cut a little at the bottom of the screen. The column scrolls to it.
- After Home or a locked screen the metrics page's graph has a red block for the frames of the time away. It reads what the Metrics display reads.
- With "Boosters" off the speed's button does nothing, as before; the switch works.
- With the option off and the game on the lower screen, Start + Select didn't open the Dock.

**Unseen:** the second screen going away and coming back (it can't be taken from the Thor), a TV or cast display, and what turbo and the switch feel like in the hand.

**Found beyond the ticket: the play time jumps after play at a speed other than 1x (Upstream's)**

`bst_update` (`gen/src/overrides/ovr_game.c`) puts back only the low 32 bits of the 64-bit play time counter after an update at another speed, so a wrap of the low word can be carried more than once. Seen with this Build, which has no hook of ticket 51's: the menu showed 11:52:03 at 23:17:34 (speed 1x; loaded about 23:17:03 from a Save at 11:51:32) and 023:52:26 at 23:22:10, where the clock gives about 11:56:39. That is 11:55:47 too much, three times the 3:58:36 of one wrap. Speed: 1x until 23:19:46, then 4x (2x for some ten seconds at 23:20:10) across the wrap due about 23:21:21. One try. Not fixed here: a matter for an issue on Upstream, which is the owner's to send. A Save made afterwards would keep the wrong time.

### 2026-12-23: open decisions settled

- **The play time that jumps by 3:58:36 for each wrap counted twice at a speed other than 1x** (the owner): Upstream's problem. It isn't fixed or worked around here, and the party page shows the play time as the game has it.

### 2026-12-23: the Dock with five actions fits

On the Thor Max "Quit game" was cut at the bottom. With five actions everything in the Dock stands a little closer (`DockDrawer.ROOMY_UP_TO`); the buttons are as high as before, and with four, as on the Nova, nothing changes. Seen on the Nova set to the Thor's 1920x1080 at 369 dpi for the picture (`52-look-dock-thor-size.png`), with seven lines of numbers; not on the Thor Max itself.

### 2026-12-24: after the review

- The option's line is "Your party, paradigms, turbo and more on the other screen while you play."
- A window that fails after it is shown is taken away again (by the code; no such failure was made).
- The ledger has a row for `WHITERECOMP_SECOND_SCREEN` and `WHITERECOMP_COMPANION_PIN`.

### 2026-12-24: one screen, with the final code (the Nova)

The App of c2b4c4b and a Build of it made by "Build again" (4 of 307 files, under a minute). One start, the newest Save loaded and not written.

- Nothing of the Companion: no presentation window (`dumpsys window windows`), no line about it in the App's log, no "Second screen" row in the Launcher's options (the page scrolled through) or the Dock's, and the Dock has Pause, Metrics, Options, Quit game.
- With "Boosters" off (`XRC_BOOST=0` for this start): turbo's button, held at the title, opened the list of saves. The speed's button left the speed at 1.00x, as before. With "Boosters" then switched on in the Dock it gave 2.00x and, pressed again, 1.00x; every other booster stayed off in the log's line.
- Found beyond the ticket: with the Metrics display at Full at the top right of the Nova it covers the game's minimap, so `play.sh load` (`on_the_field`) says that the field doesn't come up when it has.
