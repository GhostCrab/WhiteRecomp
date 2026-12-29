# Taking in a new Upstream release

Upstream publishes every few days. This brings the fork to a new release: the mirrored files by a git merge, the App by its pin (`UpstreamRelease.PINNED`), and everything in between that the App relies on. The merge takes a minute and never conflicts. The work is step 4: the **Runtime** and the translated game are in no diff on GitHub, only inside the release's launchers.

Work it as a ticket, `.scratch/upstream-sync/issues/<NN>-<version>.md`, by [ticket-workflow.md](ticket-workflow.md), in one session: the diffs are the context for the fixes. Upstream is read and never written to. Below, NEW and OLD are the two releases' unpacked Bundles.

## Steps

1. **See what is out.**
   - `git fetch upstream`, then `git log main..upstream/main`. A clone without the remote: `git remote add upstream https://github.com/ps4star/WhiteRecomp.git`, `git remote set-url --push upstream DISABLED`, `git config remote.upstream.tagOpt --no-tags` (its tags stay out of ours), and **`gh repo set-default GhostCrab/WhiteRecomp`**: with that remote there, `gh` otherwise takes Upstream's repository for ours, so CI isn't found and an issue or release would go to Upstream.
   - `gh release view vX.Y.Z -R ps4star/WhiteRecomp`: the notes, whole. They name behaviour that no diff explains.
   - **Look for files replaced under the same version** ("the launchers below were replaced"). The App refuses a file with another SHA-256, so a replaced asset stops every new setup and Build until an App update pins the new one. Compare `gh api repos/ps4star/WhiteRecomp/releases/tags/vX.Y.Z --jq '.assets[]|"\(.name) \(.size) \(.digest)"'` with the pin at the start and again before the commit.
2. **Merge, uncommitted:** `git merge --no-commit --no-ff upstream/main`. The fork edits no mirrored file, so a conflict means one was edited here: take Upstream's and find out why.
3. **Get the Bundle.** All of it outside the repo (ADR 0001), beside the earlier releases' in `%LOCALAPPDATA%\whiterecomp`:
   - every asset, `gh release download vX.Y.Z -R ps4star/WhiteRecomp`, then `:pc:run --args="report ..."` on all of them and `unpack` on the smallest with no missing Build part (`whiterecomp-android/README.md`, "PC commands")
   - `WHITERECOMP_BUNDLE` in `.claude/settings.local.json` names NEW from now on. A running session still has the old value: set it in each command
4. **Find what changed under the App.**
   - `scripts/upstream-compare.sh OLD NEW` (seconds): files, wrapped functions, the functions the hooks rely on, settings, log lines, the shaders' format.
   - Read the diff, to its last line, of every Runtime file in its list but other systems' (some 5,000 lines for v0.0.44), and of `ovr_game.c`, `include/xrc.h` and the launcher files the ledger names. The script knows only what somebody relied on before. What broke in v0.0.44 were *defaults* that changed, in functions that were still there. `vk_d3d9.c` alone is 90,000 characters and more: the two worst finds were behind the place where one reading had been cut off.
   - Go through [the ledger](../upstream-touchpoints.md) row by row, its last column. Each row ends up as still true, or changed with what the App does about it.
5. **Run the guards on the PC,** side by side, with `WHITERECOMP_BUNDLE` naming NEW: `on-device-build.sh --flags-only`, and `--compile-only` of `prepare-check.sh`, `smaller-check.sh`, `turnip-hook-check.sh`, `buttons-check.sh`, `dock-check.sh` and `game-state-check.sh`. `prepare-check.sh` is the one that fails when the Runtime's records move; without `WHITERECOMP_BUNDLE` it only notes that it didn't look.
6. **Change the App.** The pin, with the tests that name it (`ReleaseAssetTest`, `PrepareTest`, `LogReportTest`, `AppReleaseCommandTest`), what a Bundle takes on the device (`Prepare.java`, `BUNDLE_BYTES`: `du` after step 7's Build), and what step 4 found. **An App update doesn't rebuild the game:** the Player goes on playing the old Build under the new App, so:
   - a log line that was reworded is known by both its forms (`FolderTaken`)
   - a line written to `ff13.cfg` means the right thing to both Runtimes
   - what is kept from the old Build (shader packs, records) keeps its name and is never taken for the new one's (`ShaderPack.Version.under`)
   - a key that Upstream's launcher now writes gets a row in `OptionsTable`, or its place in the list there of what is left out
7. **Try it on a handheld as an update,** over an App and a Build of the old release, not on a clean one:
   - `saves-state.sh take` first, `compare` last
   - install the App: Home offers Play and says that the Build is from an older release
   - Build from the Builds page (6 minutes), then Play with a Save loaded; then prepare the shaders
   - the Companion with a Save loaded: its Party page shows the game's own numbers, which proves the addresses in the retranslated code. On the Thor Max, or on the Nova with a simulated second screen, which takes an APK whose `CompanionScreen` in `GameActivity` gets `true` as its last argument: Build that, `git checkout` the file at once, load the Save, and only then `settings put global overlay_display_devices 1240x1080/320` (`settings delete` afterwards)
   - `device-checks/run.sh` in the background (14 minutes), with the media volume above 0, or Android records no sound to judge by; and the hooks' own tests: `prepare-check.sh`, `smaller-check.sh`, `buttons-check.sh`, `dock-check.sh` and `game-state-check.sh` with `--hook`, `turnip-hook-check.sh` without arguments
8. **Have it reviewed** (ticket-workflow.md, step 2.3) without the mirrored files, which are Upstream's: `git diff --cached HEAD -- . ':!launcher_src' ':!README.md' ':!recomplauncher.json'`. Give the Spec reviewer both Bundles' folders, and what step 4 concluded as claims to check.
9. **Write it down.** The ledger's rows, `docs/upstream-mods.md`, the ticket's Comments, and a row in the table below. What a Player could now be offered (new options in the Runtime's menu, new features) goes into a ticket of its own with the questions to the owner: a sync adopts none of it.
10. **Commit the merge** with all of it (`git commit`, which keeps both parents), and `scripts/push-main.sh`. Publishing an App release with the new pin is the owner's.

## Releases taken in

| Release | What the App had to change | What to know next time |
|---|---|---|
| v0.0.44 (2026-12-25, from v0.0.43) | The Runtime's `Obj` record grew by 8 bytes (`prepare.c`). No `XRC_FORCE_BUTTONS` now means the game's own pictures on Android, so "Automatic" writes `auto`. The button icons' log lines were reworded. The game's shaders are translated otherwise on every Snapdragon with the same driver file, so packs go by the release too. A fatal graphics error closes the Activity first, so its exit code is changed (`dock.c`). Two things the Runtime now does by itself are switched off: Quick Save's file, and the hold at the start ("PREPARING GRAPHICS") | Upstream replaced the release's files a day after publishing, under the same tag. The first set was never pinned here |
