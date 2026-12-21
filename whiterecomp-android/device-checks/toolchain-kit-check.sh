#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Seam 2 for the Toolchain kit (ticket 02): the kit run on a connected handheld through adb shell, from a scratch
# folder there (/data/local/tmp, where adb shell may run programs; the App itself can't: docs/android-constraints.md).
#   1. takes the kit zip named on the command line, or downloads the fork release's (gh), and checks its SHA-256
#      against the .sha256 file beside it
#   2. pushes the kit, toolchain_kit_test.c and an Android sysroot to the scratch folder, and unpacks the kit there with
#      the device's own unzip, then sets the programs' file modes, as the App's unpacking will (java.util.zip keeps
#      none). The sysroot is laid out like the Bundle's cross/android_arm64/sysroot (usr/include,
#      usr/lib/aarch64-linux-android/29, builtins/), from the NDK that app/build.gradle pins, until ticket 03 unpacks
#      the Bundle's own
#   3. checks that clang and ld.lld run
#   4. with the kit, compiles the test file and links it twice: a shared library, with Upstream's link flags for
#      libmain.so, and a program that uses it, with the kit's own defaults (target, linker). Runs the program and
#      checks that it prints the same line as the NDK's Clang build of the same file, run beside it.
#      Of Upstream's link line (launcher_src/options.odin link_option_flags, deps.odin CROSS_ANDROID_SYS_LIBS) the
#      library leaves out what needs the game itself: -u ANativeActivity_onCreate (the glue's entry), the --wrap list
#      (the Runtime's xrc_apkfs.c), and -landroid -llog -laaudio -lmediandk (libraries only the Runtime calls).
#      Ticket 04 links the real game with the whole line
#   5. prints the kit's KIT.txt and its size, zipped and unpacked, then removes the scratch folder
# Prints PASS or FAIL per check; exits non-zero when any check fails.
#
#   device-checks/toolchain-kit-check.sh [kit.zip]   (from whiterecomp-android/; ANDROID_SERIAL and ADB: see adb.sh)
# With no zip: the release KIT_TAG (default toolchain-kit-v0) of KIT_REPO (default: origin's GitHub repo), with gh.
# Needs ANDROID_HOME with the NDK that app/build.gradle names.
set -euo pipefail
kit=${1:+$(realpath "$1")} # (before the cd below: a path relative to where the script was started)
cd "$(dirname "$0")/.."
. device-checks/adb.sh # (adb, contains, check, check_result, host_path, ndk_prebuilt: the shared helpers)
prebuilt=$(ndk_prebuilt)
ndk_clang=$(ls "$prebuilt"/bin/clang{,.exe} 2>/dev/null | head -1 || true)
[[ -n "$ndk_clang" ]] || { echo "no Clang in $prebuilt/bin"; exit 1; }
ndk_builtins=$(ls "$prebuilt"/lib/clang/*/lib/linux/libclang_rt.builtins-aarch64-android.a | head -1)
DIR=/data/local/tmp/whiterecomp-kit-check
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

dev() { adb shell "cd $DIR && $1"; } # dev <command line>: one shell command line, run in the scratch folder
indent() { sed 's/^/      /'; }
dev_says() { # dev_says <command line> <text>: the command succeeds and its output holds the text; shows it if not
	local out
	out=$(dev "$1" 2>&1) && contains "$out" "$2" && return 0
	printf '%s\n' "$out" | indent
	return 1
}
dev_ok() { dev_says "$1" ""; } # dev_ok <command line>: the command succeeds
same_line() { # same_line <reference line> <kit line>
	[[ "$1" == "kit test: "* && "$1" == "$2" ]] && return 0
	printf 'NDK build: %s\nkit build: %s\n' "$1" "$2" | indent
	return 1
}

echo "== the kit"
if [[ -z "$kit" ]]; then
	repo=${KIT_REPO:-$(git remote get-url origin | sed -E 's#^.*github\.com[:/]##; s#\.git$##')}
	gh release download "${KIT_TAG:-toolchain-kit-v0}" -R "$repo" -p '*.zip' -p '*.zip.sha256' -D "$work"
	kit=$(ls "$work"/*.zip)
fi
[[ -f "$kit.sha256" ]] || { echo "no $kit.sha256 beside the kit"; exit 1; }
want=$(cut -d' ' -f1 < "$kit.sha256")
have=$(sha256sum "$kit" | cut -d' ' -f1)
check "the kit matches its SHA-256 ($have)" test "$want" == "$have"
[[ $failed == 0 ]] || check_result # (a kit that isn't the published one isn't worth running)

echo "== push to $DIR"
adb shell rm -rf "$DIR"
adb shell mkdir -p "$DIR/sysroot/usr/lib/aarch64-linux-android" "$DIR/sysroot/builtins" "$DIR/ref"
adb push "$(host_path "$kit")" "$DIR/kit.zip" > /dev/null
adb push device-checks/toolchain_kit_test.c "$DIR/" > /dev/null
adb push "$prebuilt/sysroot/usr/include" "$DIR/sysroot/usr/include" > /dev/null
adb push "$prebuilt/sysroot/usr/lib/aarch64-linux-android/29" "$DIR/sysroot/usr/lib/aarch64-linux-android/29" > /dev/null
adb push "$ndk_builtins" "$DIR/sysroot/builtins/" > /dev/null
check "the device unpacks the kit" dev_ok "unzip -q kit.zip -d kit && chmod 755 kit/bin/*"

echo "== the kit runs"
check "clang --version runs" dev_says "kit/bin/clang --version" "clang version"
check "clang's default target is aarch64-unknown-linux-android29" dev_says "kit/bin/clang --version" "Target: aarch64-unknown-linux-android29"
check "ld.lld --version runs" dev_says "kit/bin/ld.lld --version" "LLD"

echo "== the kit builds the test program"
# (the library: Upstream's Android compile and link flags that matter here, launcher_src/options.odin; the system
# libraries named outright after Clang's runtime from the sysroot, as build_game.odin does)
target="--target=aarch64-linux-android29 --sysroot=sysroot"
libs="sysroot/builtins/libclang_rt.builtins-aarch64-android.a -lm -ldl -lc"
check "the kit compiles the library half" \
	dev_ok "kit/bin/clang $target -O2 -fPIC -fvisibility=hidden -mbranch-protection=none -fno-stack-protector -c toolchain_kit_test.c -o kit_lib.o"
check "the kit links the library with libmain.so's link flags" \
	dev_ok "kit/bin/clang $target -shared -fuse-ld=lld --ld-path=kit/bin/ld.lld -Wl,-z,max-page-size=16384 -Wl,--no-undefined -nodefaultlibs -s kit_lib.o $libs -o libkittest.so"
# (the program: no --target or linker named, so the kit's defaults are used)
check "the kit compiles the program half" dev_ok "kit/bin/clang --sysroot=sysroot -O2 -DKIT_TEST_MAIN -c toolchain_kit_test.c -o kit_main.o"
check "the kit links the program" dev_ok "kit/bin/clang --sysroot=sysroot -nodefaultlibs kit_main.o -L. -lkittest $libs -o kit_test"

echo "== the program runs"
"$ndk_clang" --target=aarch64-linux-android29 -O2 -shared -fPIC -o "$work/libkittest.so" device-checks/toolchain_kit_test.c
"$ndk_clang" --target=aarch64-linux-android29 -O2 -DKIT_TEST_MAIN -L "$work" -o "$work/kit_test" device-checks/toolchain_kit_test.c -lkittest
adb push "$(host_path "$work/libkittest.so")" "$(host_path "$work/kit_test")" "$DIR/ref/" > /dev/null
ref_line=$(dev "chmod 755 ref/kit_test && LD_LIBRARY_PATH=ref ref/kit_test 12345" 2>&1 | tr -d '\r' || true)
kit_line=$(dev "LD_LIBRARY_PATH=. ./kit_test 12345" 2>&1 | tr -d '\r' || true)
check "the kit's program prints the NDK build's line" same_line "$ref_line" "$kit_line"
echo "      ($kit_line)"

echo "== the record"
dev "cat kit/KIT.txt" | tr -d '\r' | indent || true
echo "      zipped:   $(stat -c %s "$kit") bytes"
echo "      unpacked: $(dev "du -sk kit" | tr -d '\r' | cut -f1) KB"
adb shell rm -rf "$DIR"
echo "($DIR removed)"

check_result
