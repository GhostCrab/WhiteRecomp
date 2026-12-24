#!/usr/bin/env bash
# Tests check-no-sources.sh, which decides what this repo never publishes, on an index of its own: the repo's stays as it is.
# scripts/check.sh runs it, in the commit hook too. It takes seconds.
set -euo pipefail
cd "$(dirname "$0")/.."
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
# (asked before the variables below are set, which git's answer goes by)
GIT_ALTERNATE_OBJECT_DIRECTORIES=$(cd "$(git rev-parse --git-common-dir)" && pwd)/objects
GIT_OBJECT_DIRECTORY=$work/objects
GIT_INDEX_FILE=$work/index
export GIT_OBJECT_DIRECTORY GIT_ALTERNATE_OBJECT_DIRECTORIES GIT_INDEX_FILE
mkdir -p "$GIT_OBJECT_DIRECTORY"

failed=0
says() { # says <passes|refused> <description> <path>, the file on stdin: alone in the index
	local out result=passes
	rm -f "$GIT_INDEX_FILE"
	git update-index --add --cacheinfo "100644,$(git hash-object -w --stdin),$3"
	out=$(sh scripts/check-no-sources.sh 2>&1) || result=refused
	# (nothing else printed: a stray warning hides the next real one)
	if [[ $result == "$1" && ($result == refused || -z "$out") ]] && ! grep -qE 'warning:|fatal:' <<<"$out"; then echo "ok    $2"; else echo "WRONG $2: $result"; sed 's/^/      /' <<<"$out"; failed=1; fi
}
own='// SPDX-License-Identifier: GPL-3.0-or-later'
app=whiterecomp-android
list=$app/app/src/main/assets/starter-list.bin

says passes "a document" docs/some.md <<<'text'
says refused "a C file" some.c <<<'int x;'
says refused "one with the fork's line, outside the App" docs/some.c <<<"$own"
says refused "a C file of the App's without that line" $app/some.c <<<'int x;'
says passes "one with it" $app/game-hooks/some.c <<<"$own"
says refused "translated code with it" $app/page_0040.c <<<"$own"
says refused "the Bundle" $app/bundle.bin <<<"$own"
says refused "the game's program" ffxiiiimg.exe <<<'MZ'
says refused "a cutscene" $app/z000.wmp <<<'x'
says refused "a keystore" $app/release.p12 <<<'x'
says passes "the starter list" $list < $list
says refused "the starter list with more behind it" $list < <(cat $list; echo more)
says refused "the starter list without its header" $list < <(tail -c +2 $list)
says refused "it, in another place" docs/starter-list.bin < $list
says refused "a handheld's own list" $app/vk_pipelist.bin < $list
says refused "a graphics driver's cache" $app/vk_pipelines.bin.old < $list
exit $failed
