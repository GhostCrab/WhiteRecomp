#!/usr/bin/env bash
# Downloads the linters CI uses (actionlint and ShellCheck, the versions and SHA-256s .github/workflows/checks.yml
# pins) into .tools/lint/ (gitignored), so scripts/check.sh lints locally as CI does: it looks there when ACTIONLINT
# and SHELLCHECK aren't set and the linters aren't on PATH. Windows builds, as CI's (Git Bash); run it again after
# checks.yml changes a pin. Needs gh and unzip.
#
#   scripts/fetch-linters.sh
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"
pin() { sed -n "s/^  $1: \([^ ]*\).*/\1/p" .github/workflows/checks.yml; } # pin NAME: its value in checks.yml's env
av=$(pin ACTIONLINT_VERSION) as=$(pin ACTIONLINT_SHA256) sv=$(pin SHELLCHECK_VERSION) ss=$(pin SHELLCHECK_SHA256)
[[ -n "$av" && -n "$as" && -n "$sv" && -n "$ss" ]] || { echo "no linter pins found in .github/workflows/checks.yml"; exit 1; }
a=actionlint_${av}_windows_amd64.zip s=shellcheck-v$sv.zip
dl=$(mktemp -d)
trap 'rm -rf "$dl"' EXIT
gh release download "v$av" -R rhysd/actionlint -p "$a" -D "$dl"
gh release download "v$sv" -R koalaman/shellcheck -p "$s" -D "$dl"
(cd "$dl" && printf '%s  %s\n' "$as" "$a" "$ss" "$s" | sha256sum -c)
mkdir -p .tools/lint
for z in "$a" "$s"; do unzip -o -q "$dl/$z" -d .tools/lint; done
.tools/lint/actionlint.exe -version | head -1
.tools/lint/shellcheck.exe --version | sed -n 2p
