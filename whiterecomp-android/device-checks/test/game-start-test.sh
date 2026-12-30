#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# game-start-check.sh run end to end on the PC, against a fake device (fake-adb.sh; stubs/am plays the App and its
# game, writing a Runtime log given here into the App's folder), a small fake game folder, a fake game library in a
# fake Build folder, and a fake aapt2 printing a manifest tree. So a bug in the script's own logic (the push plan,
# the stand-ins, the library copy, the log judgement) fails here in seconds rather than minutes into a device run.
# scripts/check.sh runs it. With no argument it runs its parts side by side; --files (1 and 2), --log (3 and 4),
# --manifest (5), --driver (6 and 7), --copy, --replaced and --opening (8), --refused_turnip or --refused_system (9), --device (10, 13 and 14), --screens (11) or --sync (12) runs one alone. It checks:
#   1. a full run passes every check: the game folder holds the plan (a movie outside WHOLE_MOVIES cut to 4 KB, the
#      16-byte placeholder as it is, no MP4), the library copied in, ff13.cfg written, the game on Turnip because the
#      App adds that line, started by Home's Play button, the icon going back to the running game
#   2. a rerun after a run with a wider WHOLE_MOVIES cuts that movie down again
#   3. a Runtime log naming Upstream's package folder, with no translated function count, fails those checks
#   4. a log with no swap chain fails the wait for it
#   5. a manifest whose Vulkan feature isn't required, that isn't marked as a game, lacks VIBRATE, asks for storage or
#      lets the game start twice fails that check, each on its own
#   6. DRIVER=system: ff13.cfg names the phone's driver, and a log on it passes
#   7. a run on the wrong driver fails: Turnip asked for and the phone's in the log, and the other way round
#   8. a game Activity that isn't singleTask fails when the App is opened by another intent than its icon's, whether
#      Android adds a second copy or replaces the game's process; and so does a Home that didn't leave the game, and an
#      App that starts the game by itself when it opens
#   9. a refusal of the game's in Android's log fails its check, but not a read of a setting its graphics driver looks
#      at, which is printed; a log with none says that this may not mean there was none
#  10. a device that is neither the Nova nor the Thor Max is refused before anything is changed on it, unless DEVICE_OK=1 says the owner agreed
#  11. on a device with two screens the second is sent to its own home page before the App is opened; with one screen nothing is
#  12. with the App's automatic Sync on, or when the device doesn't say, the App isn't opened, unless SYNC_OK=1 says the owner agreed; and
#      saves-state.sh tells a changed Save from the same one
#  13. while a game runs, nothing is installed and the game goes on
#  14. adb uninstall, and rm -r of what isn't a check's own, are refused, unless DELETE_OK=1 says the owner agreed
# What it can't fake: adb's own behaviour (making folders under Android/data; --sync is faked as cp -u, a copy only
# over an older file), Android's choice between bringing a task forward and starting an Activity (stubs/am follows its
# rule for the two intents adb.sh sends), the Runtime's real log and the screen: the device check itself proves those, on the handheld.
set -euo pipefail
cd "$(dirname "$0")/../.." # (whiterecomp-android/)
# shellcheck source=SCRIPTDIR/lib.sh
. device-checks/test/lib.sh # (expect, refuse, broken, run_parts, test_result)
[[ $# != 0 ]] || run_parts device-checks/test/game-start-test.sh files log manifest driver copy replaced opening refused_turnip refused_system device screens sync
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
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
manifest() { # manifest [<sed script>]: an aapt2 xmltree of the App's manifest, changed by the script
	sed -e "${1:-}" <<-EOF
	N: android=http://schemas.android.com/apk/res/android (line=9)
	  E: manifest (line=9)
	    A: package="io.whiterecomp.android" (Raw: "io.whiterecomp.android")
	      E: uses-feature (line=23)
	        A: http://schemas.android.com/apk/res/android:name(0x01010003)="android.hardware.vulkan.version" (Raw: "android.hardware.vulkan.version")
	        A: http://schemas.android.com/apk/res/android:required(0x0101028e)=true
	        A: http://schemas.android.com/apk/res/android:version(0x01010519)=0x00401000
	      E: uses-permission (line=27)
	        A: http://schemas.android.com/apk/res/android:name(0x01010003)="android.permission.VIBRATE" (Raw: "android.permission.VIBRATE")
	      E: application (line=28)
	        A: http://schemas.android.com/apk/res/android:label(0x01010001)="WhiteRecomp" (Raw: "WhiteRecomp")
	        A: http://schemas.android.com/apk/res/android:isGame(0x010103f4)=true
	        A: http://schemas.android.com/apk/res/android:appCategory(0x01010545)=0
	          E: activity (line=35)
	            A: http://schemas.android.com/apk/res/android:name(0x01010003)="io.whiterecomp.android.LauncherActivity" (Raw: "io.whiterecomp.android.LauncherActivity")
	          E: activity (line=49)
	            A: http://schemas.android.com/apk/res/android:name(0x01010003)="io.whiterecomp.android.GameActivity" (Raw: "io.whiterecomp.android.GameActivity")
	            A: http://schemas.android.com/apk/res/android:launchMode(0x0101001d)=2
	              E: meta-data (line=56)
	                A: http://schemas.android.com/apk/res/android:name(0x01010003)="android.app.lib_name" (Raw: "android.app.lib_name")
	EOF
}
manifest > "$work/manifest-ok.txt"
# the Runtime's log lines the check judges (their wording as the Runtime writes them on the device)
app=/storage/emulated/0/Android/data/io.whiterecomp.android/files
runtime_log() { # runtime_log <the app's folder> <with the swap chain: 1 or 0> <the driver it runs on: turnip or system>
	local f
	echo "xrc: android: API 33, the app's folder $1"
	echo "xrc: android: the game: $1/FINAL FANTASY XIII"
	echo "xrc: Bink2: 1 of the 3 movie files (.wmp) in /fake/movie are cut down (Discard Movies): those cutscenes use their MP4s"
	[[ "$1" == "$app" ]] && echo "xrc: C:\\FINAL FANTASY XIII\\white_data\\prog\\win\\bin\\ffxiiiimg.exe loaded, 123 translated functions, 4 overrides, 5 imports; entry 00401000"
	echo "xrc: saves: the shared save folder /storage/emulated/0/WhiteRecomp Saves cannot be opened or made (Android: the app has no access to the storage)"
	if [[ "$3" == turnip ]]; then
		for f in libadrenotools.so libhook_impl.so libmain_hook.so libvulkan_freedreno.so; do
			echo "whiterecomp: Turnip: turnip/$f served from the Bundle (/fake/bundle/cross/android_arm64/turnip/$f)"
		done
		echo "xrc: android: Vulkan through Mesa's Turnip driver (XRC_VK_DRIVER=system: the phone's own)"
		echo "xrc: vulkan: GPU 0: Turnip Adreno (TM) 740 (5143:43050a01, integrated, Vulkan 1.3): score 101058"
	else
		echo "xrc: vulkan: GPU 0: Adreno (TM) 740 (5143:43050a01, integrated, Vulkan 1.3): score 101058"
	fi
	echo "xrc: vulkan: GPU 1: llvmpipe (10005:0000, software, Vulkan 1.3): score 1"
	echo "xrc: vulkan: GPU 0, the best score"
	[[ "$2" == 1 ]] && echo "xrc: vulkan: swap chain 1920x1080, 3 images, format 44, FIFO"
	echo "xrc: android: the last 30 s: 1772 frames (59.0 fps, the worst 82.7 ms); the main thread busy 17% of core 3"
	echo "xrc: android: the last 30 s: 1796 frames (59.9 fps, the worst 20.4 ms); the main thread busy 17% of core 0"
	return 0
}
runtime_log "$app" 1 turnip > "$work/log-ok.txt"
runtime_log "$app" 1 system > "$work/log-system.txt"
runtime_log /storage/emulated/0/Android/data/com.whiterecomp.ff13/files 1 turnip > "$work/log-upstream.txt"
runtime_log "$app" 0 turnip > "$work/log-no-swap-chain.txt"

export ADB=$PWD/device-checks/test/fake-adb.sh ANDROID_HOME=$work/sdk APK=$work/fake.apk GAME=$game
export CACHE=$work/cache WAIT=1 POLL=1 SETTLE=0 PAUSE=0 FAKE_MANIFEST=$work/manifest-ok.txt FAKE_LOG=$work/log-ok.txt
echo "a fake APK" > "$APK"
run() { # (the check leaves its game running, and the next one starts without, unless GAME_RUNS=1)
	[[ "${GAME_RUNS:-}" == 1 ]] || rm -f "$FAKE_ROOT/game.running" "$FAKE_ROOT/game.front"
	device-checks/game-start-check.sh "$@" 2>&1 | tr -d '\r' || true
}
cfg=$FAKE_ROOT/sdcard/Android/data/io.whiterecomp.android/files/ff13.cfg
movie=$FAKE_ROOT/sdcard/Android/data/io.whiterecomp.android/files/"FINAL FANTASY XIII"/white_data/movie

game_on_device() { # the game files on the fake device as a full run leaves them, which the --no-push runs start from
	# (placed here, not by a full run: that takes many seconds, and part 1 checks what it leaves)
	mkdir -p "${movie%/white_data/movie}"
	cp -R "$game/." "${movie%/white_data/movie}/"
	rm -f "$movie"/*.mp4
	truncate -s 4096 "$movie/z002.win32.wmp"
}
part_files() {
echo "== 1. a full run"
out=$(run)
refuse "$out" "$broken"
refuse "$out" '^FAIL'
for line in "PASS  the APK's manifest declares Vulkan 1.1 as required" "PASS  opening the App makes its folder /sdcard/Android/data/io.whiterecomp.android/files" \
	"      the plan: 7 17135 (files, bytes); whole movies: z000.win32.wmp z000_us.win32.wmp" \
	"PASS  the device's game folder holds the plan's files and bytes" "PASS  every planned movie file is its planned size" \
	"PASS  no MP4 in the device's movie folder" "PASS  the device-built libmain.so is in the App's private folder" \
	"PASS  Home's next action is Play" "PASS  opening the App starts no game by itself" "PASS  Home's Play button is there to press" \
	"PASS  the stub loader starts the game library" "PASS  the Runtime's swap chain comes up within 1 s" \
	"PASS  the Runtime logs the App's own folder (io.whiterecomp.android), not Upstream's package" \
	"PASS  the game executable loaded with its translated function count" "PASS  a Vulkan swap chain created" \
	"PASS  no .cfg came from an APK asset" "PASS  the App folder's ff13.cfg was read (its XRC_MOVIES=bink taken)" \
	"PASS  the APK's manifest marks the App as a game (isGame, the game category)" "PASS  the APK's manifest declares VIBRATE" \
	"PASS  the APK's manifest asks for no storage permission but All files access" "PASS  the APK's manifest lets only one copy of the game run (singleTask)" \
	"PASS  ff13.cfg names the turnip driver" "PASS  the hook served Turnip's files from the Bundle" \
	"PASS  Turnip loaded as the Vulkan driver" "PASS  the game draws on Turnip" \
	"      the frame rate, over 2 windows: 59.0 to 59.9 fps, the worst frame 82.7 ms" \
	"PASS  the App's icon goes back to the running game, no second copy" \
	"PASS  opening the App another way (a game frontend) goes back to it too" \
	"PASS  the game process is up" "PASS  no crash logged" "PASS  Android's rules refuse the game nothing it needs (SELinux)" "ALL PASSED"; do
	expect "$out" "$line"
done
size_is "$movie/z002.win32.wmp" 4096
size_is "$movie/z000.win32.wmp" 5000
size_is "$movie/z000_1.win32.wmp" 16
[[ ! -e "$movie/z000.win32.mp4" ]] || { echo "FAIL  the MP4 was pushed"; failed=1; }
grep -qx "XRC_MOVIES=bink" "$cfg" \
	|| { echo "FAIL  ff13.cfg lacks XRC_MOVIES=bink"; failed=1; }
cmp -s "$build/obj/libmain.so" "$FAKE_ROOT/appdata/files/game/libmain.so" || { echo "FAIL  the library wasn't copied"; failed=1; }

echo "== 2. a movie whole from an earlier run is cut down again, though the device's copy is the newer"
WHOLE_MOVIES="z000.win32.wmp z000_us.win32.wmp z002.win32.wmp" run > /dev/null
size_is "$movie/z002.win32.wmp" 9000
touch -d "+1 day" "$movie/z002.win32.wmp" # (so a push with --sync, which the fake adb honours, would keep it whole)
out=$(run)
expect "$out" "ALL PASSED"
size_is "$movie/z002.win32.wmp" 4096
}
part_log() {
game_on_device
echo "== 3. a log naming Upstream's package folder fails"
out=$(FAKE_LOG=$work/log-upstream.txt run --no-push)
expect "$out" "FAIL  the Runtime logs the App's own folder (io.whiterecomp.android), not Upstream's package"
expect "$out" "FAIL  the game executable loaded with its translated function count"
expect "$out" "SOME CHECKS FAILED"

echo "== 4. a log with no swap chain fails the wait for it"
out=$(FAKE_LOG=$work/log-no-swap-chain.txt run --no-push)
expect "$out" "FAIL  the Runtime's swap chain comes up within 1 s"
expect "$out" "SOME CHECKS FAILED"
}
part_manifest() {
echo "== 5. each wrong manifest fails its own check, and only that one"
wrong_manifest() { # wrong_manifest <sed script> <the reason> <the check that fails>
	manifest "$1" > "$work/manifest-wrong.txt"
	out=$(FAKE_MANIFEST=$work/manifest-wrong.txt run --manifest-only)
	refuse "$out" "$broken"
	expect "$out" "      ($2)"
	expect "$out" "FAIL  the APK's manifest $3"
	[[ "$(grep -c '^FAIL' <<<"$out")" == 1 ]] || { echo "FAIL  not only the check \"$3\" failed:"; printf '%s\n' "$out"; failed=1; }
	expect "$out" "SOME CHECKS FAILED"
}
wrong_manifest '/:required(/s/true/false/' "declared, but not required" "declares Vulkan 1.1 as required"
wrong_manifest '/:isGame(/d' "no isGame=true" "marks the App as a game (isGame, the game category)"
wrong_manifest '/:appCategory(/s/=0/=1/' "its category isn't game" "marks the App as a game (isGame, the game category)"
wrong_manifest 's/permission\.VIBRATE/permission.INTERNET/g' "no uses-permission android.permission.VIBRATE" "declares VIBRATE"
wrong_manifest '/E: application/i\      E: uses-permission (line=27)\n        A: http://schemas.android.com/apk/res/android:name(0x01010003)="android.permission.WRITE_EXTERNAL_STORAGE" (Raw: "x")' \
	"it asks for android.permission.WRITE_EXTERNAL_STORAGE" "asks for no storage permission but All files access"
wrong_manifest '/:launchMode(/d' "GameActivity isn't singleTask" "lets only one copy of the game run (singleTask)"
}
part_driver() {
game_on_device
echo "== 6. DRIVER=system runs on the phone's own driver"
out=$(DRIVER=system FAKE_LOG=$work/log-system.txt run --no-push)
refuse "$out" "$broken"
expect "$out" "PASS  ff13.cfg names the system driver"
expect "$out" "PASS  the game draws on the phone's own driver"
expect "$out" "ALL PASSED"
[[ "$(grep -c '^XRC_VK_DRIVER=' "$cfg")" == 1 ]] || { echo "FAIL  ff13.cfg names more than one driver"; failed=1; }

echo "== 7. a run on the wrong driver fails"
out=$(FAKE_LOG=$work/log-system.txt run --no-push)
expect "$out" "FAIL  the hook served Turnip's files from the Bundle"
expect "$out" "FAIL  Turnip loaded as the Vulkan driver"
expect "$out" "FAIL  the game draws on Turnip"
out=$(DRIVER=system run --no-push)
expect "$out" "FAIL  the game draws on the phone's own driver"
expect "$out" "SOME CHECKS FAILED"
}
icon="the App's icon goes back to the running game, no second copy"
other="opening the App another way (a game frontend) goes back to it too"
part_copy() {
game_on_device
echo "== 8. a second copy of the game fails"
out=$(FAKE_NOT_SINGLE_TASK=copy run --no-push)
expect "$out" "PASS  $icon"
expect "$out" "      (2 copies of the game Activity)"
expect "$out" "FAIL  $other"
refuse "$out" "$broken"
}
part_replaced() {
game_on_device
echo "== 8. a game whose process was replaced fails"
out=$(FAKE_NOT_SINGLE_TASK=replace run --no-push)
expect "$out" "      (the game's process changed)"
expect "$out" "FAIL  $other"
refuse "$out" "$broken"
}
part_opening() {
game_on_device
echo "== 8. a Home that didn't leave the game fails, and so does an App that starts the game by itself"
out=$(FAKE_HOME_IGNORED=1 run --no-push)
expect "$out" "      (Home didn't take the game out of the front, so this shows nothing)"
expect "$out" "FAIL  $icon"
refuse "$out" "$broken"
out=$(FAKE_AUTOSTART=1 run --no-push)
expect "$out" "FAIL  opening the App starts no game by itself"
}
refused_check="Android's rules refuse the game nothing it needs (SELinux)"
part_refused_turnip() {
game_on_device
echo "== 9. what Android refuses the game, on Turnip"
out=$(run --no-push)
expect "$out" "      (no refusal logged: a permissive device logs the same one only once for a while, so this may hide one)"
expect "$out" "ALL PASSED"
out=$(FAKE_REFUSED=adbd_prop run --no-push)
expect "$out" "      (refused: { open } adbd_prop by pool-3-thread-1)"
expect "$out" "FAIL  $refused_check"
refuse "$out" "$broken"
out=$(FAKE_REFUSED=vendor_default_prop run --no-push)
expect "$out" "      (refused, and accepted: { open } vendor_default_prop by pool-3-thread-1)"
expect "$out" "ALL PASSED"
}
part_refused_system() {
game_on_device
echo "== 9. what Android refuses the game, on the phone's own driver"
export DRIVER=system FAKE_LOG=$work/log-system.txt
expect "$(FAKE_REFUSED=adbd_prop run --no-push)" "ALL PASSED"
expect "$(FAKE_REFUSED=adbd_prop FAKE_REFUSED_TO=write run --no-push)" "FAIL  $refused_check"
expect "$(FAKE_REFUSED=app_data_file run --no-push)" "FAIL  $refused_check"
}
part_device() {
game_on_device
echo "== 10. another device"
before=$(find "$FAKE_ROOT" | sort)
out=$(FAKE_MODEL="Pixel 9" run --no-push)
expect "$out" "adb shell refused: Pixel 9 is neither the Nova nor the Thor Max. Ask the owner first, then set DEVICE_OK=1"
refuse "$out" "PASSED|$broken"
[[ "$(find "$FAKE_ROOT" | sort)" == "$before" ]] || { echo "FAIL  something was changed on it"; failed=1; }
expect "$(FAKE_MODEL="Pixel 9" DEVICE_OK=1 run --no-push)" "ALL PASSED"
expect "$(FAKE_MODEL="AYN Thor" run --no-push)" "ALL PASSED" # (the Thor Max, by the name it gives itself)
echo "== 13. a game that runs"
before=$(cat "$FAKE_ROOT/game.running")
out=$(GAME_RUNS=1 run --no-push)
expect "$out" "not installed: a game is running there, or the device doesn't answer"
refuse "$out" "PASSED|$broken"
[[ "$(cat "$FAKE_ROOT/game.running" 2> /dev/null)" == "$before" ]] || { echo "FAIL  the game that ran doesn't any more"; failed=1; }
echo "== 14. what may be the owner's"
local command app=/sdcard/Android/data/io.whiterecomp.android/files run="run-as io.whiterecomp.android"
on_the_device() { (. device-checks/adb.sh; adb shell "$1") 2>&1 | grep -o '^adb refused' || echo let through; }
for command in "pm uninstall x" "rm -rf $app" "cd $app && rm -r 'cdrive'" "rm -f -R /data/local/tmp/*" "rm -rf /data/local/tmp/a /sdcard/b" \
	"rm -rf /data/local/tmp/../x" "$run sh -c 'rm -rf files'" "find $app -exec rm -r {} +"; do
	expect "$command: $(on_the_device "$command")" "$command: adb refused"
done
expect "$( (. device-checks/adb.sh; adb uninstall io.whiterecomp.android.test) 2>&1)" "adb refused: uninstall. That may be the owner's: ask, then set DELETE_OK=1"
[[ -d "$FAKE_ROOT$app" ]] || { echo "FAIL  the App's folder is gone"; failed=1; }
for command in "mkdir -p /data/local/tmp/a; rm -rf /data/local/tmp/a 2> /dev/null" "rm -f $app/none" "$run sh -c 'cd files && rm -rf build/obj'"; do
	expect "$command: $(on_the_device "$command")" "$command: let through"
done
expect "$(DELETE_OK=1 on_the_device "rm -rf /sdcard/none")" "let through"
}
part_sync() {
game_on_device
echo "== 12. the automatic Sync"
record=$FAKE_ROOT/appdata/files/save-sync.txt
mkdir -p "${record%/*}"
printf 'account=made-up\non=1\n' > "$record"
out=$(run --no-push)
expect "$out" "refused: the App's automatic Sync here: on. Opening the App reaches the owner's real Steam Cloud with it. Use the test App (-PtestApp), or ask the owner first, then set SYNC_OK=1"
refuse "$out" "ALL PASSED|$broken"
expect "$(SYNC_OK=1 run --no-push)" "ALL PASSED"
printf 'account=made-up\nof.another.on=1\n' > "$record" # (another account's, which isn't signed in)
expect "$(run --no-push)" "ALL PASSED"
save=$FAKE_ROOT/sdcard/Android/data/io.whiterecomp.android/files/cdrive/ff13-00.dat
mkdir -p "${save%/*}"
echo one > "$save"
state() { device-checks/saves-state.sh "$1" "$work/state" 2>&1 | tr -d '\r' || true; }
expect "$(state take)" "automatic Sync: off"
expect "$(state take)" "$work/state is there already: compare with it, or name a new one"
expect "$(state compare)" "as it was"
echo two > "$save"
expect "$(state compare)" "not as it was (< before, > now)"
}
part_screens() {
game_on_device
echo "== 11. a second screen"
sent=$FAKE_ROOT/screens.txt
expect "$(run --no-push)" "ALL PASSED"
[[ ! -e "$sent" ]] || { echo "FAIL  one screen, but sent home: $(cat "$sent")"; failed=1; }
expect "$(FAKE_SECOND_SCREEN=4 run --no-push)" "ALL PASSED"
expect "$(sort -u "$sent" 2> /dev/null)" "start --display 4 -a android.intent.action.MAIN -c android.intent.category.SECONDARY_HOME"
}

"part_${1#--}"
test_result
