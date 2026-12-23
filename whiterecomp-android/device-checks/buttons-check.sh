#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Seam 2 for the buttons (ticket 24): what the Buttons page gives a button is what the game does with it.
#   --hook    the hook alone (game-hooks/buttons.c), in seconds, with no Build and no game: compiled with buttons_hook_test.c by
#             the pinned NDK's Clang, linked with the --wrap flags the Build passes (game_build.sh --print-flags), and run through
#             adb shell in a scratch folder that it then removes. Any ARM64 device
#   --page    the Buttons page in the Launcher, by touch, with an ff13.cfg of the check's own: a button is asked for and given,
#             two operations swap, and ff13.cfg has it. The buttons are pressed on the Nova's own controller (pad_press), its
#             two extra ones among them
#   --controller   the same page with a controller alone, and left by waiting
#   --refused      left without choosing by touch, and Accept, which is never left without a button
#   --game    the real game with Accept and Cancel swapped, turbo and the game speed on the extra buttons: by its log, and by its
#             title's menu and list of saves, on the Nova's 1280x960 screen. No save is loaded or written
# Prints PASS or FAIL per check; exits non-zero when any check fails.
#
#   device-checks/buttons-check.sh [--hook | --page | --controller | --refused | --game]           (all without an argument; from whiterecomp-android/)
#   device-checks/buttons-check.sh --compile-only     the hook and its test compiled and linked with every warning an error, no
#                                                     device (scripts/check.sh runs it)
# The --hook part takes seconds, the others half a minute to a minute each. The device's own ff13.cfg, and what the App knows of the last game, are moved aside and
# come back at the end, also when the run is cut short.
# Env: CACHE (default ${TMPDIR:-/tmp}/whiterecomp-buttons: the screenshots). ANDROID_SERIAL and ADB: see adb.sh. Needs
# JAVA_HOME (JDK 17) and ANDROID_HOME, with the NDK that app/build.gradle names.
set -euo pipefail
cd "$(dirname "$0")/.."
. device-checks/adb.sh # (adb, check, need, host_path, ndk_clang, ...: the shared helpers)
SCRATCH=/data/local/tmp/whiterecomp-buttons-hook
CACHE=${CACHE:-${TMPDIR:-/tmp}/whiterecomp-buttons}
BTN_A=304 BTN_B=305 BTN_C=306 BTN_X=307 BTN_Z=309 BTN_START=315 KEY_F24=194 # (the kernel's numbers, for pad_press: C and Z are the Nova's extra ones)
part=${1:-}

build_test() { # build_test OUTPUT: the test program, from the hook and each part of buttons_hook_test.c
	local clang wrap side
	clang=$(ndk_clang) || return 1
	wrap=$(sh device-checks/game_build.sh --print-flags | grep -oE -- '-Wl,--wrap=xrc_android_player[^ ]*')
	[[ -n "$wrap" ]] || { echo "      (game_build.sh doesn't wrap xrc_android_player)"; return 1; }
	set -- "$1" --target=aarch64-linux-android29 -O2 -Wall -Wextra -Werror
	"$clang" "${@:2}" -c game-hooks/buttons.c -o "$1.hook.o" || return 1
	for side in CASES STAND_IN STAND_IN_TOUCH STAND_IN_PLAYER; do
		"$clang" "${@:2}" "-D$side" -c device-checks/buttons_hook_test.c -o "$1.$side.o" || return 1
	done
	"$clang" "${@:2}" "$wrap" "$1.hook.o" "$1.CASES.o" "$1.STAND_IN.o" "$1.STAND_IN_TOUCH.o" "$1.STAND_IN_PLAYER.o" -o "$1"
}
case_passes() { # case_passes NAME: one case of buttons_hook_test.c, on the device
	local out
	out=$(adb shell "cd $SCRATCH && ./buttons_test $1 2>&1" | tr -d '\r' || true)
	[[ "$(tail -1 <<<"$out")" == ok ]] || { indent <<<"$out"; return 1; }
}
clean_up() { # what the hook's test left, here and on the device
	rm -rf "$work"
	[[ $part == --compile-only ]] || adb shell rm -rf "$SCRATCH"
}
compiled() {
	work=$(mktemp -d)
	trap clean_up EXIT
	need "the buttons' hook and its test compile and link with the Build's --wrap flags" build_test "$(host_path "$work/buttons_test")"
}
hook() {
	echo "== the hook alone"
	compiled
	adb shell "rm -rf $SCRATCH && mkdir -p $SCRATCH"
	adb push "$(host_path "$work/buttons_test")" "$SCRATCH/" > /dev/null
	adb shell chmod 755 "$SCRATCH/buttons_test"
	check "without a line in ff13.cfg, the game gets the controller as it is" case_passes none
	check "operations get the buttons they are given, triggers and buttons outside the 16 too" case_passes swap
	check "the on-screen buttons keep their own meaning" case_passes touch
	check "turbo presses 10 times a second" case_passes turbo
	check "the game speed switch goes between normal and the speed picked" case_passes speed
	check "with a button for it, the game starts at normal speed" case_passes start
	check "without one, at the speed picked" case_passes always
	check "the other boosters' switches press theirs, once a press" case_passes boosters
	clean_up
	trap - EXIT # (the other parts have one of their own)
}

with_own_state() { # with_own_state COMMAND...: on the App as it is now, installed, with an ff13.cfg of the check's own
	mkdir -p "$CACHE"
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
open_buttons() { open_options && press_below Buttons; } # the App opened afresh, on the Buttons page
page() {
	echo "== the page shows the file"
	write_cfg "# mine" "XRC_FPS=30" "WHITERECOMP_BUTTONS=x=y,y=x"
	need "the Buttons page opens from Options" open_buttons
	check "with the usual buttons, and what the file says" shows "Accept: A" "Cancel: B" "Map: Y" "Main menu: X"
	shot buttons
	page_down; page_down; page_down
	check "the operations of the App's own have none" shows "Turbo accept: None" "Game speed on and off: None"
	shot buttons-more

	echo "== a button is asked for"
	need "Turbo accept can be pressed" press "Turbo accept: None"
	check "the page asks" screen_has "Press a button"
	shot ask
	pad_press $BTN_C; sleep 0.5; SCREEN=""
	check "the first extra button is given to it, by its number" shows "Turbo accept: Extra button 98"
	press "Game speed on and off: None"; pad_press $BTN_Z; sleep 0.5; SCREEN=""
	check "and the second to the game speed" shows "Game speed on and off: Extra button 101"
	shot given
	check "both are in ff13.cfg, with Boosters on, and every other line as it was" cfg_is "# mine" "XRC_FPS=30" \
		"WHITERECOMP_BUTTONS=x=y,y=x,turbo_a=k98,speed=k101" "XRC_BOOST=1"

	echo "== the Launcher's own buttons can be given, and one in use swaps"
	page_up; page_up; page_up
	need "Accept can be pressed" press "Accept: A"
	pad_press $BTN_B; sleep 0.5; SCREEN=""
	check "B goes to Accept, and A to Cancel, on the same page" shows "Accept: B" "Cancel: A"
	check "Reset can be pressed" press "Reset Accept"
	check "both are back" shows "Accept: A" "Cancel: B"

}
by_controller() {
	echo "== by controller"
	write_cfg "XRC_FPS=30"
	need "Options opens" open_options
	key BUTTON_A DPAD_RIGHT # (after a touch, A only shows the focus: on the tabs)
	for _ in 1 2 3 4 5 6 7 8; do key DPAD_DOWN DPAD_DOWN; done # (down past the last option, to Advanced)
	key DPAD_UP
	need "Buttons is the control before Advanced" focus_is "Buttons"
	key BUTTON_A
	need "A opens the page, on its first operation" focus_is "Accept: A"
	key DPAD_DOWN
	check "and through the operations" focus_is "Cancel: B"
	pad_press $BTN_A; SCREEN=""
	check "A asks for a button" screen_has "Press a button"
	pad_press $BTN_X; sleep 0.5; SCREEN=""
	check "X is given to it" focus_is "Cancel: X"
	check "and B to the Map, whose X it was" shows "Map: B"
	key DPAD_RIGHT
	check "Reset is beside it" focus_is "Reset Cancel"
	key BUTTON_A
	check "and takes it back" focus_is "Cancel: B"
	key BUTTON_A; key BUTTON_A
	check "a button that another operation has swaps, A too" focus_is "Cancel: A"
	key BUTTON_A; sleep 11; SCREEN=""
	check "waiting leaves it as it is" focus_is "Cancel: A"
	key BUTTON_X
	check "X asks whether to clear the operation it is on" screen_has "Clear Cancel?"
	key BUTTON_B
	check "B leaves it as it is" focus_is "Cancel: A"
	key BUTTON_X BUTTON_A
	check "A clears it" focus_is "Cancel: None"
	pad_press $BTN_A; sleep 0.3
	pad_hold $BTN_X $BTN_B # (X is given as it is let go, with B still held)
	check "a second button held meanwhile does nothing when it is let go" focus_is "Cancel: X"
	pad_press $BTN_A 1
	check "A held long asks whether to clear" screen_has "Clear Cancel?"
	check "and letting go of it answers nothing" screen_has "It is on X now, and will have no button."
	pad_press $BTN_A; sleep 0.5; SCREEN=""
	check "a press of its own does" focus_is "Cancel: None"
	key BUTTON_X
	check "X does nothing on an operation without a button" focus_is "Cancel: None"
	key DPAD_DOWN BUTTON_B
	check "B goes back to the options, from one with a button too" focus_is "Buttons"
}
game() {
	echo "== in the game"
	write_cfg "XRC_VK_DRIVER=turnip" "XRC_MOVIES=bink" "XRC_BOOST=1" "XRC_BOOST_SPEED=4" "WHITERECOMP_BUTTONS=a=b,b=a,turbo_a=k98,speed=k101"
	open_app
	need "the game starts" eval 'wait_for_log "Home'"'"'s next action: Play" && press Play && applog_says "xrc: gamepads: " 30'
	check "the hook has the line of ff13.cfg (a game library Built without it fails here)" \
		applog_says "whiterecomp: buttons: a=b,b=a,turbo_a=k98,speed=k101" 2
	for _ in 1 2 3 4 5 6; do title_menu && break; pad_press $BTN_START; sleep 2; done
	need "Start brings the title's menu" title_menu
	check "at normal speed, though 4x is picked" speed_is 1.00x
	pad_press $BTN_Z
	check "the second extra button turns 4x on" speed_is 4.00x
	pad_press $BTN_Z
	check "and off again" speed_is 1.00x
	pad_press $BTN_A; sleep 2
	check "A, which cancels now, opens nothing" title_menu
	pad_press $BTN_B
	check "B, which accepts now, opens the saves" soon saves_shown
	shot saves
	pad_press $BTN_A
	check "A goes back" soon title_menu
	pad_press $BTN_C
	check "turbo accepts too" soon saves_shown
	pad_press $BTN_A
	check "A goes back once more" soon title_menu
	touch_at 1087 850 # (the on-screen A, as in play.sh: hidden while the controller is used, so the first touch may only show it)
	soon saves_shown > /dev/null || touch_at 1087 850
	check "the on-screen A still accepts" soon saves_shown
}
soon() { # soon COMMAND: it holds within about 5 s (the game fades from one screen to the next), and says why when it doesn't
	for _ in 1 2 3 4 5; do sleep 0.7; "$@" > /dev/null && return 0; done
	"$@"
}
speed_is() { # speed_is N.NNx: what the game last said about its speed, within 3 s (it says it at the start and at each change)
	local last=""
	for _ in 1 2 3 4 5 6; do
		last=$(adb shell "grep -a 'xrc: boosters: speed ' $APPLOG | tail -1" | tr -d '\r')
		[[ "$last" != "xrc: boosters: speed $1,"* ]] || return 0
		sleep 0.5
	done
	echo "      (it says: ${last:-nothing})"
	return 1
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
pad_hold() { # pad_hold FIRST SECOND: both held, FIRST let go, then SECOND
	pad_events "$1:1" 0.2 "$2:1" 0.2 "$1:0" 0.3 "$2:0"
	sleep 0.5
	SCREEN=""
}
everything() { page; by_controller; refusals_and_leaving; game; }
refusals_and_leaving() {
	write_cfg "WHITERECOMP_BUTTONS=turbo_a=k98"
	need "the Buttons page opens from Options" open_buttons
	echo "== left without choosing"
	press "Cancel: B"; press Cancel
	check "by touch" shows "Cancel: B"
	press "Cancel: B"; key BACK
	check "by Android's Back" shows "Cancel: B"

	echo "== Accept is never left without a button"
	check "a long press on it says so" press "Accept: A" long
	check "and nothing is asked" screen_has "Not changed: Accept always needs a button. You can give it another one."
	page_down; page_down; page_down
	check "a long press on another operation asks first" press "Turbo accept: Extra button 98" long
	check "by name" screen_has "Clear Turbo accept?"
	shot clear
	check "Clear can be pressed" press Clear
	check "it has no button then" shows "Turbo accept: None"
	press "Turbo accept: None"; pad_press $BTN_A; sleep 0.5; SCREEN=""
	check "A isn't given to an operation that has none to give back" shows "Turbo accept: None"
	check "and the page says why" screen_has "Not changed: Accept always needs a button. You can give it another one."
	shot refused
	press "Turbo accept: None"; pad_press $KEY_F24; sleep 0.5; SCREEN=""
	check "a button that Android has no key code for is given by the kernel's number" shows "Turbo accept: Extra button S194"
	check "all can go back at once" press_below "All back to the usual buttons"
	check "once the question is answered" press "Put back"
	sleep 0.5
	check "ff13.cfg has no button of its own then" cfg_has "WHITERECOMP_BUTTONS="
}

# (the run is one function, read whole before it starts, and the call ends the file with exit on its line: an
# edit to this file during a run can't change what the running copy does next)
main() {
	case $part in
		--compile-only) compiled ;;
		"") hook; with_own_state everything ;;
		--hook) hook ;;
		--page) with_own_state page ;;
		--controller) with_own_state by_controller ;;
		--refused) with_own_state refusals_and_leaving ;;
		--game) with_own_state game ;;
		*) echo "usage: device-checks/buttons-check.sh [--hook | --page | --controller | --refused | --game | --compile-only]"; exit 2 ;;
	esac
	check_result
}
main "$@"; exit
