#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# on-device-build.sh and game_build.sh run end to end on the PC, against a fake device (fake-adb.sh: a temporary folder
# for /data/local/tmp, stubs/ for the device-only programs and the kit's clang), so a bug in the scripts' own logic
# (an undefined helper, a set -e exit, a broken skip) fails here in seconds rather than minutes into a device run.
# scripts/check.sh runs it. With no argument it runs its parts side by side; --build (1 to 3), --flags (4), --calls (5 and 6)
# or --loader (7 and 8) runs one alone. It checks:
#   1. a clean Build: the flags check, the pushes, the unpack, every unit compiled, the link, the library checks
#   2. a rerun: every unit skipped
#   3. a rerun after two objects are deleted: only those two compiled again (the resume a killed Build relies on)
#   4. a flag dropped from game_build.sh fails the flags check
#   5. a Runtime making an AssetManager call the Turnip hook doesn't know fails that check
#   6. a Runtime that no longer calls the function the Dock's hook counts frames in fails that check
#   7. a Build through Android's loader (KIT_LOADER, as inside the App: in-app-build.sh): every compile and the link go
#      through it, the compiler never starting the linker itself, and ONLY keeps the Build to the units it names
#   8. there, a link command the compiler reports an error with fails the Build
# What it can't fake: device output formats (toybox readelf, getprop), adb's own behaviour, and killing a running
# Build by its command line (Git Bash has no pgrep): the device check itself proves those (on-device-build.sh
# --interrupt, on the handheld). The App's private folder is a folder on the PC here, which may not be case-sensitive,
# so that platform check's result isn't judged.
# Needs JAVA_HOME (jar makes the fake kit's zip: Git Bash has no zip).
set -euo pipefail
cd "$(dirname "$0")/../.." # (whiterecomp-android/)
# shellcheck source=SCRIPTDIR/lib.sh
. device-checks/test/lib.sh # (expect, refuse, broken, run_parts, test_result)
[[ $# != 0 ]] || run_parts device-checks/test/on-device-build-test.sh build flags calls loader
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
only_expected_fails() { # every FAIL line is one the fake device can't judge
	local fails
	fails=$(grep '^FAIL' <<<"$1" | grep -vF "FAIL  the App's private folder keeps two names that differ only by case" || true)
	[[ -z "$fails" ]] && return 0
	echo "FAIL  unexpected failures:"; printf '%s\n' "$fails"; failed=1
}

export FAKE_ROOT=$work/device
mkdir -p "$FAKE_ROOT/data/local/tmp" "$FAKE_ROOT/sdcard/Download" "$FAKE_ROOT/sys/class/power_supply/battery"
echo 80 > "$FAKE_ROOT/sys/class/power_supply/battery/capacity"
echo Charging > "$FAKE_ROOT/sys/class/power_supply/battery/status"
mkdir -p "$work/kit/bin"
cp device-checks/test/stubs/clang "$work/kit/bin/clang"
cp device-checks/test/stubs/clang "$work/kit/bin/ld.lld"
"${JAVA_HOME:?set JAVA_HOME to a JDK: jar makes the fake kit}/bin/jar" cfM "$(cygpath -m "$work/kit.zip" 2> /dev/null || echo "$work/kit.zip")" -C "$work/kit" bin
(cd "$work" && sha256sum kit.zip > kit.zip.sha256)
echo "a fake asset" > "$work/WhiteRecomp-fake.tar.gz"
echo "a fake dex" > "$work/pc-dex.zip"
export ADB=$PWD/device-checks/test/fake-adb.sh KIT=$work/kit.zip ASSET=$work/WhiteRecomp-fake.tar.gz PC_DEX=$work/pc-dex.zip
export CACHE=$work/cache POLL=1 JOBS=2
run() { device-checks/on-device-build.sh "$@" 2>&1 | tr -d '\r' || true; }

units=$((10 + $(find game-hooks -name '*.c' | wc -l))) # (the fake Bundle's 10 sources, and the fork's hooks)

part_build() {
echo "== 1. a clean Build"
out=$(run --clean)
refuse "$out" "$broken"
only_expected_fails "$out"
for line in "PASS  game_build.sh passes each of the 79 flags Upstream's Odin sources give an Android Build" \
	"PASS  the device unpacks the Bundle's Build parts" \
	"PASS  the Runtime makes no AssetManager call the Turnip hook doesn't know (game-hooks/turnip_assets.c)" \
	"PASS  the Runtime hands each frame to xrc_android_frame, from another file (game-hooks/frames.c, dock.c)" "      @units $units todo $units skipped 0" "PASS  the Build succeeds" \
	"PASS  it is an AArch64 shared library" "PASS  it exports ANativeActivity_onCreate" "PASS  every LOAD segment is 16 KB-aligned" \
	"PASS  the Java heap growth limit (256m) is above the unpack's 69 MB dictionary" "== the record"; do
	expect "$out" "$line"
done

grep -q 'hook_turnip_assets\.o' "$FAKE_ROOT/data/local/tmp/whiterecomp-build/obj/link.rsp" || { echo "FAIL  the Turnip hook isn't linked in"; failed=1; }
grep -q 'hook_touch_controls\.o' "$FAKE_ROOT/data/local/tmp/whiterecomp-build/obj/link.rsp" || { echo "FAIL  the on-screen buttons' hook isn't linked in"; failed=1; }
grep -q 'hook_buttons\.o' "$FAKE_ROOT/data/local/tmp/whiterecomp-build/obj/link.rsp" || { echo "FAIL  the buttons' hook isn't linked in"; failed=1; }

echo "== 2. a rerun skips every unit"
out=$(run)
refuse "$out" "$broken"
expect "$out" "      @units $units todo 0 skipped $units"
expect "$out" "PASS  the Build succeeds"

echo "== 3. a rerun after two objects are deleted compiles only those"
rm -f "$FAKE_ROOT"/data/local/tmp/whiterecomp-build/obj/page_000{1,2}.o
out=$(run)
refuse "$out" "$broken"
expect "$out" "      @units $units todo 2 skipped $((units - 2))"
expect "$out" "PASS  the Build succeeds"
}
part_flags() {
echo "== 4. a flag dropped from game_build.sh fails the flags check"
# (in a copy of the scripts, beside the Odin sources they read: other checks may be reading the real ones)
mkdir -p "$work/copy/whiterecomp-android/device-checks" "$work/copy/launcher_src"
cp device-checks/*.sh "$work/copy/whiterecomp-android/device-checks/"
cp ../launcher_src/{options,build_game,deps,cross}.odin "$work/copy/launcher_src/"
sed -i 's/ -fno-finite-math-only//' "$work/copy/whiterecomp-android/device-checks/game_build.sh"
out=$("$work/copy/whiterecomp-android/device-checks/on-device-build.sh" --flags-only 2>&1 || true)
expect "$out" "SOME CHECKS FAILED"
expect "$out" "      page: -fno-finite-math-only"
}
part_calls() {
echo "== 5. an AssetManager call the Turnip hook doesn't know fails its check"
out=$(FAKE_ASSET_CALLS="AAssetManager_open AAsset_getLength AAsset_getLength64 AAsset_read AAsset_close AImageDecoder_createFromAAsset" run)
expect "$out" "FAIL  the Runtime makes no AssetManager call the Turnip hook doesn't know (game-hooks/turnip_assets.c)"
refuse "$out" "$broken"
expect "$out" "SOME CHECKS FAILED"
echo "== 6. a Runtime that doesn't call xrc_android_frame fails its check"
rm "$FAKE_ROOT/data/local/tmp/whiterecomp-build/bundle/runtime/vk_d3d9.c" # (made again without the call)
out=$(FAKE_NO_FRAME_CALL=1 run)
expect "$out" "FAIL  the Runtime hands each frame to xrc_android_frame, from another file (game-hooks/frames.c, dock.c)"
refuse "$out" "$broken"
}
part_loader() {
run --clean > /dev/null # (leaves the Bundle and the kit on the fake device)
local root=$FAKE_ROOT/data/local/tmp/whiterecomp-build
in_app() { # in_app [NAME=VALUE...]: game_build.sh there, the kit run through the fake loader
	rm -rf "$root/obj" "$FAKE_ROOT/linker.log"
	env PATH="$PWD/device-checks/test/stubs:$PATH" KIT_LOADER="$PWD/device-checks/test/stubs/linker64" "$@" \
		sh "$root/game_build.sh" "$root" 2>&1 || true
}
echo "== 7. a Build through Android's loader"
out=$(in_app)
refuse "$out" "$broken"
expect "$out" "@units $units todo $units skipped 0"
expect "$out" "Built $root/obj/libmain.so (13 bytes)"
# (the probe, the units, the link command asked for, ld.lld)
[[ "$(grep -c . "$FAKE_ROOT/linker.log")" == $((units + 3)) ]] || { echo "FAIL  not $((units + 3)) programs went through the loader:"; cat "$FAKE_ROOT/linker.log" || true; failed=1; }
grep -q "^$root/kit/bin/ld.lld -shared -o $root/obj/libmain.so .*/obj/page_0001.o" "$FAKE_ROOT/linker.log" \
	|| { echo "FAIL  ld.lld wasn't given the objects through the loader"; failed=1; }
out=$(in_app ONLY='/(page_0001|xrc_rt)\.c ')
refuse "$out" "$broken"
expect "$out" "@units 2 todo 2 skipped 0"
expect "$out" "Built $root/obj/libmain.so (13 bytes)"
echo "== 8. a link command that comes with an error fails"
out=$(in_app FAKE_CLANG_FAILS=1)
expect "$out" "clang: error: no such file or directory: 'gone.o'"
expect "$out" "Linking failed."
}

"part_${1#--}"
test_result
