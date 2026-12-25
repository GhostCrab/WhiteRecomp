#!/usr/bin/env bash
# Pushes this worktree's commit to main on GitHub and follows the CI run of exactly that commit (docs/agents/ticket-workflow.md).
#
#   scripts/push-main.sh            pushes HEAD, then waits for its run: 0 when it is green, 1 when it isn't
#   scripts/push-main.sh --follow   the same for a HEAD that is on GitHub already
#
# Start it in the background: a run takes about 10 minutes. It does what went wrong by hand in the Mods run: a push that main had
# moved under was refused without a word, the newest run on GitHub was then another session's and passed for this one's, and a red
# run ended in exit code 0. Where main has moved it pushes nothing and names what is new there: rebase or merge, test, and again.
# Env: gh, signed in. WAIT: seconds between two looks (default 20).
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"
[[ $# == 0 || "$*" == --follow ]] || { sed -n 's/^#   \(scripts\/push-main\)/\1/p' "$0"; exit 2; }
sha=$(git rev-parse HEAD)
short=${sha:0:7}

git fetch -q origin main
if [[ "${1:-}" != --follow ]]; then
	[[ -z "$(git status --porcelain --untracked-files=no)" ]] || { echo "not pushed: there are changes that aren't committed"; git status --short --untracked-files=no; exit 1; }
	if ! git merge-base --is-ancestor origin/main HEAD; then
		echo "not pushed: main has moved on GitHub. New there:"; git log --oneline HEAD..origin/main
		echo "git rebase origin/main (or merge it), run the tests, and start this again"
		exit 1
	fi
	git push -q origin HEAD:main || { echo "not pushed"; exit 1; }
	git fetch -q origin main
fi
git merge-base --is-ancestor HEAD origin/main || { echo "$short isn't on GitHub's main"; exit 1; }
echo "on main: $(git log -1 --format='%h %s' | cut -c1-120)"

run=""
for _ in $(seq 30); do # (GitHub takes some seconds to begin a run)
	run=$(gh run list --workflow checks.yml --commit "$sha" --limit 1 --json databaseId --jq '.[0].databaseId // empty') || true
	[[ -z "$run" ]] || break
	sleep 4
done
[[ -n "$run" ]] || { echo "no CI run for $short after 2 minutes (one belongs to the last commit of a push alone)"; exit 1; }
echo "CI run $run"
until state=$(gh run view "$run" --json status,conclusion --jq '.status + " " + .conclusion') && [[ "$state" == completed* ]]; do sleep "${WAIT:-20}"; done
if [[ "$state" == "completed success" ]]; then echo "green: $short"; exit 0; fi

echo "RED: $short, ${state#completed }. What failed (all of it: gh run view $run --log-failed):"
gh run view "$run" --log-failed | cut -f3- | sed 's/^[0-9TZ:.-]* //' > "${TMPDIR:-/tmp}/ci-$run.txt" || true
grep -nE '^CHECK FAILED|^  [a-zA-Z].*:|^FAIL |^WRONG |[A-Za-z]+Test.* FAILED|^WARNING|: error|^\* What went wrong|^> ' "${TMPDIR:-/tmp}/ci-$run.txt" | tail -30 || true
exit 1
