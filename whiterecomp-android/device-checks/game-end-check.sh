#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Seam 2 for how the real game's end shows on Home (ticket 11), on the Nova with the game files and a game library
# (game-start-check.sh puts them there). loader-check.sh --endings covers the other endings, with a stand-in library.
#   1. the game crashes on purpose, CRASH_AFTER seconds in (the Runtime's own XRC_CRASH_TEST, added to a copy of ff13.cfg): the
#      Launcher's process stays the same, and Home says so and shows the end of that game's ff13.log
#   2. by controller: the D-pad goes from Play into the log and scrolls it, and B comes back out
#   3. Play starts the game with the device's own ff13.cfg back in place, and Quit in the Dock, by
#      controller, ends it: Home says only that it is ready
#   4. Settings' Help tab shares the logs (ticket 23): Android's share sheet opens, and is closed again. The file that waits for
#      it has the crashed game's log, kept since then, and the last game's own, and nothing of the Steam account. On a device that
#      isn't signed in, a made-up account name is put into the App's folder and the game's log for that, and taken out again
# The Dock is worked by the Nova's own controller. No save is loaded or
# written. ff13.cfg, and what the App knows of the last game, are moved aside and come back at the end, also when the
# run is cut short. About a minute.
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

MADE_UP=whiterecomp-check-account
put_back() {
	adb shell am force-stop "$PKG" || true
	adb shell "run-as $PKG sh -c 'if grep -qx account=$MADE_UP files/steam-account.txt 2> /dev/null; then rm files/steam-account.txt; fi'" || true
	cfg_back && last_game_back || echo "NOT PUT BACK: ff13.cfg or the last game's marks and log are still aside; run this script again with the device connected"
}
shows_log_end() { # the last line of ff13.log is in Home's log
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

share_sheet_open() { soon chooser_in_front; }
chooser_in_front() { grep -q "ResumedActivity: .*\(Chooser\|Resolver\)Activity" <<<"$(activities)"; }
shared_file() { adb shell "run-as $PKG cat cache/shared/WhiteRecomp-logs.txt" | tr -d '\r'; }
shared_has() { contains "$(shared_file)" "$1"; }
account_not_shared() { # neither the name nor the token of files/steam-account.txt is in the shared file; neither is ever printed
	local shared account secret
	shared=$(shared_file | tr '[:upper:]' '[:lower:]') # (Git Bash's grep -i ended in "Aborted" on this text, which then counted as "not in it")
	account=$(adb shell "run-as $PKG cat files/steam-account.txt" | tr -d '\r' | tr '[:upper:]' '[:lower:]')
	[[ -n "$shared" && "$account" == account=* ]] || return 1
	while IFS= read -r secret; do
		[[ -z "$secret" ]] || ! contains "$shared" "$secret" || return 1
	done < <(sed 's/^[a-z]*=//' <<<"$account")
}

# (the run is one function, read whole before it starts, and the call ends the file with exit on its line: an
# edit to this file during a run can't change what the running copy does next)
main() {
	local launcher cfg account last=""
	mkdir -p "$CACHE"
	nova_only
	if game_process_up; then echo "the game is running on the device: close it first"; exit 1; fi
	echo "== build and install"
	./gradlew -q :app:assembleDebug
	install_app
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
	need "Home's Play button is there to press" press Play
	need "the game comes up" applog_says "xrc: vulkan: swap chain" 20
	need "it crashes, and Home says so" wait_for_log "Home's next action: Play: The game crashed." $(( CRASH_AFTER + 20 ))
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

	echo "== the game is quit from the Dock"
	cfg_back
	clear_log
	adb shell "rm -f $APPLOG" # (the crashed game's: the device's own is aside)
	key BUTTON_A
	need "A on Play starts the game" applog_says "xrc: gamepads: " 30
	sleep 2
	need "Quit is pressed in the Dock, twice" quit_from_dock
	check "the hook logs the quit" applog_says "whiterecomp: dock: the game ends" 5
	check "no :game process is left behind" no_game_process
	check "Home is back" wait_for_log "Home's next action: Play: Ready to play."
	sleep 2 # (time for Android's record of the end, which could still change what Home says)
	SCREEN=""
	check "Home says only that it is ready" screen_shows "Ready to play."
	check "Home is in front" in_front LauncherActivity
	shot quit

	echo "== the logs, shared"
	account=$(adb shell "run-as $PKG sh -c 'if test -e files/steam-account.txt; then echo there; else echo account=$MADE_UP > files/steam-account.txt; echo made up; fi'" | tr -d '\r')
	if [[ "$account" == "made up" ]]; then
		adb shell "echo 'signed in as $MADE_UP, 76561197960287930' >> $APPLOG"
	fi
	check "Settings can be tapped" press Settings
	adb shell input swipe 200 700 200 500 300; sleep 1; SCREEN="" # (the sidebar is taller than the Nova's screen: scrolled up first)
	check "Help can be tapped" press Help
	check "it says that this device is supported" screen_has "This device is supported."
	shot help
	check "Share the logs can be pressed" press_below "Share the logs"
	check "Android's share sheet opens" share_sheet_open
	shot share-sheet
	key BACK
	check "the shared file has the crashed game's log, to its last line" shared_has "$last"
	check "and says that it crashed" shared_has "==== The last game that ended badly: The game crashed. (started "
	check "and has the log of the game that was quit" shared_has "whiterecomp: dock: the game ends"
	check "nothing of the Steam account is in it" account_not_shared
	[[ "$account" != "made up" ]] || check "where the game's log had it, it is taken out" shared_has "signed in as [removed], [removed]"

	echo "(screenshots: $(host_path "$CACHE"))"
	check_result
}
main "$@"; exit
