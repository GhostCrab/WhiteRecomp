#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Seam 2 for compiling without playing (ticket 69): game-hooks/prepare.c.
#
#   device-checks/prepare-check.sh --hook          the hook alone on a device, in seconds, with no Build and no game: a stand-in for
#                                                  the Runtime and the driver (prepare_hook_test.c)        (from whiterecomp-android/)
#   device-checks/prepare-check.sh --compile-only  the hook and its test compiled and linked with every warning an error, no
#                                                  device (scripts/check.sh runs it)
# Both check, where $WHITERECOMP_BUNDLE names the unpacked Bundle, that the offsets the hook writes into the Runtime's records are
# the ones its headers give: a new Upstream release is looked at with it (docs/upstream-touchpoints.md).
# Needs ANDROID_HOME with the NDK that app/build.gradle names. ANDROID_SERIAL and ADB: see adb.sh.
set -euo pipefail
cd "$(dirname "$0")/.."
. device-checks/adb.sh # (adb, check, check_result, host_path, ndk_clang, hook_test_build, ...: the shared helpers)
case ${1:-} in
	--hook | --compile-only) mode=$1 ;;
	*) echo "usage: device-checks/prepare-check.sh --hook | --compile-only"; exit 2 ;;
esac
DIR=/data/local/tmp/whiterecomp-prepare-hook

build_test() { # build_test OUTPUT
	hook_test_build "$1" prepare.c prepare_hook_test.c d3_be_init "-rdynamic -Wno-unused-command-line-argument" CASES RUNTIME
}
offsets() { # offsets FOLDER: the hook's own numbers against the Runtime's headers
	local file=$1/offsets.c name member value
	{
		printf '#include <stddef.h>\n#include "hle_d3d9.h"\n'
		# (the hook's enums: OBJ_HOST = 88, ...)
		for name in OBJ_KIND:Obj:kind OBJ_GUEST:Obj:guest OBJ_MEM:Obj:mem OBJ_SIZE:Obj:size OBJ_HOST:Obj:host \
			DEV_FREQ:Dev:freq DEV_DECL:Dev:decl DEV_VS:Dev:vs DEV_PS:Dev:ps DEV_DECLO:Dev:declo DEV_VSO:Dev:vso DEV_PSO:Dev:pso; do
			member=${name##*:}
			value=$(grep -oE "\b${name%%:*} = [0-9]+" game-hooks/prepare.c | head -1 | grep -oE '[0-9]+$')
			name=${name#*:}
			printf '_Static_assert(offsetof(%s, %s) == %s, "%s.%s");\n' "${name%:*}" "$member" "$value" "${name%:*}" "$member"
		done
		for name in OBJ_BYTES:Obj DEV_BYTES:Dev; do
			value=$(grep -oE "\b${name%%:*} = [0-9]+" game-hooks/prepare.c | head -1 | grep -oE '[0-9]+$')
			printf '_Static_assert(sizeof(%s) == %s, "%s");\n' "${name#*:}" "$value" "${name#*:}"
		done
		for name in KIND_DECL:K_DECL KIND_VS:K_VS KIND_PS:K_PS; do
			value=$(grep -oE "\b${name%%:*} = [0-9]+" game-hooks/prepare.c | head -1 | grep -oE '[0-9]+$')
			printf '_Static_assert(%s == %s, "%s");\n' "${name#*:}" "$value" "${name#*:}"
		done
	} > "$file"
	MSYS_NO_PATHCONV=1 "$clang" --target=aarch64-linux-android29 -I "$(host_path "$WHITERECOMP_BUNDLE/include")" \
		-I "$(host_path "$WHITERECOMP_BUNDLE/runtime")" -c "$(host_path "$file")" -o "$(host_path "$1/offsets.o")"
}

# (the run is one function, read whole before it starts, and the call ends the file with exit on its line: an
# edit to this file during a run can't change what the running copy does next)
main() {
	clang=$(ndk_clang)
	work=$(mktemp -d)
	trap 'rm -rf "$work"' EXIT
	check "the preparing hook and its test compile and link with the Build's --wrap flags" build_test "$(host_path "$work/hook_test")"
	if [[ -n "${WHITERECOMP_BUNDLE:-}" && -d "$WHITERECOMP_BUNDLE/runtime" ]]; then
		check "the offsets the hook writes are the Runtime's" offsets "$work"
	else
		echo "      (no WHITERECOMP_BUNDLE: the offsets into the Runtime's records are not checked)"
	fi
	[[ $failed == 0 && $mode == --hook ]] || { check_result; exit 0; }
	trap 'rm -rf "$work"; adb shell rm -rf "$DIR"' EXIT
	hook_test_push "$work/hook_test" "$DIR"
	check "without a request the game is as it was: the Saves' sync, the driver" hook_test_passes "$DIR/hook_test" off
	check "with one, every shader is taken, its batches compiled and saved, no Save touched, and the process ends" hook_test_passes "$DIR/hook_test" all
	check "a stream cut short ends as failed with its finished batches saved" hook_test_passes "$DIR/hook_test" cut
	check "on another release of the game nothing is written or called, and the status says so" hook_test_passes "$DIR/hook_test" release
	check_result
}
main "$@"; exit
