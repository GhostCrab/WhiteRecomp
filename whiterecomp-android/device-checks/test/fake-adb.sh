#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# A fake adb for on-device-build-test.sh: the "device" is the folder FAKE_ROOT on the PC. Device paths in a command
# (/data/local/tmp, /sdcard, /sys/class/power_supply) are rewritten under it, and shell commands run there with
# stubs/ ahead on PATH, standing in for the device-only programs (app_process, readelf, run-as, getprop, ...).
# It answers what on-device-build.sh asks: shell, push, pull, get-state, get-serialno, connect.
set -uo pipefail
root=${FAKE_ROOT:?set FAKE_ROOT to the folder of the fake device}
stubs=$(cd "$(dirname "$0")/stubs" && pwd)
map() { sed "s#/data/local/tmp#$root/data/local/tmp#g; s#/sdcard#$root/sdcard#g; s#/sys/class/power_supply#$root/sys/class/power_supply#g" <<<"$1"; }
case ${1:-} in
	get-state) echo device ;;
	get-serialno) echo fake-device ;;
	connect) ;;
	shell) shift; FAKE_ROOT=$root PATH="$stubs:$PATH" sh -c "$(map "$*")" ;;
	push) # push SRC... DEST: into DEST when it is a folder or ends in /
		shift
		dest=$(map "${*: -1}")
		set -- "${@:1:$#-1}"
		if [[ -d "$dest" || "$dest" == */ ]]; then mkdir -p "$dest" && cp "$@" "$dest"; else cp "$1" "$dest"; fi ;;
	pull) cp "$(map "$2")" "$3" ;;
	*) echo "fake adb: no $*" >&2; exit 1 ;;
esac
