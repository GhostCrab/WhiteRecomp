# 05: Device-built game starts in the App

**What to build:** FINAL FANTASY XIII, built on the device, starting inside the fork's own **App**. The game library from 04 goes into the App's storage, along with the game files. They come from the owner's own copy: the PC's Steam install, or the data in Upstream's installed Android build; never downloaded from anywhere else. The App's stub loader (01) starts the game. Seam 2 judges the result by the **Runtime**'s own log.

**Blocked by:** 01 (App skeleton with a game loader), 04 (On-device Build over adb)

**Status:** resolved

- [x] The game starts from the App's icon and reaches the title screen with the controller working
- [x] The Runtime's `ff13.log` in the App's folder shows the game executable loaded with its translated function count, and a Vulkan swap chain created
- [x] The log shows the Runtime found the App's own folder (the `io.whiterecomp.android` package): it doesn't depend on Upstream's package name
- [x] Whole `.wmp` cutscenes play when no MP4s are present (or the reason they don't is recorded)
- [x] The **Shared save folder** behaviour is observed and recorded: the owner's existing saves are offered or taken in
- [x] The APK assets Upstream's Runtime reads through the AssetManager are accounted for: `assets/WhiteRecomp.cfg` and, with Turnip on, `assets/turnip/*` (`launcher_src/apk.odin`). The App's APK carries neither. Record whether the Runtime starts from the App folder's `ff13.cfg` alone, and how Turnip would be supplied
- [x] The manifest declares Vulkan as required (`<uses-feature android:name="android.hardware.vulkan.version" …>`, the spec's "Vulkan required")
- [x] The steps are scripted, so the check can be rerun (the start of seam 2's smoke test)
- [x] Whether the game runs correctly from a library Built at `-O2` (ticket 04's, and the spec's default) is recorded; Upstream's launcher defaults to `-O1`, so a fault seen only at `-O2` is checked against an `-O1` Build (`OPT=1 device-checks/on-device-build.sh --clean`)

## Comments

### 2026-12-22: built (ticket 05)

**What was built**

- **The App:**
  - `AndroidManifest.xml` declares Vulkan 1.1 as required: `<uses-feature android:name="android.hardware.vulkan.version" android:version="0x00401000" android:required="true">`. 1.1 is the version Upstream's own APK names; Upstream marks it not required.
  - `LauncherActivity` asks Android for the App's folder on shared storage (`getExternalFilesDir`), which makes `Android/data/io.whiterecomp.android/files` on its first start. That is the Runtime's own folder, so the game files can go there before the game first runs.
- **`whiterecomp-android/device-checks/game-start-check.sh [--no-push | --judge | --manifest-only]`**, run from the PC:
  1. checks the built APK's manifest with the SDK's `aapt2`
  2. installs the APK and opens it once, so the folder is made
  3. pushes the game files from the PC's Steam install into the folder's `FINAL FANTASY XIII` (`adb push --sync`, so a rerun skips what is there). The folder tree is made with `adb shell mkdir -p` first: adb from Windows can't make nested folders under `Android/data` ("remote secure_mkdirs failed: Operation not permitted"). Of the cutscenes, `WHOLE_MOVIES` go whole (by default the opening movie, `z000`, in both voice languages; pushed when the device's copy isn't that size). The game's 16-byte placeholders go as they are, every other `.wmp` as its first 4 KB, and MP4s never. Then it checks that the device's folder has the plan's file count and bytes, every movie at its planned size, and no MP4
  4. copies ticket 04's device-built `libmain.so` into the App's private folder through `run-as`, unless it is already the same bytes
  5. writes the folder's `ff13.cfg` (`XRC_MOVIES=bink`), deletes the last `ff13.log`, and opens the App the way its icon does
  6. waits for the Runtime's swap chain, then judges `ff13.log`: the App's own folder, the game found there, the executable loaded with its translated function count, a swap chain, no `.cfg` from an APK, `ff13.cfg`'s key taken, the game process up, no crash. It prints the lines a person records (the Shared save folder, controllers, cutscenes, frame rate) and saves a screenshot
- **Repo:**
  - `scripts/check.sh` runs `--manifest-only` after the Gradle step (only when that step passed) and the new fake-device test in step 4.
  - Docs:
    - `docs/upstream-touchpoints.md`: the rows for `.cfg` keys, App folder discovery, the Shared save folder and cutscene playback verified and rewritten; new rows for the game folder search, the Turnip driver and the Runtime log lines the check reads
    - `docs/android-constraints.md`: the App's `Android/data` folder; another app's files in a top-level shared folder; `<uses-feature>` and sideloading
    - `whiterecomp-android/README.md`

**Tests and their seams**

- **Seam 2** (the device, judged by the Runtime's log): `game-start-check.sh`, one check per ticket item the log can show.
- **Added beyond the ticket's list: the manifest check** (`--manifest-only`, on every commit). It was red before the `<uses-feature>` was added ("no uses-feature"), then green. It also failed, each with its reason, on `required="false"` and on version `0x00400000` (Vulkan 1.0).
- **Added beyond the ticket's list: `device-checks/test/game-start-test.sh`**, the script end to end against the fake device (5 cases):
  - a full run, with the plan, stand-ins, library and `ff13.cfg` checked on the fake device's files
  - a movie whole from an earlier run cut down again, though its copy is the newer
  - a log naming Upstream's package folder failing
  - a log with no swap chain failing
  - a Vulkan feature that isn't required failing
  - It was proven red by a stand-in size of 4095 bytes, and by `--sync` on the stand-in push.
- **Fake device and helpers:**
  - `fake-adb.sh` now answers `install`, `logcat`, `exec-out` and folder pushes, with `--sync` faked as `cp -u`.
  - New stubs: `am` (it plays the App and its game), `input`, `wm`, `screencap`; `pidof` now sees the game process.
  - Both tests share `device-checks/test/lib.sh`.

**Record** (Retroid Pocket Nova, Android 13, over wireless adb; the full run, then `--judge` after the owner played)

- **The library:** `libmain.so` is ticket 04's: SHA-256 `b646c8b1...e8aa958d`, Built at `-O2`. The stub loader started it, and the swap chain came up within the 180 s wait.
- **The game files:** 215 files, 19,679,262,923 bytes, pushed at 20-23 MB/s (`sys` 6.1 GB in 4.8 min, `zone` 13.0 GB in 9.0 min). The Nova has 13 GB free with them.
- **Started from the App's icon:**
  - the game reached its opening movie and then the title screen. The owner confirmed on the Nova that the controls work, their saved game loads, and the game runs
  - the controller was an Xbox Wireless Controller, found as game controller 1. Rumble isn't recorded: the game asked for no vibration in the session
  - the script doesn't check the title screen or the controller itself: those rest on the owner's report and the log's controller lines
- **The log:**
  - "the app's folder /storage/emulated/0/Android/data/io.whiterecomp.android/files": the Runtime found the App's own folder, with nothing tied to Upstream's package name
  - the game executable loaded: 55,719 translated functions, 53 overrides, 394 imports
  - swap chain 1280x960, 4 images, FIFO
  - the core layout "spread (a gaming handheld)"
  - frame rate 58.7 to 59.9 fps per 30 s window in play. The worst frame was 99.9 ms, in the window where the movie handed over to the game
- **Cutscenes:** the opening movie played from its whole `z000_us.win32.wmp` through the game's own translated Bink2, for 148.8 s (4,458 of its 5,160 frames; most likely skipped near its end). Bink2 was chosen because `ff13.cfg` said `XRC_MOVIES=bink`: 34 of the 36 movie files were 4 KB stand-ins. The Runtime's own choice, with every movie whole, no MP4 and no override, wasn't exercised. It needs all 41 GB of movies, more than the Nova has free.
- **The Shared save folder:** the App declares no storage permission, yet the Runtime opened `/storage/emulated/0/WhiteRecomp Saves` and copied in the owner's two saves there (`ff13-00.dat`, `ff13-01.dat`, written by Upstream's app) into the App's own save folder. The owner's saved game loaded. A save written by the App's game, and its copy back to the shared folder, wasn't observed.
- **APK assets:**
  - The Runtime reads the App folder's `ff13.cfg` first, and the APK's `assets/WhiteRecomp.cfg` only for keys still unset. The App's APK has none, and the game started from `ff13.cfg` alone: its `XRC_MOVIES=bink` was taken, and no "the APK's WhiteRecomp.cfg applied" line appeared.
  - Turnip: with `XRC_VK_DRIVER=turnip`, the Runtime copies Turnip and libadrenotools only from the APK's `assets/turnip/`, through the AssetManager. Without them it keeps the system's driver, as it did here on the Adreno 740.
- **`-O2`:** the game runs correctly from the `-O2` library (no fault in play), so no `-O1` Build was needed.

**Review fixes**

- **The App-folder check:** on a rerun the folder is already there, and it holds the game files, so it isn't deleted. The check then says it comes from an earlier run instead of claiming the open made it.
- **Movie sizes** are matched as whole lines, so 4096 no longer matches a whole file's size that starts with those digits.
- **The MP4 check** fails when the movie folder can't be read.
- **`BUILD`** is quoted in the device shell commands.
- **The `ff13.cfg` proof:** it now matches only the Bink2 lines that `XRC_MOVIES=bink` causes ("are cut down", "no whole movie files"), not the Runtime's own choice of Bink2.
- **The process and crash checks** are part of the judgement, for both modes.
- **`check.sh`** runs the manifest check only after a passing Gradle step.
- **Smaller fixes:** a push helper; the `record` helper's line limit documented; `build_opt_level` renamed; the missing log line added to the touchpoints row.
- **Found by the honest `--sync` fake:** a movie added to `WHOLE_MOVIES` would never have been pushed, since the stand-in from an earlier run is newer than the PC's file. Whole movies are now pushed by size.
- **On the device:** after the fixes only `--judge` was rerun on the Nova (all passed). The changed push paths are proven on the fake device.

**Release notes**

- **No new permissions and no network endpoints.** The game reads only files already on the device.
- **Vulkan required:** the manifest now declares Vulkan 1.1 as required. It changes nothing for a sideloaded install (Android installs it anyway), and the Readiness check still has to test for Vulkan.
- **Storage:** the Launcher now has Android make `Android/data/io.whiterecomp.android/files` on its first start, empty until something puts the game there. It is deleted with the App. The game library's place (`files/game/libmain.so`) is unchanged.
- **The game in the App, as it now runs:**
  - It writes `ff13.log`, its saves (`cdrive/`) and its shader cache into that folder.
  - It copies saves in from, and out to, the Shared save folder, with no permission asked.
  - With no game files found, the Runtime shows its waiting screen and opens Android's "all files access" page (open decision 2).
- **New failures:** none for Players beyond those. The device check fails closed: no library, no game files, a wrong file count or size, an MP4 present, or a log line missing.

**Open decisions**

1. **How Turnip would be supplied (owner: what is shipped or downloaded).** The Runtime takes Turnip only from APK assets. The ways to supply it:
   - (a) put the Bundle's Turnip files (Mesa's Turnip, MIT; libadrenotools, BSD-2; Upstream's builds) into the fork's APK
   - (b) build Turnip and libadrenotools in the fork's CI, like the Toolchain kit, and ship those
   - (c) a fork-owned link-time wrap of the AssetManager calls in the Build (ADR 0002), serving the files from the device's Bundle, so nothing is redistributed
   - (d) no Turnip: the system driver ran the game at about 59.5 fps on the Nova
2. **The Runtime's own storage prompt (owner: permissions asked).** When the game files aren't found, the Runtime asks for storage access and opens Android's "all files access" page. The App declares no such permission, so a Player would meet a settings page that can't grant anything. Should the App only ever start the game once its files are in place (setup), or also declare the permission for an SD-card or custom folder (stories 7-9)?
3. **The Shared save folder works without a permission on the Nova (owner: save sync).** The App's game took in Upstream's saves with no permission. Copying saves back out wasn't observed, and other Android versions may refuse. Confirm the App asks for no storage permission for it (story 54), with copying out left to a later device check.
4. **The Runtime's own choice of Bink2 for a full set of whole movies** wasn't exercised (41 GB of movies; the Nova has 13 GB free). The App could rely on that rule, or always write `XRC_MOVIES=bink` when cutscenes are included (the OptionsTable).
5. **Upstream's APK flags.** Upstream's manifest sets `isGame`, `appCategory` game, `resizeableActivity` false and `launchMode` singleTask on its game Activity. The App sets none. `isGame` puts the App among Android's games (Game Dashboard, game mode): a Player-facing choice. The launch mode matters if the icon is tapped while the game runs (not tested).
6. **Controller rumble and the VIBRATE permission.** Upstream's APK declares VIBRATE (a normal permission, granted without asking). The App doesn't, so the Runtime's rumble would be refused. The game asked for none in this session.

**Decided without asking**

- **The game files' source:** the PC's Steam install, not Upstream's data APKs on the Nova. Those hold MP4s and stand-ins, so whole `.wmp` playback couldn't be tested, and the PC's files are what the App will later download from Steam.
- **Whole movies:** only the opening movie (`z000`, about 550 MB), since the Nova can't hold 41 GB. The rest are Upstream's 4 KB stand-ins.
- **`ff13.cfg` holds `XRC_MOVIES=bink`:** it makes the whole movie play beside stand-ins, and it is the proof that the App folder's `ff13.cfg` is read.
- **Vulkan:** 1.1 (`0x00401000`, Upstream's version), required.
- **The Launcher makes the App's folder** on its first start (an empty folder, nothing a Player sees).
- **What stays on the Nova** (the owner's choice for this ticket): the game files (19.7 GB in the App's folder), the library in the App's private folder, and the `ff13.cfg` with `XRC_MOVIES=bink`.
- **Folder names:** they are put in single quotes for the device's shell. A folder name containing `'` would break that, and the game's 7 folders have none.
- **The fake `--sync`** is `cp -u`, which compares times as adb's does.

### 2026-12-22: open decisions settled

**The owner decided**

1. **Turnip goes in the Build as soon as possible** (open decision 1). The owner considers it a requirement for decent performance. It is supplied through a fork-owned hook: a C file linked into the game with `-Wl,--wrap` on the Runtime's AssetManager calls serves `turnip/...` from the Bundle on the device, so the fork ships nothing. Turnip is on by default, with a way back to the phone's own driver (`XRC_VK_DRIVER=system` now; a switch in the App's options later). New work: ADR 0004; ticket 08, ahead of 06; the spec's Runtime hooks and OptionsTable.
2. **The Runtime's own storage prompt never shows** (open decision 2). The App starts the game only once its files and library are in place; "all files access" stays only for an SD card or custom folder (stories 7-9). New work: the spec's Shape. Today's milestone-0 Launcher starts the game whenever a library exists; the setup and Home work replaces that.
3. **No storage permission for the Shared save folder** (open decision 3). Confirmed: the App declares none, and the Runtime took in the owner's saves without one. New work: ticket 08 checks that a save is copied back out, and a refusal comes back to the owner.
4. **The App is marked as a game** (open decision 5): `isGame` and the game category. New work: ticket 08; the spec's Shape.
5. **VIBRATE is declared** (open decision 6), so controller rumble works. New work: ticket 08; the spec's Shape.

**Decided without asking**

- **Open decision 4 (Bink2 for whole movies):** the OptionsTable writes `XRC_MOVIES=bink` whenever cutscenes are included, rather than relying on the Runtime's own choice, which was never seen to work with a full set of movies. New work: the spec's OptionsTable.
- **Tapping the icon while the game runs** returns to the running game (open decision 5's launch-mode half). New work: ticket 08; the spec's Shape.
- **ADR 0004** records the Turnip route, since packing Upstream's build into the APK or building Turnip in CI were real alternatives.
- **Ticket 08's place:** before 06, as the owner asked for Turnip as soon as possible. Both are unblocked; 08's only blocker is 05.
- **The glossary:** no change. Turnip is a product name, not a project term.
