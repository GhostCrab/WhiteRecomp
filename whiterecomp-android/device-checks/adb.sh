# SPDX-License-Identifier: GPL-3.0-or-later
# shellcheck shell=bash
# Shared helpers for the App's device checks (seam 2): source this from a check script, after `set -euo pipefail`.
# Each helper holds a fix a device check once failed without:
#   - adb():          Git Bash rewrites /data/... and /sdcard/... arguments into Windows paths; adb gets them untouched
#   - contains():     adb's output is captured before grep reads it; under pipefail, grep -q stopping at its first match
#                     would fail the adb it cut off and turn the match into a failure
#   - open_app():     wakes the screen, dismisses a swipe lock and goes Home first; a sleeping or locked device shows
#                     no App, and one opened straight over a just-woken screen can't be read by UI dumps
#   - screen_has():   retries the UI dump; one taken while the lock screen animates away has no window to read
#   - no_crash_logged(): a failed log read counts as a failed check, never as "no crash"
#   - host_path():    with Git Bash's rewriting off (adb() above), a PC path like /tmp/... or /c/... reaches the
#                     Windows adb untouched and can't be opened: a local file given to adb goes through this
#   - ndk_prebuilt(): the folder of the NDK app/build.gradle pins, found once for every check that compiles
#   - kit_download(), kit_matches(): the Toolchain kit from the fork's release, and its SHA-256 compared with the
#     .sha256 beside it, for every check that runs the kit (a kit that isn't the published one isn't worth running)
# ADB overrides the adb on PATH; ANDROID_SERIAL picks the device when several are connected.
PKG=io.whiterecomp.android
ADB=${ADB:-adb}
failed=0

# (`command` so an ADB of plain "adb" runs the program, not this function)
adb() { MSYS_NO_PATHCONV=1 command "$ADB" "$@"; }
contains() { grep -qF -- "$2" <<<"$1"; } # contains <text> <fixed string>
host_path() { if command -v cygpath > /dev/null; then cygpath -m "$1"; else printf '%s' "$1"; fi; }
ndk_prebuilt() { # the pinned NDK's prebuilt toolchain folder (run from whiterecomp-android/)
	local version folder
	version=$(sed -n "s/^ *ndkVersion = '\(.*\)'.*/\1/p" app/build.gradle)
	folder=$(ls -d "${ANDROID_HOME:?set ANDROID_HOME to the Android SDK}"/ndk/"$version"/toolchains/llvm/prebuilt/* 2>/dev/null | head -1 || true)
	[[ -n "$folder" ]] || { echo "no NDK $version under $ANDROID_HOME/ndk" >&2; return 1; }
	printf '%s' "$folder"
}

kit_download() { # kit_download DIR: the release KIT_TAG (default toolchain-kit-v0) of KIT_REPO (default: origin's
	# GitHub repo) downloaded into DIR with gh, its .sha256 beside it; prints the zip's path (run from the repo)
	local repo
	repo=${KIT_REPO:-$(git remote get-url origin | sed -E 's#^.*github\.com[:/]##; s#\.git$##')}
	gh release download "${KIT_TAG:-toolchain-kit-v0}" -R "$repo" -p '*.zip' -p '*.zip.sha256' -D "$1" --skip-existing >&2
	ls "$1"/toolchain-kit-*.zip | head -1
}
kit_matches() { # kit_matches ZIP: the zip's SHA-256 is the one in ZIP.sha256
	[[ -f "$1.sha256" ]] || { echo "      (no $1.sha256 beside the kit)"; return 1; }
	[[ "$(cut -d' ' -f1 < "$1.sha256")" == "$(sha256sum "$1" | cut -d' ' -f1)" ]]
}

check() { # check <description> <command...>; prints PASS or FAIL and sets failed=1 on a FAIL
	if "${@:2}"; then echo "PASS  $1"; else echo "FAIL  $1"; failed=1; fi
}
check_result() { # the script's last line: exits non-zero when any check failed
	[[ $failed == 0 ]] && echo "ALL PASSED" || { echo "SOME CHECKS FAILED"; exit 1; }
}

tap_icon() { # start the App with the intent a home screen sends for its icon: the main action, the launcher category, and
	# new task + reset task if needed (0x10200000). Android compares it with the running task's to choose between them
	adb shell am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -f 0x10200000 -n "$PKG/.LauncherActivity" > /dev/null
}
open_plainly() { # start the App by its component alone, as a game frontend may: to Android not the icon's intent
	adb shell am start -W -n "$PKG/.LauncherActivity" > /dev/null
}
open_app() { # open the App the way its icon does, from a stopped state, with a cleared log, on a woken screen
	adb shell input keyevent KEYCODE_WAKEUP
	adb shell wm dismiss-keyguard # (a swipe lock only: a PIN or pattern lock stays, and unlocked() says so)
	# (Home before the launch: an App opened straight over a just-woken screen gives every UI dump "null root node",
	# for a minute and more, on the Nova)
	adb shell input keyevent KEYCODE_HOME
	adb shell am force-stop "$PKG"
	adb logcat -c
	tap_icon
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
