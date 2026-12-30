#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Cutscenes on the connected handheld for a check, and off it again with its movie folder as it was. The originals there are the
# owner's, and an hour's push: they are renamed, never deleted.
#
#   device-checks/cutscene.sh index WMP       what stands in an original's index, from the PC's copy, which is only read: a line for each of
#                                             its cutscenes, "place frames width height rate rate_div" (from whiterecomp-android/)
#   device-checks/cutscene.sh folder          where the game's movie folder is on the device
#   device-checks/cutscene.sh put FILE...     MP4s and indexes (NAME.wmp.heads) into the game's movie folder; again for more
#   device-checks/cutscene.sh cut NAME...     a stand-in, the first 4 KB, in place of a whole original
#   device-checks/cutscene.sh away NAME...    a file that is there renamed, so that put can take its name: the App's own index, for one
#   device-checks/cutscene.sh back            all of that undone, and the folder's names, sizes and times compared with those before the first
#
# The names decide what plays (docs/upstream-touchpoints.md, "Cutscene playback"): NAME.mp4 for a file's first cutscene, NAME_PLACE.mp4
# for the others, and which player comes first is XRC_MOVIES in ff13.cfg.
# put, cut and away write down each step before they do it, so back undoes one that was cut off too. put refuses a name that is there
# already, and all of them refuse while a game runs. The App gives a stand-in its index when it is opened (DeviceCutscenes): one that came
# beside a stand-in of cut's goes with it.
# Env: KEEP: the record's folder (default .tmp/cutscenes-DEVICE in the repo, which git ignores; it goes once everything is as it was).
# ANDROID_SERIAL and ADB: see adb.sh.
set -euo pipefail
cd "$(dirname "$0")/.."
. device-checks/adb.sh # (adb, host_path, no_game_running, on_device)
STAND_IN=4096

number() { od -An -tu4 -j "$2" -N 4 "$1" | tr -d ' '; } # number FILE PLACE: the 32 bits there, little-endian
index() { # index WMP
	local place=16 size
	[[ "$(head -c 3 "$1")" == WMP ]] || { echo "$1 is no original" >&2; return 1; }
	size=$(stat -c %s "$1")
	while (( place + 48 <= size )) && [[ "$(od -An -c -j "$place" -N 3 "$1" | tr -d ' ')" == KB2 ]]; do
		echo "$place $(number "$1" $((place + 8))) $(number "$1" $((place + 20))) $(number "$1" $((place + 24))) $(number "$1" $((place + 28))) $(number "$1" $((place + 32)))"
		place=$(( place + $(number "$1" $((place + 4))) + 8 ))
	done
}
movie_folder() { # where the game is: the place chosen in the App, or the App's own folder
	local chosen
	chosen=$(adb shell "cat /sdcard/Android/data/$PKG/files/game_dir.txt 2> /dev/null || true" < /dev/null | tr -d '\r' | head -1)
	echo "${chosen:-/sdcard/Android/data/$PKG/files/FINAL FANTASY XIII}/white_data/movie"
}
listing() { # every file of the movie folder, "NAME SIZE TIME" a line; fails when the device doesn't answer to the end
	local said
	said=$(adb shell "cd '$MOVIES' && stat -c '%n %s %Y' * && echo done" < /dev/null | tr -d '\r')
	[[ "$said" == *done ]] || { echo "the device doesn't say what is in $MOVIES" >&2; return 1; }
	sed '$d' <<<"$said"
}
begin() { # the record, before the first change
	local now
	[[ ! -f "$KEEP/listing" ]] || return 0
	now=$(listing) || return 1
	mkdir -p "$KEEP"
	echo "$MOVIES" > "$KEEP/folder"
	printf '%s\n' "$now" > "$KEEP/listing"
}
put() { # put FILE...
	local file name there
	for file in "$@"; do
		name=${file##*/}
		[[ -f "$file" ]] || { echo "no file $file"; return 2; }
		[[ "$name" =~ ^[A-Za-z0-9_.]+$ ]] || { echo "not a cutscene's name: $name"; return 2; }
		there=$(on_device "$MOVIES/$name") || return 1
		[[ "$there" == none ]] || { echo "$name is on the device already: nothing was put there"; return 1; }
	done
	begin || return 1
	for file in "$@"; do
		name=${file##*/}
		echo "put $name" >> "$KEEP/done"
		adb push "$(host_path "$file")" "$MOVIES/$name" > /dev/null
		[[ "$(adb shell "stat -c %s '$MOVIES/$name'" < /dev/null | tr -d '\r')" == "$(stat -c %s "$file")" ]] || { echo "$name didn't arrive whole"; return 1; }
		echo "$name is on the device"
	done
}
none_aside() { # none_aside NAME: nothing was put away under that name yet. A second one would be written over the first, an original too
	local there
	there=$(on_device "$MOVIES/$1.aside") || return 1
	[[ "$there" == none ]] || { echo "$1.aside is there already: back first"; return 1; }
}
cut_down() { # cut_down NAME...
	local name size
	for name in "$@"; do
		size=$(adb shell "stat -c %s '$MOVIES/$name' 2> /dev/null || echo 0" < /dev/null | tr -d '\r')
		(( size > STAND_IN )) || { echo "$name is no whole original: nothing was cut"; return 1; }
	done
	begin || return 1
	for name in "$@"; do
		none_aside "$name" || return 1
		echo "cut $name" >> "$KEEP/done"
		adb shell "cd '$MOVIES' && head -c $STAND_IN '$name' > '$name.cut' && mv '$name' '$name.aside' && mv '$name.cut' '$name'" < /dev/null
		echo "$name is a stand-in now, its original beside it as $name.aside"
	done
}
away() { # away NAME...
	local name there
	for name in "$@"; do
		there=$(on_device "$MOVIES/$name") || return 1
		[[ "$there" == there ]] || { echo "$name isn't there: nothing was put away"; return 1; }
	done
	begin || return 1
	for name in "$@"; do
		none_aside "$name" || return 1
		echo "away $name" >> "$KEEP/done"
		adb shell "mv '$MOVIES/$name' '$MOVIES/$name.aside'" < /dev/null
		echo "$name is put away as $name.aside"
	done
}
time_back() { # time_back NAME: that of a renamed file, as it was before. The Thor Max's shared storage gave an original of 1.7 GB, whose
	# content was the PC's to the byte, the time of its renaming; only for one of the size it had. Android lets nobody but its owner set the
	# time of a file the App wrote (its index, on the Nova): one that has its time isn't touched, and the listing says when one hasn't
	local size time
	read -r size time < <(sed -n "s/^$1 //p" "$KEEP/listing") || return 0
	adb shell "cd '$MOVIES' && if [ \"\$(stat -c %s '$1' 2> /dev/null)\" = $size ] && [ \"\$(stat -c %Y '$1')\" != $time ]; then touch -m -d @$time '$1' || true; fi" < /dev/null
}
back() {
	local what name now
	[[ -f "$KEEP/listing" ]] || { echo "no cutscene was put on this device from here ($KEEP)"; return 1; }
	MOVIES=$(cat "$KEEP/folder")
	if [[ -f "$KEEP/done" ]]; then
		# (the last step first: a file put where another was put away goes before that one comes back. Each step undone is struck off at once:
		# undone again, "put" would delete what had come back, as it did to an index of the App's)
		while [[ -s "$KEEP/done" ]]; do
			read -r what name < <(tail -1 "$KEEP/done")
			case $what in
				put) adb shell "rm -f '$MOVIES/$name'" < /dev/null ;;
				cut | away) adb shell "cd '$MOVIES' && { test ! -e '$name.aside' || mv '$name.aside' '$name'; } && rm -f '$name.cut'" < /dev/null ;;
			esac
			if [[ "$what" == cut ]] && ! grep -q "^$name.heads " "$KEEP/listing"; then adb shell "rm -f '$MOVIES/$name.heads'" < /dev/null; fi
			[[ "$what" == put ]] || time_back "$name"
			sed -i '$d' "$KEEP/done"
		done
	fi
	now=$(listing) || return 1
	if [[ "$now" != "$(cat "$KEEP/listing")" ]]; then
		echo "NOT AS BEFORE (< before, > now):"
		diff "$KEEP/listing" - <<<"$now" || true
		echo "the record stays in $KEEP"
		return 1
	fi
	rm -r "$KEEP"
	echo "the movie folder is as before"
}
main() {
	local what=${1:-}
	case $what:$# in
		index:2) index "$2"; return ;;
		folder:1) movie_folder; return ;;
		put:1 | cut:1 | away:1) ;;
		put:* | cut:* | away:* | back:1)
			KEEP=${KEEP:-../.tmp/cutscenes-$(adb get-serialno | tr -dc 'A-Za-z0-9.')}
			no_game_running || { echo "a game runs on the device: close it first"; exit 1; }
			MOVIES=$(movie_folder)
			shift
			case $what in put) put "$@" ;; cut) cut_down "$@" ;; away) away "$@" ;; back) back ;; esac
			return ;;
	esac
	sed -n '/^#   device-checks/,/^#$/p' device-checks/cutscene.sh
	exit 2
}
main "$@"; exit
