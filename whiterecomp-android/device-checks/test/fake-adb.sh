#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# A fake adb for the device checks' tests (on-device-build-test.sh, game-start-test.sh): the "device" is the folder
# FAKE_ROOT on the PC. Device paths in a command (/data/local/tmp, /sdcard, /sys/class/power_supply, /system/etc/selinux) are rewritten
# under it, and shell commands run there with stubs/ ahead on PATH, standing in for the device-only programs
# (app_process, readelf, run-as, getprop, am, ...). Its log is FAKE_ROOT/logcat.txt, its crash log FAKE_ROOT/crash.txt, its
# events log FAKE_ROOT/events.txt, which a plain logcat neither reads nor clears, as on the Nova.
# It answers what the checks ask: shell, exec-out, push (folders too; the files keep their times, as adb's do; --sync as cp -u: a file is copied only over
# a missing or older one, as adb's --sync compares times), pull (folders too), install, logcat (-c, -d), get-state, get-serialno,
# connect.
set -uo pipefail
root=${FAKE_ROOT:?set FAKE_ROOT to the folder of the fake device}
stubs=${0%/*}/stubs
[[ "$stubs" == /* ]] || stubs=$PWD/$stubs
# (in bash alone: starting programs is slow in Git Bash on Windows, and without the three it took a call half its time)
map() { # map TEXT: into mapped, with the device's paths under the root
	local path
	mapped=$1
	for path in /system/etc/selinux /data/local/tmp /sdcard /sys/class/power_supply; do mapped=${mapped//"$path"/"$root$path"}; done
}
case ${1:-} in
	get-state) echo device ;;
	get-serialno) echo fake-device ;;
	connect | install) ;;
	shell | exec-out) shift; map "$*"; FAKE_ROOT=$root PATH="$stubs:$PATH" sh -c "$mapped" ;;
	push) # push [--sync] SRC... DEST: into DEST when it is a folder or ends in /
		shift
		sync=()
		[[ "${1:-}" == --sync ]] && { sync=(-u); shift; }
		map "${*: -1}"; dest=$mapped
		set -- "${@:1:$#-1}"
		if [[ -d "$dest" || "$dest" == */ ]]; then mkdir -p "$dest" && cp -pR "${sync[@]}" "$@" "$dest"; else cp -p "${sync[@]}" "$1" "$dest"; fi
		echo "$*: 1 file pushed, 0 skipped. (fake)" ;;
	pull) map "$2"; cp -R "$mapped" "$3" ;; # (folders too)
	logcat)
		case "$*" in
			*events*" -c"*) : > "$root/logcat.txt"; : > "$root/crash.txt"; echo "--------- beginning of events" > "$root/events.txt" ;;
			*" -c"*) : > "$root/logcat.txt"; : > "$root/crash.txt" ;;
			*"-b events"*) cat "$root/events.txt" 2> /dev/null ;;
			*"-b crash"*) cat "$root/crash.txt" 2> /dev/null ;;
			*) cat "$root/logcat.txt" 2> /dev/null ;;
		esac ;;
	*) echo "fake adb: no $*" >&2; exit 1 ;;
esac
