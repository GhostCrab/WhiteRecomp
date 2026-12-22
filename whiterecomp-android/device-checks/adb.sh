# SPDX-License-Identifier: GPL-3.0-or-later
# shellcheck shell=bash
# Shared helpers for the App's device checks (seam 2): source this from a check script, after `set -euo pipefail`.
# Each helper holds a fix a device check once failed without:
#   - adb():          Git Bash rewrites /data/... and /sdcard/... arguments into Windows paths; adb gets them untouched
#   - contains():     adb's output is captured before grep reads it; under pipefail, grep -q stopping at its first match
#                     would fail the adb it cut off and turn the match into a failure
#   - open_app():     wakes the screen, dismisses a swipe lock and goes Home first; a sleeping or locked device shows
#                     no App, and one opened straight over a just-woken screen can't be read by UI dumps
#   - read_screen():  retries the UI dump; one taken while the lock screen animates away has no window to read. A dump takes
#                     2 s on the Nova, so checks of an unchanged screen share one
#   - press():        a control pressed by its name where the UI dump has it, so no check knows a place on a screen
#   - library_aside(), library_back(): the device's own game library put out of the way for a check, and back
#   - no_crash_logged(): a failed log read counts as a failed check, never as "no crash"
#   - only_expected_refusals(): a device whose SELinux is permissive (the Nova) logs what Android's rules refuse an app
#     and lets it happen, so "it ran" doesn't show that another device allows it (docs/android-constraints.md)
#   - host_path():    with Git Bash's rewriting off (adb() above), a PC path like /tmp/... or /c/... reaches the
#                     Windows adb untouched and can't be opened: a local file given to adb goes through this
#   - ndk_prebuilt(): the folder of the NDK app/build.gradle pins, found once for every check that compiles
#   - push_changed(): a big file pushed only when the device lacks its bytes, its SHA-256 checked there afterwards
#   - arm64_library(): the ELF header's machine has two names, toybox's "arm64" and binutils' "AArch64"
#   - on_device():    whether a path is on the device, in the device's own words. "adb shell test -e" answers "no" to a dropped
#                     connection too: loader-check.sh once could have taken that for a missing game folder, and deleted it
#   - indent(), phase_times(): the checks' own output, and game_build.sh's times for the record
#   - asset_download(): the pinned Upstream asset, fetched by the PC command, which checks its SHA-256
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

asset_download() { # asset_download DIR: the pinned Upstream asset, in DIR (an intact copy there is kept); prints its path (run
	# from whiterecomp-android/)
	local asset
	asset=$(./gradlew -q :pc:run --args="fetch $(host_path "$1")" | tr -d '\r' | sed -n 's/^ok, SHA-256 [0-9a-f]*: //p')
	cygpath -u "$asset" 2> /dev/null || printf '%s' "$asset"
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

on_device() { # on_device PATH: prints "there" or "none"; fails when the device gives neither. Keep the answer in a variable first
	# (answer=$(on_device ...)): there a failure ends the script, inside [[ ... ]] it wouldn't
	local answer
	answer=$(adb shell "if test -e '$1'; then echo there; else echo none; fi" | tr -d '\r')
	[[ "$answer" == there || "$answer" == none ]] || { echo "the device doesn't say whether it has $1" >&2; return 1; }
	echo "$answer"
}
clear_log() { adb logcat -b main,system,crash,events -c; } # (plain -c leaves the events log, which refusals reads)
refusals() { # what SELinux refused the App since the log was last cleared, enforced or only logged, one "{ PERMISSION } TYPE by
	# PROGRAM" a line; fails when the log can't be read or is empty
	local log
	# (the events log: the main one gets these lines too, but on the Nova it rolls over in a quarter of an hour)
	log=$(adb logcat -d -b events | tr -d '\r') && [[ -n "$log" ]] || { echo "      (the device's log can't be read)" >&2; return 1; }
	{ grep 'avc: *denied' <<<"$log" | grep "app=$PKG" || true; } \
		| sed -n 's/.*denied *\({[^}]*}\) for.*comm="\([^"]*\)".*tcontext=[^:]*:[^:]*:\([^:]*\):.*/\1 \3 by \2/p' | sort -u
}
only_expected_refusals() { # only_expected_refusals [TYPE|TYPE... [PERMISSION|PERMISSION...]]: nothing was refused but these SELinux
	# types (and of them only these permissions, when given), each looked at and found harmless; prints
	# them all, so a PASS shows what it saw. A log with none says so: a permissive device logs the same refusal once
	# for a while, so one an earlier run caused can be missing
	local all expected="^[{] ((${2:-[a-z_]+}) )+} (${1:-none}) by "
	all=$(refusals) || return 1
	[[ -n "$all" ]] || { echo "      (no refusal logged: a permissive device logs the same one only once for a while, so this may hide one)"; return 0; }
	sed -nE "/$expected/s/.*/      (refused, and accepted: &)/p" <<<"$all"
	! grep -vE "$expected" <<<"$all" | sed 's/^/      (refused: /; s/$/)/' | grep .
}
push_changed() { # push_changed FILE DEVICE_PATH (FILE's own SHA-256 is the caller's to check)
	local want
	want=$(sha256sum "$1" | cut -d' ' -f1)
	device_has() { [[ "$(adb shell "sha256sum $1 2> /dev/null || true" | cut -d' ' -f1)" == "$want" ]]; }
	device_has "$2" && return
	adb push "$(host_path "$1")" "$2" > /dev/null
	check "the device's copy of ${1##*/} has its SHA-256" device_has "$2"
}
arm64_library() { # arm64_library TEXT: readelf -h's TEXT is an ARM64 shared library's
	contains "$1" ELF64 && contains "$1" DYN && { contains "$1" arm64 || contains "$1" AArch64; }
}
indent() { sed 's/^/      /'; }
phase_times() { sed -n 's/^@time \([a-z]*\) \(.*\)$/\1 \2 s/p' | paste -sd, | sed 's/,/, /g'; } # game_build.sh's log on stdin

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
	SCREEN=""
	adb shell input keyevent KEYCODE_WAKEUP
	adb shell wm dismiss-keyguard # (a swipe lock only: a PIN or pattern lock stays, and unlocked() says so)
	# (Home before the launch: an App opened straight over a just-woken screen gives every UI dump "null root node",
	# for a minute and more, on the Nova)
	adb shell input keyevent KEYCODE_HOME
	adb shell am force-stop "$PKG"
	clear_log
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
SCREEN="" # (the screen's Views as read last, one <node .../> a line, as uiautomator writes them; empty once it may have changed)
read_screen() { # fills SCREEN unless it still holds; up to 5 tries. Call it in this shell, not in $(...), or the reading is lost
	local xml
	[[ -z "$SCREEN" ]] || return 0
	unlocked || return 1
	for _ in 1 2 3 4 5; do
		xml=$(adb shell "uiautomator dump /sdcard/whiterecomp-ui.xml > /dev/null 2>&1 && cat /sdcard/whiterecomp-ui.xml; rm -f /sdcard/whiterecomp-ui.xml" 2> /dev/null || true)
		if contains "$xml" "<node"; then SCREEN=$(sed "s/<node/\n<node/g; s/&apos;/'/g" <<<"$xml"); return 0; fi
		sleep 1
	done
	echo "      (the screen can't be read)"
	return 1
}
screen_has() { # screen_has <text>: up to 5 tries
	for _ in 1 2 3 4 5; do
		read_screen && contains "$SCREEN" "text=\"$1\"" && return 0
		SCREEN=""
		sleep 1
	done
	return 1
}
press() { # press <name>: a tap on the control of that name (the Launcher's controls carry it as their description)
	local node x1 y1 x2 y2
	for _ in 1 2 3 4 5; do
		read_screen || true
		node=$(grep -F "content-desc=\"$1\"" <<<"$SCREEN" | grep -F 'clickable="true"' | head -1 || true)
		[[ -z "$node" ]] || break
		SCREEN=""
		sleep 1
	done
	[[ -n "$node" ]] || { echo "      (no \"$1\" to press on the screen)"; return 1; }
	read -r x1 y1 x2 y2 < <(sed -E 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/' <<<"$node")
	SCREEN=""
	adb shell input tap $(( (x1 + x2) / 2 )) $(( (y1 + y2) / 2 ))
}
library_aside() { # the App's own game library (minutes of Building) out of the way, until library_back; with none there, an
	# empty folder is put aside, so that library_back takes away what a check left
	adb shell "run-as $PKG sh -c 'test -e files/game.aside || { mkdir -p files/game && mv files/game files/game.aside; }'"
}
library_back() { # puts it back, over whatever a check left there; does nothing when none was put aside
	adb shell "run-as $PKG sh -c 'test ! -e files/game.aside || { rm -rf files/game && mv files/game.aside files/game; }'"
}
game_process_up() { adb shell pidof "$PKG:game" > /dev/null; }
no_game_running() { ! game_process_up; }
activities() { adb shell dumpsys activity activities | tr -d '\r'; }
in_front() { grep -q "ResumedActivity: .*$PKG/\.$1[ }]" <<<"${2:-$(activities)}"; } # in_front <Activity> [<activities' output>]
no_game_process() { # up to 5 s: a process takes a moment to end
	for _ in 1 2 3 4 5; do game_process_up || return 0; sleep 1; done
	return 1
}
main_process_up() { adb shell pidof "$PKG" > /dev/null; }
no_crash_logged() {
	local crashes
	crashes=$(adb logcat -d -b crash) || return 1
	! contains "$crashes" "$PKG"
}
