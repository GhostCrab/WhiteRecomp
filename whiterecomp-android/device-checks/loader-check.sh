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
#   device-checks/loader-check.sh        (from whiterecomp-android/; ANDROID_SERIAL picks the device when several are
#                                          connected; ADB overrides the adb on PATH)
# Needs JAVA_HOME (JDK 17) and ANDROID_HOME with the NDK that app/build.gradle names.
set -euo pipefail
cd "$(dirname "$0")/.."
PKG=io.whiterecomp.android
ADB=${ADB:-adb}
# (Git Bash: device paths go to adb untouched; `command` so an ADB of plain "adb" runs the program, not this function)
adb() { MSYS_NO_PATHCONV=1 command "$ADB" "$@"; }
# (adb's output is captured before grep reads it: grep -q stops at the first match, and under pipefail the adb it cut
# off would turn that match into a failure)
contains() { grep -qF -- "$2" <<<"$1"; } # contains <text> <fixed string>
: "${ANDROID_HOME:?set ANDROID_HOME to the Android SDK}"
ndk_version=$(sed -n "s/^ *ndkVersion = '\(.*\)'.*/\1/p" app/build.gradle)
clang=$(ls "$ANDROID_HOME"/ndk/"$ndk_version"/toolchains/llvm/prebuilt/*/bin/clang{,.exe} 2>/dev/null | head -1 || true)
[[ -n "$clang" ]] || { echo "no NDK $ndk_version Clang under $ANDROID_HOME/ndk"; exit 1; }
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
failed=0
check() { # check <description> <command...>
	if "${@:2}"; then echo "PASS  $1"; else echo "FAIL  $1"; failed=1; fi
}
open_app() { # open the App the way its icon does, from a stopped state, with a cleared log, on a woken screen
	adb shell input keyevent KEYCODE_WAKEUP
	adb shell wm dismiss-keyguard # (a swipe lock only: a PIN or pattern lock stays, and unlocked() says so)
	adb shell am force-stop "$PKG"
	adb logcat -c
	adb shell am start -W -n "$PKG/.LauncherActivity" > /dev/null
}
log_has() { contains "$(adb logcat -d -s 'WhiteRecomp:*')" "$1"; }
wait_for_log() { # up to 10 s
	for _ in $(seq 20); do log_has "$1" && return 0; sleep 0.5; done
	return 1
}
unlocked() {
	contains "$(adb shell dumpsys window)" "isKeyguardShowing=false" && return 0
	echo "      (the device's lock screen is up: unlock it and rerun)"
	return 1
}
screen_has() { # up to 5 tries: a dump taken while the lock screen animates away has no window to read
	unlocked || return 1
	local found=1
	for _ in 1 2 3 4 5; do
		if adb shell uiautomator dump /sdcard/whiterecomp-ui.xml > /dev/null 2>&1 \
			&& contains "$(adb exec-out cat /sdcard/whiterecomp-ui.xml)" "text=\"$1\""; then
			found=0; break
		fi
		sleep 1
	done
	adb shell rm -f /sdcard/whiterecomp-ui.xml
	return $found
}
main_process_up() { adb shell pidof "$PKG" > /dev/null; }
no_crash_logged() { # (a failed read counts as a failed check, never as "no crash")
	local crashes
	crashes=$(adb logcat -d -b crash) || return 1
	! contains "$crashes" "$PKG"
}
remove_game_library() { adb shell run-as "$PKG" rm -rf files/game; }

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

echo "== test game library"
"$clang" --target=aarch64-linux-android29 -shared -fPIC -Wall -Werror -Wl,-z,max-page-size=16384 \
	-o "$work/libmain.so" device-checks/test_game_library.c -landroid -llog
# (piped in through run-as: the App's own user writes the file, as the Build will)
adb exec-in "run-as $PKG sh -c 'mkdir -p files/game && cat > files/game/libmain.so'" < "$work/libmain.so"
open_app
check "the stub loader starts the game library" wait_for_log "starting the game library /data/user/0/$PKG/files/game/libmain.so"
check "the test library's startup entry runs in the :game process" wait_for_log "test game library: startup entry ran in process $PKG:game"
check "no crash logged" no_crash_logged

echo "== cleanup"
remove_game_library
adb shell am force-stop "$PKG"
echo "(test game library removed; the App stays installed)"

[[ $failed == 0 ]] && echo "ALL PASSED" || { echo "SOME CHECKS FAILED"; exit 1; }
