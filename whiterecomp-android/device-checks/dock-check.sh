#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Seam 2 for the Dock (ticket 13): it opens over the running game, and what it asks of the game happens.
#   --hook    the game's side alone (game-hooks/dock.c, options.c, frames.c), in seconds, with no Build and no game: compiled with dock_hook_test.c by
#             the pinned NDK's Clang, linked with the --wrap flags the Build passes (game_build.sh --print-flags), and run through
#             adb shell in a scratch folder that it then removes. Any ARM64 device
#   --game    the real game on its opening movie, by controller: Start + Select opens the Dock and presses nothing in the game,
#             the numbers are there, Pause stops the picture and the sound, also over Home and back, closing the Dock has the game go on and
#             leaves nothing running, an option changed in it counts at once and is saved, and Quit asks before it ends the game
#   --touch   by touch: the swipe from the right edge, with the on-screen buttons off, a tap beside the Dock, and the on-screen
#             options button, which opens the Dock too and not the Runtime's menu
# --game and --touch need the Nova, with the game files and a game library Built with the hook (on-device-build.sh, game-start-check.sh).
# They tell by the App's and the Runtime's logs, by whether the movie moves, and by how loud Android's output is. No save is loaded or written. The device's
# own ff13.cfg, and what the App knows of the last game, are moved aside and come back at the end, also when the run is cut short.
# Prints PASS or FAIL per check; exits non-zero when any check fails.
#
#   device-checks/dock-check.sh [--hook | --game | --touch]           (all without an argument; from whiterecomp-android/)
#   device-checks/dock-check.sh --compile-only     the hook and its test compiled and linked with every warning an error, no
#                                                  device (scripts/check.sh runs it)
# Env: CACHE (default ${TMPDIR:-/tmp}/whiterecomp-dock: the screenshots). ANDROID_SERIAL and ADB: see adb.sh. Needs
# JAVA_HOME (JDK 17) and ANDROID_HOME, with the NDK that app/build.gradle names.
set -euo pipefail
cd "$(dirname "$0")/.."
. device-checks/adb.sh # (adb, check, need, host_path, pad_press, ...: the shared helpers)
SCRATCH=/data/local/tmp/whiterecomp-dock-hook
CACHE=${CACHE:-${TMPDIR:-/tmp}/whiterecomp-dock}
BTN_A=304 BTN_B=305 # (the kernel's numbers, for pad_press)
part=${1:-}

case_passes() { hook_test_passes "$SCRATCH/dock_test" "$1"; } # case_passes NAME: one case of dock_hook_test.c, on the device
clean_up() { # what the hook's test left, here and on the device
	rm -rf "$work"
	[[ $part == --compile-only ]] || adb shell rm -rf "$SCRATCH"
}
compiled() {
	work=$(mktemp -d)
	trap clean_up EXIT
	need "the Dock's hook and its test compile and link with the Build's --wrap flags" \
		hook_test_build "$(host_path "$work/dock_test")" "dock.c options.c frames.c" dock_hook_test.c "xrc_menu_show xrc_boost_on" "" CASES STAND_IN
}
hook() {
	echo "== the hook alone"
	compiled
	hook_test_push "$work/dock_test" "$SCRATCH"
	check "without the App's Dock, all is as Upstream has it" case_passes without
	check "every way into the Runtime's menu opens the Dock, a keyboard's F1 too, and none the menu" case_passes menu
	check "an option goes to the running game, with what it needs besides" case_passes options
	check "a booster gets to the state picked, by presses, and one it won't take is given up" case_passes boosters
	check "Boosters can be switched on in a game that started without them" case_passes boosters_on
	check "a swipe from the right edge opens it, and the game gets none of that touch" case_passes swipe
	check "what is held as it closes presses nothing in the game" case_passes held
	check "Start and Select reach the game late alone, and not at all together" case_passes controller
	check "Pause holds picture and sound, a closed window gets its frame, and quitting lets go" case_passes hold
	check "the last second's frames are counted and each one's time told, and a pause is none of them" case_passes frames
	check "an App that doesn't know of the frames' numbers has the Dock all the same" case_passes old_app
	clean_up
	trap - EXIT # (the other parts have one of their own)
}

with_own_state() { # with_own_state COMMAND...: on the App as it is now, installed, with an ff13.cfg of the check's own
	mkdir -p "$CACHE"
	nova_only
	if game_process_up; then echo "the game is running on the device: close it first"; exit 1; fi
	echo "== build and install"
	./gradlew -q :app:assembleDebug
	adb install -r app/build/outputs/apk/debug/app-debug.apk > /dev/null
	trap own_state_back EXIT
	own_state_aside
	"$@"
	check "no crash logged" no_crash_logged
	echo "(screenshots: $(host_path "$CACHE"))"
}
start_with() { # start_with TOUCH: the game started with that XRC_TOUCH, on its opening movie
	write_cfg "XRC_VK_DRIVER=turnip" "XRC_MOVIES=bink" "XRC_TOUCH=$1"
	adb shell "rm -f $APPLOG"
	open_app
	wait_for_log "Home's next action: Play" && press Play && applog_says "xrc: gamepads: " 30 && moves
}
rows() { # the left half of a few rows of the screen: the Dock, whose numbers change, is beside it
	adb exec-out 'f=/data/local/tmp/whiterecomp-screen; screencap > $f; for row in 250 350 450 550 650 750; do dd if=$f bs=5120 skip=$row count=1 2> /dev/null | head -c 2560; done; rm -f $f'
}
picture() { rows | sha256sum; }
lit() { rows | tr -d '\000\377' | wc -c; } # how much of them is neither black nor white
moves() { # within 20 s: the movie begins with a black picture
	local before
	before=$(picture)
	for _ in $(seq 20); do [[ "$(picture)" == "$before" ]] || return 0; sleep 0.7; done
	echo "      (the picture stands still)"
	return 1
}
stands_still() { # over 3 s; a hold comes with the next frame
	local before
	sleep 0.3
	before=$(picture)
	sleep 3
	[[ "$(picture)" == "$before" ]] || { echo "      (the picture moves)"; return 1; }
}
menu_never_opened() { # by the log of this game, which has to be there
	local log
	log=$(adb shell "cat $APPLOG") && contains "$log" "xrc: gamepads: " && ! contains "$log" "xrc: menu: open"
}
reading_threads() { # how many threads of the game's process read the device for the Dock; fails when its threads can't be listed
	local names
	names=$(adb shell "run-as $PKG sh -c 'cat /proc/$(app_pid :game)/task/*/comm'" | tr -d '\r')
	[[ "$(grep -c . <<<"$names")" -gt 10 ]] || { echo "      (the game's threads can't be listed)" >&2; return 1; }
	grep -cx dock <<<"$names" || true
}
threads_are() { local now; now=$(reading_threads) && [[ "$now" == "$1" ]] || { echo "      (threads that read: ${now:-?})"; return 1; }; }
lit_as_before() { # lit_as_before LIT: at least half as much as then (the movie goes on by the few frames a new window needs)
	local now
	now=$(lit)
	(( $1 > 500 && now > $1 / 2 )) || { echo "      (lit: $1 before, $now now)"; return 1; }
}
game() {
	echo "== the Dock over the opening movie, by controller"
	local held
	need "the game starts" start_with 0
	start_and_select
	need "Start + Select opens the Dock (a game library Built without the hook fails here)" dock_says "is open"
	check "with the FPS, the frame time, the battery, the processor's temperature, the clocks and the memory" eval \
		'wait_for_log "the Dock shows" 3 && log_has "label=FPS" && log_has "label=Frame time" && log_has "label=Battery" && log_has "label=Processor" && log_has "label=CPU clocks" && log_has "label=Memory"'
	check "the movie goes on behind it: Start, which skips it, didn't reach the game" moves
	check "a thread reads the numbers" threads_are 1
	shot open
	pad_press $BTN_A
	check "Pause stops the picture" stands_still
	check "and the sound" sound_stopped
	shot paused
	held=$(lit)
	adb shell input keyevent KEYCODE_HOME
	sleep 4 # (past the 3 s after which the Runtime gives up on a game that doesn't let go of its window)
	tap_icon
	need "the paused game is still there after Home and back" in_front GameActivity
	check "and its window was let go in time" applog_says "xrc: android: the window was closed: the game goes on without it" 1
	check "with its picture, not a black one" soon lit_as_before "$held"
	check "still paused" stands_still
	shot back
	pad_press $BTN_A
	check "Resume has it go on" moves
	sleep 2.5
	check "and the sound, without a break" sound_goes_on_whole
	pad_press $BTN_A
	check "paused again" stands_still
	pad_press $BTN_B
	check "B closes the Dock" dock_says "is closed"
	check "and the game goes on" moves
	check "closed, nothing reads any more" threads_are 0
	check "Start + Select never opened the Runtime's menu" menu_never_opened

	echo "== the App's options in it"
	start_and_select
	need "the Dock opens again" dock_says "is open"
	pad_dpad DOWN; pad_dpad DOWN; pad_press $BTN_A
	check "Options shows the App's options (a game library Built without game-hooks/options.c fails here)" soon log_has "the Dock shows the options"
	SCREEN=""
	check "with what only counts while playing, and a mark on what waits" eval 'shows "Free camera: Off" && screen_has "Next time you start the game"'
	shot options
	pad_dpad DOWN; pad_dpad DOWN; pad_dpad DOWN
	SCREEN=""
	need "the D-pad goes down to the frame rate" focus_is "Frame rate: 60"
	pad_press $BTN_A
	SCREEN=""
	need "A opens the frame rates, on the one picked" focus_is "60 (default)"
	pad_dpad UP; pad_press $BTN_A
	check "a frame rate picked counts at once" applog_says "xrc: frame limiter: on (a 30 fps limit)" 3
	check "and is in ff13.cfg" cfg_has "XRC_FPS=30"
	check "the numbers aren't read meanwhile" threads_are 0
	pad_press $BTN_B
	check "B goes back to the Dock's actions" soon threads_are 1
	pad_press $BTN_B
	check "and once more closes it" dock_says "is closed"
	check "the Runtime's menu never opened" menu_never_opened

	echo "== quit"
	start_and_select
	need "the Dock opens once more" dock_says "is open"
	pad_dpad DOWN; pad_dpad DOWN; pad_dpad DOWN; pad_press $BTN_A; sleep 0.3
	shot quit
	pad_press $BTN_A; sleep 1
	check "Quit asks first: A alone answers Cancel" game_process_up
	pad_press $BTN_A; pad_dpad DOWN
	clear_log
	pad_press $BTN_A
	check "Quit ends the game" no_game_process
	check "and Home is back, with nothing to tell" wait_for_log "Home's next action: Play: Ready to play."
}
touch_part() {
	echo "== by touch, with the on-screen buttons off"
	need "the game starts" start_with 0
	adb shell input swipe 1275 500 1000 500 200
	need "a swipe from the right edge opens the Dock" dock_says "is open"
	sleep 0.3
	shot swiped
	touch_at 300 500
	check "a tap beside it closes it" dock_says "is closed"
	adb shell input swipe 1200 500 900 500 200
	sleep 1
	check "a swipe that starts further in doesn't open it" dock_says "is closed"
	check "Options in it shows the App's" open_dock_options
	touch_at 300 500
	check "a tap beside them closes the Dock" dock_says "is closed"

	echo "== with the on-screen buttons"
	need "the game starts" start_with 2
	touch_at 640 85 # (the options button)
	check "the options button opens the Dock" dock_says "is open"
	check "and not the Runtime's menu" menu_never_opened
}
everything() { game; touch_part; }

# (the run is one function, read whole before it starts, and the call ends the file with exit on its line: an
# edit to this file during a run can't change what the running copy does next)
main() {
	case $part in
		--compile-only) compiled ;;
		"") hook; with_own_state everything ;;
		--hook) hook ;;
		--game) with_own_state game ;;
		--touch) with_own_state touch_part ;;
		*) echo "usage: device-checks/dock-check.sh [--hook | --game | --touch | --compile-only]"; exit 2 ;;
	esac
	check_result
}
main "$@"; exit
