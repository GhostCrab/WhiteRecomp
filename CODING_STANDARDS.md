# Coding standards

Read at review time. Mechanical rules live in `scripts/check.sh` instead (forbidden files, doc links and named paths, type checks, tests); these are the judgement calls no check can make. Apply every rule to the diff.

## Code and tests

- **A function does what its name says.** A stub that returns its input unchanged, or a comment saying the real version comes later, is a defect.
- **Ports are defined where they are used**, as a narrow interface in the module that consumes them, with an adapter over the concrete implementation.
- **Prefactors fit their consumers.** A function built for a later ticket takes the types that ticket's module already holds (its ports), not only what today's caller has.
- **A test earns its time:** it covers a decision or a failure that would cost a Player files or money, once.
- **Tests check observable behaviour at the agreed seams**, never internal call order or private state. A test sits at the seam its ticket names:
  - **Seam 1, the App's core behind its ports**: JVM tests drive a core module through its public interface with fake ports, and check what it decides.
  - **Seam 2, the real device over adb, judged by what it produced**: adb scripts install, Build and launch, and check the outcome: the Build's output and the game library before the game runs, the Runtime's `ff13.log` once it does.

## Docs

- **A measured figure in a doc is also in a ticket's Comments**, with the device and the run it came from. The logs it was read from sit in the PC's temporary folder, where they don't last.
- **A deleted or renamed path leaves no mention in current docs**: CLAUDE.md, CODING_STANDARDS, GLOSSARY, `docs/`, and specs still in use. `scripts/check.sh` checks links and backticked paths in the always-loaded docs; the reviewer covers specs and prose mentions. Resolved tickets' Comments are history and stay as written.

## Mirrored files

- A diff that touches a mirrored file (the table in `CLAUDE.md`: `README.md`, `recomplauncher.json`, `THIRD_PARTY_LICENSES.txt`, `launcher_src/`, `macos-launcher.yml`) says so in its description: the change lasts only if offered upstream as an issue with the patch.
- `recomplauncher.json` and `launcher_src/release/recomplauncher.json` stay identical.

## The Android App (`whiterecomp-android/`)

- **Touchpoints ledger.** A diff that starts relying on an upstream internal (Bundle layout, a compile or link flag, a `.cfg` key, a Runtime symbol or log line, a hook) adds its row to `docs/upstream-touchpoints.md` in the same diff.
- **Changing Runtime behaviour.** Use fork-owned C files first, link-time wrapping second, and a text patch only when neither reaches (ADR 0002). Upstream files are never edited.
- **Nothing of upstream's code is shipped.** The Runtime or translated code never goes into an APK, the repo or a release (ADR 0001).
- **An extra fails alone.** When something added to a main function goes wrong (a count for the shared log, a file put in place before Play), the main function goes on and says what is missing, and what is left from an earlier run is gone before the attempt, so it never passes for new. A list that couldn't be read once kept every log from being shared (ticket 68).
- **Done is what the one who did the work has confirmed.** A record that something is made, sent or saved is written from the report of the part that did it, never from having asked for it, and what was asked for and isn't in the report is counted as such. The App once counted each batch of shaders as ready though the game had left some out (the review of the shaders' spec, 2026-12-24).
- **A mark that something follows goes at every ending.** A file or flag that says "the next step is due" is taken away when the step before it is done, cancelled, failed or declined alike; the reviewer walks through each ending. One left by a cancelled Build had the Launcher draw its page anew every second.
- **Vocabulary.** Names, log lines and UI text use `GLOSSARY.md`'s terms: **Build**, not "recompile"; **Dock**, not "overlay"; **Bundle**, not "sources".
- **The game's memory is the game's.** A hook reads it through `take()`, `word()` and `follow()` (`whiterecomp-android/game-hooks/game_state.c`), so that every pointer is checked before it is followed; only the game's own functions write to it, called on its own thread with the CPU's state kept (but for `prepare.c`, in whose mode the game never runs, filling a block of its own from the Runtime's allocator). On a game that isn't the pinned release it reads and calls nothing. `scripts/check.sh` refuses a direct access; the reviewer looks at what a called function writes, and at prototypes: ticket 51's wrote a word itself (the owner's rule, 2026-12-23).
- **Platform rules.** The design respects `docs/android-constraints.md`. A diff that leans on a platform behaviour not listed there adds it.
- **A screen that takes buttons accounts for held ones.** A page, question or drawer that opens, closes or stops taking buttons does so with some still held: their releases go to whatever comes next, and a release alone presses nothing (`ButtonPress` in the core; ticket 24, where letting go of A answered a question it had opened). A button it gives no meaning is taken too where Android would make a press of it (`docs/android-constraints.md`).
- **A screen fits the smaller handheld.** A new or changed page or question is looked at in 1280x960 (the Nova) at its longest text, with every button on the screen or reachable by scrolling. "Keep both" fitted in 1920x1080 and lay below the edge on the Nova (ticket 33).
- **An accidental press changes nothing.** A question or wait that opens by itself, or right after a press of A, has its focus on the answer that leaves everything as it is: a double press reaches it (ticket 77; `ConfirmDialog.showUnasked`).
- **Data sized by Upstream or Steam is streamed.** Bundle blocks, depot files and kit archives are read and written as streams, never held whole; the diff's peak memory fits the heap row of `docs/android-constraints.md`.
- **Synthetic fixtures reproduce the real thing.** A test's fixture, a preview and a sample write data the way its source does, Upstream, Steam, the device or the running game (headers, markers, field values, and how far real numbers scatter), checked once against a real file, log or reading, which the ticket's Comments name. A log line counts as real when it was seen in a device's `ff13.log`: the Runtime's code has lines that Android never shows. The graph's preview had evenly timed frames, and over the real game half of it stood in the warning color (ticket 45); the driver's test had a line that no handheld writes (ticket 46).
- **A device check proves its premise.** A check whose PASS rests on something having happened (a Build killed before it ended, work left for the rerun, a file actually pushed) checks that too, so it can't pass vacuously. "It ran on the Nova" shows neither what Android allows an app (the Nova only logs refusals) nor how fast the App is (`adb shell` is slower there): a claim about the first cites the device's SELinux policy or its log, one about the second is measured inside the App (`docs/android-constraints.md`). What the log says more than once is judged by its last line (`applog_last_says`). A figure in a ticket's Comments says the same of itself: what else it could have been. "The list grew by 0" at a place where that list had been made could hardly have been anything else (ticket 68)..
- **A device check waits for a state, never a time.** What it presses next, and what it judges, comes after the screen or log line it expects (`soon`, `wait_for_log`, `applog_says`); a screen is told by several points far apart, since one can match a movie's frame.
- **The screen's thread waits for no file.** Work that reads or writes more than a small settings file runs on a thread of its own. A debug APK logs what held the screen up by files (`SlowWork`), and `screen_not_held_up` in `whiterecomp-android/device-checks/adb.sh` judges it: a change to what a page or Play does first is tried with it, on a device with the whole Shader pack.
- **A device check is tight.** It runs in parts of about a minute that can be started alone, longer only for work that is long by itself (a Build, a push). A step that others depend on goes through `need` (`whiterecomp-android/device-checks/adb.sh`), which ends the run when it fails, so nothing waits for what can no longer come.
- **A device check leaves the device as it found it.** What belongs to the device (the game's folder, its library, a setting) is renamed or moved aside, never deleted, and comes back in an `EXIT` trap, also after a run cut short. What the check made is removed by its own name: `rm` for the file, `rmdir` for its folders, `rm -r` only on a scratch folder of the check's own. Before it writes or removes anything, the device itself has said what is there (`on_device` in `whiterecomp-android/device-checks/adb.sh`).
- **A fake-device stub answers like the real tool for every flag the check passes it.** When a check starts passing a flag (`adb push --sync`, a `logcat` buffer), `whiterecomp-android/device-checks/test/fake-adb.sh` or the stub models what the flag does, or the test's header names it among what it can't fake. A stub's output is copied from a real run on the device, which its header names (`whiterecomp-android/device-checks/test/stubs/dumpsys`). A stub that ignores a flag lets the test pass on behaviour the device won't show: in ticket 05 the fake ignored `--sync`, and so hid a movie that would never have been pushed.
- **Device checks hand adb PC paths through `host_path`.** `adb()` in `whiterecomp-android/device-checks/adb.sh` turns off Git Bash's path rewriting, so a local `/tmp/...` or `/c/...` path given to `adb push` reaches the Windows adb unreadable. Relative paths and paths built from `ANDROID_HOME` are already readable.

## Launcher couplings (`launcher_src/`)

- **Window actions and headless flags.** `main.odin` scans `os.args` for flags that run a window action's task without the window (`--build`, `--install`, `--clear-cache`, …). A new or changed action has its matching flag. Arguments that `recomplauncher.json` passes (`--prepare`, `--play`, `--install-compiler`, …) are flags the launcher accepts (`recomplauncher.odin`).
- **English text is the translation key.** `tr(s)` looks up the English string itself, and the text widgets call it, so call sites pass plain English literals and translate a format string, not its output: `fmt.tprintf(tr("%d of %d"), a, b)`. A changed user-facing string orphans its translations in `i18n/*.txt`: the review says which.
- **Background work is a task.** Long work runs as a `proc(t: ^Task)` (`task.odin`), and the programs it starts are registered as its children so Cancel can kill them.
- **`shared/` is project-agnostic.** The `iv_*` libraries know nothing about WhiteRecomp: game- or launcher-specific code stays in `package launcher`.
- **Platform code.** Small differences are `when ODIN_OS` branches in place; a procedure with a separate implementation per OS goes in suffixed files (`_windows`, `_darwin`, `_linux`) or files with a `#+build` line (`_posix` is `linux, darwin`; `_other` is every OS but the named one), defined once per OS.

## Style

- Comments are full prose that say *why* and cross-reference the files involved, e.g. `(launcher/wine.odin)`: match the surrounding comments. A file's header comment changes with its behaviour.
- `README.md` is the player's manual, with a section per launcher option. A new or changed option updates its section.
- Commits: a release commit is `vX.Y.Z: feature, feature, fix (#issue)`; others start with their area (`launcher: …`, `README: …`, `macOS workflow: …`).
