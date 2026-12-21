#!/usr/bin/env bash
# Make a linked worktree for a ticket built side by side with others (docs/agents/ticket-workflow.md).
#
#   scripts/worktree.sh <branch> [base]   ../whiterecomp-wt-<branch> on a new <branch> from base (default HEAD)
#
# It points the new worktree at this clone's hooks, so its commits run scripts/check.sh --staged too.
# Remove one with: git worktree remove ../whiterecomp-wt-<branch>
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"

branch=${1:?usage: scripts/worktree.sh <branch> [base]}
base=${2:-HEAD}
dir="../whiterecomp-wt-$branch"

git worktree add -b "$branch" "$dir" "$base"
git -C "$dir" config core.hooksPath .githooks
echo "ready: $(cd "$dir" && pwd) on $branch from $base"
