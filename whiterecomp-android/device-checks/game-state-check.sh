#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Seam 2 for what the Companion reads of the running game, and the shift it asks of it (tickets 54 to 56).
#   --hook    the hook alone (game-hooks/game_state.c), in seconds, with no Build and no game: compiled with
#             game_state_hook_test.c by the pinned NDK's Clang, linked with the --wrap flag the Build passes (game_build.sh
#             --print-flags), and run through adb shell against a made-up memory, in a scratch folder that it then removes.
#             Any ARM64 device
#   --compile-only   the hook and its test compiled and linked with every warning an error, no device (scripts/check.sh runs it)
# Prints PASS or FAIL per check; exits non-zero when any check fails.
#
#   device-checks/game-state-check.sh [--hook | --compile-only]      (--hook without an argument; from whiterecomp-android/)
# Env: ANDROID_SERIAL and ADB: see adb.sh. Needs ANDROID_HOME, with the NDK that app/build.gradle names.
set -euo pipefail
cd "$(dirname "$0")/.."
. device-checks/adb.sh

SCRATCH=/data/local/tmp/whiterecomp-game-state
part=${1:---hook}

build_test() { hook_test_build "$1" game_state.c game_state_hook_test.c xrc_translation_of "" CASES STAND_IN; }
case_passes() { hook_test_passes "$SCRATCH/game_state_test" "$1"; } # case_passes NAME: one case of game_state_hook_test.c
clean_up() { # what the hook's test left, here and on the device
	rm -rf "$work"
	[[ $part == --compile-only ]] || adb shell rm -rf "$SCRATCH"
}
compiled() {
	work=$(mktemp -d)
	trap clean_up EXIT
	need "the game's state hook and its test compile and link with the Build's --wrap flag" build_test "$(host_path "$work/game_state_test")"
}
hook() {
	echo "== the hook alone"
	compiled
	hook_test_push "$work/game_state_test" "$SCRATCH"
	check "a loaded game gives its party, names, roles, equipment, gil and play time, and nothing is written" case_passes good
	check "nothing is read unless the App asked, and nothing old is shown" case_passes unasked
	check "a name is asked of the game once, and one that doesn't come is left" case_passes names_once
	check "with more names than are kept, a new one takes the place of the one used longest ago" case_passes names_full
	check "without a name the rest is there, and the name is asked again" case_passes no_name
	check "a pointer to nowhere leaves its field empty" case_passes nowhere
	check "a value that can't be right is left out" case_passes half
	check "a record that is half there gives its half" case_passes half_there
	check "another release is neither read nor called" case_passes release
	check "at the title, and without a party, no game is loaded" case_passes no_game
	check "a battle gives the party's side with HP and present role, and nothing is written" case_passes battle
	check "the party page reads no unit, and the battle page no equipment" case_passes two_asks
	check "nothing of a battle is read or kept once it is over" case_passes battle_over
	check "a battle's pointers to nowhere and values that can't be leave their fields empty, and the walk ends" case_passes battle_nowhere
	check "frames with no ask call nothing in a battle either" case_passes sign
	check "a shift is one message posted by the game's own function, with nothing written by the hook" case_passes shift
	check "a shift older than half a second is dropped" case_passes shift_late
	check "of two shifts at once the last alone is called" case_passes shift_twice
	check "a shift for a deck that has changed is dropped" case_passes shift_deck
	check "a shift for another battle is dropped, the next one and Retry included" case_passes shift_battle
	check "each flag that refuses a shift, the pause among them, drops it and greys the deck" case_passes shift_refused
	check "another release is shifted in nothing" case_passes shift_release
	check "at the title no shift is called" case_passes shift_title
	check "before the game has paradigms, and for a deck that can't be right, there is no deck" case_passes no_deck
}

main() {
	case $part in
		--hook) hook ;;
		--compile-only) compiled ;;
		*) echo "usage: device-checks/game-state-check.sh [--hook | --compile-only]"; exit 2 ;;
	esac
	check_result
}
main "$@"; exit
