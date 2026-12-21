#!/bin/sh
# Fails if git's index holds a file this repo must never publish: C/C++ sources, the launcher's bundle.bin, translated
# code pages, or the game's own files. The translated game code ships only inside the launcher executables.
# The pattern is upstream's no_sources (launcher_src/publish.sh), which only runs in ff13decomp2; this runs it here.
# Run by .githooks/pre-commit and scripts/check.sh (CI). The index includes staged files, so `git add -f` is caught too.
set -eu
cd "$(dirname "$0")/.."
bad=$(git ls-files | grep -iE '\.(c|h|cc|cpp|hpp|inc)$|(^|/)bundle\.bin$|(^|/)page_[0-9a-f]+\.|(^|/)ffxiiiimg[^/]*\.exe$|(^|/)bink2w32\.dll$|\.wmp$' || true)
if [ -n "$bad" ]; then
	echo "check-no-sources: these files must not be committed (git rm --cached them):"
	echo "$bad" | head -20
	exit 1
fi
