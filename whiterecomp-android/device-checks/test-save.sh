#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# A test Save on the connected handheld and off it again, with the owner's own files as they were. One place for what every agent
# with a test Save once typed by hand, where an options file came back with other line ends and a copy stayed behind.
#
#   device-checks/test-save.sh put FILE     FILE as ff13-12.dat, the newest, which play.sh's load:12 loads (from whiterecomp-android/)
#   device-checks/test-save.sh back         the copy off again, achievements and options as they were, and the Saves compared
#
# put first takes a record of the device's Saves, achievements and options (saves-state.sh take), and refuses while a game runs, while the
# automatic Sync isn't off (it would take the copy to the owner's Steam Cloud), and where the device has a Save of that number already.
# back removes only a file that is FILE by its SHA-1: one that was saved into stays, and is named. It says what else is another now
# than before put, puts the achievements and options back byte for byte, and fails when anything is left that differs.
# The owner's agreement to that removal without being asked each time: 2026-12-24, ticket 56's retro.
# Env: NUMBER (default 12, a number nobody uses there). KEEP: the record's folder (default .tmp/test-save-DEVICE in the repo, which git
# ignores; it goes once everything is as it was). ANDROID_SERIAL and ADB: see adb.sh.
set -euo pipefail
cd "$(dirname "$0")/.."
. device-checks/adb.sh # (adb, app_sync, cfg_back, host_path, no_game_running, SAVES_DIR)
NUMBER=${NUMBER:-12}
SHARED_COPY="/sdcard/WhiteRecomp Saves/ff13-$NUMBER.dat"
GAMES_COPY=$SAVES_DIR/ff13-$NUMBER.dat
ACHIEVEMENTS=${SAVES_DIR%/save}/xrc_achievements.txt
PASSING=/data/local/tmp/whiterecomp-test-save

sha() { sha1sum | cut -d' ' -f1; }
sha_there() { # sha_there FILE: its SHA-1 on the device, or "none"; fails when the device says neither
	local said
	said=$(adb shell "run-as $PKG sh -c 'if test -e \"$1\"; then sha1sum \"$1\"; else echo none; fi'" < /dev/null | tr -d '\r')
	[[ "$said" == none || "$said" =~ ^[0-9a-f]{40}\  ]] || { echo "the device doesn't say whether it has $1" >&2; return 1; }
	echo "${said%% *}"
}
put() { # put FILE
	local shared game
	[[ -f "$1" ]] || { echo "no file $1"; return 2; }
	[[ ! -e "$KEEP" ]] || { echo "a test Save is on the device already ($KEEP): test-save.sh back first"; return 1; }
	[[ "$(app_sync)" == off ]] || { echo "the automatic Sync isn't off: a copy would reach the owner's Steam Cloud"; return 1; }
	shared=$(sha_there "$SHARED_COPY") && game=$(sha_there "$GAMES_COPY") || return 1
	[[ "$shared$game" == nonenone ]] || { echo "the device has a ff13-$NUMBER.dat already: take another NUMBER"; return 1; }
	mkdir -p "$(dirname "$KEEP")"
	bash device-checks/saves-state.sh take "$KEEP" > /dev/null || { echo "no record of the Saves could be taken"; return 1; }
	sha < "$1" > "$KEEP/copy.sha1"
	adb push "$(host_path "$1")" "$SHARED_COPY" > /dev/null
	adb shell "touch '$SHARED_COPY'" # (push keeps the PC's time; the newest is the first of the game's list)
	echo "ff13-$NUMBER.dat is on the device, the newest of its Saves"
}
remove() { # remove FILE: only when it is the copy
	local there
	there=$(sha_there "$1") || return 1
	case $there in
		none) ;;
		"$(cat "$KEEP/copy.sha1")") adb shell "run-as $PKG rm '$1'" ;;
		*) echo "NOT REMOVED, it isn't the copy any more (was the game saved?): $1"; return 1 ;;
	esac
}
restore() { # restore NAME FILE KEPT: FILE as KEPT on the PC, or gone where there was none
	local there want=none
	there=$(sha_there "$2") || return 1
	[[ ! -f "$3" ]] || want=$(sha < "$3")
	[[ "$there" != "$want" ]] || return 0
	echo "$1 changed meanwhile, put back as before"
	if [[ $want == none ]]; then adb shell "run-as $PKG rm '$2'"; return; fi
	# (pushed, then copied into the file that is there, which keeps its owner: through adb shell's input Windows drops a \r)
	adb push "$(host_path "$3")" "$PASSING" > /dev/null && adb shell "chmod 644 $PASSING; run-as $PKG sh -c 'cat $PASSING > \"$2\"'; rm $PASSING"
}
back() {
	local bad=0
	[[ -f "$KEEP/copy.sha1" ]] || { echo "no test Save was put on this device from here ($KEEP)"; return 1; }
	cfg_back
	remove "$SHARED_COPY" || bad=1
	remove "$GAMES_COPY" || bad=1
	restore "the achievements" "$ACHIEVEMENTS" "$KEEP/cdrive/${ACHIEVEMENTS#*/cdrive/}" || bad=1
	restore "ff13.cfg" "$CFG" "$KEEP/ff13.cfg" || bad=1
	bash device-checks/saves-state.sh compare "$KEEP" || bad=1
	[[ $bad == 0 ]] || { echo "the record stays in $KEEP"; return 1; }
	rm -r "$KEEP"
}
main() {
	[[ $# == 2 && "$1" == put || $# == 1 && "$1" == back ]] || { sed -n '/^#   device-checks/p' device-checks/test-save.sh; exit 2; }
	KEEP=${KEEP:-../.tmp/test-save-$(adb get-serialno | tr -dc 'A-Za-z0-9.')}
	no_game_running || { echo "a game runs on the device: close it first"; exit 1; }
	"$@"
}
main "$@"; exit
