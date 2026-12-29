#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# cutscene.sh on the PC, against a fake device (fake-adb.sh) with a small made-up movie folder: what it puts there and cuts down must come
# off again to the byte and the minute, whatever cut it off, since the originals are the owner's and take an hour to push. scripts/check.sh runs it.
#   1. index: the lines the Runtime reads (host_movie_convert.c), from a made-up original of three cutscenes with a known answer
#   2. put, cut and back: the folder is as before, names, sizes and times
#   3. put twice adds to the first; a name the device has already is refused, and nothing of that call is put there
#      A name that is taken can be put away first; an index that the App wrote beside a stand-in of cut's goes with it
#   4. back after a cut that ended between any two of its steps, and after a push that ended halfway. The time of an original that the
#      device's storage changed as it was renamed comes back; one of another size is told
#   5. a file of the folder that changed meanwhile is named, and the record stays
#   6. nothing is done while a game runs
# What it can't fake: how adb pushes, and Android's rules for the App's folder.
set -euo pipefail
cd "$(dirname "$0")/../.." # (whiterecomp-android/)
# shellcheck source=SCRIPTDIR/lib.sh
. device-checks/test/lib.sh # (expect, refuse, broken, test_result)
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
export FAKE_ROOT=$work/device ADB=$PWD/device-checks/test/fake-adb.sh ANDROID_SERIAL=fake-device KEEP=$work/keep
movies="$FAKE_ROOT/sdcard/Android/data/io.whiterecomp.android/files/FINAL FANTASY XIII/white_data/movie"
mkdir -p "$movies"

word() { printf "\\x$(printf %02x $(($1 & 255)))\\x$(printf %02x $(($1 >> 8 & 255)))\\x$(printf %02x $(($1 >> 16 & 255)))\\x$(printf %02x $(($1 >> 24 & 255)))"; }
scene() { # scene BYTES FRAMES RATE DIV: a Bink 2 cutscene's header as the game's files have it (z016_us's fields), then zeros up to BYTES
	printf 'KB2j'; word $(($1 - 8)); word "$2"; word 0; word "$2"; word 1280; word 736; word "$3"; word "$4"
	head -c $(($1 - 36)) /dev/zero
}
original() { printf 'WMP\0'; word 1; word 0; word 0; scene 6000 3782 5000000 166833; scene 9000 6480 5000000 166833; scene 7000 1859 10000000 333667; }
original > "$work/z016_us.win32.wmp"
index='16 3782 1280 736 5000000 166833
6016 6480 1280 736 5000000 166833
15016 1859 1280 736 10000000 333667'
echo "== 1. the index"
[[ "$(bash device-checks/cutscene.sh index "$work/z016_us.win32.wmp")" == "$index" ]] || { echo "FAIL  the index"; bash device-checks/cutscene.sh index "$work/z016_us.win32.wmp"; failed=1; }

run() { bash device-checks/cutscene.sh "$@" 2>&1 || echo "(exit $?)"; }
there() { (cd "$movies" && stat -c '%n %s %Y' ./*); }
fresh() { # the device's movie folder: one original, one stand-in, one of the game's 16-byte placeholders
	rm -rf "$KEEP"; rm -rf "$movies"; mkdir -p "$movies"
	cp "$work/z016_us.win32.wmp" "$movies/z000_us.win32.wmp"
	head -c 4096 "$work/z016_us.win32.wmp" > "$movies/z016_us.win32.wmp"
	head -c 16 "$work/z016_us.win32.wmp" > "$movies/z000_1.win32.wmp"
	touch -d "2026-12-20 20:09" "$movies"/*
	before=$(there); sum=$(sha1sum < "$movies/z000_us.win32.wmp")
}
as_before() { # as_before WHAT
	[[ "$(there)" == "$before" && "$(sha1sum < "$movies/z000_us.win32.wmp")" == "$sum" && ! -e "$KEEP" ]] && return 0
	echo "FAIL  $1: the folder isn't as before"; there; failed=1
}
echo "an MP4" > "$work/z016_us.win32.mp4"; echo "another" > "$work/z016_us.win32_6016.mp4"; echo "$index" > "$work/z016_us.win32.wmp.heads"

echo "== 2. on, and off again"
fresh
out=$(run put "$work/z016_us.win32.mp4" "$work/z016_us.win32_6016.mp4"; run cut z000_us.win32.wmp)
refuse "$out" "$broken|exit"
[[ "$(cat "$movies/z016_us.win32_6016.mp4")" == another && "$(stat -c %s "$movies/z000_us.win32.wmp")" == 4096 ]] || { echo "FAIL  not put or not cut"; there; failed=1; }
cmp -s "$movies/z000_us.win32.wmp" <(head -c 4096 "$work/z016_us.win32.wmp") || { echo "FAIL  the stand-in isn't the original's first 4 KB"; failed=1; }
echo "== 3. more of it later, and a name that is taken"
out=$(run put "$work/z016_us.win32.wmp.heads"); refuse "$out" "$broken|exit"
[[ "$(cat "$movies/z016_us.win32.wmp.heads")" == "$index" ]] || { echo "FAIL  the index isn't there"; failed=1; }
expect "$(run put "$work/z016_us.win32.wmp")" "z016_us.win32.wmp is on the device already: nothing was put there"
expect "$(run cut z016_us.win32.wmp)" "z016_us.win32.wmp is no whole original: nothing was cut"
expect "$(run back)" "the movie folder is as before"
as_before "put, cut, put, back"

echo "== 3b. a name that is taken, put away first; and an index that the App wrote beside the stand-in of a check"
fresh; echo "the App's own" > "$movies/z016_us.win32.wmp.heads"; touch -d "2026-12-20 20:09" "$movies/z016_us.win32.wmp.heads"; before=$(there)
out=$(run away z016_us.win32.wmp.heads; run put "$work/z016_us.win32.wmp.heads"; run cut z000_us.win32.wmp); refuse "$out" "$broken|exit"
[[ "$(cat "$movies/z016_us.win32.wmp.heads")" == "$index" ]] || { echo "FAIL  the check's index isn't in the App's place"; failed=1; }
echo "written meanwhile" > "$movies/z000_us.win32.wmp.heads"
expect "$(run away z099_us.win32.wmp)" "z099_us.win32.wmp isn't there: nothing was put away"
refuse "$(run back)" "$broken|exit"
[[ "$(cat "$movies/z016_us.win32.wmp.heads")" == "the App's own" ]] || { echo "FAIL  the App's index isn't back"; failed=1; }
as_before "away, put, cut, back"

echo "== 4. cut off in the middle"
for state in "cp z z.cut" "cp z z.cut; mv z z.aside" "mv z z.aside; cp z.aside z"; do
	fresh
	run put "$work/z016_us.win32.mp4" > /dev/null
	echo "cut z000_us.win32.wmp" >> "$KEEP/done"
	(cd "$movies" && eval "${state//z/z000_us.win32.wmp}") # (the file names' own z's aren't touched: the pattern stands alone)
	refuse "$(run back)" "$broken|exit"
	as_before "cut off after: $state"
done
fresh
run put "$work/z016_us.win32.mp4" > /dev/null
echo "put z016_us.win32_6016.mp4" >> "$KEEP/done"; printf 'ano' > "$movies/z016_us.win32_6016.mp4"
refuse "$(run back)" "$broken|exit"
as_before "a push cut off"

fresh
run cut z000_us.win32.wmp > /dev/null
touch "$movies/z000_us.win32.wmp.aside" # (as the Thor Max's shared storage does it with a file that is renamed)
refuse "$(run back)" "$broken|exit"
as_before "a renaming that changed the time"
fresh
run cut z000_us.win32.wmp > /dev/null
echo more >> "$movies/z000_us.win32.wmp.aside"
expect "$(run back)" "NOT AS BEFORE (< before, > now):"

echo "== 5. changed by somebody else"
fresh
run put "$work/z016_us.win32.mp4" > /dev/null
echo more >> "$movies/z000_1.win32.wmp"
out=$(run back)
expect "$out" "NOT AS BEFORE (< before, > now):"; expect "$out" "(exit 1)"
[[ -e "$KEEP" ]] || { echo "FAIL  the record is gone"; failed=1; }
expect "$(rm -rf "$KEEP"; run back)" "no cutscene was put on this device from here ($KEEP)"
fresh
run away z000_us.win32.wmp > /dev/null; run put "$work/z016_us.win32.mp4" > /dev/null
echo "the check's" > "$work/z000_us.win32.wmp"; run put "$work/z000_us.win32.wmp" > /dev/null
echo more >> "$movies/z000_1.win32.wmp"
expect "$(run back)" "NOT AS BEFORE (< before, > now):"; expect "$(run back)" "NOT AS BEFORE (< before, > now):"
[[ "$(sha1sum < "$movies/z000_us.win32.wmp")" == "$sum" ]] || { echo "FAIL  putting back a second time took the original that had come back"; failed=1; }

echo "== 5b. one name twice: the original that is put away isn't written over"
fresh
sum=$(sha1sum < "$movies/z000_us.win32.wmp")
run cut z000_us.win32.wmp > /dev/null
expect "$(run away z000_us.win32.wmp)" "z000_us.win32.wmp.aside is there already: back first"
run back > /dev/null
as_before "cut, then away of the same one"
run cut z000_us.win32.wmp z000_us.win32.wmp > /dev/null || true
run back > /dev/null
as_before "cut twice in one go"
[[ "$(sha1sum < "$movies/z000_us.win32.wmp")" == "$sum" ]] || { echo "FAIL  an original was lost"; failed=1; }

echo "== 6. a game runs"
fresh
echo 4242 > "$FAKE_ROOT/game.running"
expect "$(run put "$work/z016_us.win32.mp4")" "a game runs on the device: close it first"
expect "$(run cut z000_us.win32.wmp)" "a game runs on the device: close it first"
as_before "a game runs"

test_result
