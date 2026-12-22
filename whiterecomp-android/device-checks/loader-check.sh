#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Seam 2 for the stub game loader (ticket 01): on a connected handheld, judged by what the device shows and logs.
#   1. builds and installs the debug APK (app/), which is debuggable, so run-as can reach the App's private folder
#   2. with no game library in the App's private folder: Home's next action is Build, and the App's process stays up
#   3. with a game library that isn't one: Play fails in the stub, no ":game" process is left behind (the Launcher
#      takes one for a running game: GameProcess.java), and Home is in front again
#   4. with test_game_library.c (built here with the NDK's Clang) copied in as the game library: Play starts the game
#      Activity, the stub loads the test library, and its startup entry logs from the ":game" process
#   5. puts back what was there: the device's own game library is only moved aside meanwhile
# Home offers Play only with the game files there: a device without a game folder gets one with a stand-in for the game's
# program, and only those are removed at the end. The App stays installed. Prints PASS or FAIL per check; exits non-zero when any check fails.
#
#   device-checks/loader-check.sh        (from whiterecomp-android/; ANDROID_SERIAL and ADB: see adb.sh)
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
stand_in=0 # (1 once this run made the game folder)
game_folder() { # "there" or "none", in the device's own words: a dropped connection is neither, and stops the run
	local answer
	answer=$(adb shell "if test -e '$APPDIR/FINAL FANTASY XIII'; then echo there; else echo none; fi" | tr -d '\r')
	[[ "$answer" == there || "$answer" == none ]] || { echo "the device didn't say whether it has the game's folder" >&2; return 1; }
	echo "$answer"
}
put_back() {
	rm -rf "$work"
	adb shell am force-stop "$PKG"
	library_back
	# (the one file this run wrote, then its folders while they are empty: never rm -r, the folder may be 19 GB of game)
	(( stand_in == 0 )) || adb shell "cd '$APPDIR' && rm '$PROGRAM' && rmdir -p '$(dirname "$PROGRAM")'"
}
library_in() { # library_in: stdin as the App's game library
	# (piped in through run-as: the App's own user writes the file, as the Build will)
	adb exec-in "run-as $PKG sh -c 'mkdir -p files/game && cat > files/game/libmain.so'"
}

# (the run is one function, read whole before it starts, and the call ends the file with exit on its line: an
# edit to this file during a run can't change what the running copy does next)
main() {
	echo "== build and install"
	./gradlew -q :app:assembleDebug
	adb install -r app/build/outputs/apk/debug/app-debug.apk > /dev/null
	check "installed as $PKG" adb shell pm path "$PKG"

	echo "== no game library"
	trap put_back EXIT
	library_aside
	open_app # (makes the App's folder on a first install)
	local folder
	folder=$(game_folder)
	if [[ "$folder" == none ]]; then
		# (mkdir without -p first: it fails on a folder that is there after all, before anything is written)
		adb shell "cd '$APPDIR' && mkdir 'FINAL FANTASY XIII' && mkdir -p '$(dirname "$PROGRAM")' && echo stand-in > '$PROGRAM'"
		stand_in=1
		open_app
	fi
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
	check "no crash logged" no_crash_logged

	echo "== test game library"
	"$clang" --target=aarch64-linux-android29 -shared -fPIC -Wall -Werror -Wl,-z,max-page-size=16384 \
		-o "$work/libmain.so" device-checks/test_game_library.c -landroid -llog
	library_in < "$work/libmain.so"
	open_app
	check "Home's Play button is there to press" press Play
	check "the stub loader starts the game library" wait_for_log "starting the game library /data/user/0/$PKG/files/game/libmain.so"
	check "the test library's startup entry runs in the :game process" wait_for_log "test game library: startup entry ran in process $PKG:game"
	check "no crash logged" no_crash_logged
	check "Android's rules refuse the App nothing (SELinux)" only_expected_refusals

	echo "(the test library is removed and what was there put back; the App stays installed)"
	check_result
}
main "$@"; exit
