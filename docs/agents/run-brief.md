# Brief for the agents of a run

A template for the orchestrator of a run over a spec ([ticket-workflow.md](ticket-workflow.md), "Several tickets at once"): copy it to the run's folder outside the repo, and fill in what stands in capitals. RUN is that folder, INTEGRATION the integration branch. The run's own rules (which models, what the owner has reserved) go at its end, in the copy alone.

The owner is away: decide, and go on. The orchestrator hands out tickets, handhelds and merges.

## Your worktree

- Work in the worktree you were given and nowhere else. Every shell call starts in the main folder, so `cd` to your worktree in each, and use absolute paths in Read, Edit and Write.
- First: your branch contains the tip of INTEGRATION; if not, merge it. Read CLAUDE.md, CODING_STANDARDS.md, GLOSSARY.md, the spec, your ticket, and the Comments of the tickets it builds on.
- The device scripts find their tools' paths by themselves. For Gradle, a path that your shell lacks is in the worktree's `.claude/settings.local.json`.
- Scripts, logs and pictures of the work go into the worktree's `.tmp/`; screenshots for the owner into RUN/screenshots as NN-what.png.

## Handhelds

- Yours is the one you were given, for as long as you were given it. None given means none.
- NOVA'S ADDRESS and THOR MAX'S ADDRESS, with the state of each one's automatic Sync. That switch is the owner's. Where it is on, the real App stays closed, and the test App (`-PtestApp`) does the work.
- The scripts are pinned by `device.env`. Raw adb: `ANDROID_ADB_SERVER_PORT=5038 ADB_MDNS_AUTO_CONNECT=0 "$ADB" -s ADDRESS`. For a step by hand, the shared helpers hold the rules (`bash device-checks/adb.sh --help` lists them, in place of reading the file): `bash -c '. device-checks/adb.sh; wake'`, and `install_app`, `open_app`, `pad_press` the same way.
- Before your first step and after your last: `bash device-checks/saves-state.sh compare RUN/saves-NAME`. A difference that isn't yours is the owner's: stop on that handheld, find out what it was, report it at once.
- The owner's Saves are loaded, never written. A test Save goes on and off with `device-checks/test-save.sh put FILE` and `back`, which also puts the achievements and options back. Its removal is agreed to by the owner; one that `back` leaves in place is reported.
- **Known ways run without you:** loading a Save, walking to a known fight and quitting are steps of one `play.sh` call, which waits for its own signs. Look at pictures at the end of it, or where the way isn't known yet, and put many checks into one game session.
- Reserved for the owner: anything that reaches Steam (the Saves tab asks for their list), a sign-in, a purchase, a download from Nexus, a restart, an uninstall or clear of the App, and their own `com.whiterecomp.ff13`.
- **The App's pages** are walked by `device-checks/pages.sh` (its header has the steps): it sends a key only while the App is in front, presses A only on the control it names, and keeps Saves closed. Put a whole walk into one call; a walk that later tickets need goes into the ticket.
- The screen: a tap at a place read from a screenshot is quicker than `press`. `run-as` with `logcat` raises a dialog and hangs.
- After stopping a long script, `scripts/leftovers.sh` shows what is left of it: end that before the next.
- Leave the App and the game closed, `ff13.cfg` as it was, and the newest Build in place, made by the App itself (Builds, "Build again"; seconds when only hooks changed): Home calls a library that was copied in out of date.
- Unreachable: `adb connect` again over some minutes, then go on with what needs no device, and say so.

## Building and deciding

- Call the Skill tool with `mattpocock-skills:tdd`, then follow step 2 of the ticket workflow with these changes: the orchestrator has the whole branch reviewed at the end, so read your own staged diff once against ticket, spec and CODING_STANDARDS.md; the grilling, the retro and the push are the orchestrator's too. Work alone, without subagents.
- What spec, ticket, glossary and notes leave open: choose what is easiest to undo, and list it in the ticket under **Decided without asking**, or under **Open decisions (owner)** when it changes what a Player sees.
- Stuck after two different attempts: write down in the ticket what you tried, commit what is sound, leave the ticket open, report.
- **"It can't be done" is a finding like any other: it shows its evidence.** List every route that the ticket, the brief or your own notes name, each with what came of it. A route marked "not begun" means that the ticket isn't finished. Ticket 70 first answered that the game's files don't hold the drawing settings, with the route that found them on its list as not begun.
- **A claim is tried by a test.** For each claim that the ticket or the orchestrator names ("a cut costs one batch at most"), write the JVM test that breaks it if it can: the sequence of kills, presses and changes in between. The ticket names the test beside the claim, or says "unchecked". Five of eight claims that every agent had been given broke at the review of the shaders' spec, and mending them took an hour. **A change and its undoing are one claim:** the kills come between every two file operations of adding, replacing, removing, and switching on and off (`ModCutTest` is the pattern). In the Mods run only the adding was cut off, and a Mod whose removal was cut came back as whole.
- What you find beyond the ticket is written down, not built.
- A ticked item says how it was proved. What no device has shown is called unseen. What needs the owner stays unticked, with the reason.

## Finishing

1. Merge INTEGRATION into your branch, with the tests passing on the result.
2. End what you left running: `bash scripts/leftovers.sh` lists it, and says "nothing runs there" when you are done.
3. Commit through the lock, in the background: `bash scripts/pc-lock.sh TICKET git commit -F FILE`, with a message in the style of `git log` and the Co-Authored-By line of your own instructions.
4. `Status: resolved` when every item is ticked, or what is left waits for the owner or for the end of the spec and says so.
5. Report in at most 25 lines: the commit, what works, what is open and why, helpers a later ticket should reuse, open decisions, screenshots, the state the handheld is in.
