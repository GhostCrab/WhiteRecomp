#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Seam 2 for the Turnip hook (ticket 08, ADR 0004): game-hooks/turnip_assets.c on a connected handheld, in seconds, with no
# Build and no game. It compiles the hook with turnip_hook_test.c by the pinned NDK's Clang, linked with the --wrap flags the
# Build passes (game_build.sh --print-flags), and runs the test there through adb shell in a scratch folder it then
# removes. The test asks for assets as the Runtime does: turnip/ files must come from the Bundle's folder (a
# stand-in with two small files), everything else must reach Android unchanged.
# The hook in the real game, with the real files, is game-start-check.sh's: its driver checks.
#
#   device-checks/turnip-hook-check.sh                 the test on the device   (from whiterecomp-android/)
#   device-checks/turnip-hook-check.sh --compile-only  the hook and the test compiled and linked with every warning an
#                                                      error, no device (scripts/check.sh runs it)
# Both compile the fork's other hooks (game-hooks/) that way too; how those behave is options-check.sh's and buttons-check.sh's.
# Needs ANDROID_HOME with the NDK that app/build.gradle names. ANDROID_SERIAL and ADB: see adb.sh.
set -euo pipefail
cd "$(dirname "$0")/.."
. device-checks/adb.sh # (adb, check, check_result, host_path, ndk_clang, hook_test_build, ...: the shared helpers)
compile_only=0
case ${1:-} in
	"") ;;
	--compile-only) compile_only=1 ;;
	*) echo "usage: device-checks/turnip-hook-check.sh [--compile-only]"; exit 2 ;;
esac
DIR=/data/local/tmp/whiterecomp-turnip-hook
SIZE=200001 # (more than three of the Runtime's 64 KB reads, and not a whole number of them)

build_hooks() { # build_hooks FOLDER: each C file of game-hooks/
	local hook
	for hook in game-hooks/*.c; do
		MSYS_NO_PATHCONV=1 "$clang" --target=aarch64-linux-android29 -Wall -Wextra -Werror '-DWHITERECOMP_TURNIP_DIR="/"' -c "$hook" -o "$(host_path "$1")/hook.o" || return 1
	done
}
build_test() { # build_test OUTPUT: the test program, from the hook and both halves of turnip_hook_test.c
	hook_test_build "$1" turnip_assets.c turnip_hook_test.c AAsset "-DWHITERECOMP_TURNIP_DIR=\"$DIR/turnip\" -DTURNIP_FILE_SIZE=$SIZE" CASES ANDROID_STAND_IN
}
pattern_file() { # pattern_file FILE: SIZE bytes, each the low byte of its offset times 7 (256 of them, then doubled)
	local turn="" i
	for ((i = 0; i < 256; i++)); do turn+="\\x$(printf %02x $((i * 7 % 256)))"; done
	printf '%b' "$turn" > "$1"
	while (( $(stat -c %s "$1") < SIZE )); do cat "$1" "$1" > "$1.twice" && mv "$1.twice" "$1"; done
	truncate -s "$SIZE" "$1"
}

# (the run is one function, read whole before it starts, and the call ends the file with exit on its line: an
# edit to this file during a run can't change what the running copy does next)
main() {
	clang=$(ndk_clang)
	work=$(mktemp -d)
	trap 'rm -rf "$work"' EXIT
	check "every hook of the fork's compiles without a warning" build_hooks "$work"
	check "the Turnip hook and its test compile and link with the Build's --wrap flags" build_test "$(host_path "$work/hook_test")"
	[[ $failed == 0 && $compile_only == 0 ]] || { check_result; exit 0; }

	mkdir "$work/turnip"
	pattern_file "$work/turnip/turnip_file"
	: > "$work/turnip/empty_file"
	trap 'rm -rf "$work"; adb shell rm -rf "$DIR"' EXIT
	hook_test_push "$work/hook_test" "$DIR"
	adb shell mkdir "$DIR/turnip"
	adb push "$(host_path "$work/turnip/turnip_file")" "$(host_path "$work/turnip/empty_file")" "$DIR/turnip/" > /dev/null
	check "turnip/ files come from the Bundle's folder, everything else from Android" hook_test_passes "$DIR/hook_test"
	check_result
}
main "$@"; exit
