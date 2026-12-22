#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Seam 2 for the Toolchain kit inside the App (ticket 06): the App's own ":build" process compiles and links with the
# kit from the App's private folder, where Android refuses to start a program file. adb only puts there what the App will
# one day download, starts each step and reads its log: everything else is done by the App (KitCheckService, in the debug
# APK only). Run from the PC, with the App closed.
#   1. installs the debug APK, and fetches the pinned Upstream asset and the Toolchain kit, as on-device-build.sh does
#   2. records what Android gives the ":build" process as a foreground service with the App out of sight: its SELinux
#      domain (an app's, not adb shell's) and the CPU cores it may use
#   3. the App unpacks the Bundle and the kit into its private folder
#   4. the App runs game_build.sh, every program of the kit through Android's loader, /system/bin/linker64: one translated
#      page and one Runtime source to objects, and a test shared library linked from them
#   5. checks that Android's rules allow this, and not just that it ran. A handheld may ship with SELinux permissive
#      (the Nova does): Android then only logs what it would refuse, and everything runs. So the check reads the device's
#      policy for the two rules the loader needs, reads the log for refusals during step 4 (EXPECTED below names the ones looked at and harmless), and
#      then has the App start the kit's Clang directly, which must be refused, or logged as such. That comes last: a
#      permissive device logs the same refusal once, so an earlier one would hide step 4's
#   6. with --full, the App Builds the whole game, for its time and memory as a Player gets them. The game library
#      that makes isn't started, and the App's own is left alone. Prints the record: times, jobs, peak memory
#   7. deletes the App's test folder and the pushed files (--keep: leaves them for a next run)
# Prints PASS or FAIL per check; exits non-zero when any check fails.
#
#   device-checks/in-app-build.sh [--full] [--keep]     (from whiterecomp-android/; ANDROID_SERIAL and ADB: see adb.sh)
# Env: JOBS (default: game_build.sh's own rule), OPT, CPU and PGO as game_build.sh's; CACHE, KIT and ASSET as
# on-device-build.sh's; APK (default: the debug APK, built by Gradle first); POLL, the seconds between looks at a
# running step (default 2). device-checks/test/in-app-build-test.sh runs this script against a fake device.
# Needs JAVA_HOME (JDK 17), ANDROID_HOME, gh and adb, less what APK, ASSET and KIT stand in for.
set -euo pipefail
KIT=${KIT:+$(realpath "$KIT")} ASSET=${ASSET:+$(realpath "$ASSET")}
cd "$(dirname "$0")/.."
. device-checks/adb.sh # (adb, contains, check, check_result, push_changed, arm64_library, asset_download, kit_download, ...)
CACHE=${CACHE:-${TMPDIR:-/tmp}/whiterecomp-device-build}
INBOX=/sdcard/Android/data/$PKG/files/kit-check
# What the App is refused during a Build and doesn't need, by SELinux type: two folders Android's loader looks at as it
# starts any program (/data/local/tests, /postinstall), and the battery's temperature, which game_build.sh samples
EXPECTED='shell_test_data_file|postinstall_mnt_dir|vendor_sysfs_battery_supply'
full=0 keep=0
while [[ $# -gt 0 ]]; do
	case $1 in
		--full) full=1 ;;
		--keep) keep=1 ;;
		*) echo "usage: device-checks/in-app-build.sh [--full] [--keep]"; exit 2 ;;
	esac
	shift
done
log_value() { sed -n "s/^@$2 //p" <<<"$1" | tail -1; } # log_value LOG KEY: the rest of the last "@KEY ..." line

step() { # step NAME [ENV]: has the App do NAME and waits for it; its log goes to $log, its exit status to $status
	local start=$SECONDS next=60
	adb shell "rm -f $INBOX/$1.exit $INBOX/$1.log"
	adb shell "am start-foreground-service -n $PKG/.KitCheckService --es do $1 --es env '${2:-}'" > /dev/null
	while :; do
		status=$(adb shell "cat $INBOX/$1.exit 2> /dev/null" | tr -d '\r' || true)
		[[ -z "$status" ]] || break
		# (a service Android refused or killed never writes one. Asked twice, as the process takes a moment to start)
		if ! adb shell pidof "$PKG:build" > /dev/null && sleep 2 && adb get-state > /dev/null 2>&1 \
			&& ! adb shell "pidof $PKG:build || ls $INBOX/$1.exit" > /dev/null 2>&1; then
			status="none: the :build process is gone"; break
		fi
		if [[ $((SECONDS - start)) -ge $next ]]; then echo "      $((next / 60)) min"; next=$((next + 60)); fi
		sleep "${POLL:-2}"
	done
	log=$(adb shell "cat $INBOX/$1.log 2> /dev/null" | tr -d '\r' || true)
}

main() {
	echo "== the inputs, on the PC ($CACHE)"
	mkdir -p "$CACHE"
	asset=${ASSET:-$(asset_download "$CACHE")}
	check "the pinned Upstream asset is there (${asset##*/})" test -f "$asset"
	kit=${KIT:-$(kit_download "$CACHE")}
	check "the Toolchain kit matches its SHA-256 (${kit##*/})" kit_matches "$kit"
	[[ -n "${APK:-}" ]] || { ./gradlew -q :app:assembleDebug; APK=app/build/outputs/apk/debug/app-debug.apk; }
	[[ $failed == 0 ]] || check_result

	# (an install ends the running App, and a Build over adb shell would share the cores with this one)
	if adb shell pidof "$PKG:game" "$PKG:build" > /dev/null; then echo "the App's game or Build is running: close it first"; exit 1; fi
	if adb shell "pgrep -f '[g]ame_build.sh'" > /dev/null; then echo "on-device-build.sh's Build is running: wait for it"; exit 1; fi
	# (Android keeps the idle process of a service that ended; and a run cut short here must not leave the App Building)
	trap 'adb shell am force-stop "$PKG"' EXIT
	echo "== the :build process"
	adb install -r "$(host_path "$APK")" > /dev/null
	step facts # (its first start also has Android make INBOX, owned by the App)
	facts=$log
	indent <<<"$log"
	check "the App's service runs in its :build process, for an app targeting API 29 or newer" \
		eval 'read -r target process <<<"$(log_value "$facts" process)" && [[ "$process" == "$PKG:build" && "$target" -ge 29 ]]'
	check "in an app's SELinux domain, not adb shell's" contains "$(log_value "$facts" domain)" ":untrusted_app"
	[[ $failed == 0 ]] || check_result

	echo "== the App unpacks the Bundle and the kit"
	push_changed "$asset" "$INBOX/${asset##*/}"
	push_changed "$kit" "$INBOX/kit.zip"
	adb shell "rm -f $INBOX/*.c" # (a hook deleted here goes there too)
	adb push device-checks/game_build.sh game-hooks/*.c "$INBOX/" > /dev/null
	step unpack
	unpacked=$log
	indent <<<"$log"
	check "the App unpacks both into its private folder" test "$status" == 0

	settings="" # (only what was set here, so game_build.sh's own defaults stand)
	for name in JOBS OPT CPU PGO; do [[ -z "${!name:-}" ]] || settings+=" $name=${!name}"; done
	in_app() { adb shell "run-as $PKG sh -c 'cd files/kit-check && $1'" | tr -d '\r'; } # in_app <command line>: in the test folder
	check_build() { # check_build UNITS WHAT: the build step just run compiled UNITS units, none skipped, and linked a library
		grep -v '^  probe:' <<<"$log" | indent
		check "the App's Build of $2 succeeds" test "$status" == 0
		check "it compiled $2" test "$(log_value "$log" units)" == "$1 todo $1 skipped 0" -a "$1" -gt 0
		check "the library it linked is an ARM64 shared library" arm64_library "$(in_app "readelf -h obj/libmain.so" || true)"
	}
	if [[ $failed == 0 ]]; then
		echo "== the App compiles a page and a Runtime source, and links a test library"
		page=$(in_app "ls -S bundle/gen/src | grep ^page_ | head -1") # (the largest)
		adb logcat -c
		step build "$settings ONLY=/(${page%.c}|xrc_rt)\\.c"
		device_log=$(adb logcat -d | tr -d '\r') || device_log=""
		denied=$(grep 'avc: *denied' <<<"$device_log" | grep "app=$PKG" || true)
		check_build 2 "one page (${page:-none}) and one Runtime source"

		echo "== Android's rules allow it"
		policy=$(adb shell "cat /system/etc/selinux/plat_sepolicy.cil" | grep '^(allow untrusted_app_all ' || true)
		check "the device's policy lets an app start the loader" \
			grep -q '^(allow untrusted_app_all system_linker_exec (file (.*execute_no_trans' <<<"$policy"
		check "and lets it load code from its own storage" grep -q '^(allow untrusted_app_all app_data_file (file (.*map execute ' <<<"$policy"
		check "the device's log could be read" test -n "$device_log"
		only_expected() { ! grep . <<<"$denied" | grep -vE "tcontext=[^ ]*:($EXPECTED):"; } # (shows the others)
		check "nothing the Build needs was refused" only_expected
		adb logcat -c
		step direct
		indent <<<"$log"
		refused_directly() { # by an error, or in the log of a permissive device
			[[ "$(log_value "$log" direct)" == "refused: "*"error=13, Permission denied"* ]] && { echo "      (SELinux enforcing)"; return; }
			adb logcat -d | tr -d '\r' | grep "app=$PKG" | grep 'avc: *denied *{ execute_no_trans } .*/kit/bin/clang.* permissive=1' > /dev/null \
				&& echo "      (SELinux permissive: logged as refused, and run)"
		}
		check "Android's policy refuses to start the kit's Clang directly" refused_directly
	fi
	if [[ $failed == 0 && $full == 1 ]]; then
		echo "== the App Builds the whole game"
		sources=$(in_app "ls bundle/gen/src/*.c bundle/gen/xrc_table.c bundle/gen/match/*.c bundle/runtime/*.c bundle/gen/src/overrides/*.c hooks/*.c bundle/cross/android_arm64/sysroot/glue/*.c | wc -l" | tr -d ' ')
		step build "$settings"
		check_build "$sources" "the whole game, each of its $sources sources"
		stamp=$(date +%Y%m%d-%H%M%S)
		printf '%s\n%s\n%s\n' "$facts" "$unpacked" "$log" > "$CACHE/in-app-$stamp.log"
		adb exec-out "run-as $PKG cat files/kit-check/obj/samples.txt" > "$CACHE/in-app-samples-$stamp.txt"
		echo "== the record"
		{
			echo "process:  cores $(log_value "$facts" cpus), cpuset $(log_value "$facts" cpuset)"
			echo "unpacked: Bundle $(log_value "$unpacked" bundle); kit $(log_value "$unpacked" kit)"
			echo "units:    $(log_value "$log" units)"
			echo "jobs:     $(log_value "$log" jobs)"
			echo "time:     $(phase_times <<<"$log")"
			echo "peak:     $(log_value "$log" peak)"
			echo "library:  $(in_app "sha256sum obj/libmain.so" | cut -d' ' -f1), $(in_app "stat -c %s obj/libmain.so") bytes"
			echo "kept:     $CACHE/in-app-$stamp.log, $CACHE/in-app-samples-$stamp.txt"
		} | indent
	fi

	if [[ $keep == 0 ]]; then
		step clean
		cleaned=$status
		adb shell "rm -rf $INBOX"
		folder_gone() { # (an ls that fails shows nothing gone)
			local left
			[[ "$cleaned" == 0 ]] && left=$(adb shell "run-as $PKG ls files" | tr -d '\r') && ! grep -x kit-check <<<"$left"
		}
		check "the App's test folder is deleted" folder_gone
	fi
	check_result
}
main "$@"; exit
