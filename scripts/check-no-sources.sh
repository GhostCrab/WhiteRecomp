#!/bin/sh
# Fails if git's index holds a file this repo must never publish: C/C++ sources, the launcher's bundle.bin, translated
# code pages, the game's own files, or a keystore (the key the App's releases are signed with). The translated game code ships only inside the launcher executables.
# The pattern is upstream's no_sources (launcher_src/publish.sh), which only runs in ff13decomp2; this runs it here.
# Two exceptions. The Android App's own C files (whiterecomp-android/, e.g. its stub game loader) are the fork's, under
# the GPL, so a C/C++ file there passes when its first line is "// SPDX-License-Identifier: GPL-3.0-or-later" (read
# from the index, so the staged text is what counts). Upstream's Runtime and translated code never carry that line.
# And the App's starter list, the one list of shader combinations that belongs here (hashes and drawing settings, no code): it passes when it is
# exactly a header and whole records, by its size (what is in the records: pc/'s StarterListCommandTest). The Runtime's own files are
# refused by their names: vk_pipelines.bin, the graphics driver's cache, does hold compiled shaders.
# Run by .githooks/pre-commit and scripts/check.sh (CI). The index includes staged files, so `git add -f` is caught too.
set -eu
cd "$(dirname "$0")/.."
SPDX='// SPDX-License-Identifier: GPL-3.0-or-later'
bad=$(git ls-files | grep -iE '\.(c|h|cc|cpp|hpp|inc)$|(^|/)bundle\.bin$|(^|/)page_[0-9a-f]+\.|(^|/)ffxiiiimg[^/]*\.exe$|(^|/)bink2w32\.dll$|\.wmp$|(^|/)vk_pipeli[^/]*\.bin|(^|/)starter-list\.bin$|\.(p12|pfx|jks|keystore)$' \
	| while IFS= read -r f; do
		case "$f" in
		whiterecomp-android/app/src/main/assets/starter-list.bin)
			size=$(git cat-file -s ":$f")
			if [ "$(git cat-file blob ":$f" 2> /dev/null | head -c 12 | od -An -tx1 | tr -d ' \n')" = 585243504c30303100010000 ] \
				&& [ $((size % 272)) = 12 ]; then continue; fi ;;
		whiterecomp-android/*)
			if ! printf '%s' "$f" | grep -qE '(^|/)(bundle\.bin|page_[0-9a-f]+\.[^/]*)$' \
				&& [ "$(git show ":$f" | head -1 | tr -d '\r\0')" = "$SPDX" ]; then continue; fi ;;
		esac
		echo "$f"
	done || true)
if [ -n "$bad" ]; then
	echo "check-no-sources: these files must not be committed (git rm --cached them):"
	echo "$bad" | head -20
	echo "(whiterecomp-android/app/src/main/assets/starter-list.bin passes as whole records alone: ./gradlew :pc:starterList writes it)"
	echo "(the App's own C files under whiterecomp-android/ pass when their first line is: $SPDX)"
	exit 1
fi
