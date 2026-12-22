#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Seam 2 for the stub game loader (ticket 01) and for how a game's end shows on Home (ticket 11): on a
# connected handheld, judged by what the device shows and logs.
#   1. builds and installs the debug APK (app/), which is debuggable, so run-as can reach the App's private folder
#   2. with no game library in the App's private folder: Home's next action is Build, and the App's process stays up
#   3. with a game library that isn't one: Play fails in the stub, no ":game" process is left behind (the Launcher
#      takes one for a running game: GameProcess.java), and Home is in front again with the loader's reason
#   4. with test_game_library.c (built here with the NDK's Clang) copied in as the game library: Play starts the game
#      Activity, the stub loads the test library, and its startup entry logs from the ":game" process. It closes itself
#      as the game does when the Player quits, and Home says nothing about that. In between, the App closed and opened
#      afresh says no more about the library that couldn't be loaded
#   5. with the same library ending badly: a crash, twice in a row (Android treats a second one within a minute
#      differently), and an error exit. The Launcher's process stays the same one, and Home says what happened, also
#      after the Player went to the device's own home screen and back
#   6. a game left in the background and killed there with SIGKILL, as Android does for memory (on a device that reports
#      low memory Android's record says so instead; that can't be brought about here, and the core's tests cover it): the
#      App's icon, and a game frontend's intent, lead to Home, which says so, and no game starts by itself. Play starts one
#   7. puts back what was there: the device's own game library, and what the App knows of the last game, are only
#      moved aside meanwhile
# Home offers Play only with the game files there: a device without a game folder gets one with a stand-in for the game's
# program, and only those are removed at the end. The App stays installed. Prints PASS or FAIL per check; exits non-zero when any check fails.
# One device takes one check at a time, and Android takes 2 s to read its screen out: each half is about half a minute.
#
#   device-checks/loader-check.sh             all of the above   (from whiterecomp-android/)
#   device-checks/loader-check.sh --loading   1 to 4 and 7
#   device-checks/loader-check.sh --endings   1 and 5 to 7
# ANDROID_SERIAL and ADB: see adb.sh.
# Env: CACHE (default ${TMPDIR:-/tmp}/whiterecomp-loader: the screenshots).
# Needs JAVA_HOME (JDK 17) and ANDROID_HOME with the NDK that app/build.gradle names.
set -euo pipefail
cd "$(dirname "$0")/.."
. device-checks/adb.sh # (adb, check, open_app, screen_has, log_has, ...: the shared helpers)
prebuilt=$(ndk_prebuilt)
clang=$(ls "$prebuilt"/bin/clang{,.exe} 2>/dev/null | head -1 || true)
[[ -n "$clang" ]] || { echo "no Clang in $prebuilt/bin"; exit 1; }
work=$(mktemp -d)
APPDIR=/sdcard/Android/data/$PKG/files
PROGRAM="FINAL FANTASY XIII/white_data/prog/win/bin/ffxiiiimg.exe"
CACHE=${CACHE:-${TMPDIR:-/tmp}/whiterecomp-loader} # (screenshots of Home after each ending)
case ${1:-} in
	"" | --loading | --endings) half=${1:-} ;;
	*) echo "usage: device-checks/loader-check.sh [--loading | --endings]"; exit 2 ;;
esac
stand_in=0 # (1 once this run made the game folder)
put_back() {
	rm -rf "$work"
	adb shell am force-stop "$PKG"
	library_back
	last_game_back
	# (the one file this run wrote, then its folders while they are empty: never rm -r, the folder may be 19 GB of game)
	(( stand_in == 0 )) || adb shell "cd '$APPDIR' && rm '$PROGRAM' && rmdir -p '$(dirname "$PROGRAM")'"
}
library_in() { # library_in: stdin as the App's game library
	# (piped in through run-as: the App's own user writes the file, as the Build will)
	adb exec-in "run-as $PKG sh -c 'mkdir -p files/game && cat > files/game/libmain.so'"
}
test_library() { # test_library ENDING: test_game_library.c, compiled to end that way, as the App's game library
	"$clang" --target=aarch64-linux-android29 -shared -fPIC -Wall -Werror -Wl,-z,max-page-size=16384 -DENDING="$1" \
		-o "$work/libmain.so" device-checks/test_game_library.c -landroid -llog
	library_in < "$work/libmain.so"
}
test_game_up() { wait_for_log "test game library: startup entry ran in process $PKG:game"; }
start_test_game() { # Play pressed, the test game runs; fails when it doesn't
	clear_log # (the game before logged the same lines)
	check "Home's Play button is there to press" press Play
	check "the test game runs" test_game_up
	test_game_up
}
ends_badly() { # ends_badly SENTENCE: the test game, started with Play, ends, and Home says SENTENCE
	local launcher
	launcher=$(app_pid "")
	start_test_game || return 0
	check "Home knows how it ended" wait_for_log "Home's next action: Play: $1"
	check "the Launcher's process is still the same" same_launcher "$launcher"
	check "no :game process is left behind" no_game_process
	check "Home is in front again" in_front LauncherActivity
	SCREEN=""
	check "Home says: $1" screen_shows "$1"
}
left_and_killed() { # left_and_killed HOW...: the test game started with Play, left with Home and killed there; opened
	# again with HOW, the App shows Home, which says so
	local game
	start_test_game || return 0
	adb shell input keyevent KEYCODE_HOME
	sleep 1
	game=$(app_pid :game)
	check "the game is there in the background" test -n "$game"
	[[ -n "$game" ]] || return 0
	adb shell "run-as $PKG kill -9 $game"
	check "it is killed" no_game_process
	clear_log
	"$@"
	check "Home knows how it ended" wait_for_log "Home's next action: Play: Android closed the game, probably to free up memory."
	SCREEN=""
	check "Home says that Android closed the game" screen_shows "Android closed the game, probably to free up memory."
	check "no game has started by itself" no_game_running
	check "Home is in front" in_front LauncherActivity
}

# (the run is one function, read whole before it starts, and the call ends the file with exit on its line: an
# edit to this file during a run can't change what the running copy does next)
main() {
	mkdir -p "$CACHE"
	echo "== build and install"
	./gradlew -q :app:assembleDebug
	adb install -r app/build/outputs/apk/debug/app-debug.apk > /dev/null
	check "installed as $PKG" adb shell pm path "$PKG"

	trap put_back EXIT
	library_aside
	last_game_aside
	open_app # (makes the App's folder on a first install)
	local folder
	folder=$(on_device "$APPDIR/FINAL FANTASY XIII")
	if [[ "$folder" == none ]]; then
		# (mkdir without -p first: it fails on a folder that is there after all, before anything is written)
		adb shell "cd '$APPDIR' && mkdir 'FINAL FANTASY XIII' && mkdir -p '$(dirname "$PROGRAM")' && echo stand-in > '$PROGRAM'"
		stand_in=1
		open_app
	fi
	[[ "$half" == --endings ]] || loading
	[[ "$half" == --loading ]] || endings

	echo "(screenshots: $(host_path "$CACHE"))"
	echo "(the test library is removed and what was there put back; the App stays installed)"
	check_result
}
loading() {
	echo "== no game library"
	check "Home's next action is Build" wait_for_log "Home's next action: Build"
	check "Home says that the game still has to be Built" screen_has "The game's files are here. Next comes the Build for this device."
	check "the App's process is still running" main_process_up
	check "no crash logged" no_crash_logged
	check "Android's rules refuse the App nothing (SELinux)" only_expected_refusals

	echo "== a game library that can't be loaded"
	echo "not a library" | library_in
	open_app
	check "Home's Play button is there to press" press Play
	check "the stub loader says why it can't load it" wait_for_log "cannot load the game library"
	check "no :game process is left behind" no_game_process
	check "Home is in front again" in_front LauncherActivity
	check "Home knows why" wait_for_log "Home's next action: Play: The game couldn't start: this device can't load it."
	SCREEN=""
	check "Home says that the game couldn't start" screen_shows "The game couldn't start: this device can't load it."
	check "it shows the loader's reason" screen_shows "dlopen failed"
	check "no crash logged" no_crash_logged
	shot cannot-load

	echo "== test game library"
	test_library QUIT
	open_app # (the App stopped, and opened afresh)
	check "Home says no more about it" wait_for_log "Home's next action: Play: Ready to play."
	check "Home's Play button is there to press" press Play
	check "the stub loader starts the game library" wait_for_log "starting the game library /data/user/0/$PKG/files/game/libmain.so"
	check "the test library's startup entry runs in the :game process" test_game_up
	check "no :game process is left behind" no_game_process
	sleep 2
	check "after a quit, Home says only that it is ready" screen_shows "Ready to play."
	check "no crash logged" no_crash_logged
	check "Android's rules refuse the App nothing (SELinux)" only_expected_refusals
}
endings() {
	echo "== a game that crashes"
	test_library CRASH
	open_app
	check "Home's next action is Play" wait_for_log "Home's next action: Play"
	ends_badly "The game crashed."
	check "Android logged that crash" contains "$(adb logcat -d -b crash)" "$PKG:game"
	shot crashed
	ends_badly "The game crashed."
	adb shell input keyevent KEYCODE_HOME
	sleep 1
	clear_log
	tap_icon
	check "after a look at the device's own home screen, Home still says so" wait_for_log "Home's next action: Play: The game crashed."

	echo "== a game that ends with an error"
	test_library ERROR
	ends_badly "The game stopped because of an error."

	echo "== a game killed in the background"
	test_library STAY
	left_and_killed tap_icon
	shot killed
	left_and_killed open_plainly
	start_test_game || return 0
	sleep 1
	check "that game stays" in_front GameActivity
}
main "$@"; exit
