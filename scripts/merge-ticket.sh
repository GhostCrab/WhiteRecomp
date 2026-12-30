#!/usr/bin/env bash
# Merges a ticket's branch into the branch that is checked out (docs/agents/ticket-workflow.md, "Several tickets at once").
#
#   scripts/merge-ticket.sh <branch> [message]
#
# Uncommitted at first, so that the pre-commit hook tests the result, which a plain git merge doesn't. It stops at a conflict and leaves
# it to be settled. Its exit code is git's own: behind a pipe or an echo a refused merge once passed for done.
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"
[[ $# == 1 || $# == 2 ]] || { echo "usage: scripts/merge-ticket.sh <branch> [message]"; exit 2; }
branch=$1
[[ -z "$(git status --porcelain --untracked-files=no)" ]] || { echo "not merged: there are changes that aren't committed"; git status --short --untracked-files=no; exit 1; }
code=0
git merge --no-commit --no-ff "$branch" || code=$?
if [[ $code != 0 ]]; then
	conflicts=$(git diff --name-only --diff-filter=U)
	[[ -z "$conflicts" ]] || printf 'NOT MERGED, conflicts in:\n%s\nSettle and git add them, then git commit; or git merge --abort\n' "$conflicts"
	exit "$code"
fi
git rev-parse -q --verify MERGE_HEAD > /dev/null || { echo "nothing to merge: $branch is in already"; exit 0; }
bash scripts/pc-lock.sh "merge of $branch" git commit -m "${2:-Merge $branch}" || code=$?
[[ $code == 0 ]] || echo "NOT COMMITTED (exit code $code): the merge stands uncommitted. Mend it and git commit, or git merge --abort"
exit "$code"
