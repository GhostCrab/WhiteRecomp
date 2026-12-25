# Spec: the WhiteRecomp Android App

Status: ready-for-agent

Vocabulary: `GLOSSARY.md`. Decisions on record: ADR 0001 (the **Bundle** is fetched from **Upstream** on the device), ADR 0002 (Upstream stays untouched: hooks before patches, touchpoints ledger), ADR 0003 (a fork-built **Toolchain kit**), ADR 0004 (Turnip through a fork-owned asset hook). Upstream internals relied on: `docs/upstream-touchpoints.md`. Upstream's mod support: `docs/upstream-mods.md`.

**Replaced in part (2026-12-23)** by `.scratch/saves-and-first-beta/spec.md` and ADR 0005. No longer true below: Steam's copy or the newer one winning a sync (story 50, CloudSync), the GitHub token and the private repo (story 65, HttpPort, UpdateCheck, "Releases, CI and repo"), the App's name and icon ("Shape"), and that the App may never be public ("Releases, CI and repo", "Out of Scope"). Contacting Upstream is still the owner's decision alone. No longer out of scope: metrics over the running game (`.scratch/metrics-on-screen/spec.md`), a second screen (`.scratch/second-screen/spec.md`) and mods (`.scratch/mods/spec.md`).

## Problem Statement

I own FINAL FANTASY XIII on Steam and play on Android handhelds (an AYN Thor Max and a Retroid Pocket Nova). Upstream can produce an Android build, but only from a PC. Its desktop **Launcher** cross-compiles the game, writes and signs the APK, and leaves me to get about 15–60 GB of game data onto the device: either split "data APKs" installed with `adb install-multiple`, or the game folder copied over by hand. Nothing on the device helps me install, update, sync saves or change options. In the game, upstream's options menu and touch controls aren't designed for a small handheld screen, and I can't see performance metrics. I want the game to feel like a native Android app on my handheld, built and maintained entirely on the device.

## Solution

A lightweight Android **App** that I install once and that handles everything else on the device:

- I sign in to Steam in the App. It downloads my copy of FINAL FANTASY XIII, fetches Upstream's runtime, **Builds** the game natively for my device, and starts it.
- The App keeps my saves in sync with Steam Cloud and offers boosters and graphics options before launch.
- It updates itself from the fork's GitHub releases.
- In the game, a slide-out **Dock** shows performance metrics and gives quick controls.

Upstream's desktop launcher, and every Upstream file, stay unchanged, so the fork can keep pulling Upstream's improvements.

## User Stories

### Installing and first run

1. As a player, I want to install one small APK, so that the App doesn't take up much space before I've decided to use it.
2. As a player, I want a guided first-run setup (Welcome → Storage → Steam sign-in → Download → Prepare → Build → Done), so that I'm never left wondering what to do next.
3. As a player, I want setup to resume at the step I left, so that closing the App or rebooting doesn't start me over.
4. As a player, I want every setup step to work with my handheld's controller, so that I don't have to touch the screen.
5. As a player, I want touch to work everywhere too, so that I can set up on a phone.
6. As a player, I want setup to say before it starts how much space and time it needs, so that I can prepare my device.

### Storage

7. As a player, I want to choose where the game goes (App storage, my SD card, or a folder I pick), with free space shown for each, so that I can put 20–60 GB where I have room.
8. As a player, I want App storage as the recommended default that needs no special permission, so that the simple path stays simple.
9. As a player, I want the App to ask for "all files" access only when I pick an SD card or custom folder, so that I'm not asked for a broad permission I don't need.
10. As a player, I want to be told that App storage is deleted if I uninstall the App, so that I'm not surprised.
11. As a player, I want to change the storage location later in Settings and have the App offer to move the files, so that my first choice isn't permanent.

### Steam

12. As a player, I want to sign in to Steam by scanning a QR code with the Steam mobile app, so that I never type my password on a handheld.
13. As a player, I want to sign in with my username and password instead, with Steam Guard (approve in the Steam app, or a typed device or email code), so that I can sign in without a second device.
14. As a player, I want the App to keep only a sign-in token, never my password, so that my account is safe.
15. As a player, I want signing in on the App to leave my other Steam sessions signed in, so that I'm not kicked off my PC.
16. As a player, I want the App to check that I own FINAL FANTASY XIII, so that I get a clear answer instead of a failed download.
17. As a player who owns only another regional edition, I want a clear "this edition isn't supported" message, so that I know why it won't work.
18. As a player, I want the App to sign me out cleanly when Steam revokes the token, and ask me to sign in again, so that I'm not stuck.

### Downloading the game

19. As a player, I want the App to download the game from Steam on the device, so that I don't need a PC.
20. As a player, I want the download to run in the background with progress in a notification, so that I can leave the App.
21. As a player, I want to pause and continue the download, and have it survive dropped connections and reboots, so that a 20–60 GB download is practical.
22. As a player, I want a cutscenes switch ("Include cutscenes, +~43 GB"), on by default when there's room, so that I can save space on a small device.
23. As a player, I want every file checked against Steam's records, so that I never play on corrupt data.
24. As a player, I want a "Repair from Steam" action that re-downloads only damaged or missing files, so that I can fix problems without starting over.
25. As a player, I want the download to stop with a clear message when space runs out, so that it doesn't fill my device.

### Preparing and Building

26. As a player, I want the App to fetch Upstream's runtime and the Toolchain kit automatically during setup, so that I don't need to know they exist.
27. As a player, I want everything the App downloads checked against a known SHA-256, so that a tampered or broken download is never used.
28. As a player, I want the App to Build the game natively for my device on the device, so that it runs at full speed.
29. As a player, I want the Build to run in the background with progress, an ETA and a log, so that I can see it's working during a long build.
30. As a player, I want the Build to pause when the battery is low and no charger is plugged in, and resume on its own, so that it doesn't drain my handheld flat. Heat never pauses it: Android throttles the chip itself (ticket 04: CPU sensors spiked to 95-96 °C while Android's thermal status stayed normal; ticket 06: inside the App the hottest one averages 94 °C for a Build of 5 to 6 minutes).
31. As a player, I want the Build to resume from where it stopped after a cancel, crash or reboot, so that I never lose finished work.
32. As a player, I want to cancel a Build, so that I can use my device for something else.
33. As a player, I want a builds page with the current Build and a history of past ones (time per step, result), so that I can see what happened.
34. As a player, I want to share a Build log easily, so that I can report a failed Build.
35. As a player, I want the App to use as many parallel jobs as my RAM allows and no more, so that the Build doesn't crash from running out of memory.
36. As a player who knows what they're doing, I want an Advanced section to change the optimization level and switch on link-time optimization, so that I can trade Build time for speed.
37. As a player, I want the App to tell me when my built game is out of date (after an App update that pins a new Upstream release) and offer to rebuild, so that I'm never on stale code.

### Playing

38. As a player, I want one big button on Home that always shows the next action (Set up, Download, Build, Play), so that playing is one press once everything's ready.
39. As a player, I want the game to start straight into full-screen play with my controller, so that it feels like a native game.
40. As a player, I want a game crash, or a game library that fails to load, to leave the App running and show what happened, so that I can retry or report it.
41. As a player, I want the game to play offline once it's built, so that I can play anywhere.
42. As a player, I want Upstream's touch controls and everything its in-game options menu can do still available, so that I keep everything Upstream already offers. (The App's options in the Dock replace that menu: ticket 25.)
43. As a player, I want the game's 35 achievements tracked with in-game pop-ups, so that progress still feels rewarded.

### Options

44. As a player, I want boosters on the options screen, so that I can make the game easier before launching it.
45. As a player, I want the graphics options Upstream allows on Android (resolution, FPS, shadows and the like), so that I can balance looks against battery.
46. As a player, I want options I change while I play to show up in the App's options screen, so that the two never disagree.
47. As a player, I want options that need a rebuild marked as such, and everything else applied at the next launch, so that I know what a change costs.
47a. As a player, I want to choose which button does what in the game, and give my handheld's extra buttons a job (another button's, turbo, or a booster's switch such as game speed), so that the controls suit my hands and my device.
47b. As a player, I want the same options while I play as in the Launcher, taking effect at once where the game can, so that I can judge a change where it matters.

### Saves

48. As a player, I want my saves synced with Steam Cloud before I play and after I quit, so that I can carry on from my PC.
49. As a player, I want a save to be uploaded right after the game writes it, so that a crash or dead battery doesn't lose it from the cloud.
50. As a player, I want the side that changed to win a sync, and the newer save to win when both changed, so that sync does the obvious thing.
51. As a player, I want every save the App is about to replace backed up first, so that a bad sync can always be undone.
52. As a player, I want a "Sync now" action and the last sync time shown, so that I'm in control.
53. As a player, I want sync skipped quietly when I'm offline and done when I'm back online, so that offline play just works.
54. As a player who used Upstream's own Android build, I want my existing saves picked up automatically from the shared save folder, so that I can switch to the App without losing progress.

### The Dock

55. As a player, I want to open the Dock with a swipe from the screen edge or a controller button chord, so that I can reach it without leaving the game.
56. As a player, I want the Dock to show FPS and frame time, so that I can see how the game runs.
57. As a player, I want the Dock to show battery level and temperature, SoC temperature, CPU clocks, RAM use and power draw, so that I can judge thermals and battery life.
58. As a player, I want to pause the game, open the options, or quit from the Dock, so that common actions are one gesture away.
59. As a player, I want the Dock to cost no frame rate while it's closed, so that it never hurts my game.
60. As a player, I want the Dock sized for a small handheld screen and fully controller-navigable, so that it suits my device.

### Updates

61. As a player, I want the App to check the fork's releases for a new version and offer it, so that I stay current without hunting for APKs.
62. As a player, I want updates downloaded with resume, checked by size and SHA-256 and only from GitHub's own hosts, so that a bad download is never installed.
63. As a player, I want updates installed through Android's normal installer, never while a game or Build is running, so that nothing breaks mid-session.
64. As a player who wants new things early, I want an opt-in beta channel, so that I can test pre-releases.
65. As the fork owner with a private repo, I want to enter a read-only GitHub token once in Settings, so that updates and Toolchain kit downloads work from private releases.

### The fork owner

66. As the fork owner, I want no Upstream file ever edited, so that pulling a new Upstream release never conflicts.
67. As the fork owner, I want each App release to pin one Upstream release (recorded with its SHA-256) that I've tested, so that Upstream changes never reach players untested.
68. As the fork owner, I want every Upstream internal the App relies on listed in the touchpoints ledger, so that I know exactly what to check on an Upstream upgrade.
69. As the fork owner, I want Runtime changes made with fork-owned C files or link-time wrapping, and text patches only as a last resort, so that hooks survive Upstream edits.
70. As the fork owner, I want the Toolchain kit built reproducibly in CI and published as a release asset, so that I don't need a Linux machine.
71. As the fork owner, I want App builds and the core's tests in CI, so that every push is checked.
72. As the fork owner, I want App versions of their own (`vX.Y.Z`, with pre-release tags for beta), with release notes naming the pinned Upstream release, so that versions never collide with Upstream's.
73. As the fork owner, I want nothing of Upstream's Runtime or translated code in any APK, repo or release of the fork, so that the fork never redistributes Upstream's unlicensed code.
74. As the fork owner, I want the App to install beside Upstream's own Android build without conflict, so that I can compare the two.

### Coverage and diagnosis

75. As a Snapdragon 8 Gen 2 handheld owner, I want the App fully supported on my device, so that the main target is solid.
76. As a player on another chip, I want the App to run where it can and to tell me clearly when my device isn't supported, so that I know where I stand.
77. As a tester, I want a readiness check (Vulkan, driver, RAM, free space) and an easy way to share logs, so that my reports explain themselves.

## Implementation Decisions

### Shape

- **The App is its own top-level project** (`whiterecomp-android`), beside the untouched Upstream files. Package `io.whiterecomp.android`, labelled "WhiteRecomp". Java 17, plain Android Views built in code: no Kotlin, Compose or AndroidX. Gradle; arm64-v8a only; minimum API 29; Vulkan required. Marked as a game for Android (`isGame`, the game category), and VIBRATE declared for controller rumble (a permission Android grants without asking). No storage permission for the **Shared save folder**: on the Nova the Runtime reads it without one (ticket 05). GPL-3.0-or-later, so code can come from peanuts-native and ff9-recomp-android (both GPL-3.0).
- **Two layers.** A **core** of plain Java, with no Android classes, makes every decision. A thin **Android shell** (Activities, Views, foreground services, the game Activity, the Dock) renders state and carries out what the core decides.
- **Two processes.** The Launcher runs in the main process. The game runs in a separate `:game` process, so a crash leaves the Launcher alive. An invisible Activity lies between the two, because Android closes the screen right below a crashed one (ticket 11).
- **Home tells how a bad ending came about.** The game leaves marks of its run in the App's private folder; the core reads them with Android's record of the ended process (`ApplicationExitInfo`, Android 11 and newer) and gives a sentence and the last lines of the log; the button stays Play. They stay until the game is started again or the App is closed and opened afresh. A quit shows nothing. A game that Android closed in the background never starts over by itself (ticket 11).
- **Android's own backup is off** (`allowBackup="false"`). Saves leave the device only through the App's Steam Cloud sync (stories 48–54), so a second, invisible cloud copy can't restore stale saves over it.
- **The game is landscape, either way up** (`sensorLandscape`).
- **The game starts only once its files and game library are in place.** Until then Home's button says Set up, Download or Build, so the Runtime's own "game not found" screen and its "all files access" prompt never show (ticket 05). Tapping the App's icon while the game runs returns to the running game, never a second copy.
- **The game Activity is a Java subclass of Upstream's NativeActivity.** The Runtime keeps starting through its own NDK glue, and the subclass layers the Dock's Views on top.

### Core modules and their external interfaces

The core talks to the world only through these **ports** (interfaces the shell implements and tests fake):

- **SteamPort**: sign-in (QR with challenge-URL refresh; password with a Steam Guard callback), sign-in token persistence, ownership check, depot manifest fetch, depot chunk fetch (decrypted and decompressed), cloud file list, download and upload.
- **HttpPort**: GitHub release metadata and asset downloads with Range resume, with an optional token header. Its adapter, `UrlHttp`, is in the core, since the PC command and the App share it (ticket 18).
- **FileStore**: the files and folders under the chosen storage root and the App's private folder; free space.
- **ProcessRunner**: runs a program (the Toolchain kit's clang and lld) with arguments and environment, streams its output, and can kill it. The shell's adapter starts the kit's programs through Android's loader, `/system/bin/linker64` (ADR 0003).
- **DeviceState**: total and free RAM, core count, thermal status and headroom, battery level and charging state, free space per storage root.
- **Clock**.

Core modules (deep modules with small interfaces):

- **SetupFlow**: the setup steps as data (Welcome → Storage → Steam sign-in → Download → Prepare → Build → Done). Each step has a completion test against current state. Given the state, it answers "which step now?", so setup resumes anywhere.
- **StorageChoice**: lists the candidate roots (App storage, SD card when present, a picked folder) with free space, says whether "all files" access is needed, and turns a picked folder into its path. Wherever the game goes, a Build also needs about 1.2 GB of the App's private folder at its peak (the sum of the sizes measured in milestone 0: `docs/milestone-0-report.md`), and the step counts it.
- **GameMove** (ticket 15): brings the game's files to another place: it copies them all, switches the game over, then deletes the old ones, and goes on from its record after being cut short anywhere. On one volume it renames the folder.
- **LauncherPage** (ticket 15): which page the **Launcher** shows when it is opened, made again by Android or finds the device changed.
- **DepotPlan**: given a manifest, the files already on disk and the cutscenes switch, produces the download plan: files to fetch, files already valid (size and SHA-1 match), skipped cutscene files replaced by Upstream's tiny stand-ins (the file's first 4 KB, as Upstream's packer does), and space needed (plus a 256 MB margin). The same plan drives Repair.
- **DepotDownloader**: runs a plan through SteamPort with 8 workers, round-robin servers, 10 retries with exponential backoff (up to 30 s), writes at chunk offsets into a partial file, and renames it into place after a SHA-1 check. Pause and resume. Only depot 292122 (North America / Europe) of app 292120.
- **UpstreamFetch**: knows the pinned Upstream release (tag, asset name, SHA-256), downloads that asset, finds the embedded Bundle in it, and unpacks the Bundle parts the Build needs. A Java reader of Upstream's `FFBUNDL2` format, with its `.lzma` blocks decoded by xz-java. The asset is Upstream's Linux ARM64 tarball (`WhiteRecomp-<tag>-linux-arm64.tar.gz`, 54 MB for v0.0.43), the smallest asset whose Bundle carries every Build part; ticket 03 found every asset carries the same ones. Unpacking into a folder an older Bundle filled also deletes the files under the Build parts that the new Bundle no longer has (Upstream's `bundle_prune`), so an Upstream upgrade leaves no stale translated pages for the Build to compile.
- **ToolchainKitFetch**: downloads the pinned Toolchain kit release asset (a zip: `bin/clang`, `bin/ld.lld`, Clang's headers; about 52 MB, 143 MB unpacked), verifies its SHA-256 and unpacks it with `java.util.zip`, which keeps no file modes, so the programs' modes are set after unpacking.
- **Prepare** (ticket 18): setup's Prepare step. It runs UpstreamFetch and ToolchainKitFetch, both over one `Download` with resume, into `files/build` in the App's private folder, and keeps a record of what each folder was unpacked from, so that a step already done is passed over and one cut short goes on.
- **BuildPlanner**: from the unpacked Bundle layout and the build options, produces the Build plan: one compile job per translated page and runtime source, mirroring Upstream's Android compile flags, defines (`XRC_FRAME_LIMIT=60`, `XRC_NO_TOOLS`), PGO profile and link line (libraries, the NDK glue, the file-access `--wrap` list, `libmain.so`). Defaults: PGO at `-O2`, no LTO. Parallel jobs = min(cores, free RAM ÷ 512 MB), counting every core, parked ones too (`availableProcessors()`, not `nproc`: ticket 06). Clang is called with `-no-canonical-prefixes`, and the link runs in two steps, since Clang can't start the linker inside an app: `-###` gives the `ld.lld` command, which then runs through the loader. The plan can pause (battery low and no charger plugged in: a phone held at a charge limit reports "discharging" while plugged in, as the Nova did in ticket 04, so the charger's presence counts, not the charging status) and resume (finished objects are kept and skipped). Heat never pauses it: Android throttles the chip itself. The link runs ld.lld on one thread (`-Wl,--threads=1`: threaded, it aborted in 2 of 26 links on the Nova, ticket 04). A Build is stale when its inputs (pinned Upstream release, Toolchain kit, build options) differ from the last successful Build's record.
- **BuildRunner**: carries out a plan through ProcessRunner. Progress is weighted by time and only moves forward.
- **GameBuild** (ticket 19): one Build from beginning to end, over BuildPlanner and BuildRunner: it puts the game library in its place, writes the last Build's record, keeps the per-step history and the logs (BuildHistory), and remembers a Build that was cut short. The Upstream release, the kit, the options and the App's own C files make a Build out of date.
- **CloudSync**: a three-way sync between the game's own save folder and Steam Cloud, using each file's last-synced SHA-1. A side that changed alone wins; when both changed, the newer timestamp wins; on the very first sync, Steam's copy wins. Every file about to be replaced is backed up first. Triggers: before launch, after the game exits, on a save written during play, and "Sync now". Skipped while offline. The **Shared save folder** is left to the Runtime and isn't part of the sync.
- **OptionsTable**: the launch options as data (key, label, allowed values, default, needs-rebuild flag). Covers boosters and every option Upstream allows on Android. Writes the Runtime's `.cfg` lines and reads them back from the app folder's `ff13.cfg`. It also knows which values the running game takes at once, for the same page in the Dock (ticket 25). Lines it always decides: the graphics driver (`XRC_VK_DRIVER`: Turnip by default, ADR 0004, with a switch back to the phone's own), the resolution (the screen's own size by default; sizes of its shape first, others when asked for), FXAA 4x and 16x anisotropic filtering as Upstream's launcher has them (ticket 12), and `XRC_MOVIES=bink` whenever cutscenes are included, so whole movies play through the game's own Bink2 without relying on the Runtime's own choice (ticket 05; written with the download, ticket 17).
- **UpdateCheck**: reads release metadata from the configured release source (the fork's repo; a token when private), compares `vX.Y.Z[-pre]` tags numerically, offers pre-releases only with beta on, and requires a size and SHA-256 per release. It lists the releases and reads only `vX.Y.Z` tags, never GitHub's `releases/latest`: Toolchain kit releases (`toolchain-kit-*`) share the fork's Releases, and with no App release yet `releases/latest` answers with a kit. It refuses to install while a game or Build is running. Downloads are allowed only from GitHub's own hosts.
- **Readiness**: from DeviceState and probes the shell reports (Vulkan version, driver), says whether the device is supported (Snapdragon 8 Gen 2 or newer), best effort, or unable to run (no Vulkan 1.1). Too little free space is said and doesn't change the answer (ticket 23).
- **LogReport, LogText and BadGame** (ticket 23): the one file the Player shares, what is taken out of it, and the log of the last game that ended badly, kept before the next one starts.

### Android shell

- **Launcher UI**: peanuts-native's layout with WhiteRecomp's own colours, icon and name. One dark look, day and night: black and white with ice blue. A Home game card with one state-driven button (Set up / Download / Build / Play; an out-of-date Build keeps Play and says so); Settings (Options, Storage, Steam, Saves, Updates, Help) with a sidebar on screens ≥600dp; a Builds page (Now and History). Full controller focus: D-pad, A/B, L1/R1 for tabs.
- **Foreground services** (data sync type) run the download and the Build, with notification progress, pause and cancel. Android 15 and newer stop such a service after 6 hours in 24: the download then pauses and keeps what it has, a notification says "Download paused by Android: open WhiteRecomp to continue", and opening the App continues it with no other press. The notification permission (Android 13 and newer) is asked for once, when the Player starts the first download, with a line saying it is for progress; refused, the download and the Build still run, with their progress inside the App (`docs/android-constraints.md`).
- **Storage picking** uses the system folder picker, converted to a path. "All files" access is requested only for an SD card or custom folder. The choice is kept in the Runtime's own `game_dir.txt`. Android 10 offers App storage alone. A foreground service moves the files when the place changes later (ticket 15).
- **A save-file watcher** in the game process tells CloudSync when the game writes a save.
- **The Dock** is an Android View drawer in a window of its own over the game's, opened by a swipe from the right edge or a controller chord, closed by default. A fork-owned hook in the game notices both (ticket 13). Its metrics come from Android and sysfs (battery, temperatures, CPU clocks, RAM, power). Where a device doesn't let apps read the SoC temperature, the Dock leaves that line out (ticket 06; `docs/android-constraints.md`). FPS and frame time come from the Runtime hook below. Its actions are pause, the options (the App's own page, ticket 25), and quit. It polls every 500 ms only while open.

### Runtime hooks (the only changes to Runtime behaviour in v1)

- **Frame statistics** (FPS, frame time) are exposed to the Dock through JNI. Per ADR 0002 they come from a fork-owned C file, preferably by link-time wrapping an Upstream function on the frame path. A text patch is used only if wrapping can't reach it. The hook goes in the touchpoints ledger.
- **On-screen buttons** (ticket 12): a fork-owned C file wraps the Runtime's `xrc_touch_show`, so that "Always on" keeps them while a controller is used. In the touchpoints ledger.
- **Buttons** (ticket 24): the core's ButtonMap keeps which button does what in a line of `ff13.cfg` of the fork's own, and a fork-owned C file, which wraps the way the game reads its controller, does it. A button outside the usual 16 is known by the number Android reports, never by a guessed name. In the touchpoints ledger.
- **Turnip** (ADR 0004): a fork-owned C file, linked into the game with `-Wl,--wrap` on the Runtime's AssetManager calls, serves the Runtime's requests for `turnip/...` from the Bundle's Turnip files unpacked on the device; every other request passes through. The folder's path is compiled into the game, so the App keeps the Bundle's Turnip folder (16.6 MB) after the Build, whatever else of the Bundle it deletes. In the touchpoints ledger.

### Releases, CI and repo

- The Toolchain kit (a self-contained clang + lld for Android hosts) is built by a GitHub Actions workflow (`.github/workflows/toolchain-kit.yml`, started by hand) and published as a fork release asset with its SHA-256. Its inputs are pinned (LLVM source SHA-256, the App's NDK, the CMake options), but two runs don't give byte-identical zips; the App trusts the SHA-256 of the one release it pins.
- App releases are `vX.Y.Z` tags, with pre-release tags for beta, starting at `v0.1.0`. The version code is computed from the tag. Release notes name the pinned Upstream release. Release APKs are built in CI.
- The repo moves to a new private repo, keeping Upstream as a remote for pulls. Downloads from private releases use a read-only token entered in the App.
- Nobody contacts Upstream (ps4star) without the fork owner's explicit decision. The App may never be released publicly.

## Testing Decisions

- **A good test checks external behaviour only:** what the core decides or produces, given the state and the ports' answers. It never checks how a module does it, so implementations can be refactored freely.
- **Seam 1, the core behind its ports (JVM unit tests).** Tests drive each core module through its public interface with fake ports (a scripted SteamPort, an in-memory FileStore, a fake ProcessRunner that records commands and fakes outputs, a settable DeviceState and Clock). Modules covered: SetupFlow, StorageChoice, DepotPlan, DepotDownloader (retries, resume, SHA-1 failures), UpstreamFetch (Bundle parsing against small synthetic bundles; SHA-256 refusal), BuildPlanner (job plan and parallelism from RAM and cores, pause and resume, staleness), BuildRunner (progress, resume after a failure), CloudSync (every branch of the three-way comparison, first sync, backups, offline), OptionsTable (`.cfg` write and read-back), UpdateCheck (version ordering, beta channel, refusing during play or Build, host allowlist), Readiness. They run on the PC through Gradle, and `scripts/check.sh` runs them, so CI covers every push.
- **Seam 2, the real device judged by the Runtime's log (adb scripts).** They install, unpack the Bundle, Build and launch on a connected handheld. A pass means `libmain.so` was produced and the Runtime's `ff13.log` shows the game executable loaded with its translated function count, plus a Vulkan swap chain. Build time and peak RAM are recorded inside the App: `adb shell` programs run about 3.5 times slower on the Nova (ticket 06). The Nova only logs what Android's security rules refuse an app, so the checks read that log too, and "it ran" isn't proof for another device. This seam covers what fakes can't: the Toolchain kit, the Bundle's sysroot and Upstream's Runtime on real hardware. It starts as milestone 0's spike, and later becomes a smoke test before each release.
- **The Android shell is tested by hand** on the Thor Max and Nova. It's kept thin enough that this is enough.
- **Prior art.** The core's JVM tests (`whiterecomp-android/core/`), run by `scripts/check.sh` and its CI workflow. The external model is peanuts-native's plain-Java logic classes with JVM unit tests, which keep Android classes out of decision logic.

## Out of Scope

- Any change to Upstream's desktop launcher, or edits to any mirrored Upstream file.
- Translating the game (XRC); the Bundle already carries the translated code.
- Shipping or publishing Upstream's Runtime or translated code in any form.
- Mods in v1 (documented in `docs/upstream-mods.md` for later).
- Second-screen support, and metrics drawn inside the game's own frame (all later).
- Steam achievement sync (achievements stay local through the Runtime).
- Upstream's Asset Reducer. (Converting cutscenes on the device was out of scope here too, and has a spec of its own since 2026-12-24: `.scratch/cutscenes/`.)
- The Play Store, and any distribution other than the fork's GitHub releases.
- iOS.
- Official support for chips other than Snapdragon 8 Gen 2 and newer (best effort only).
- Contacting ps4star or making the fork public (the owner's decision, outside this work).

## Further Notes

- **Milestone 0 came first** (tickets 01 to 08): a spike on the Retroid Pocket Nova, with no Launcher UI, that Built the whole game inside the App and started it there. Its measurements, what it left unproven and the v1 slices are in `docs/milestone-0-report.md`. The checks that need the owner's devices are ticket 09.
- **v1's order** (the owner's, 2026-12-22): first what can be built and checked remotely on the Nova, with the game and library already there: the Launcher's Home, crash handling, options, button mapping (ticket 24, asked for during ticket 12), the Dock and its metrics (tickets 10 to 14). Setup, Steam and the rest follow (15 to 23), since signing in to Steam needs the owner at the device.
- **Running the Toolchain kit inside the App (settled by ticket 06).** Android doesn't let an app start a program file from its own storage, where the downloaded kit lives, but lets Android's loader, `/system/bin/linker64`, load and run it from there. So the kit stays two plain programs, `toolchain-kit-v0` works as it is, and the App keeps targeting API 36 (ADR 0003). NativeActivity also loads only libraries packaged in the APK, so a small fork-owned stub library in the APK loads the device-built game library from App storage.
- **Device facts (Nova).** Android 13 (API 33), QCS8550 (Snapdragon 8 Gen 2), Adreno 740, about 7 GB RAM (about 4.3 GB free), 13 GB free internal storage with the App's copy of the game on it (ticket 05), too little for the cutscenes, an SD card present. Upstream's own Android build is installed with its game data in 4 data APKs (14.7 GB, without cutscenes: none was converted when it was made). The player's two saves are in the Shared save folder.
- **Sizes.** The game is about 19 GB without cutscenes, about 62 GB with them. The Build compiles 300 files, at about 220 MB of RAM for each one compiled at the same time (ticket 06).
- **Reference code.** Steam sign-in, depot download and cloud sync come from ff9-recomp-android (JavaSteam with its permissive dependencies). Setup steps, BuildService, the updater, the side panel, overlay metrics and readiness come from peanuts-native. Check peanuts-native's companion runtime folder before reusing it: its `AGENTS.md` says that part is meant to stay private. Both are checked out beside this repo, with their Java under `android/app/src/main/java/`:
  - `../peanuts-native`, in `dev/peanuts/`: `ui/PUi.java` (the shared Views), `ui/SettingsPage.java`, `ui/SetupPage.java`, `ui/BuildsPage.java`, `ui/StatsView.java` (metrics), `build/BuildService.java`; in `dev/nxnative/android/`: `SidePanel.java` (the in-game drawer), `PadFocus.java` (controller focus), `Updater.java`, `Readiness.java`. Start at a file's header comment: most run to over 900 lines
  - `../ff9-recomp-android`, in `com/ff9recomp/`: the files named `Steam*.java`
- **Touchpoints ledger.** Every new reliance on an Upstream internal (Bundle layout, link flags, `.cfg` keys, Runtime log lines, the hook) gets a row in `docs/upstream-touchpoints.md` in the same change.
