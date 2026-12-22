#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# on-device-build.sh and game_build.sh run end to end on the PC, against a fake device (fake-adb.sh: a temporary folder
# for /data/local/tmp, stubs/ for the device-only programs and the kit's clang), so a bug in the scripts' own logic
# (an undefined helper, a set -e exit, a broken skip) fails here in seconds rather than minutes into a device run.
# scripts/check.sh runs it. It checks:
#   1. a clean Build: the flags check, the pushes, the unpack, every unit compiled, the link, the library checks
#   2. a rerun: every unit skipped
#   3. a rerun after two objects are deleted: only those two compiled again (the resume a killed Build relies on)
#   4. a flag dropped from game_build.sh fails the flags check
# What it can't fake: device output formats (toybox readelf, getprop), adb's own behaviour, and killing a running
# Build by its command line (Git Bash has no pgrep): the device check itself proves those (on-device-build.sh
# --interrupt, on the handheld). The App's private folder is a folder on the PC here, which may not be case-sensitive,
# so that platform check's result isn't judged.
# Needs JAVA_HOME (jar makes the fake kit's zip: Git Bash has no zip).
set -euo pipefail
cd "$(dirname "$0")/../.." # (whiterecomp-android/)
work=$(mktemp -d)
# (case 4 edits game_build.sh in place and restores it; the trap restores it too if the test stops in between)
trap '[[ -f "$work/game_build.sh" ]] && cp "$work/game_build.sh" device-checks/game_build.sh; rm -rf "$work"' EXIT
failed=0
expect() { # expect <output> <line>: the output holds the line
	grep -qxF -- "$2" <<<"$1" && return 0
	echo "FAIL  expected the line: $2"; failed=1
}
refuse() { # refuse <output> <regex>: no line of the output matches
	local hit
	hit=$(grep -E -- "$2" <<<"$1" || true)
	[[ -z "$hit" ]] && return 0
	echo "FAIL  unexpected: $hit"; failed=1
}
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
broken='command not found|unbound variable|syntax error|No such file or directory$'

echo "== 1. a clean Build"
out=$(run --clean)
refuse "$out" "$broken"
only_expected_fails "$out"
for line in "PASS  game_build.sh passes each of the 79 flags Upstream's Odin sources give an Android Build" \
	"PASS  the device unpacks the Bundle's Build parts" "      @units 8 todo 8 skipped 0" "PASS  the Build succeeds" \
	"PASS  it is an AArch64 shared library" "PASS  it exports ANativeActivity_onCreate" "PASS  every LOAD segment is 16 KB-aligned" \
	"PASS  the Java heap growth limit (256m) is above the unpack's 69 MB dictionary" "== the record"; do
	expect "$out" "$line"
done

echo "== 2. a rerun skips every unit"
out=$(run)
refuse "$out" "$broken"
expect "$out" "      @units 8 todo 0 skipped 8"
expect "$out" "PASS  the Build succeeds"

echo "== 3. a rerun after two objects are deleted compiles only those"
rm -f "$FAKE_ROOT"/data/local/tmp/whiterecomp-build/obj/page_000{1,2}.o
out=$(run)
refuse "$out" "$broken"
expect "$out" "      @units 8 todo 2 skipped 6"
expect "$out" "PASS  the Build succeeds"

echo "== 4. a flag dropped from game_build.sh fails the flags check"
cp device-checks/game_build.sh "$work/game_build.sh"
sed -i 's/ -fno-finite-math-only//' device-checks/game_build.sh
out=$(device-checks/on-device-build.sh --flags-only 2>&1 || true)
cp "$work/game_build.sh" device-checks/game_build.sh
expect "$out" "      page: -fno-finite-math-only"

[[ $failed == 0 ]] && echo "ALL PASSED" || { echo "SOME CHECKS FAILED"; exit 1; }
