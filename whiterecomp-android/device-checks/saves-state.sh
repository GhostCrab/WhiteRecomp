#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# The owner's Saves on the connected handheld, before and after work there: they must end as they were. It only reads the device.
#
#   device-checks/saves-state.sh take DIR       copies the Saves, Backups and options into DIR on the PC, with a list of their SHA-1
#   device-checks/saves-state.sh compare DIR    what is another now, against that list; fails when anything is (from whiterecomp-android/)
#
# DIR is new for take, and outside the repo: Saves are never committed. One folder for each handheld. The list has the App's Saves and
# Backups, the Runtime's copies, the Shared save folder, the options and buttons, the game's place, and the App's private records of
# Steam: the account's by its SHA-1 alone, and whether the automatic Sync is on in words.
# A difference that nobody of the run made is the owner's: they use their handhelds too. Stop there, find out what it was, tell them,
# and take a new list only then.
# Env: ANDROID_SERIAL and ADB: see adb.sh.
set -euo pipefail
cd "$(dirname "$0")/.."
. device-checks/adb.sh # (adb, app_sync, host_path)
SHARED=/sdcard
APP=$SHARED/Android/data/$PKG/files

state() { # one line for each file: SHA-1, path
	local files
	files=$(adb shell "echo looked
		find '$SHARED/WhiteRecomp Saves' '$SHARED/Documents/WhiteRecomp Backups' -type f -exec sha1sum {} + 2> /dev/null
		run-as $PKG sh -c 'find $APP/cdrive $APP/save-backups -type f -exec sha1sum {} + 2> /dev/null; for f in $APP/ff13.cfg $APP/game_dir.txt files/steam-account.txt; do [ ! -f \$f ] || sha1sum \$f; done'
		echo done" | tr -d '\r')
	[[ "$files" == looked*done ]] || { echo "the device didn't answer to the end" >&2; return 1; }
	sed -e 1d -e '$d' <<<"$files" | sort -k2
	echo "automatic Sync: $(app_sync)"
}
main() {
	local dir=${2:-} now from
	[[ $# == 2 && ("$1" == take || "$1" == compare) ]] || { sed -n '/^#   device-checks/p' device-checks/saves-state.sh; exit 2; }
	now=$(state)
	if [[ "$1" == take ]]; then
		[[ ! -e "$dir" ]] || { echo "$dir is there already: compare with it, or name a new one"; exit 1; }
		mkdir -p "$dir"
		for from in "$SHARED/WhiteRecomp Saves" "$SHARED/Documents/WhiteRecomp Backups" "$APP/cdrive" "$APP/save-backups" "$APP/ff13.cfg"; do
			[[ "$(on_device "$from")" == there ]] || continue
			adb pull "$from" "$(host_path "$dir")/" > /dev/null 2>&1 || { echo "$from can't be copied"; exit 1; }
		done
		printf '%s\n' "$now" | tee "$dir/state.txt"
		return
	fi
	[[ -f "$dir/state.txt" ]] || { echo "no list in $dir (take makes one)"; exit 1; }
	diff "$dir/state.txt" - <<<"$now" || { echo "not as it was (< before, > now)"; exit 1; }
	echo "as it was"
}
main "$@"; exit
