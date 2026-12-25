# Ticket workflow

Tickets under `.scratch/<feature>/issues/` are worked one per session in a fixed **loop**. Open every message during the loop with the step marker, for example `📍 Ticket 02 · Step 3/5: grill open decisions`.

1. **Clear.** The owner runs `/clear`.
2. **Implement.** The owner runs `/implement <ticket path>`.
   1. Build it test-first. The ticket's acceptance list is the agreed set of seams; name any seam you add beyond it in Comments. When a better approach than the ones the ticket names turns up, say so and why before building it, then go on without waiting, unless it changes what a Player meets. Comments say which named approaches were set aside untried.
      - **What only play shows is the owner's.** On a device, the agent starts the game, loads a test save, works its menus and runs fixed checks. An acceptance item that needs more (reaching a place, winning a battle, earning something) moves to ticket 09, the owner's list, when the ticket is started, and Comments say so.
      - **A request of the owner's that comes in while you build** goes into this ticket when it belongs to its screen or module: build it, and list it in Comments under what was built. Otherwise write it up at once as a ticket of its own, or as an item of the later ticket it belongs to, with what you found out, and put its questions to the owner in the same message.
      - **The owner sees a changed screen first.** As soon as a screen the Player meets works on a device, send the owner a screenshot with its wording and buttons, before the reviews. Go on with the rest while they look.
   2. Get the tests of what changed passing: `./gradlew -q :core:test :app:assembleDebug` from `whiterecomp-android/`, and a hook's own `--hook` test. Then stage everything for the review. `scripts/check.sh --staged` runs once, by the commit hook in item 5, after the review's fixes. CI runs the rest: the full script is for a change that `--staged` skips and CI can't show.
      - **On the device, try the change and stop** (the owner, ticket 13: a ticket took 20 minutes to build and an hour to test). Use what the ticket built, by hand or with `play.sh` (its header has steps for starting with other options, for the Dock's options and for the log), for about five minutes in all.
      - **A cost in frames is measured once per spec,** when its other tickets are closed, on what is merged, at the most demanding setting: that covers the lighter ones. Again only when the result could change a decision. `display-cost.sh` for what can be switched in a running game (4 minutes), `frames-check.sh` for two Builds (8).
      - **The device check scripts are for a release, a new Upstream release, or when the owner asks** (`whiterecomp-android/device-checks/run.sh`). When a ticket changes what a script presses or reads, update the script and say in Comments that it hasn't been run. Write a new script only for what `run.sh` should cover from then on.
   3. Run the `mattpocock-skills:code-review` skill against `git diff --cached HEAD`, with the ticket as its spec:
      - Give the Spec reviewer the "Open decisions settled" sections of the resolved tickets this one builds on, as decisions already made.
      - Give the Spec reviewer every claim you made that a case is unreachable, for it to check.
      - Tell both reviewers that the ticket's Comments and Status are written after the review, and to read each changed file as staged (`git show :path`): the working tree moves on while they read.
   4. Append a `## Comments` entry to the ticket listing:
      - what was built, with the tests added and the seam each sits at
      - **Release notes**: what reaching Players changes (new Android permissions, a changed pinned **Upstream** release or **Toolchain kit**, storage layout changes or migrations, new network endpoints), and for each new failure whether it fails closed or exposes something
      - every **open decision** (judgement calls the ticket or spec left unsettled, deviations, follow-ups)
      - **Decided without asking**: one line per decision you settled yourself, on the behaviour it gives
   5. Set `Status: resolved` and commit, in the background: the commit hook takes seconds for notes alone, some two minutes for code.
   - **A ticket proved by a GitHub workflow run** (a workflow started by hand runs only from main on GitHub): after the review, commit and push the code, then ask the owner before starting the run if it publishes anything (a release). Write the Comments from the run's results and resolve in a second commit. This step then has two commits.
3. **Grill open decisions.** Start this step yourself as soon as step 2 commits.
   - Run the `grilling` and `domain-modeling` skills on the open decisions that belong to the owner (CLAUDE.md, "Working constraints"). Update `GLOSSARY.md`, ADRs, the spec and later tickets as answers land.
   - Before turning a decision into a ticket item, check whether the code already behaves that way. If it does, record it as confirmed, not as work.
   - Settle the rest yourself under "Decided without asking".
   - Append a `### <date>: open decisions settled` entry to the ticket's Comments: each owner answer, marked confirmed (the code already did it) or new work (and where it went), then your own settlements under **Decided without asking**. Step 2's Spec reviewer reads these entries for later tickets.
   - Commit when the frontier is empty. With no owner decisions open, say so and move on.
4. **Retro.** Prompt the owner to run `/retro`. Apply the changes they accept, then commit.
5. **Next.**
   - When the ticket just resolved was the last open one under its spec, set the spec's `Status:` to `resolved`.
   - State whether the work is ready to release, from the Release notes and any device checks still open.
   - Name the next frontier ticket (its blockers all `resolved`, and not itself in the `backlog`) and give the owner the exact commands: `/clear`, then `/implement <path>`.

Commit directly on `main`, one commit per step, unless the owner names another branch. The pre-commit hook runs `scripts/check.sh --staged`; fix what it reports rather than bypassing it. Push to `origin` after every commit (the owner's standing rule), and follow its CI run, both by `scripts/push-main.sh` in the background (about 10 minutes): it pushes nothing where another session's commit came first, and its exit code is that of this commit's own run. Work is done when it's committed, pushed and **green**: a red run is fixed before the next step.

## Several tickets at once

When a spec's tickets are built side by side (`/implement-spec`), each ticket gets its own worktree from `scripts/worktree.sh <branch> <integration branch>`. The script needs no isolation support from the agent harness. One agent, the orchestrator, hands out tickets and handhelds and merges.

**Before anyone starts,** the orchestrator runs `device-checks/saves-state.sh take <folder outside the repo>` for each handheld, copies [run-brief.md](run-brief.md) to a folder outside the repo, fills in its placeholders and this run's own rules, and has every agent read that copy and this section first.

It also sets an hourly wake-up (`CronCreate`, recurring; it fires only while the session is idle), because a usage limit ends every agent and nothing else resumes the run: one stood still from 3:20 to 6:44, with a game open in a battle. Its prompt names the skill and its argument as the owner gave them, and says: "Continue this run where it stands: resume the agents that a limit cut off, with SendMessage, after looking at their worktrees and handhelds. Nothing to resume: end the turn. The run is finished: delete this wake-up and start nothing else." The orchestrator deletes it (`CronDelete`) before its closing summary.

**What holds in every run,** so that the owner's prompt needs only what is special about this one (the spec, the models, files and reserved handhelds, claims to break):

- Only the named spec's tickets are built. What turns up beyond them is written down.
- **These wait for the owner,** and the run goes on with the rest: what the backlog holds; publishing, tags, releases, contacting Upstream; whatever reaches Steam; whatever could lose Saves or game files; changes to the PC's setup (installs, firewall, services, a USB connection that adds a network adapter); restarting a handheld, a purchase, a sign-in, a download from Nexus.
- Nobody is asked in between: run-brief.md, "Building and deciding", says how decisions are made and listed.
- Files from outside are read where the owner put them, and worked on as copies. Removals name the whole path. One that the safety check refuses is left and named in the summary.
- **After a usage limit,** before any agent is resumed: each worktree, both handhelds and `scripts/leftovers.sh --all`, and a game or an import that was left running is closed.
- **At the end:** everything on `main`, pushed and green; no worktree left; both handhelds with the App of `main`, a Build made by the App, the owner's options, and the shaders prepared, so that Play starts at once. Then one short summary: what works and how it was proved, what is open and why, what to try by hand and on which handheld, the decisions made for the owner with the weightiest first, and where the time went.

**Order**

- **Code first, device after.** An agent commits its code with the ticket still open, so that it can be merged and the next tickets can build on it. Its short try on a handheld is a second commit.
- **Test-only tickets come last,** when the others are closed, with anything wider than a short try: a long play-through, going through every option, the full `scripts/check.sh`. That happens once (the owner, ticket 40: "those full tests take forever"). Until then such work goes into its ticket as "to do at the end of the spec".
- **A merge that isn't a fast-forward is committed with `git merge --no-commit`, then `git commit`,** so that the commit hook builds and tests the result: two branches can each add the same function and merge without a conflict into code that no longer builds.
- **The last round on a handheld covers what changed since each ticket's own try,** in ten minutes at most. With the cost, it is the only device work after the review.
- **An answer that closes a gate is read before it is taken,** above all a "no": the orchestrator looks in the ticket for the routes that weren't tried (run-brief.md, "shows its evidence") and sends the same agent back for those.
- **A review of more than some 5,000 lines is split by package,** each reviewer with its own part, and every report lists the files that were read whole. What nobody lists goes back to a reviewer. In the Mods run one reviewer of 25,000 lines sampled, and left out the parts where a fault weighs most.
- The foundation ticket's notes list the shared helpers it provides, so the parallel tickets reuse them rather than each writing its own.

**On the PC**

- Every heavy job goes through `scripts/pc-lock.sh <ticket> <command>`, whose header says what counts as heavy: a walk for screenshots doesn't. When it says that a job has run for 10 minutes, look whether that one still works.
- `scripts/leftovers.sh --all` lists what still runs in any worktree. The orchestrator runs it before it removes one, and after a usage limit.
- Scripts, logs and pictures of the work go into the worktree's own `.tmp/`.
- Source code stays as it is meant: a fault put in to see a test fail goes into a copy of the file in `.tmp/`. One was left in the Sync's code for a while (ticket 31).

**On a handheld**

- One agent for each at a time. **A hook's own test (`--hook`) is the exception:** it runs beside another agent's work without asking, since it takes a minute, uses a scratch folder of its own and opens neither App nor game. Only a measurement of frames keeps it off (`pc-lock.sh` is held then). With a handheld each, a worktree names its own: `scripts/worktree.sh ticket-NN <base> --device <its Wi-Fi address>` pins every device script in it to that one, through an adb server the others never see. Give long scripts a `CACHE` folder of their own.
- `device-checks/saves-state.sh compare` before the first step there and after the last. What differs and is nobody's in the run is the owner's: they pick their handhelds up in the middle of a run. Stop there, find out what it was, and tell them.
- Raw `adb` commands follow the scripts' rule too: with the automatic Sync on, the real App stays closed. Made-up data is shown in the test App (`-PtestApp`), and the game is never started in it, since it would use the owner's Shared save folder.

**Two tickets by two sessions, straight onto `main`** (tickets 15 and 25). Pick tickets that touch different files. The first session works in the main folder, the second in a worktree. When the second is done:

1. `git rebase main`, then `./gradlew -q :core:test :app:assembleDebug`: the other ticket may have landed meanwhile.
2. Finish the device checks on that merged App, and commit.
3. `scripts/push-main.sh` from the worktree. Not pushed means the other session pushed first: `git rebase origin/main`, and again.
4. Tell the other session to pull (`SendMessage`): its own `main` is behind now.

## A small change with no ticket

`/clear`, then `/implement <plain description>`. It builds the change, runs `scripts/check.sh`, runs `mattpocock-skills:code-review`, and commits on `main`. There is no ticket, so there are no Comments, Release notes or grilling step: state any judgement call in the final message instead. The owner runs `/retro` afterwards if they want it.

A bug fix with no ticket: `/diagnosing-bugs <the specific symptom>`. It ends at its own cleanup checklist and runs no review. Once the fix is committed, the owner runs `/mattpocock-skills:code-review HEAD~1`, then `/retro`.
