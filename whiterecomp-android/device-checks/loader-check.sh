#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Seam 2 for the stub game loader (ticket 01): on a connected handheld, judged by what the device shows and logs.
#   1. builds and installs the debug APK (app/), which is debuggable, so run-as can reach the App's private folder
#   2. with no game library in the App's private folder: the App shows "no game built yet" and its process stays up
#   3. with test_game_library.c (built here with the NDK's Clang) copied in as the game library: opening the App starts
#      the game Activity, the stub loads the test library, and its startup entry logs from the ":game" process
#   4. removes the test library again, so the App is left showing "no game built yet"
# The App stays installed. Prints PASS or FAIL per check; exits non-zero when any check fails.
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
trap 'rm -rf "$work"' EXIT
remove_game_library() { adb shell run-as "$PKG" rm -rf files/game; }

# (the run is one function, read whole before it starts, and the call ends the file with exit on its line: an
# edit to this file during a run can't change what the running copy does next)
main() {
	echo "== build and install"
	./gradlew -q :app:assembleDebug
	adb install -r app/build/outputs/apk/debug/app-debug.apk > /dev/null
	check "installed as $PKG" adb shell pm path "$PKG"

	echo "== no game library"
	remove_game_library
	open_app
	sleep 2
	check "the App shows \"no game built yet\"" screen_has "no game built yet"
	check "the Launcher logs that no game library is there" log_has "no game built yet: no game library in"
	check "the App's process is still running" main_process_up
	check "no crash logged" no_crash_logged
	check "Android's rules refuse the App nothing (SELinux)" only_expected_refusals

	echo "== test game library"
	"$clang" --target=aarch64-linux-android29 -shared -fPIC -Wall -Werror -Wl,-z,max-page-size=16384 \
		-o "$work/libmain.so" device-checks/test_game_library.c -landroid -llog
	# (piped in through run-as: the App's own user writes the file, as the Build will)
	adb exec-in "run-as $PKG sh -c 'mkdir -p files/game && cat > files/game/libmain.so'" < "$work/libmain.so"
	open_app
	check "the stub loader starts the game library" wait_for_log "starting the game library /data/user/0/$PKG/files/game/libmain.so"
	check "the test library's startup entry runs in the :game process" wait_for_log "test game library: startup entry ran in process $PKG:game"
	check "no crash logged" no_crash_logged
	check "Android's rules refuse the App nothing (SELinux)" only_expected_refusals

	echo "== cleanup"
	remove_game_library
	adb shell am force-stop "$PKG"
	echo "(test game library removed; the App stays installed)"

	check_result
}
main "$@"; exit
