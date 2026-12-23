#!/usr/bin/env bash
# No commit gives an email address away: this fork is public, and the owner's own address stays out of it (the spec of
# .scratch/saves-and-first-beta/, "Commits"). Only GitHub's private addresses pass.
#
#   scripts/check-author.sh            whom git would name in a commit made now (the pre-commit hook, by check.sh --staged)
#   scripts/check-author.sh REV...     the authors and committers of these commits, as git log takes them (the pre-push hook)
#
# A clone sets it once: git config user.email 6493923+GhostCrab@users.noreply.github.com
set -euo pipefail
if [[ $# == 0 ]]; then
	found=$(for who in GIT_AUTHOR_IDENT GIT_COMMITTER_IDENT; do git var "$who" | sed -E 's/^.*<(.*)>.*$/\1/'; done)
else
	found=$(git log --format='%ae%n%ce' "$@")
fi
wrong=$(sort -u <<<"$found" | grep -vE '@users\.noreply\.github\.com$|^noreply@github\.com$|^$' || true)
[[ -n "$wrong" ]] || { echo "ok"; exit 0; }
echo "not GitHub's private address (git config user.email ID+NAME@users.noreply.github.com, then commit again):"
printf '%s\n' "$wrong"
exit 1
