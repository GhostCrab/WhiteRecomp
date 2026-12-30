# SPDX-License-Identifier: GPL-3.0-or-later
# shellcheck shell=bash
# Shared helpers for the App's device checks (seam 2): source this from a check script, after `set -euo pipefail`.
# Each helper holds a fix a device check once failed without:
#   - adb():          Git Bash rewrites /data/... and /sdcard/... arguments into Windows paths; adb gets them untouched
#   - device_agreed(): every adb call goes through it: on any device but the Nova and the Thor Max it is refused until DEVICE_OK=1 says that
#                     the owner agreed (a rule that was only written down was once overlooked: ticket 24)
#   - may_delete():   so does this: "uninstall", and "rm -r" of anything but a scratch folder in /data/local/tmp or what a Build remakes in the
#                     App's private folder, are refused until DELETE_OK=1 says that the owner agreed. A test App with unknown contents was
#                     once uninstalled (the cutscenes run)
#   - no_real_sync(), app_sync(): the App isn't opened while its automatic Sync is on: the owner once switched it on in the middle of a run,
#                     and the next start of the App by an agent would have reached their real Steam Cloud
#   - contains():     adb's output is captured before grep reads it; under pipefail, grep -q stopping at its first match
#                     would fail the adb it cut off and turn the match into a failure
#   - open_app():     wakes the screen, dismisses a swipe lock and goes Home first; a sleeping or locked device shows
#                     no App, and one opened straight over a just-woken screen can't be read by UI dumps
#                     The App is stopped before the screen wakes: one left open on its Saves page asks Steam for its list whenever it
#                     comes to the front, which a mere waking did (the Metrics run)
#   - wake():         the screen woken by hand, for a look or a tap, with Home in front for the same reason
#   - install_app():  the debug APK installed, never while a game runs: that would end it, with whatever its player hasn't saved
#   - pc_lock(), pc_unlock(): scripts/pc-lock.sh held for a part of a script: a check that held it for all of its 9 minutes kept finished
#                     work from being committed (the Metrics run)
#   - other_screens_home(): a UI dump waits for a moment in which no screen changes. On the Thor Max a Settings page left open on
#                     the second screen changed twice a second: every dump took 12 s and failed (ticket 09)
#   - read_screen():  retries the UI dump; one taken while the lock screen animates away has no window to read. A dump takes
#                     2 s on the Nova, so checks of an unchanged screen share one
#                     It lists what is visible alone: a row further down the page isn't there until the page is scrolled
#   - press():        a control pressed by its name where the UI dump has it, so no check knows a place on a screen; press_starting() by
#                     how its name begins (a row's value or free space at the end varies), tap_text() by a text, in Android's own
#                     screens too (Settings, the folder picker), and on_screen() lists the texts and controls to press
#   - key(), focus_is(): a controller's buttons, and which control has the focus after them
#   - library_aside(), library_back(): the device's own game library put out of the way for a check, and back
#   - last_game_aside(), last_game_back(): the same for what the App knows of the last game
#   - offline_while(): the device without internet for a while, though adb reaches it by that same Wi-Fi. Android 13 has no command that cuts
#                     one app off, and the App takes no notice of Android's proxy setting (ticket 18)
#   - pad_press(), pad_events(): Android's injected gamepad keys (input keyevent) don't reach the game; this writes to the kernel's own
#                     device, which is the same to the game as a finger on the button
#   - pad_stick(): the controller's sticks. A touch on the on-screen stick turned the camera after the controller had been used (ticket 26)
#   - pad_dpad(): the D-pad, which is an axis; open_dock_options(), dock_says(): the App's options over the running game, and
#                     what the App's log says last of the Dock; quit_from_dock(): by the controller
#   - soon(), applog_last_says(): a check waits for the state it expects, and looks at the last line about it: a fixed wait
#                     once ended while a screen still faded in, and an old line passed for a new one (ticket 24)
#   - hook_test_build(), hook_test_push(), hook_test_passes(): a C hook of game-hooks/ alone on the device, without a Build
#   - cfg_back(), applog_says(), touch_at(): the device's own ff13.cfg put back, the Runtime's log waited
#                     for, and touches the running game takes
#   - own_state_aside(), own_state_back(): what a check with an ff13.cfg of its own (write_cfg, cfg_is, cfg_has) does first and last
#   - open_options(), page_up(), page_down(), scroll_to(), press_below(), shows(): Settings' Options tab, and what is on the screen of it
#   - shot(), red_at(): a screenshot into the check's CACHE folder, and one point of the screen
#   - screen_not_held_up(): how long the App's own screen thread waited for files, by what the debug APK has Android log (SlowWork.java)
#   - no_crash_logged(): a failed log read counts as a failed check, never as "no crash"
#   - only_expected_refusals(): a device whose SELinux is permissive (the Nova) logs what Android's rules refuse an app
#     and lets it happen, so "it ran" doesn't show that another device allows it (docs/android-constraints.md)
#   - host_path():    with Git Bash's rewriting off (adb() above), a PC path like /tmp/... or /c/... reaches the
#                     Windows adb untouched and can't be opened: a local file given to adb goes through this
#   - ndk_prebuilt(), ndk_clang(): the folder of the NDK app/build.gradle pins, and its Clang, found once for every check that
#                     compiles
#   - push_changed(): a big file pushed only when the device lacks its bytes, its SHA-256 checked there afterwards
#   - arm64_library(): the ELF header's machine has two names, toybox's "arm64" and binutils' "AArch64"
#   - on_device():    whether a path is on the device, in the device's own words. "adb shell test -e" answers "no" to a dropped
#                     connection too: loader-check.sh once could have taken that for a missing game folder, and deleted it
#   - nova_only():    pressed on another screen, the fixed places of a check are somewhere else, and its FAILs mean nothing
#   - library_into_app(): the game library that on-device-build.sh Built, into the App's private folder
#   - title_menu(), saves_shown(), load_newest_save(), on_the_field(), start_and_select(): the game brought to the field, and the Dock's chord
#   - wide_screen(), load_wide(), fight_wide(), newest_save_is(): the same on the Thor Max, and on into a battle that stands, with the
#     device looking at its own screen: press by press over Wi-Fi with a look at each screenshot took three times as long
#   - sound_stopped(), sound_goes_on_whole(): Android's own record of how loud its output was. It showed a dropout of half
#                     a second after a pause, which nothing else did (ticket 13)
#   - need():         loader-check.sh once waited 4 minutes for steps that could no longer pass after an early one failed
#   - indent(), phase_times(): the checks' own output, and game_build.sh's times for the record
#   - asset_download(): the pinned Upstream asset, fetched by the PC command, which checks its SHA-256
#   - kit_download(), kit_matches(): the Toolchain kit from the fork's release, and its SHA-256 compared with the
#     .sha256 beside it, for every check that runs the kit (a kit that isn't the published one isn't worth running)
# An EXIT trap puts back what is the owner's first (library_back, last_game_back, cfg_back), and any command of it that may fail ends in
# "|| true": under set -e the first failure ends the trap too, and once left the game library aside (ticket 18).
# ADB overrides the adb on PATH; ANDROID_SERIAL picks the device when several are connected. Without it, device-checks/device.env
# does, where a worktree has one (scripts/worktree.sh --device): it names the worktree's own handheld and adb server, so that two
# sessions side by side never reach each other's. A shell that lacks ADB, JAVA_HOME or ANDROID_HOME gets them from the worktree's
# .claude/settings.local.json, where it has one: agents set them by hand 155 times in the Mods run.
if [[ "${BASH_SOURCE[0]}" == "$0" ]]; then # (run, not sourced: what there is; the reasons are in the header above)
	sed -n -e 's/^#   - \([a-z_0-9]*().*\)/\1/p' "$0"
	echo "How they are called:"
	sed -nE 's/^([a-z_0-9]+)\(\) \{.* # (\1( |:).*)/  \2/p' "$0"
	exit
fi
PKG=io.whiterecomp.android
settings=$(dirname "${BASH_SOURCE[0]}")/../../.claude/settings.local.json
from_settings() { [[ ! -f "$settings" ]] || sed -n "s/^ *\"$1\": *\"\(.*\)\",\{0,1\}\r\{0,1\}$/\1/p" "$settings"; }
if [[ -z "${ADB:-}" ]] && ! command -v adb > /dev/null; then ADB=$(from_settings ADB); fi
[[ -n "${JAVA_HOME:-}" ]] || { JAVA_HOME=$(from_settings JAVA_HOME); export JAVA_HOME; }
[[ -n "${ANDROID_HOME:-}" ]] || { ANDROID_HOME=$(from_settings ANDROID_HOME); export ANDROID_HOME; }
ADB=${ADB:-adb}
failed=0
device_env=$(dirname "${BASH_SOURCE[0]}")/device.env
# shellcheck source=/dev/null
if [[ -z "${ANDROID_SERIAL:-}" && -f "$device_env" ]]; then set -a; . "$device_env"; set +a; fi

# (`command` so an ADB of plain "adb" runs the program, not this function)
adb() { may_delete "$*" && device_agreed "$1" && MSYS_NO_PATHCONV=1 command "$ADB" "$@"; }
may_delete() { # may_delete COMMAND: it uninstalls nothing, and each "rm -r" in it names only what is a check's own. What it can't read it refuses
	local part word words found recursive removes targets
	[[ "${DELETE_OK:-}" != 1 && "$1" =~ (^|[^[:alnum:]_])(uninstall|rm)([^[:alnum:]_]|$) ]] || return 0
	while read -ra words; do
		removes=0 recursive=0 targets=()
		for word in "${words[@]}"; do
			if [[ "$word" == uninstall ]]; then found="uninstall"; break 2; fi
			if [[ "$word" == rm || "$word" == */rm ]]; then removes=1
			elif [[ $removes == 0 ]]; then continue
			elif [[ "$word" == --recursive || "$word" =~ ^-[a-zA-Z]*[rR] ]]; then recursive=1
			elif [[ "$word" != -* && "$word" != [0-9]\>* && "$word" != \>* && "$word" != /dev/null ]]; then targets+=("$word"); fi
		done
		[[ $recursive == 1 ]] || continue
		[[ ${#targets[@]} -gt 0 ]] || { found="rm -r of something it doesn't name"; break; }
		for part in "${targets[@]}"; do
			[[ "$part" != *..* && "$part" =~ ^/data/local/tmp/[A-Za-z0-9_-][A-Za-z0-9_./-]*$ ]] && continue
			[[ "$1" == *"run-as $PKG "* && "$part" =~ ^(files/game|files/build|files/shaders|build|build/obj)$ ]] && continue
			found="rm -r $part"; break 2
		done
	done <<<"$(tr -d "\"'\\\\" <<<"$1" | tr ';&|(){}`' '\n')"
	[[ -n "${found:-}" ]] || return 0
	echo "adb refused: $found. That may be the owner's: ask, then set DELETE_OK=1" >&2
	return 1
}
agreed="" # (set once the device has been looked at)
device_agreed() { # the Nova or the Thor Max, which are free to use (CLAUDE.md), or DEVICE_OK=1: the owner agreed to this device in this session
	local model connected
	[[ -z "$agreed" && "${DEVICE_OK:-}" != 1 ]] || return 0
	case $1 in connect | devices | get-state | get-serialno) return 0 ;; esac # (these change nothing, and work without a device)
	# (</dev/null: it would read what is piped into the script's first adb call, which then writes an empty file: ticket 18)
	model=$(MSYS_NO_PATHCONV=1 command "$ADB" shell getprop ro.product.model < /dev/null | tr -d '\r') || true
	if [[ "$model" == "Retroid Pocket Nova" || "$model" == "AYN Thor" ]]; then agreed=1; return 0; fi
	if [[ -z "$model" && -z "${ANDROID_SERIAL:-}" ]]; then
		connected=$(MSYS_NO_PATHCONV=1 command "$ADB" devices | tr -d '\r' | awk '$2 == "device" {print $1}' | paste -sd' ')
		[[ "$connected" != *" "* ]] || { echo "adb $1 refused: several devices are connected ($connected). Set ANDROID_SERIAL to the one that is yours" >&2; return 1; }
	fi
	[[ -n "$model" ]] || model="a device that doesn't say its model"
	echo "adb $1 refused: $model is neither the Nova nor the Thor Max. Ask the owner first, then set DEVICE_OK=1" >&2
	return 1
}
# (the built-in controller's name to the kernel: the Thor Max's and the Nova's first one, and the one that the Nova gives since a restart
# in December 2026, with the same numbers for its buttons and axes)
PAD_NAME='Name=.(Xbox Wireless|Retroid Pocket) Controller'
nova_only() { # for a check that presses or looks at fixed places: ends the script on any other device
	local size
	size=$(adb shell "wm size; cat /proc/bus/input/devices" | tr -d '\r')
	[[ "$size" == *960x1280* || "$size" == *1280x960* ]] && grep -qE "$PAD_NAME" <<<"$size" && return 0
	echo "this check knows only the Nova: its 1280x960 screen"
	exit 1
}
app_sync() { # whether the App's automatic Sync is on, by its own record (files/save-sync.txt): "on", "off", or "not known" without a clear answer
	local said
	said=$(adb shell "run-as $PKG sh -c 'if grep -qs ^on=1 files/save-sync.txt; then echo sync on; else echo sync off; fi' 2>&1" | tr -d '\r') || true
	case $said in *"sync on"*) echo on ;; *"sync off"* | *"unknown package"*) echo off ;; *) echo "not known" ;; esac
}
no_real_sync() { # ends the script where opening the App would sync the owner's Saves with their real Steam Cloud (SYNC_OK=1: they agreed)
	local sync
	[[ "${SYNC_OK:-}" != 1 ]] || return 0
	sync=$(app_sync)
	[[ "$sync" != off ]] || return 0
	echo "refused: the App's automatic Sync here: $sync. Opening the App reaches the owner's real Steam Cloud with it. Use the test App (-PtestApp), or ask the owner first, then set SYNC_OK=1" >&2
	exit 1
}
contains() { grep -qF -- "$2" <<<"$1"; } # contains <text> <fixed string>
host_path() { if command -v cygpath > /dev/null; then cygpath -m "$1"; else printf '%s' "$1"; fi; }
ndk_prebuilt() { # the pinned NDK's prebuilt toolchain folder (run from whiterecomp-android/)
	local version folder
	version=$(sed -n "s/^ *ndkVersion = '\(.*\)'.*/\1/p" app/build.gradle)
	folder=$(ls -d "${ANDROID_HOME:?set ANDROID_HOME to the Android SDK}"/ndk/"$version"/toolchains/llvm/prebuilt/* 2>/dev/null | head -1 || true)
	[[ -n "$folder" ]] || { echo "no NDK $version under $ANDROID_HOME/ndk" >&2; return 1; }
	printf '%s' "$folder"
}
ndk_clang() { # the pinned NDK's Clang (run from whiterecomp-android/)
	local folder clang
	folder=$(ndk_prebuilt) || return 1
	clang=$(ls "$folder"/bin/clang{,.exe} 2> /dev/null | head -1 || true)
	[[ -n "$clang" ]] || { echo "no Clang in $folder/bin" >&2; return 1; }
	printf '%s' "$clang"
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
	# (by the label of the App's own processes too: the Nova's log once named the App for what its maker's performance service,
	# pservice, was refused)
	{ grep 'avc: *denied' <<<"$log" | grep "app=$PKG" | grep -E 'scontext=u:r:(untrusted|isolated)_app' || true; } \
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
need() { # need <description> <command...>: a check the rest depends on; a FAIL ends the script there (its EXIT trap puts things back)
	if "${@:2}"; then echo "PASS  $1"; return; fi
	echo "FAIL  $1"; echo "      (stopped here: the rest depends on this)"
	failed=1; check_result
}
check_result() { # the script's last line: exits non-zero when any check failed
	[[ $failed == 0 ]] && echo "ALL PASSED" || { echo "SOME CHECKS FAILED"; exit 1; }
}

LAUNCHER=io.whiterecomp.android.LauncherActivity # (whole: the test App has an ID of its own, and the same classes)
tap_icon() { # start the App with the intent a home screen sends for its icon: the main action, the launcher category, and
	# new task + reset task if needed (0x10200000). Android compares it with the running task's to choose between them
	no_real_sync
	adb shell am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -f 0x10200000 -n "$PKG/$LAUNCHER" > /dev/null
}
open_plainly() { # start the App by its component alone, as a game frontend may: to Android not the icon's intent
	no_real_sync
	adb shell am start -W -n "$PKG/.LauncherActivity" > /dev/null
}
other_screens_home() { # every screen but the first shows its own home page; what was open there stays open behind it
	# (by that page's intent: the Home key, sent to the second screen, left Settings in front there)
	adb shell 'for screen in $(dumpsys window displays | sed -n "s/.*Display: mDisplayId=\([1-9][0-9]*\).*/\1/p"); do
		am start --display $screen -a android.intent.action.MAIN -c android.intent.category.SECONDARY_HOME; done' > /dev/null
}
wake() { adb shell "input keyevent KEYCODE_HOME; sleep 1; input keyevent KEYCODE_WAKEUP"; }
install_app() { # install_app [APK]
	no_game_running || { echo "not installed: a game is running there, or the device doesn't answer" >&2; return 1; }
	adb shell input keyevent KEYCODE_HOME
	adb install -r "$(host_path "${1:-app/build/outputs/apk/debug/app-debug.apk}")" > /dev/null
}
pc_lock() { # until pc_unlock, or the script's end however it comes: the lock's holder reads from this script, and ends with it
	local held
	coproc PC_LOCK { exec bash "$(git rev-parse --show-toplevel)/scripts/pc-lock.sh" "${0##*/}" sh -c 'echo held; cat > /dev/null'; }
	read -r held <&"${PC_LOCK[0]}" && [[ "$held" == held ]]
}
pc_unlock() {
	local holder=${PC_LOCK_PID:-} in=${PC_LOCK[1]:-}
	[[ -n "$holder" && -n "$in" ]] || return 0
	exec {in}>&-
	wait "$holder" 2> /dev/null || true
}
open_app() { # open the App the way its icon does, from a stopped state, with a cleared log, on a woken screen
	SCREEN=""
	no_real_sync
	adb shell am force-stop "$PKG"
	adb shell input keyevent KEYCODE_WAKEUP
	adb shell wm dismiss-keyguard # (a swipe lock only: a PIN or pattern lock stays, and unlocked() says so)
	# (Home before the launch: an App opened straight over a just-woken screen gives every UI dump "null root node",
	# for a minute and more, on the Nova)
	adb shell input keyevent KEYCODE_HOME
	other_screens_home
	clear_log
	tap_icon
}
offline_while() { # offline_while SECONDS COMMANDS: the device's Wi-Fi off, COMMANDS run on the device 3 s later (key presses, a screencap into
	# /data/local/tmp), SECONDS more, and Wi-Fi on again; then waits up to 40 s for adb. The device does it all by itself, and turns
	# Wi-Fi on a second time a minute later, whatever became of the first. COMMANDS have no adb and none of these helpers
	local script=/data/local/tmp/whiterecomp-offline.sh serial
	serial=${ANDROID_SERIAL:-$(adb get-serialno | tr -d '\r')}
	printf '%s\n' "(sleep $(($1 + 60)); svc wifi enable) &" "svc wifi disable; sleep 3" "$2" "sleep $1" "svc wifi enable" | adb shell "cat > $script"
	adb shell "setsid nohup sh $script > /dev/null 2>&1 &"
	SCREEN=""
	sleep $(($1 + 5))
	for _ in $(seq 40); do
		[[ "$serial" != *:* ]] || adb connect "$serial" > /dev/null 2>&1 || true
		if adb shell "rm -f $script" 2> /dev/null; then return 0; fi
		sleep 1
	done
	echo "      (the device didn't come back after its Wi-Fi was off: look whether it is on)"
	return 1
}
log_has() { contains "$(adb logcat -d -s 'WhiteRecomp:*')" "$1"; } # the App's own log tag
wait_for_log() { # wait_for_log <text> [<seconds, default 10>]
	for _ in $(seq $(( ${2:-10} * 2 ))); do log_has "$1" && return 0; sleep 0.5; done
	return 1
}
unlocked() {
	# (searched on the device: over 64 KB of it in a here-string had Git Bash stand still, twice in one run on a locked Thor Max)
	[[ "$(adb shell "dumpsys window | grep -cF isKeyguardShowing=false" < /dev/null | tr -d '\r')" == [1-9]* ]] && return 0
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
		if [[ "$(adb logcat -d -s 'WhiteRecomp:*' | grep -oE 'the Dock (is|shows the).*' | tail -1 | tr -d '\r')" == "the Dock is open" ]]; then
			echo "      (the screen can hardly be read while the Dock's numbers are on it: they change twice a second. Use the controller there)"
			return 1
		fi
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
screen_shows() { # screen_shows <text>: somewhere in a View's text of the App's, up to 3 tries
	for _ in 1 2 3; do
		read_screen && grep -F -- "$1" <<<"$SCREEN" | grep -qF "package=\"$PKG\"" && return 0
		SCREEN=""
		sleep 1
	done
	return 1
}
press() { # press <name> [long]: a tap, or a long press, on the control of that name (the Launcher's controls carry it as their description)
	# (that tab asks Steam for the owner's list, which is theirs to do: SAVES_OK=1 where they agreed)
	[[ "$1" != Saves || "${SAVES_OK:-}" == 1 ]] || { echo "      (Saves isn't pressed: it asks Steam)"; return 1; }
	press_node "content-desc=\"$1\"" 'clickable="true"' "$1" "${2:-}"
}
press_starting() { press_node "content-desc=\"$1" 'clickable="true"' "$1"; } # press_starting <start of the name>
tap_text() { press_node "text=\"$1\"" "" "$1"; } # tap_text <text>: where that text stands, on any app's screen
on_screen() { # what is on the screen now, read afresh: each text, then each control to press by its name
	SCREEN=""; read_screen || return 1
	sed -n 's/.* text="\([^"][^"]*\)".*/\1/p' <<<"$SCREEN" | indent
	grep -F 'clickable="true"' <<<"$SCREEN" | sed -n 's/.*content-desc="\([^"][^"]*\)".*/press: \1/p' | indent
}
# (out here: scripts/check.sh takes a helper that names one of the Nova's for one of them too)
FURTHER_DOWN="further down the page: press_below"
press_node() { # press_node <attribute text> <another it must have> <name for the message> [long]: the helpers above; up to 5 tries
	local node x1 y1 x2 y2
	[[ -n "$3" ]] || { echo "      (nothing named to press)"; return 1; } # (it would press the first control without a name)
	for _ in 1 2 3 4 5; do
		read_screen || true
		node=$(grep -F -- "$1" <<<"$SCREEN" | grep -F -- "$2" | head -1 || true)
		[[ -z "$node" ]] || break
		SCREEN=""
		sleep 1
	done
	[[ -n "$node" ]] || { echo "      (no \"$3\" to press on the screen; $FURTHER_DOWN)"; return 1; }
	read -r x1 y1 x2 y2 < <(sed -E 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/' <<<"$node")
	SCREEN=""
	x1=$(( (x1 + x2) / 2 )) y1=$(( (y1 + y2) / 2 ))
	if [[ "${4:-}" == long ]]; then adb shell input swipe $x1 $y1 $x1 $y1 900; else adb shell input tap $x1 $y1; fi
}
key() { # key NAME...: pressed one after the other
	local k
	for k in "$@"; do adb shell input keyevent "KEYCODE_$k"; done
	SCREEN=""
	sleep 0.3
}
described() { sed -n 's/.*content-desc="\([^"]*\)".*/\1/p' | head -1; }
focus_is() { # focus_is <name>: that control alone has the focus, and all of it is on the screen
	local focused width height x1 y1 x2 y2
	read_screen || return 1
	focused=$(grep -F 'focused="true"' <<<"$SCREEN" || true)
	[[ "$(grep -c . <<<"$focused")" == 1 && -n "$focused" ]] || { echo "      (focused: ${focused:-nothing})"; return 1; }
	[[ "$(described <<<"$focused")" == "$1" ]] || { echo "      (the focus is on \"$(described <<<"$focused")\")"; return 1; }
	read -r width height < <(sed -nE 's/.*bounds="\[0,0\]\[([0-9]+),([0-9]+)\]".*/\1 \2/p' <<<"$SCREEN" | head -1)
	read -r x1 y1 x2 y2 < <(sed -E 's/.*bounds="\[(-?[0-9]+),(-?[0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/' <<<"$focused")
	(( x1 >= 0 && y1 >= 0 && x2 <= width && y2 <= height && x2 > x1 && y2 > y1 )) || { echo "      (it is at $x1,$y1 to $x2,$y2 of $width x $height)"; return 1; }
}
BUILD=${BUILD:-/data/local/tmp/whiterecomp-build} # (on-device-build.sh's folder on the device)
app_library_sha() { adb shell "run-as $PKG sha256sum files/game/libmain.so 2>/dev/null" | cut -d' ' -f1 || true; }
library_into_app() { # library_into_app [FILE, default the Built one]: unless it is there already. Read by the shell, written by the App's own
	# user: the App's private folder is the App's alone
	local from=${1:-$BUILD/obj/libmain.so} want
	want=$(adb shell "sha256sum '$from'" | cut -d' ' -f1)
	[[ -n "$want" ]] || { echo "      (no $from: run device-checks/on-device-build.sh first)"; return 1; }
	if [[ "$(app_library_sha)" == "$want" ]]; then echo "      (already there)"; return 0; fi
	adb shell "cat '$from' | run-as $PKG sh -c 'mkdir -p files/game && cat > files/game/libmain.so.new && mv files/game/libmain.so.new files/game/libmain.so'"
	[[ "$(app_library_sha)" == "$want" ]]
}
library_aside() { # the App's own game library (minutes of Building) out of the way, until library_back; with none there, an
	# empty folder is put aside, so that library_back takes away what a check left
	adb shell "run-as $PKG sh -c 'test -e files/game.aside || { mkdir -p files/game && mv files/game files/game.aside; }'"
}
library_back() { # puts it back, over whatever a check left there; does nothing when none was put aside
	adb shell "run-as $PKG sh -c 'test ! -e files/game.aside || { rm -rf files/game && mv files/game.aside files/game; }'"
}
# What the App knows of the last game: its marks (the core's GameRun) and the Runtime's log. After one that ended badly Home
# shows both; a check's own games write over both, and over the log kept of the last game that ended badly (the core's BadGame)
APPLOG=/sdcard/Android/data/$PKG/files/ff13.log
last_game_aside() { # both out of the way, until last_game_back; where there is none, an empty file is put aside, so that
	# last_game_back takes away what a check's games left. Kept if a run cut short had put them aside already
	adb shell "run-as $PKG sh -c 'test -e files/last-game.aside || { touch files/last-game.txt && mv files/last-game.txt files/last-game.aside; }; rm -f files/last-game.txt;
		test -e files/last-bad-game.aside || { touch files/last-bad-game.txt && mv files/last-bad-game.txt files/last-bad-game.aside; }; rm -f files/last-bad-game.txt'"
	adb shell "test -e $APPLOG.aside || { touch $APPLOG && mv $APPLOG $APPLOG.aside; }; rm -f $APPLOG"
}
last_game_back() { # puts them back, over those of the check's own games; does nothing when none were put aside
	adb shell "run-as $PKG sh -c 'test ! -e files/last-game.aside || mv files/last-game.aside files/last-game.txt;
		test ! -e files/last-bad-game.aside || mv files/last-bad-game.aside files/last-bad-game.txt; test -s files/last-bad-game.txt || rm -f files/last-bad-game.txt'"
	adb shell "test ! -e $APPLOG.aside || mv $APPLOG.aside $APPLOG"
}
CFG=/sdcard/Android/data/$PKG/files/ff13.cfg
cfg_back() { # the device's own ff13.cfg, if a check (or a run of it cut short) moved it aside, over the check's own
	adb shell "test ! -e '$CFG.aside' || mv '$CFG.aside' '$CFG'"
}
own_state_aside() { # ff13.cfg and what the App knows of the last game, out of the way for a check with files of its own
	cfg_back # (what a cut-off run left aside)
	[[ "$(on_device "$CFG")" == there ]] || { echo "no ff13.cfg on the device: run device-checks/game-start-check.sh first"; exit 1; }
	last_game_aside
	adb shell "mv '$CFG' '$CFG.aside'"
}
own_state_back() { # such a check's EXIT trap: the App closed, and both put back
	adb shell am force-stop "$PKG" || true
	cfg_back && last_game_back || echo "NOT PUT BACK: ff13.cfg or the last game's marks and log are still aside; run this script again with the device connected"
}
write_cfg() { # write_cfg LINE...: the check's own ff13.cfg, over the last
	printf '%s\n' "$@" | adb shell "cat > '$CFG'"
}
cfg_is() { # cfg_is LINE...: ff13.cfg is these lines and no others
	local now
	now=$(adb shell "cat '$CFG'" | tr -d '\r')
	[[ "$now" == "$(printf '%s\n' "$@")" ]] || { echo "      (it is:)"; indent <<<"$now"; return 1; }
}
cfg_has() { # cfg_has LINE
	local now
	now=$(adb shell "cat '$CFG'" | tr -d '\r')
	grep -qxF -- "$1" <<<"$now" || { echo "      (it is:)"; indent <<<"$now"; return 1; }
}
open_options() { # the App opened afresh, on the Options tab
	open_app
	wait_for_log "Home's next action: Play" && press Settings
}
page_up() { adb shell input swipe 900 250 900 900 150; sleep 0.7; SCREEN=""; }
page_down() { adb shell input swipe 900 800 900 250 300; sleep 0.7; SCREEN=""; }
shows() { # shows "NAME: VALUE"...: these rows are on the screen (Android reads out no others)
	local row
	for row in "$@"; do
		read_screen && contains "$SCREEN" "content-desc=\"$row\"" || { echo "      (no \"$row\")"; return 1; }
	done
}
none_shown() { read_screen && ! contains "$SCREEN" "content-desc=\"$1\""; }
scroll_to() { # scroll_to "NAME: VALUE": that row, on the screen or further down
	for _ in 1 2 3 4 5 6 7 8; do
		shows "$1" > /dev/null && return 0
		adb shell input swipe 1000 800 1000 450 250
		sleep 0.5 # (it goes on by itself for a moment)
		SCREEN=""
	done
	echo "      (no \"$1\" on the page)"
	return 1
}
press_below() { # press_below NAME: a control further down the page, scrolled to first
	adb shell input swipe 900 850 900 100 150
	adb shell input swipe 900 850 900 100 150
	sleep 1
	SCREEN=""
	press "$1"
}
applog_says() { # applog_says <text> <seconds>: the Runtime's log comes to hold it. A check takes the log away before it starts a
	# game (last_game_aside), so what it finds is never an earlier game's
	local log
	for _ in $(seq $(( $2 * 2 ))); do
		log=$(adb shell "cat $APPLOG 2> /dev/null || true")
		contains "$log" "$1" && return 0
		sleep 0.5
	done
	return 1
}
soon() { # soon COMMAND...: it holds within about 5 s; when it doesn't, its last try says why
	for _ in 1 2 3 4 5; do sleep 0.7; "$@" > /dev/null && return 0; SCREEN=""; done
	"$@"
}
applog_last_says() { # applog_last_says START REST: the last line of the Runtime's log that begins with START goes on with REST,
	# within 3 s. For what the log says again and again: applog_says would find the line before
	local last=""
	for _ in 1 2 3 4 5 6; do
		last=$(adb shell "grep -a '^$1' $APPLOG | tail -1" | tr -d '\r')
		[[ "$last" != "$1$2"* ]] || return 0
		sleep 0.5
	done
	echo "      (it says: ${last:-nothing})"
	return 1
}
hook_test_build() { # hook_test_build OUTPUT HOOKS TEST WRAPPED FLAGS PART...: game-hooks/HOOKS (one or more, in one word) with
	# device-checks/TEST, every warning an error, linked with the --wrap flags the Build passes for each of WRAPPED (the first
	# of a group of them). The test file is compiled once for each PART, with -DPART: --wrap redirects a call only when the
	# function is in another object (run from whiterecomp-android/)
	local clang wrap wraps=() part objects=() out=$1 hook hooks=$2 test=$3 wrapped=$4 options=()
	read -ra options <<<"$5"
	shift 5
	clang=$(ndk_clang) || return 1
	for wrap in $wrapped; do
		wraps+=("$(sh device-checks/game_build.sh --print-flags | grep -oE -- "-Wl,--wrap=${wrap}[^ ]*")") || { echo "      (game_build.sh doesn't wrap $wrap)"; return 1; }
	done
	options+=(--target=aarch64-linux-android29 -O2 -Wall -Wextra -Werror)
	for hook in $hooks; do
		MSYS_NO_PATHCONV=1 "$clang" "${options[@]}" -c "game-hooks/$hook" -o "$out.$hook.o" || return 1
		objects+=("$out.$hook.o")
	done
	for part in "$@"; do
		MSYS_NO_PATHCONV=1 "$clang" "${options[@]}" "-D$part" -c "device-checks/$test" -o "$out.$part.o" || return 1
		objects+=("$out.$part.o")
	done
	"$clang" "${options[@]}" "${wraps[@]}" "${objects[@]}" -o "$out"
}
hook_test_push() { # hook_test_push PROGRAM FOLDER: into that scratch folder on the device, made afresh
	adb shell "rm -rf $2 && mkdir -p $2" && adb push "$(host_path "$1")" "$2/" > /dev/null && adb shell chmod 755 "$2/${1##*/}"
}
hook_test_passes() { # hook_test_passes FOLDER/PROGRAM [CASE]: it ends in "ok"; if not, what it said, less the hooks' own reports
	local out
	out=$(adb shell "cd ${1%/*} && ./${1##*/} ${2:-} 2>&1" | tr -d '\r' || true)
	[[ "$(tail -1 <<<"$out")" == ok ]] || { grep -v '^whiterecomp: ' <<<"$out" | indent; return 1; }
}
on_pad() { # on_pad COMMANDS: on the device, with $e its built-in controller
	adb shell "e=/dev/input/\$(grep -A4 -E '$PAD_NAME' /proc/bus/input/devices | grep -o 'event[0-9]*' | head -1); test -c \$e && { $1 }"
}
pad_events() { # pad_events CODE:DOWN|SECONDS...: buttons of the built-in controller put down (1) and let go (0), by their
	# numbers in Linux's input-event-codes.h (310 is LB), and waits between them
	local step steps=""
	for step in "$@"; do
		if [[ "$step" == *:* ]]; then steps+="sendevent \$e 1 ${step%:*} ${step#*:}; sendevent \$e 0 0 0; "; else steps+="sleep $step; "; fi
	done
	on_pad "$steps"
}
pad_press() { pad_events "$1:1" "${2:-0.15}" "$1:0" 0.15; } # pad_press CODE [SECONDS held]
pad_dpad() { # pad_dpad UP|DOWN|LEFT|RIGHT [SECONDS held]: the D-pad is an axis to the kernel, -1 or 1. (The Nova's device also names
	# buttons for it, which Android has no key code for: presses of those did nothing, ticket 13)
	local axis=17 value=1
	case $1 in LEFT | RIGHT) axis=16 ;; esac
	case $1 in LEFT | UP) value=-1 ;; esac
	on_pad "sendevent \$e 3 $axis $value; sendevent \$e 0 0 0; sleep ${2:-0.1}; sendevent \$e 3 $axis 0; sendevent \$e 0 0 0; sleep 0.1;"
}
pad_stick() { # pad_stick LEFT|RIGHT X Y SECONDS: a stick held, X to the right and Y down in percent of the way (-100 to 100)
	local x=0 y=1
	[[ "$1" != RIGHT ]] || { x=2; y=5; }
	on_pad "sendevent \$e 3 $x $(($2 * 327)); sendevent \$e 3 $y $(($3 * 327)); sendevent \$e 0 0 0; sleep $4; sendevent \$e 3 $x 0; sendevent \$e 3 $y 0; sendevent \$e 0 0 0;"
}
dock_says() { # dock_says WHAT: the App's last word about the Dock is "the Dock WHAT", within 3 s
	local last=""
	for _ in 1 2 3 4 5 6; do
		last=$(adb logcat -d -s 'WhiteRecomp:*' | tr -d '\r' | grep -o 'the Dock .*' | grep -v '^the Dock shows' | tail -1 || true)
		[[ "$last" != "the Dock $1" ]] || return 0
		sleep 0.5
	done
	echo "      (it says: ${last:-nothing})"
	return 1
}
open_dock_options() { # the Dock's Options by touch, over the running game: a swipe from the right edge, and a tap (their places on the
	# Nova's screen: while the Dock's numbers change, no UI dump gets the still moment it needs)
	adb shell input swipe 1275 500 1000 500 200
	dock_says "is open" || { echo "      (the swipe didn't open the Dock: is the game library Built with game-hooks/dock.c?)"; return 1; }
	sleep 0.3 # (it slides in for 150 ms, which no log or screen tells the end of)
	touch_at 1010 674
	SCREEN=""
	soon log_has "the Dock shows the options"
}
title_menu() { # the title with its menu: white in three places far apart (one was, in a frame of the opening movie), and a letter
	# of the copyright line, which comes with the menu
	local white=() letter place
	for place in "200 700" "1100 700" "100 400"; do
		# shellcheck disable=SC2086 # (two arguments)
		white+=("$(red_at $place)") || return 1
	done
	letter=$(red_at 137 775) || return 1
	(( white[0] > 180 && white[1] > 180 && white[2] > 180 && letter < 100 )) || { echo "      (white ${white[*]}, letter $letter)"; return 1; }
}
saves_shown() { # the list of saves: black where the title is white
	local black
	black=$(red_at 200 700) || return 1
	(( black < 30 )) || { echo "      (the point's red is $black)"; return 1; }
}
# The Thor Max's way (1920x1080): the device looks at its own screen and presses, in one adb shell, so no time goes into Wi-Fi.
# Each screen is told by a few of its pixels, and A is pressed only on one that was recognised: in the field a save station answers to it
wide_screen() { # whether the device is one of 1920x1080 (the Thor Max)
	contains "$(adb shell wm size < /dev/null)" 1080x1920
}
# (on the device; at X Y leaves that pixel's red, green and blue in r, g, b, from screencap's raw form: 16 bytes of header, 4 a pixel)
# shellcheck disable=SC2016
WIDE_LOOK='f=/data/local/tmp/whiterecomp-screen
up=$(dumpsys SurfaceFlinger --display-id | sed -n "1s/^Display \([0-9]*\).*/\1/p")
look() { screencap -d $up $f 2> /dev/null; }
at() { set -- $(tail -c +$((17 + ($2 * 1920 + $1) * 4)) $f | head -c 3 | od -An -tu1); r=${1:-0}; g=${2:-0}; b=${3:-0}; }
tap_button() { sendevent $e 1 $1 1; sendevent $e 0 0 0; sleep 0.1; sendevent $e 1 $1 0; sendevent $e 0 0 0; }
now() { cut -d" " -f1 /proc/uptime; }
white() { at $1 $2; [ $r -gt 180 ]; }
minimap() { at $1 $2; [ $r -le 30 ] && [ $b -ge 14 ] && [ $b -le 80 ] && [ $b -ge $((r + 8)) ] && [ $b -ge $((g - 2)) ]; }
line() { at 60 $1; [ $r -gt 100 ] || return 1; at 600 $1; [ $r -gt 100 ] || return 1; at 1860 $1; [ $r -gt 100 ]; }
screen() {
	if minimap 1450 190 && minimap 1520 220 && minimap 1700 220; then echo field; return; fi
	if white 200 400 && white 1700 800 && white 570 140; then at 330 800; [ $r -ge 180 ] || { echo title; return; }; fi
	if ! white 200 400 && line 120 && line 570; then echo chapter; return; fi
	at 570 140
	if [ $r -gt 170 ] && [ $r -lt 220 ]; then
		at 200 400; [ $r -lt 30 ] || { echo other; return; }
		at 820 516; [ $b -lt 40 ] || { at 1400 976; [ $r -ge 20 ] || { echo loaded; return; }; }
		at 796 600; [ $b -le 35 ] || { echo yes; return; }
		echo list; return
	fi
	echo other
}'
# shellcheck disable=SC2016
WIDE_LOAD='start=$(now); last=; pressed=0; wait=1; seen=; left=
while [ $SECONDS -lt 90 ]; do
	look; is=$(screen)
	[ "$is" = "$last" ] || { echo "@at $is $(now)"; }
	if [ $is = field ]; then rm -f $f; echo "@start $start"; exit 0; fi
	# (a chapter page before the list of saves is a frame of the opening movie)
	if [ $is = other ] || { [ $is = chapter ] && [ -z "$seen" ]; }; then
		# (the logos and the opening movie, which Start skips; after the title, black between two screens: nothing is pressed)
		[ -n "$seen" ] || [ $((SECONDS - pressed)) -lt $wait ] || { tap_button 315; pressed=$SECONDS; }
	# (the chapter page takes A only once it has loaded: asked for every second)
	elif [ "$is" != "$last" ] || [ $((SECONDS - pressed)) -ge 2 ] || { [ $is = chapter ] && [ $((SECONDS - pressed)) -ge 1 ]; }; then
		[ $is = title ] || seen=1
		tap_button 304; pressed=$SECONDS; wait=3
	fi
	# (the loading page goes some three seconds before the field is there)
	if [ $is = chapter ] && [ -n "$seen" ]; then left=$SECONDS; fi
	[ -z "$left" ] || [ $((SECONDS - left)) -lt 20 ] || break
	last=$is
done
echo "@start $start"; rm -f $f; exit 1
'
SAVES_DIR=/sdcard/Android/data/$PKG/files/cdrive/Users/Player/AppData/Local/SquareEnix/FinalFantasyXIII/save
newest_save_is() { # newest_save_is NUMBER: ff13-NUMBER.dat is the newest in the game's folder, so the first of its list
	local newest
	newest=$(adb shell "run-as $PKG ls -t $SAVES_DIR" < /dev/null | tr -d '\r' | grep '^ff13-.*\.dat$' | head -1)
	[[ "$newest" == "ff13-$1.dat" ]] || { echo "      (the newest save is ${newest:-none}, not ff13-$1.dat: nothing is loaded)"; return 1; }
}
load_wide() { # from the game's start to the field on a 1920x1080 screen; prints when each screen came up
	local said result=0
	said=$(on_pad "$WIDE_LOOK
$WIDE_LOAD" | tr -d '\r') || result=1
	awk '$1 == "@start" { s = $2; next } $1 == "@at" { n++; what[n] = $2; t[n] = $3 }
		END { for (i = 1; i <= n; i++) printf "      %5.1f s  %s\n", t[i] - s, what[i] }' <<<"$said"
	[[ $result == 0 && "$said" == *"@at field"* ]] || { echo "      (the field isn't seen: it goes by the minimap, which a Metrics display at Normal or Full at the top right covers)"; return 1; }
}
# (the chapter 7 test copy, from the field where it loads: the soldiers in front, then the paradigm Solidarity, where nobody does
# damage and the Medic heals, so the battle stands until someone acts. The walk is timed, at game speed 1.5x)
# shellcheck disable=SC2016
WIDE_FIGHT='stick() { sendevent $e 3 0 $(($1 * 327)); sendevent $e 3 1 $(($2 * 327)); sendevent $e 0 0 0; sleep $3; sendevent $e 3 0 0; sendevent $e 3 1 0; sendevent $e 0 0 0; }
down() { sendevent $e 3 17 1; sendevent $e 0 0 0; sleep 0.1; sendevent $e 3 17 0; sendevent $e 0 0 0; sleep 0.25; }
commands() { at 200 794; [ $b -gt 110 ] && [ $r -lt 110 ] || return 1; at 600 794; [ $b -gt 100 ] && [ $r -lt 110 ]; }
stick -70 -70 1.5; stick 0 -100 1.5
while [ $SECONDS -lt 30 ]; do
	look
	if commands; then
		tap_button 310; sleep 0.5; for i in 1 2 3 4 5; do down; done; tap_button 304; rm -f $f; echo up; exit 0
	fi
done
rm -f $f; exit 1
'
fight_wide() { # from the test copy's field into its first battle, which then stands
	local said
	wide_screen || { echo "      (the way to the fight is known on the Thor Max's screen alone)"; return 1; }
	said=$(on_pad "$WIDE_LOOK
$WIDE_FIGHT" | tr -d '\r') || true
	[[ "$said" == *up* ]] || { echo "      (no battle began)"; return 1; }
}
load_newest_save() { # load_newest_save [NUMBER, refused unless that save is the newest]: from the game's start to the field, by the controller: the first save in the list, the newest. It is the
	# owner's, whose place changes as they play: loaded, never written. The last screen before the field waits for A
	[[ -z "${1:-}" ]] || newest_save_is "$1" || return 1
	if wide_screen; then load_wide; return; fi
	nova_only
	for _ in 1 2 3 4 5 6 7 8; do title_menu > /dev/null && break; pad_press 315; sleep 1.2; done
	title_menu || return 1
	pad_press 304
	soon saves_shown || return 1
	sleep 1 # (the list slides in)
	pad_press 304; sleep 1; pad_press 304 # (which save, and Yes)
	for _ in $(seq 20); do on_the_field && return 0; sleep 1; pad_press 304 0.1; done
	echo "      (the field isn't seen: it goes by the minimap, which a Metrics display at Normal or Full at the top right covers)"
	return 1
}
on_the_field() { # the minimap's inside, at three places: a dark blue green with little red, also where a line of its grid runs, which nothing round it has
	local colours
	colours=$(adb exec-out 'f=/data/local/tmp/whiterecomp-point; screencap > $f
		for place in "982 200" "1114 186" "1138 150"; do set -- $place; tail -c +$(( 16 + ($2 * 1280 + $1) * 4 + 1 )) $f | head -c 3; done; rm -f $f' | od -An -tu1 -w3)
	awk '$1 <= 30 && $3 >= 18 && $3 >= $1 + 8 && $3 <= 80 && $3 >= $2 - 2 { n++ } END { exit n != 3 }' <<<"$colours"
}
dock_turned() { adb logcat -d -s 'WhiteRecomp:*' | tr -d '\r' | grep -E 'the Dock is (open|closed)$' | tail -1 || true; } # the log's last line of that, with its time
quit_from_dock() { # the Dock opened, down to Quit game, and down to Quit in its question
	local before now=""
	for _ in 1 2; do # (twice: if it was open, the first closes it)
		before=$(dock_turned)
		start_and_select
		# (a line that is new: the old one says "open" for a moment longer, and the presses went into a closing Dock)
		for _ in 1 2 3 4 5 6; do now=$(dock_turned); [[ "$now" == "$before" ]] || break; sleep 0.5; done
		[[ "$now" == "$before" || "$now" != *"is open" ]] || break
	done
	[[ "$now" != "$before" && "$now" == *"is open" ]] || { echo "      (Start + Select doesn't open the Dock)"; return 1; }
	# (four down: Quit game is the fifth where the Dock has "Hide second screen", and the focus stops at the last on a shorter one)
	pad_dpad DOWN; pad_dpad DOWN; pad_dpad DOWN; pad_dpad DOWN; pad_press 304; pad_dpad DOWN; pad_press 304
}
start_and_select() { pad_events 315:1 314:1 0.15 314:0 315:0; } # which opens the Dock
sound_history() { # Android's record of how loud its output was, silence left out: "SECONDS new|on" a line, by the device's clock (a line
	# for each half second; "new" where a silence came before it). The first line is the clock now.
	# Today's alone: the record keeps other days', and with the media volume at 0 it stands still, so a check needs it above that
	adb shell 'date "+%m-%d %H:%M:%S"; dumpsys media.audio_flinger' | tr -d '\r' | awk '
		function seconds(clock, t) { split(clock, t, ":"); return t[1] * 3600 + t[2] * 60 + t[3] }
		NR == 1 { day = $1; print seconds($2), "now"; next }
		/Signal power history:$/ { on = 1; next }
		on && /-\|/ { exit }
		on && /^ *[0-9][0-9]-[0-9][0-9] / && $1 == day { print seconds($2), ($3 == "[" ? "new" : "on") }'
}
sound_stopped() { # silent for the last 2 s, and there was a sound in the 8 s before
	sound_history | awk 'NR == 1 { now = $1; next } { last = $1 } END { exit !(NR > 1 && now - last >= 2 && now - last < 10) }' || { echo "      (there is a sound, or there was none before: is the media volume at 0?)"; return 1; }
}
sound_goes_on_whole() { # a sound within the last 2 s, and one silence before it at most in the last 4: the pause's own
	sound_history | awk 'NR == 1 { now = $1; next } { last = $1 } now - $1 < 4 && $2 == "new" { gaps++ } END { exit !(NR > 1 && now - last < 2 && gaps <= 1) }' \
		|| { echo "      (silent, or it broke off:)"; sound_history | tail -5 | indent; return 1; }
}
screen_not_held_up() { # screen_not_held_up [MS]: since the log was cleared, no file held up the screen's thread for that long (200). It names where.
	# On the Nova with the whole Shader pack the most was 50 ms (2026-12-24); the lists once read there as Play was pressed took 500 to 1100
	local log
	log=$(adb logcat -d -s 'StrictMode:*' | tr -d '\r') || return 1
	contains "$log" "policy violation" || { echo "      (the log has nothing of the detector: not a debug APK, or the log was cleared since)"; return 1; }
	# (piped: Git Bash stands still at a here-string just over 64 KB, which this log can be)
	printf '%s\n' "$log" | awk -v most="${1:-200}" '
		/policy violation; ~duration=/ { split($0, d, "duration="); ms = d[2] + 0; slow = ms >= most; next }
		slow && /at io\.whiterecomp/ { sub(/.*at io\.whiterecomp\.android\./, ""); print "      (" ms " ms: " $0 ")"; slow = 0; n++ }
		slow && !/\tat / { print "      (" ms " ms, not in our code)"; slow = 0; n++ }
		END { exit n > 0 }'
}
touch_at() { adb shell input swipe "$1" "$2" "$1" "$2" 150; } # (held 150 ms: a tap can fall between two of the game's looks)
game_process_up() { [[ "$(app_pid :game)" == [0-9]* ]]; }
no_game_running() { # in the device's own words: a dropped connection is no answer
	[[ "$(adb shell "pidof $PKG:game || echo none" | tr -d '\r')" == none ]]
}
activities() { adb shell dumpsys activity activities | tr -d '\r'; }
red_at() { # red_at X Y: how red that point of the Nova's 1280x960 screen is, 0 to 255; fails when no screenshot can be read
	local red
	red=$(adb exec-out screencap | tail -c +$(( 16 + ($2 * 1280 + $1) * 4 + 1 )) | head -c 1 | od -An -tu1 | tr -d ' ' || true)
	[[ -n "$red" ]] || { echo "      (no screenshot)" >&2; return 1; }
	echo "$red"
}
shot() { adb exec-out screencap -p > "$CACHE/$1.png"; } # shot <name>
same_launcher() { # same_launcher PID: the Launcher's process is still that one
	local now
	now=$(app_pid "")
	[[ -n "$1" && "$now" == "$1" ]] || { echo "      (it was ${1:-nothing}, now ${now:-nothing})"; return 1; }
}
app_pid() { adb shell "pidof $PKG$1 || true" | tr -d '\r'; } # app_pid [:game]: that process of the App's, or nothing
in_front() { grep -q "ResumedActivity: .*$PKG/\.$1[ }]" <<<"${2:-$(activities)}"; } # in_front <Activity> [<activities' output>]
no_game_process() { # up to 5 s: a process takes a moment to end
	for _ in 1 2 3 4 5; do no_game_running && return 0; sleep 1; done
	return 1
}
main_process_up() { adb shell pidof "$PKG" > /dev/null; }
no_crash_logged() {
	local crashes
	crashes=$(adb logcat -d -b crash) || return 1
	! contains "$crashes" "$PKG"
}
