#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Seam 2 for the App's own Build (tickets 06 and 19): started from the Builds page as a Player does, run by BuildService in the App's
# ":build" process with the Toolchain kit from the App's private folder, where Android refuses to start a program file. Run
# from the PC, with the App closed. It needs no game files.
#   1. installs the debug APK and puts the App's own game library aside. What a Build needs, setup's Prepare step fetches first where it
#      isn't there yet (111 MB from GitHub)
#   2. puts the App's own objects aside and works on a copy (184 MB) without those of the largest page and of one Runtime source, and has the
#      App Build: those two compiled, the whole game linked. Where the device has no objects yet, and with --full, which copies none, every
#      file is compiled: then it is the record of a Player's Build, its time and memory
#   3. checks that the ":build" process runs in an app's SELinux domain, that the Build is done and in the history, and that its library
#      is an ARM64 one, in its place with the record beside it
#   4. checks that Android's rules allow this, and not just that it ran. A handheld may ship with SELinux permissive
#      (the Nova does): Android then only logs what it would refuse, and everything runs. So the check says which it is, reads the device's
#      policy for the two rules the loader needs, and the log for refusals during the Build (EXPECTED below names the ones looked at and
#      harmless)
#   5. puts the library and the objects back, and deletes what Prepare fetched where nothing was there before. The history keeps the Build
# Prints PASS or FAIL per check; exits non-zero when any check fails.
#
#   device-checks/in-app-build.sh [--full]     (from whiterecomp-android/; ANDROID_SERIAL and ADB: see adb.sh)
# Env: CACHE (default ${TMPDIR:-/tmp}/whiterecomp-device-build) keeps the log of a --full Build. Needs JAVA_HOME (JDK 17), ANDROID_HOME and adb.
set -euo pipefail
cd "$(dirname "$0")/.."
. device-checks/adb.sh # (adb, contains, check, need, check_result, arm64_library, library_aside, only_expected_refusals, ...)
CACHE=${CACHE:-${TMPDIR:-/tmp}/whiterecomp-device-build}
# What the App is refused during a Build and doesn't need, by SELinux type: two folders Android's loader looks at as it
# starts any program (/data/local/tests, /postinstall)
EXPECTED='shell_test_data_file|postinstall_mnt_dir'
full=0
case ${1:-} in
	"") ;;
	--full) full=1 ;;
	*) echo "usage: device-checks/in-app-build.sh [--full]"; exit 2 ;;
esac
in_app() { adb shell "run-as $PKG sh -c 'cd files && $1'" | tr -d '\r'; } # in_app <command line>: in the App's private folder
had_build=there

OBJ=build-obj.aside # (beside the Build's folder, whose own steps never see it)
objects_aside() { # the App's own objects (minutes of Building) out of the way, until objects_back. Kept if a run cut short had put them aside already
	in_app "test -e $OBJ || test ! -d build/obj || mv build/obj $OBJ"
}
objects_back() { # puts them back, over the check's own; does nothing when none were put aside
	in_app "test ! -e $OBJ || { rm -rf build/obj && mv $OBJ build/obj; }"
}
put_back() {
	adb shell am force-stop "$PKG" || true
	[[ "$had_build" == there ]] || in_app "rm -rf build" || true # (this check's own)
	library_back && last_game_back && objects_back || echo "NOT PUT BACK: the App's library, its objects or the last game's marks are still aside; run this script again with the device connected"
}
selinux() { # whether the device enforces its rules, by its own log of the refusals (the Nova doesn't let adb shell run getenforce)
	local log
	log=$(adb logcat -d -b events | tr -d '\r' | grep 'avc: *denied' | grep "app=$PKG" || true)
	if contains "$log" "permissive=0"; then echo "SELinux enforcing"
	elif contains "$log" "permissive=1"; then echo "SELinux permissive"
	else echo "nothing was refused, so the log doesn't say whether SELinux enforces its rules"; fi
}
press_build() { # whichever the page has: it goes by how the last Build ended
	local name
	screen_has "Now" || return 1 # (the page is up)
	for name in "Build again" "Build" "Continue the Build" "Try again"; do
		if read_screen && contains "$SCREEN" "content-desc=\"$name\""; then press "$name"; return; fi
	done
	echo "      (no Build can be begun from the page)"
	return 1
}

# (the run is one function, read whole before it starts, and the call ends the file with exit on its line: an
# edit to this file during a run can't change what the running copy does next)
main() {
	local sources todo started process policy page ended log peak=0 rss
	./gradlew -q :app:assembleDebug
	if game_process_up; then echo "the game is running on the device: close it first"; exit 1; fi
	adb install -r app/build/outputs/apk/debug/app-debug.apk > /dev/null
	had_build=$(in_app "if test -e build; then echo there; else echo none; fi")
	trap put_back EXIT
	library_aside; last_game_aside; objects_aside
	in_app "rm -rf build/obj" # (what a run cut short left of its own)
	if [[ $full == 0 ]]; then in_app "test ! -e $OBJ || cp -pr $OBJ build/obj"; fi # (with their times, which the Build goes by)
	page=$(in_app "ls -S build/bundle/gen/src 2> /dev/null | grep ^page_ | head -1") # (the largest)
	in_app "rm -f build/obj/${page%.c}.o build/obj/rt_xrc_rt.o"
	todo=$(in_app "ls build/obj 2> /dev/null | grep -c [.]o\$ || true")

	echo "== the App Builds, from its Builds page"
	open_app
	need "Builds can be pressed" press "Builds"
	clear_log
	need "and a Build begun" press_build
	need "it begins, after what it needs was fetched where that wasn't there" wait_for_log "the Build begins" 240
	started=$SECONDS
	process=$(adb shell "ps -A -Z -o LABEL,NAME" | tr -d '\r' | grep "$PKG:build" || true)
	check "in the :build process, in an app's SELinux domain and not adb shell's" contains "$process" "u:r:untrusted_app"
	while ! log_has "the Build ended"; do
		[[ $((SECONDS - started)) -lt 1800 ]] || break
		rss=$(adb shell "ps -A -o RSS,NAME" | awk '$2 == "linker64" { sum += $1 } END { print int(sum / 1024) }')
		[[ "$rss" -le "$peak" ]] || peak=$rss
		sleep 2
	done
	ended=$(adb logcat -d -s WhiteRecomp:I | tr -d '\r' | sed -n 's/.*the Build ended: //p' | tail -1)
	log=$(in_app 'cat "$(ls -t builds/*.log | head -1)"')
	need "it is done ($ended)" contains "$ended" "DONE, "
	sources=$(in_app "ls build/bundle/gen/src/*.c build/bundle/gen/xrc_table.c build/bundle/gen/match/*.c build/bundle/runtime/*.c build/bundle/gen/src/overrides/*.c build/hooks/*.c build/bundle/cross/android_arm64/sysroot/glue/*.c | wc -l" | tr -d ' ')
	if [[ "$todo" -gt 1 ]]; then sources="2 of $sources"; else sources="$sources of $sources"; fi # (pgo_probe.o is always there)
	check "it compiled $sources files" contains "$ended" "DONE, $sources files compiled"
	check "the game library in its place is an ARM64 shared library" arm64_library "$(in_app "readelf -h game/libmain.so" || true)"
	check "with its record beside it" contains "$(in_app "cat game/build-record.txt")" "upstream=v"

	echo "== Android's rules allow it"
	echo "      ($(selinux))"
	check "nothing the Build needs was refused" only_expected_refusals "$EXPECTED"
	policy=$(adb shell "cat /system/etc/selinux/plat_sepolicy.cil" | grep '^(allow untrusted_app_all ' || true)
	check "the device's policy lets an app start the loader" \
		grep -q '^(allow untrusted_app_all system_linker_exec (file (.*execute_no_trans' <<<"$policy"
	check "and lets it load code from its own storage" grep -q '^(allow untrusted_app_all app_data_file (file (.*map execute ' <<<"$policy"

	if [[ $full == 1 ]]; then
		mkdir -p "$CACHE"
		printf '%s\n' "$log" > "$CACHE/in-app-build.log"
		echo "== the record"
		{ head -3 <<<"$log"; tail -1 <<<"$log"; echo "the compilers' memory, at most: $peak MB"; echo "kept: $(host_path "$CACHE/in-app-build.log")"; } | indent
	fi
	check "no crash logged" no_crash_logged
	check_result
}
main "$@"; exit
