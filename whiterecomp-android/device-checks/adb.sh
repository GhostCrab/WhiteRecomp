# SPDX-License-Identifier: GPL-3.0-or-later
# Shared helpers for the App's device checks (seam 2): source this from a check script, after `set -euo pipefail`.
# Each helper holds a fix a device check once failed without:
#   - adb():          Git Bash rewrites /data/... and /sdcard/... arguments into Windows paths; adb gets them untouched
#   - contains():     adb's output is captured before grep reads it; under pipefail, grep -q stopping at its first match
#                     would fail the adb it cut off and turn the match into a failure
#   - open_app():     wakes the screen, dismisses a swipe lock and goes Home first; a sleeping or locked device shows
#                     no App, and one opened straight over a just-woken screen can't be read by UI dumps
#   - screen_has():   retries the UI dump; one taken while the lock screen animates away has no window to read
#   - no_crash_logged(): a failed log read counts as a failed check, never as "no crash"
# ADB overrides the adb on PATH; ANDROID_SERIAL picks the device when several are connected.
PKG=io.whiterecomp.android
ADB=${ADB:-adb}
failed=0

# (`command` so an ADB of plain "adb" runs the program, not this function)
adb() { MSYS_NO_PATHCONV=1 command "$ADB" "$@"; }
contains() { grep -qF -- "$2" <<<"$1"; } # contains <text> <fixed string>

check() { # check <description> <command...>; prints PASS or FAIL and sets failed=1 on a FAIL
	if "${@:2}"; then echo "PASS  $1"; else echo "FAIL  $1"; failed=1; fi
}
check_result() { # the script's last line: exits non-zero when any check failed
	[[ $failed == 0 ]] && echo "ALL PASSED" || { echo "SOME CHECKS FAILED"; exit 1; }
}

open_app() { # open the App the way its icon does, from a stopped state, with a cleared log, on a woken screen
	adb shell input keyevent KEYCODE_WAKEUP
	adb shell wm dismiss-keyguard # (a swipe lock only: a PIN or pattern lock stays, and unlocked() says so)
	# (Home before the launch: an App opened straight over a just-woken screen gives every UI dump "null root node",
	# for a minute and more, on the Nova)
	adb shell input keyevent KEYCODE_HOME
	adb shell am force-stop "$PKG"
	adb logcat -c
	adb shell am start -W -n "$PKG/.LauncherActivity" > /dev/null
}
log_has() { contains "$(adb logcat -d -s 'WhiteRecomp:*')" "$1"; } # the App's own log tag
wait_for_log() { # up to 10 s
	for _ in $(seq 20); do log_has "$1" && return 0; sleep 0.5; done
	return 1
}
unlocked() {
	contains "$(adb shell dumpsys window)" "isKeyguardShowing=false" && return 0
	echo "      (the device's lock screen is up: unlock it and rerun)"
	return 1
}
screen_has() { # screen_has <text>: up to 5 tries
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
no_crash_logged() {
	local crashes
	crashes=$(adb logcat -d -b crash) || return 1
	! contains "$crashes" "$PKG"
}
