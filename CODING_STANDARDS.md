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
- **An extra fails alone.** When something added to a main function goes wrong (a count for the shared log, a file put in place before Play), the main function goes on and says what is missing. What is left from an earlier run is gone before the attempt, so it never passes for new.
- **Done is what the one who did the work has confirmed.** A record that something is made, sent or saved is written from the report of the part that did it, never from having asked for it; what isn't in the report is counted as missing.
- **A mark that something follows goes at every ending.** A file or flag that says "the next step is due" is taken away when the step before it is done, cancelled, failed or declined alike; the reviewer walks through each ending.
- **Vocabulary.** Names, log lines and UI text use `GLOSSARY.md`'s terms: **Build**, not "recompile"; **Dock**, not "overlay"; **Bundle**, not "sources".
- **The game's memory is the game's.** A hook reads it through `take()`, `word()` and `follow()` (`whiterecomp-android/game-hooks/game_state.c`). Only the game's own functions write to it, called on its own thread with the CPU's state kept (but for `prepare.c` and `smaller.c`, in whose modes the game never runs, filling blocks of their own). On a game that isn't the pinned release a hook reads and calls nothing. `scripts/check.sh` refuses a direct access; the reviewer looks at what a called function writes, and at prototypes.
- **Platform rules.** The design respects `docs/android-constraints.md`. A diff that leans on a platform behaviour not listed there adds it.
- **A screen that takes buttons accounts for held ones.** A page, question or drawer that opens, closes or stops taking buttons does so with some still held: a release alone presses nothing (`ButtonPress` in the core). A button it gives no meaning is taken too where Android would make a press of it (`docs/android-constraints.md`).
- **A screen fits the smaller handheld.** A new or changed page or question is looked at in 1280x960 (the Nova) at its longest text, with every button on the screen or reachable by scrolling.
- **An accidental press changes nothing.** A question or wait that opens by itself, or right after a press of A, has its focus on the answer that leaves everything as it is (`ConfirmDialog.showUnasked`).
- **The screen's thread waits for no file.** Work that reads or writes more than a small settings file runs on a thread of its own. A debug APK logs what held the screen up (`SlowWork`, judged by `screen_not_held_up` in adb.sh).
- **Data sized by Upstream or Steam is streamed.** Bundle blocks, depot files and kit archives are never held whole; the diff's peak memory fits the heap row of `docs/android-constraints.md`.
- **Synthetic fixtures reproduce the real thing.** A test's fixture, a preview and a sample write data the way its source does (headers, markers, field values, how far real numbers scatter), checked once against a real file, log or reading that the ticket names. A log line is real when a device's `ff13.log` had it.
- **A device check can be believed, and leaves nothing behind.** It uses the helpers of `whiterecomp-android/device-checks/adb.sh`, whose header says what each prevents. It also checks what its PASS rests on, waits for a state and never a time, runs in parts of about a minute, and moves aside what belongs to the device, back in an `EXIT` trap. A fake device's stub answers as the real tool did for every flag it is passed.

## Launcher couplings (`launcher_src/`)

- **Window actions and headless flags.** `main.odin` scans `os.args` for flags that run a window action's task without the window (`--build`, `--install`, `--clear-cache`, …). A new or changed action has its matching flag. Arguments that `recomplauncher.json` passes (`--prepare`, `--play`, `--install-compiler`, …) are flags the launcher accepts (`recomplauncher.odin`).
- **English text is the translation key.** `tr(s)` looks up the English string itself, and the text widgets call it, so call sites pass plain English literals and translate a format string, not its output: `fmt.tprintf(tr("%d of %d"), a, b)`. A changed user-facing string orphans its translations in `i18n/*.txt`: the review says which.
- **Background work is a task.** Long work runs as a `proc(t: ^Task)` (`task.odin`), and the programs it starts are registered as its children so Cancel can kill them.
- **`shared/` is project-agnostic.** The `iv_*` libraries know nothing about WhiteRecomp: game- or launcher-specific code stays in `package launcher`.
- **Platform code.** Small differences are `when ODIN_OS` branches in place; a procedure with a separate implementation per OS goes in suffixed files (`_windows`, `_darwin`, `_linux`) or files with a `#+build` line (`_posix` is `linux, darwin`; `_other` is every OS but the named one), defined once per OS.

## Style

- A comment says why, in one line or two. A file's header comment changes with its behaviour.
- `README.md` is the player's manual, with a section per launcher option. A new or changed option updates its section.
- Commits: a release commit is `vX.Y.Z: feature, feature, fix (#issue)`; others start with their area (`launcher: …`, `README: …`, `macOS workflow: …`).
