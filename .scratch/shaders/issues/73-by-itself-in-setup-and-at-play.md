# 73: By itself, in setup and at Play

**What to build:** The Player needn't think of shaders: after the Build, setup goes on to prepare them, and Play does it whenever something is missing. They can skip it and play at once.

**Stories:** 6, 8 to 10, 13, 22, 23

**Blocked by:** 72 (A Shader pack for each driver, to rebuild and purge)

**Blocks:** 74 (Every shader in the game)

**Status:** resolved

- [x] Setup has the step "Shaders" after the Build. It starts by itself and can be skipped; skipped or done, setup is over **Thor Max: library put aside, Build in setup, the step began by itself, Skip, Done (73-07). JVM: SetupFlowTest**
- [x] **The shaders are a step of the Build as the Player sees it** (the owner, 2026-12-24): whatever starts a Build in the Launcher, setup or Builds, it goes on into the shaders by itself when something is missing, as the next step with its own progress bar, in the look of the Build's. The packs stay through a Build, so with nothing missing the step is over at once. Skipped, it follows the rule for skips below, and the Build counts as done either way **Thor Max: "Build again" went on into them on the Builds page (73-06). Over at once with nothing missing: JVM tests alone**
- [x] A device that was set up before gets it at the next Play, not a setup again **Thor Max, a device set up before: Play offered them after a purge. An App update itself: JVM tests alone**
- [x] At Play with something missing, the progress comes up with "Skip and play". When it is done, the game starts with no other press. With nothing missing, Play is as fast as before **Thor Max: the page, the game 0.3 s after the preparing with no press; "Skip and play" started it. Play with nothing missing: 121 ms the first time after a change, then 8 to 9 ms (the App's own log); before this ticket Play looked at nothing**
- [x] Skipped, it doesn't come again until something has changed: the driver, its version, an option that matters, a longer list, or a purge. What was made until then is kept **JVM: ShaderTurnTest, each change. Thor Max: after a skip the next Play started the game (8 ms)**
- [x] After a skip, Home's line says that shaders wait, and where to prepare them. The button stays Play **Thor Max (73-05)**
- [x] The options that matter say so, in the Launcher and in the Dock: "Shaders are prepared at the next start" **Thor Max: Settings (73-01) and the Dock (73-04), at Anti-aliasing**
- [ ] The question about a Conflict and the Sync before Play come first, the shaders after them, and the game last. Leaving at any of them starts no game **Unseen: the automatic Sync is off on both handhelds. In the code Play asks the sync first, the shaders second (LauncherActivity.play). Seen: B and Home on the progress page started no game**
- [x] It works with the controller: Skip has the focus at a place where Play pressed twice doesn't skip by mistake **Thor Max: at Play the focus was on a row that does nothing and A there skipped nothing; on the Builds page the D-pad reached "Skip"**
- [x] JVM tests: setup with the step, skipped and done; Play for each thing that can change; a skip that holds and one that ends **`SetupFlowTest`, `ShaderTurnTest`, `HomeTest`**
- [x] The owner gets screenshots of both places **In the run's folder, 73-01 to 73-08**

## Comments

### 2026-12-24: the logic part, tried on the Thor Max

**What was built**

- **Core:** `ShaderTurn` decides whether something is to be prepared first, keeps the skip and the last "nothing missing" in `files/shaders/play.txt`, and marks that a Build is followed by the shaders. `OptionsTable.preparesShaders` is the one place that says which options need other shaders: the graphics driver, anti-aliasing, interlaced 3D (ticket 69: no other graphics option does)
- **App:** `ShaderStepPart` (progress, a row, "Skip") is used by the page at Play (`ShaderPlayPage`), the Builds page and setup's new step "Shaders". The dialog "Stop and play" is gone: Play during a preparing shows the page
- **Nothing is held up** with an older game library, beside a Build or a move, or without the game

**For ticket 74**

- The App's list goes into `ShaderFiles.lists()` (the stamp that ends a skip) and into `Facts.brought()` in `ShaderFiles.look`
- `ShaderSettings` now has `interlaced`
- `ShaderFiles.look` runs on the screen's thread, at Play and as setup draws. With some 46,000 combinations the first look after a change reads two lists of 13 MB: time it, and move it to a thread if it shows

**Seen on the Thor Max** (Turnip, about 1,430 combinations): a preparing takes about 37 s, 16 s of it reading the game's files. No file `-` was made by a Play with today's code; the one of 27 MB from 10:13 (a library from before ticket 69) was deleted. Saves and options as before (`saves-thor-2`)

**Unseen:** an old Build with this App (JVM test alone), a preparing that fails or is stopped from the notification (the page's "Try again"), the low battery, a Build that ends while the App isn't in front, the Nova's screen. `home-check.sh` now expects "Step 8 of 8" and was not run

**Decided without asking**

- **What play has met holds nothing up:** the device's own list counts for Play only with anti-aliasing that nothing was ever prepared for. The game compiled the rest as it played
- **One skip is kept, not one for each driver:** skipped with Turnip, then changed to the other driver and back, it is offered again
- **A purge of either driver ends a skip**
- **The focus is on a row that does nothing,** and "Skip" takes no press in its first 0.7 s (a double tap)
- **Leaving (Home, another App, B) ends the wait at Play:** the preparing goes on, no game follows, and Play shows the page again
- **After a Build the preparing starts from whatever page the Launcher is on;** Home says "Shaders are being prepared"
- **A preparing begun on the Shaders tab is shown on the Builds page with "Skip" too,** in place of "Stop preparing"
- **Interlaced 3D says that shaders are prepared** although no list has its variants before ticket 74

**Open decisions (owner)**

1. **The wording,** with the screenshots: "Before you play", "No need to wait", "Skip and play"

### 2026-12-24: two things from the owner, on branch ticket-73-notifications (unseen on a device)

- **The screen stays on during a Build** (the owner's decision): while the step before it, the Build, or a preparing of shaders is at work and the Launcher is in front, so that setup goes through to "Ready to play" with the handheld put down. Also for a preparing begun with "Prepare now" or at Play. Not while either waits for a charger. The power button works as ever. One place decides (the core's `ScreenOn`, `ScreenOnTest`); the progress part no longer keeps the screen on by itself
- **Notifications are asked for at the first launch** (the owner's decision, in place of ticket 07's and 17's): the press that goes on from setup's Welcome step brings up Android's question, once, with a line there that says what they are for. A device set up without having been asked gets it at a press that starts a Build or a preparing, not at Play. The download no longer asks. `NotificationQuestion` (`NotificationQuestionTest`), `Notifications`

### 2026-12-24: the look

- **The Build has the shaders' bar,** `ProgressMeter`: share, time left, count. The share is the one it said in words before (`BuildProgress.percent`), nothing is made up. On the Builds page a line over both says "Build > Shaders", with a tick once the Build is done; setup has its list of steps for that
- **At Play:** "The game starts by itself when this is done." stands right under the heading, then the bar with the time left, then that it is much quicker with WhiteRecomp open and that no game follows if the Player leaves. The row with the focus says "You can skip this" and still does nothing
- **Home:** "Some shaders aren't prepared yet: Settings, Shaders." and "Shaders are being prepared: Play shows how far they are."
- **Options:** "After a change, shaders are prepared before the game starts."

**Seen on the Thor Max,** at 1920x1080 and with its screen set to the Nova's 1280x960 at 320 dpi: Play (A pressed twice, and once more later, skipped nothing), Builds, setup from the Build into the shaders, Home, Settings' options; at 1920x1080 alone the Dock's. **Made up for the picture:** the running Build at 44 % (a temporary build of the App). **Unseen:** the Nova itself, a long real Build with the bar, its last step, the pause for the battery.

**For ticket 74:** no page says before the start how long the preparing takes. With the whole set it is about 11 minutes on the Nova, which belongs on setup's Welcome page ("Time") and beside "Prepare now".

### 2026-12-24: review fixes

- **Settled by the owner (2026-12-24, "screenshots look good"):** the wording above. New, in the same voice and unseen: "Getting ready to play" / "Looking at which shaders the game still needs." with "Cancel", shown only when Play's look takes over 0.3 s
- A Build that ends in any way but done is followed by nothing and forgotten (seen on the Thor Max: cancelled, then no page redrawn for 15 s, on Builds and on Home)
- **Skip** ends a preparing that doesn't stop within 3 s, the list's making stops too, and the game never starts beside one. A skip is noted also while something else is in the way. Seen on the Thor Max by Skip on the Builds page, and by ending the App in the middle (3,880 noted, nothing blamed)
- **Play's look** runs on a thread of its own, begun when the Launcher opens; the files' sum is made again only when a size or time changed. Nothing changed, a new process: 52 to 53 ms on the Nova with the whole set, 60 ms on the Thor Max; after a change 0.5 to 0.9 s, off the screen's thread
- **Home** says that shaders wait whenever some do; the shared log has a line for each pack
- **The screen** (Thor Max, its timeout at 15 s): on from a Build through its shaders to "Ready to play" (51 s, untouched), off within 16 s after. Waiting for the Player to come back no longer counts as work
- **The notification question at setup's Welcome step stays unseen:** setup can't be reached without clearing the App's data. The core's `NotificationQuestionTest` covers when it is asked
- "Skip and play" on the "Before you play" page was pressed as the preparing was ending: the game started with no compiling process beside it

### 2026-12-24: open decisions settled

- **The owner:** the wording (confirmed, "screenshots look good"); notifications asked for at the first launch, and the screen on during a Build (new work, both built, above); the shaders as a step of every Build in the Launcher, with a progress bar (new work, built)
- **Waits for the owner:** the order of the Conflict's question and the Sync before the shaders, seen on a device only once the automatic Sync is on; the notification question at a first launch

### 2026-12-24: open decisions settled, second round

- **The owner:** "Getting ready to play" stays as it is; one skip is kept, not one for each driver; a purge of either driver ends a skip (all confirmed)
- **The owner, new work:** a preparing that ends tells so in a notification when the App isn't in front, also when it fails, as a Build does; the notification of a finished Build says to open WhiteRecomp for the shaders when some are to be prepared
- **The order of the Conflict's question, the Sync before Play and the shaders** is to be seen in ticket 34, with the Sync on

### 2026-12-24: a preparing tells that it is over (the owner's new work)

**What was built**

- **Core:** `ShaderNotice` beside `BuildNotice`: "The shaders are ready" / "FINAL FANTASY XIII can be played." (opens Home), or "Preparing the shaders failed" with the problem's sentence (opens the Shaders tab). None with the App in front, none for one that was stopped or skipped. It is asked once, when the whole preparing ends, so a compiling process that ends tells nothing, and nor does a wait for a charger (`ShaderNoticeTest`)
- **The Build's:** "The Build is done" adds "Open WhiteRecomp to prepare its shaders." when shaders are to be prepared next (`BuildNoticeTest`); the Build's process looks for that itself, only when the App isn't in front
- Both go through `Notifications.tell`. The permission is as it was

**Seen**

- **Setup's Welcome step** (Thor Max, the test App): the line on notifications, then Android's question at "Start" (80-01, 80-02). Allowed and refused (the test App cleared in between), setup went on to "Where the game goes" both times (80-03, 80-04). The test App was taken off again; it wasn't there before
- **The notification** (Thor Max, the real App): anti-aliasing to MSAA 2x, "Prepare now", Home while it compiled: "The shaders are ready" about 90 s later (80-05). Pressed, it opened Home with "Ready to play." (80-06). Back on FXAA 4x, `ff13.cfg` is as before and the pack is whole (46,525 of 46,525; 508 MB with the MSAA 2x part, 444 MB before)
- **Nova:** the same App installed, no Build needed: Home says "Ready to play." (80-07)

**Unseen:** the notification of a preparing that failed, and the Build's with the new sentence (JVM tests alone); that none comes with the App in front or after Stop on a device

**Decided without asking**

- One that Android ends (its 6 hour limit) tells nothing, like one that was stopped
- The notification goes when the Player is back in the Launcher or a new preparing starts, as the Build's does
- Its kind is named "Preparing shaders is over" in Android's settings

**Found, not built:** "Skip" pressed as a preparing is ending notes the skip after everything was made, and Home then says "Some shaders aren't prepared yet" over a whole pack until something changes or a preparing runs. The Thor Max was in that state before this try (the Shaders tab said 46,525 of 46,525); the preparing here ended it

### 2026-12-24: a skip with nothing missing

- **Fixed,** the fault found above: a skip is kept only while something is missing. A look reads the lists for a skipped state once and drops the skip when nothing is missing, so Home's line goes by what is missing, and a device left in that state comes right at its next look without a preparing. Looks stay off the screen's thread (`ShaderTurnTest`: the skip noted after the last batch and after the record was deleted, and one whose rest was compiled since; both failed first)
- **Seen:** the App installed on both handhelds, Home says "Ready to play." on each (80-08, 80-09). Neither was in the faulty state any more, so the self-repair is **unseen on a device** (JVM tests alone)
