#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Seam 2 for how the real game's end shows on Home (ticket 11), on the Nova with the game files and a game library
# (game-start-check.sh puts them there). loader-check.sh --endings covers the other endings, with a stand-in library.
#   1. the game crashes on purpose, CRASH_AFTER seconds in (the Runtime's own XRC_CRASH_TEST, added to a copy of ff13.cfg): the
#      Launcher's process stays the same, and Home says so and shows the end of that game's ff13.log
#   2. by controller: the D-pad goes from Play into the log and scrolls it, and B comes back out
#   3. Play starts the game with the device's own ff13.cfg back in place, and QUIT GAME in the Runtime's own menu
#      ends it: Home says only that it is ready
# The menu is worked by touches at fixed places on the Nova's 1280x960 screen (as play.sh does). No save is loaded or
# written. ff13.cfg, and what the App knows of the last game, are moved aside and come back at the end, also when the
# run is cut short. About 45 seconds.
# Prints PASS or FAIL per check; exits non-zero when any check fails.
#
#   device-checks/game-end-check.sh      (from whiterecomp-android/)
# Env: CRASH_AFTER (default 8), CACHE (default ${TMPDIR:-/tmp}/whiterecomp-game-end: the screenshots). ANDROID_SERIAL and ADB:
# see adb.sh. Needs JAVA_HOME (JDK 17) and ANDROID_HOME.
set -euo pipefail
cd "$(dirname "$0")/.."
. device-checks/adb.sh # (adb, check, open_app, press, focus_is, ...: the shared helpers)
CRASH_AFTER=${CRASH_AFTER:-8}
CACHE=${CACHE:-${TMPDIR:-/tmp}/whiterecomp-game-end}
APPDIR=/sdcard/Android/data/$PKG/files

cfg_back() { # the device's own ff13.cfg, if this run (or one cut short) moved it aside
	adb shell "test ! -e '$APPDIR/ff13.cfg.aside' || mv '$APPDIR/ff13.cfg.aside' '$APPDIR/ff13.cfg'"
}
put_back() {
	adb shell am force-stop "$PKG" || true
	cfg_back && last_game_back || echo "NOT PUT BACK: ff13.cfg or the last game's marks and log are still aside; run this script again with the device connected"
}
touch_at() { adb shell input swipe "$1" "$2" "$1" "$2" 150; } # (held 150 ms, as in play.sh)
log_says() { # log_says <text> <seconds>: the Runtime's log comes to hold it. Before each start the log is taken away, so it is
	# never an earlier game's
	local log
	for _ in $(seq $(( $2 * 2 ))); do
		log=$(adb shell "cat $APPLOG 2> /dev/null || true")
		contains "$log" "$1" && return 0
		sleep 0.5
	done
	return 1
}
shows_log_end() { # the last line of ff13.log is in Home's log
	local last
	last=$(adb shell "tail -1 $APPLOG" | tr -d '\r')
	echo "      (the log's last line: $last)"
	[[ -n "$last" ]] && screen_shows "$last"
}
scrolls() { # scrolls KEY: the screen's lower half, where the log is, changes with it (the clock is above)
	local before after
	before=$(adb exec-out screencap | tail -c 2400000 | sha256sum)
	key "$1"
	sleep 0.5
	after=$(adb exec-out screencap | tail -c 2400000 | sha256sum)
	[[ "$before" != "$after" ]]
}

# (the run is one function, read whole before it starts, and the call ends the file with exit on its line: an
# edit to this file during a run can't change what the running copy does next)
main() {
	local launcher size cfg
	mkdir -p "$CACHE"
	size=$(adb shell wm size)
	contains "$size" "960x1280" || contains "$size" "1280x960" || { echo "not the Nova's 1280x960 screen: the menu would be elsewhere"; exit 1; }
	if game_process_up; then echo "the game is running on the device: close it first"; exit 1; fi
	echo "== build and install"
	./gradlew -q :app:assembleDebug
	adb install -r app/build/outputs/apk/debug/app-debug.apk > /dev/null
	trap put_back EXIT
	cfg_back
	last_game_aside

	echo "== the game crashes"
	cfg=$(on_device "$APPDIR/ff13.cfg")
	[[ "$cfg" == there ]] || { echo "no ff13.cfg on the device: run device-checks/game-start-check.sh first"; exit 1; }
	adb shell "cd '$APPDIR' && mv ff13.cfg ff13.cfg.aside && { cat ff13.cfg.aside; echo; echo XRC_CRASH_TEST=$CRASH_AFTER; } > ff13.cfg"
	open_app
	check "Home's next action is Play" wait_for_log "Home's next action: Play"
	launcher=$(app_pid "")
	check "Home's Play button is there to press" press Play
	check "the game comes up" log_says "xrc: vulkan: swap chain" 20
	check "it crashes, and Home says so" wait_for_log "Home's next action: Play: The game crashed." $(( CRASH_AFTER + 20 ))
	check "the Launcher's process is still the same" same_launcher "$launcher"
	check "Home is in front" in_front LauncherActivity
	SCREEN=""
	check "it is on the screen" screen_shows "The game crashed."
	check "Home shows the end of its log" shows_log_end
	shot crashed

	echo "== the log, by controller"
	key DPAD_DOWN
	focus_is "Play" || key DPAD_DOWN # (after a touch, the first press only shows the focus)
	focus_is "The game's log" || key DPAD_DOWN
	check "down from Play: the log has the focus" focus_is "The game's log"
	check "up scrolls it" scrolls DPAD_UP
	shot log
	key BUTTON_B
	check "B comes back out, to Play" focus_is "Play"

	echo "== the game is quit from its own menu"
	cfg_back
	clear_log
	adb shell "rm -f $APPLOG" # (the crashed game's: the device's own is aside)
	key BUTTON_A
	check "A on Play starts the game" log_says "xrc: gamepads: " 30
	sleep 2
	touch_at 640 85 # (the options button)
	sleep 1.5
	touch_at 1130 795 # (QUIT GAME, which asks once)
	sleep 1
	touch_at 1130 795
	check "the Runtime logs the quit" log_says "xrc: menu: the game ends (QUIT GAME)" 5
	check "no :game process is left behind" no_game_process
	check "Home is back" wait_for_log "Home's next action: Play: Ready to play."
	sleep 2 # (time for Android's record of the end, which could still change what Home says)
	SCREEN=""
	check "Home says only that it is ready" screen_shows "Ready to play."
	check "Home is in front" in_front LauncherActivity
	shot quit

	echo "(screenshots: $(host_path "$CACHE"))"
	check_result
}
main "$@"; exit
