#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Seam 2 for making cutscenes smaller on the handheld (ticket 81): game-hooks/smaller.c.
#
#   device-checks/smaller-check.sh --hook          the hook alone on a device, in half a minute, with no Build and no game: a stand-in for
#                                                  the Runtime and its decoder (smaller_hook_test.c), and Android's own encoders. What it
#                                                  makes is decoded again: pictures counted, colors, each channel of the sound in its place.
#                                                  It fails where a device's encoder wants the channels in another order, begins later or
#                                                  passes over how coarse a picture may get
#                                                                                                   (from whiterecomp-android/)
#   device-checks/smaller-check.sh --compile-only  the hook and its test compiled and linked with every warning an error, no
#                                                  device (scripts/check.sh runs it)
# Both check, where $WHITERECOMP_BUNDLE names the unpacked Bundle, that the Runtime's functions are declared as the hook calls them, and
# that the decoder still starts before the game: a new Upstream release is looked at with it (docs/upstream-touchpoints.md).
# Needs ANDROID_HOME with the NDK that app/build.gradle names. ANDROID_SERIAL and ADB: see adb.sh.
set -euo pipefail
cd "$(dirname "$0")/.."
. device-checks/adb.sh # (adb, check, check_result, host_path, ndk_clang, hook_test_build, ...: the shared helpers)
case ${1:-} in
	--hook | --compile-only) mode=$1 ;;
	*) echo "usage: device-checks/smaller-check.sh --hook | --compile-only"; exit 2 ;;
esac
DIR=/data/local/tmp/whiterecomp-smaller-hook

build_test() { hook_test_build "$1" smaller.c smaller_hook_test.c xrc_bink_attach "-lmediandk -lm -Wno-unused-command-line-argument" CASES RUNTIME; } # build_test OUTPUT
declared() { # declared FOLDER: the hook's own declarations against the Runtime's header
	local file=$1/declared.c
	cat > "$file" <<-'C'
		#include "xrc_rt.h"
		extern u8 *xrc_mem;
		extern u32 xrc_bink_base;
		void xrc_bink_attach(XCtx *c);
		_Static_assert(__builtin_types_compatible_p(__typeof__(&xrc_bink_export), u32 (*)(const char *)), "xrc_bink_export");
		_Static_assert(__builtin_types_compatible_p(__typeof__(&xrc_call_guest), u32 (*)(XCtx *, u32, int, const u32 *)), "xrc_call_guest");
		_Static_assert(__builtin_types_compatible_p(__typeof__(&xrc_heap_alloc), u32 (*)(u32, int)), "xrc_heap_alloc");
	C
	MSYS_NO_PATHCONV=1 "$clang" --target=aarch64-linux-android29 -I "$(host_path "$WHITERECOMP_BUNDLE/include")" \
		-I "$(host_path "$WHITERECOMP_BUNDLE/runtime")" -c "$(host_path "$file")" -o "$(host_path "$1/declared.o")"
}
before_the_game() { # in the Runtime's main: the decoder's library added, bound and started, and the game's entry only after that
	[[ "$(sed -n '/^int main(int argc/,/^}/p' "$WHITERECOMP_BUNDLE/runtime/xrc_rt.c" | grep -oE 'xrc_bink_(add|bind|attach)\(|xrc_dispatch\(&c, entry_point' | tr '\n' ' ')" \
		== "xrc_bink_add( xrc_bink_bind( xrc_bink_attach( xrc_dispatch(&c, entry_point " ]]
}

# (one function, read whole before it starts: an edit to this file during a run can't change what the running copy does next)
main() {
	clang=$(ndk_clang)
	work=$(mktemp -d)
	trap 'rm -rf "$work"' EXIT
	check "the hook that makes cutscenes smaller and its test compile and link with the Build's --wrap flags" build_test "$(host_path "$work/hook_test")"
	if [[ -n "${WHITERECOMP_BUNDLE:-}" && -d "$WHITERECOMP_BUNDLE/runtime" ]]; then
		check "the Runtime's functions are as the hook calls them" declared "$work"
		check "the Runtime starts the decoder before the game" before_the_game
	else
		echo "      (no WHITERECOMP_BUNDLE: the Runtime's side is not checked)"
	fi
	[[ $failed == 0 && $mode == --hook ]] || { check_result; exit 0; }
	trap 'rm -rf "$work"; adb shell rm -rf "$DIR"' EXIT
	hook_test_push "$work/hook_test" "$DIR"
	check "without a request the game is as it was" hook_test_passes "$DIR/hook_test" off
	runs "make"
	check "two cutscenes of one file come out whole: pictures, colors, sound" hook_test_passes "$DIR/hook_test" whole
	runs "cut"
	check "cut off in the second, the first is there and nothing half made has a whole one's name" hook_test_passes "$DIR/hook_test" was-cut
	adb shell "cd $DIR && printf 'game=the game\nfrom=folder/made up.wmp\nstatus=status\nmake=5000000000 two.mp4\n' > request && cp one.mp4 kept.mp4 && ./hook_test again > /dev/null 2>&1"
	check "gone on with, only what was missing is made" hook_test_passes "$DIR/hook_test" was-again
	runs "hard"; runs "bounded"; runs "odd"
	check "a scene that needs more than the average gets it, and a bound that no codec has stops nothing" hook_test_passes "$DIR/hook_test" was-bounded
	runs "unreadable"
	check "an original that ends early leaves no MP4, and the status names it" hook_test_passes "$DIR/hook_test" was-unreadable
	runs "other"
	check "with another release's decoder nothing is called, and the status says so" hook_test_passes "$DIR/hook_test" was-other
	runs "nowhere"
	check "an MP4 that can't be written is a failure, and the status says so" hook_test_passes "$DIR/hook_test" was-nowhere
	check_result
}
runs() { adb shell "cd $DIR && ./hook_test $1 > said 2>&1; tail -1 said" | grep FAILED | indent || true; } # runs CASE: the hook's own mode, which ends the process
main "$@"; exit
