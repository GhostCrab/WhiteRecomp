# Ticket workflow

Tickets under `.scratch/<feature>/issues/` are worked one per session in a fixed **loop**. Open every message during the loop with the step marker, for example `📍 Ticket 02 · Step 3/5: grill open decisions`.

1. **Clear.** The owner runs `/clear`.
2. **Implement.** The owner runs `/implement <ticket path>`.
   1. Build it test-first. The ticket's acceptance list is the agreed set of seams; name any seam you add beyond it in Comments. When a better approach than the ones the ticket names turns up, say so and why before building it, then go on without waiting, unless it changes what a Player meets. Comments say which named approaches were set aside untried.
      - **What only play shows is the owner's.** On a device, the agent starts the game, loads a test save, works its menus and runs fixed checks. An acceptance item that needs more (reaching a place, winning a battle, earning something) moves to ticket 09, the owner's list, when the ticket is started, and Comments say so.
      - **A request of the owner's that comes in while you build** goes into this ticket when it belongs to its screen or module: build it, and list it in Comments under what was built. Otherwise write it up at once as a ticket of its own, or as an item of the later ticket it belongs to, with what you found out, and put its questions to the owner in the same message.
      - **The owner sees a changed screen first.** As soon as a screen the Player meets works on a device, send the owner a screenshot with its wording and buttons, before the reviews. Go on with the rest while they look.
   2. Get the tests of what changed passing: `./gradlew -q :core:test :app:assembleDebug` from `whiterecomp-android/`, and a hook's own `--hook` test. Then stage everything for the review. `scripts/check.sh --staged` runs once, by the commit hook in item 5, after the review's fixes. CI runs the rest (lint, the APK, the hooks' compile checks): the full script is for a change that `--staged` skips and CI can't show.
      - **On the device, try the change and stop** (the owner, ticket 13: a ticket took 20 minutes to build and an hour to test). Use what the ticket built, by hand or with `play.sh` (its header has steps for starting with other options, for the Dock's options and for the log), for about five minutes in all.
      - **A cost in frames is measured once per spec,** when its other tickets are closed, on what is merged, at the most demanding setting: that covers the lighter ones. Again only when the result could change a decision. `display-cost.sh` for what can be switched in a running game (4 minutes), `frames-check.sh` for two Builds (8).
      - **The device check scripts are for a release, a new Upstream release, or when the owner asks** (`whiterecomp-android/device-checks/run.sh`). When a ticket changes what a script presses or reads, update the script and say in Comments that it hasn't been run. Write a new script only for what `run.sh` should cover from then on.
   3. Run the `mattpocock-skills:code-review` skill (its agents need the owner's budget, `scripts/run-budget.py`; one at a time) against `git diff --cached HEAD`, with the ticket as its spec:
      - Give the Spec reviewer the "Open decisions settled" sections of the resolved tickets this one builds on, as decisions already made.
      - Tell both reviewers that the ticket's Comments and Status are written after the review, and to read each changed file as staged (`git show :path`): the working tree moves on while they read.
   4. Append a `## Comments` entry to the ticket listing:
      - what was built, with the tests added and the seam each sits at
      - **Release notes**: what reaching Players changes (new Android permissions, a changed pinned **Upstream** release or **Toolchain kit**, storage layout changes or migrations, new network endpoints), and for each new failure whether it fails closed or exposes something
      - every **open decision** (judgement calls the ticket or spec left unsettled, deviations, follow-ups)
      - **Decided without asking**: one line per decision you settled yourself, on the behaviour it gives
   5. Set `Status: resolved` and commit, in the background: the commit hook takes seconds for notes alone, under a minute for code.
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

A run over a spec (`/implement-spec`): the orchestrator hands out steps, merges and pushes.

- **One builder at a time.** Two only where the tickets share no file, each in its own worktree (`scripts/worktree.sh`), heavy jobs through `scripts/pc-lock.sh`.
- **An agent does one step:** code with tests, or the device try, or mends. It commits and ends. Its brief names its files. A fresh one goes on.
- **The orchestrator writes `<run folder>/progress.md`,** outside the repo, and asks for `/clear` after every second ticket.
- **The owner sets the budget first** (`scripts/run-budget.py`). A usage limit ends the run with a note, and the owner starts it again.
- **Review,** in place of step 2.3: one question, a named list of at most ten files, Sonnet, 25 calls, no tests. The questions: can a Player lose something; does it do what the ticket says. A security review where a port opens, once.
- **A merge** is `git merge --no-commit`, then `git commit`: the hook tests the result.
- **On a handheld,** `device-checks/saves-state.sh compare` before and after. A difference that isn't yours is the owner's: stop, and tell them. While automatic Sync is on, the real App stays closed. Made-up data goes into the test App (`-PtestApp`), never with the game.
- **These wait for the owner,** and the run goes on with the rest: the backlog, publishing, Upstream, whatever reaches Steam or could lose Saves or game files, the PC's setup, and a handheld's restart, sign-in, purchase, Nexus download or uninstall.
- "It can't be done" names the routes tried.
- **At the end:** `main` pushed and green, no worktree or process left (`scripts/leftovers.sh --all`), both handhelds with `main`'s App, a Build made by it and the owner's options. Then a summary: works, open, decided.

## A small change with no ticket

`/clear`, then `/implement <plain description>`. It builds the change, runs `scripts/check.sh`, runs `mattpocock-skills:code-review`, and commits on `main`. There is no ticket, so there are no Comments, Release notes or grilling step: state any judgement call in the final message instead. The owner runs `/retro` afterwards if they want it.

A bug fix with no ticket: `/diagnosing-bugs <the specific symptom>`. It ends at its own cleanup checklist and runs no review. Once the fix is committed, the owner runs `/mattpocock-skills:code-review HEAD~1`, then `/retro`.
