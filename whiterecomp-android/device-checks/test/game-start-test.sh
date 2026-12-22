#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# game-start-check.sh run end to end on the PC, against a fake device (fake-adb.sh; stubs/am plays the App and its
# game, writing a Runtime log given here into the App's folder), a small fake game folder, a fake game library in a
# fake Build folder, and a fake aapt2 printing a manifest tree. So a bug in the script's own logic (the push plan,
# the stand-ins, the library copy, the log judgement) fails here in seconds rather than minutes into a device run.
# scripts/check.sh runs it. It checks:
#   1. a full run passes every check: the game folder holds the plan (a movie outside WHOLE_MOVIES cut to 4 KB, the
#      16-byte placeholder as it is, no MP4), the library copied in, ff13.cfg written
#   2. a rerun after a run with a wider WHOLE_MOVIES cuts that movie down again
#   3. a Runtime log naming Upstream's package folder, with no translated function count, fails those checks
#   4. a log with no swap chain fails the wait for it
#   5. a manifest whose Vulkan feature isn't required fails the manifest check
# What it can't fake: adb's own behaviour (making folders under Android/data; --sync is faked as cp -u, a copy only
# over an older file), the Runtime's real log and
# the screen: the device check itself proves those, on the handheld.
set -euo pipefail
cd "$(dirname "$0")/../.." # (whiterecomp-android/)
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
# shellcheck source=SCRIPTDIR/lib.sh
. device-checks/test/lib.sh # (expect, refuse, broken, test_result)
size_is() { # size_is <file> <bytes>
	local got
	got=$(stat -c %s "$1" 2> /dev/null || echo none)
	[[ "$got" == "$2" ]] && return 0
	echo "FAIL  $1 is $got bytes, not $2"; failed=1
}

# the fake device, with ticket 04's Build folder holding a game library
export FAKE_ROOT=$work/device
build=$FAKE_ROOT/data/local/tmp/whiterecomp-build
mkdir -p "$build/obj" "$FAKE_ROOT/sdcard"
echo "fake libmain" > "$build/obj/libmain.so"
echo "clang|--target=aarch64-linux-android29 -O2 -mcpu=generic|0" > "$build/obj/pages.stamp"
# the fake game folder on the PC
game="$work/FINAL FANTASY XIII"
mkdir -p "$game/white_data/prog/win/bin" "$game/white_data/sys" "$game/white_data/movie"
echo "fake exe" > "$game/white_data/prog/win/bin/ffxiiiimg.exe"
head -c 3000 /dev/zero > "$game/white_data/sys/filelist.bin"
echo "fake launcher" > "$game/FFXiiiLauncher.exe"
head -c 5000 /dev/zero > "$game/white_data/movie/z000.win32.wmp"
head -c 5000 /dev/zero > "$game/white_data/movie/z000_us.win32.wmp"
head -c 16 /dev/zero > "$game/white_data/movie/z000_1.win32.wmp"
head -c 9000 /dev/zero > "$game/white_data/movie/z002.win32.wmp"
echo "a converted movie" > "$game/white_data/movie/z000.win32.mp4"
# a fake aapt2 in a fake SDK: prints FAKE_MANIFEST
mkdir -p "$work/sdk/build-tools/99.0.0"
printf '#!/bin/sh\ncat "$FAKE_MANIFEST"\n' > "$work/sdk/build-tools/99.0.0/aapt2"
chmod +x "$work/sdk/build-tools/99.0.0/aapt2"
manifest() { # manifest <required> <version>: an aapt2 xmltree of a manifest with that Vulkan feature
	cat <<-EOF
	N: android=http://schemas.android.com/apk/res/android (line=9)
	  E: manifest (line=9)
	    A: package="io.whiterecomp.android" (Raw: "io.whiterecomp.android")
	      E: uses-feature (line=23)
	        A: http://schemas.android.com/apk/res/android:name(0x01010003)="android.hardware.vulkan.version" (Raw: "android.hardware.vulkan.version")
	        A: http://schemas.android.com/apk/res/android:required(0x0101028e)=$1
	        A: http://schemas.android.com/apk/res/android:version(0x01010519)=$2
	      E: application (line=28)
	        A: http://schemas.android.com/apk/res/android:label(0x01010001)="WhiteRecomp" (Raw: "WhiteRecomp")
	EOF
}
manifest true 0x00401000 > "$work/manifest-ok.txt"
manifest false 0x00401000 > "$work/manifest-not-required.txt"
# the Runtime's log lines the check judges (their wording as the Runtime writes them on the device)
app=/storage/emulated/0/Android/data/io.whiterecomp.android/files
runtime_log() { # runtime_log <the app's folder> <with the swap chain: 1 or 0>
	echo "xrc: android: API 33, the app's folder $1"
	echo "xrc: android: the game: $1/FINAL FANTASY XIII"
	echo "xrc: Bink2: 1 of the 3 movie files (.wmp) in /fake/movie are cut down (Discard Movies): those cutscenes use their MP4s"
	[[ "$1" == "$app" ]] && echo "xrc: C:\\FINAL FANTASY XIII\\white_data\\prog\\win\\bin\\ffxiiiimg.exe loaded, 123 translated functions, 4 overrides, 5 imports; entry 00401000"
	echo "xrc: saves: the shared save folder /storage/emulated/0/WhiteRecomp Saves cannot be opened or made (Android: the app has no access to the storage)"
	[[ "$2" == 1 ]] && echo "xrc: vulkan: swap chain 1920x1080, 3 images, format 44, FIFO"
	return 0
}
runtime_log "$app" 1 > "$work/log-ok.txt"
runtime_log /storage/emulated/0/Android/data/com.whiterecomp.ff13/files 1 > "$work/log-upstream.txt"
runtime_log "$app" 0 > "$work/log-no-swap-chain.txt"

export ADB=$PWD/device-checks/test/fake-adb.sh ANDROID_HOME=$work/sdk APK=$work/fake.apk GAME=$game
export CACHE=$work/cache WAIT=4 SETTLE=0 FAKE_MANIFEST=$work/manifest-ok.txt FAKE_LOG=$work/log-ok.txt
echo "a fake APK" > "$APK"
run() { device-checks/game-start-check.sh "$@" 2>&1 | tr -d '\r' || true; }
movie=$FAKE_ROOT/sdcard/Android/data/io.whiterecomp.android/files/"FINAL FANTASY XIII"/white_data/movie

echo "== 1. a full run"
out=$(run)
refuse "$out" "$broken"
refuse "$out" '^FAIL'
for line in "PASS  the APK's manifest declares Vulkan 1.1 as required" "PASS  opening the App makes its folder /sdcard/Android/data/io.whiterecomp.android/files" \
	"      the plan: 7 17135 (files, bytes); whole movies: z000.win32.wmp z000_us.win32.wmp" \
	"PASS  the device's game folder holds the plan's files and bytes" "PASS  every planned movie file is its planned size" \
	"PASS  no MP4 in the device's movie folder" "PASS  the device-built libmain.so is in the App's private folder" \
	"PASS  the stub loader starts the game library" "PASS  the Runtime's swap chain comes up within 4 s" \
	"PASS  the Runtime logs the App's own folder (io.whiterecomp.android), not Upstream's package" \
	"PASS  the game executable loaded with its translated function count" "PASS  a Vulkan swap chain created" \
	"PASS  no .cfg came from an APK asset" "PASS  the App folder's ff13.cfg was read (its XRC_MOVIES=bink taken)" \
	"PASS  the game process is up" "PASS  no crash logged" "ALL PASSED"; do
	expect "$out" "$line"
done
size_is "$movie/z002.win32.wmp" 4096
size_is "$movie/z000.win32.wmp" 5000
size_is "$movie/z000_1.win32.wmp" 16
[[ ! -e "$movie/z000.win32.mp4" ]] || { echo "FAIL  the MP4 was pushed"; failed=1; }
grep -qx "XRC_MOVIES=bink" "$FAKE_ROOT/sdcard/Android/data/io.whiterecomp.android/files/ff13.cfg" \
	|| { echo "FAIL  ff13.cfg lacks XRC_MOVIES=bink"; failed=1; }
cmp -s "$build/obj/libmain.so" "$FAKE_ROOT/appdata/files/game/libmain.so" || { echo "FAIL  the library wasn't copied"; failed=1; }

echo "== 2. a movie whole from an earlier run is cut down again, though the device's copy is the newer"
WHOLE_MOVIES="z000.win32.wmp z000_us.win32.wmp z002.win32.wmp" run > /dev/null
size_is "$movie/z002.win32.wmp" 9000
touch -d "+1 day" "$movie/z002.win32.wmp" # (so a push with --sync, which the fake adb honours, would keep it whole)
out=$(run)
expect "$out" "ALL PASSED"
size_is "$movie/z002.win32.wmp" 4096

echo "== 3. a log naming Upstream's package folder fails"
out=$(FAKE_LOG=$work/log-upstream.txt run --no-push)
expect "$out" "FAIL  the Runtime logs the App's own folder (io.whiterecomp.android), not Upstream's package"
expect "$out" "FAIL  the game executable loaded with its translated function count"
expect "$out" "SOME CHECKS FAILED"

echo "== 4. a log with no swap chain fails the wait for it"
out=$(FAKE_LOG=$work/log-no-swap-chain.txt run --no-push)
expect "$out" "FAIL  the Runtime's swap chain comes up within 4 s"
expect "$out" "SOME CHECKS FAILED"

echo "== 5. a Vulkan feature that isn't required fails the manifest check"
out=$(FAKE_MANIFEST=$work/manifest-not-required.txt run --manifest-only)
expect "$out" "      (declared, but not required)"
expect "$out" "SOME CHECKS FAILED"

test_result
