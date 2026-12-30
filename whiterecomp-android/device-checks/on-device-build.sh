#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Seam 2 for the on-device Build (ticket 04): FINAL FANTASY XIII Built on a connected handheld, through adb shell, in
# /data/local/tmp/whiterecomp-build (where adb shell may start programs; the App, which may not, goes through Android's
# loader: in-app-build.sh). Run from the PC; it leaves the game library on the device, at obj/libmain.so in that folder.
#   1. checks that game_build.sh's flags hold every flag Upstream's Odin sources give an Android Build
#      (launcher_src/options.odin, build_game.odin, deps.odin, cross.odin): a changed Upstream line fails here first. The App's own
#      Build passes the same ones: the core's BuildPlannerTest compares them with that script's
#   2. fetches the pinned Upstream release asset with the PC command (its SHA-256 checked) and the Toolchain kit from
#      the fork's release (its .sha256 checked), into CACHE on the PC
#   3. converts the PC command (pc/) to Android bytecode with the SDK's d8, and pushes it with the asset, the kit,
#      game_build.sh and the fork's C files the Build links in (game-hooks/). The device unpacks the Bundle itself, running the same command with app_process: its storage is
#      case-sensitive, so the sysroot's header names that differ only by case all stay (a Windows unpack loses 8).
#      Then it checks that the Runtime there makes no AssetManager call the Turnip hook doesn't know, and still hands every
#      frame to the function the Dock's hook counts them in
#   4. runs game_build.sh there, detached, so a dropped wireless adb connection doesn't stop it, and follows it. With
#      --interrupt SECONDS it first kills a Build that many seconds in, then runs it again: the rerun must skip the
#      objects the first one finished
#   5. checks the game library: an AArch64 shared library exporting ANativeActivity_onCreate, needing Upstream's
#      libraries, with 16 KB-aligned segments; and that the Build used the Bundle's PGO profile
#   6. checks two platform rows of docs/android-constraints.md: the App's private folder keeps two names that differ
#      only by case (run-as, so the debug App must be installed: loader-check.sh), shared storage doesn't, and the Java
#      heap growth limit is above the unpack's largest LZMA dictionary
#   7. prints the record: Build time per phase, parallel jobs, peak RAM, peak temperatures, the cooling settings; the
#      full log and the 2 s samples are kept in CACHE
# Prints PASS or FAIL per check; exits non-zero when any check fails.
#
#   device-checks/on-device-build.sh [--clean] [--interrupt SECONDS]   (from whiterecomp-android/)
#   device-checks/on-device-build.sh --hooks                            (after a change in game-hooks/ or game_build.sh, in about 10
#                                                                        seconds: only those are pushed, Built with the objects of the last
#                                                                        Build, and the library put into the App. The library before it
#                                                                        stays in the folder as before.so, for frames-check.sh, until
#                                                                        --keep replaces it)
#   device-checks/on-device-build.sh --keep                             (the library as it is Built now becomes before.so)
#   device-checks/on-device-build.sh --flags-only                       (step 1 alone: scripts/check.sh runs it, so an
#                                                                        Upstream sync that changes a flag fails there)
# --clean deletes the objects first (a full Build). CACHE (default ${TMPDIR:-/tmp}/whiterecomp-device-build) keeps the
# downloads between runs; KIT names a kit zip to use instead of the release's (its .sha256 beside it), ASSET an
# Upstream asset instead of the PC command's fetch (its SHA-256 is then the caller's), PC_DEX the converted PC command
# instead of Gradle and d8; POLL is the seconds between looks at a running Build (default 10); OPT, CPU, PGO and JOBS
# pass through to game_build.sh. device-checks/test/on-device-build-test.sh runs this script against a fake device.
# Needs JAVA_HOME (JDK 17), ANDROID_HOME (for d8), gh, and adb (adb.sh), less what ASSET, KIT and PC_DEX stand in for.
set -euo pipefail
# (before the cd below: paths relative to where the script was started)
KIT=${KIT:+$(realpath "$KIT")} ASSET=${ASSET:+$(realpath "$ASSET")} PC_DEX=${PC_DEX:+$(realpath "$PC_DEX")}
cd "$(dirname "$0")/.."
. device-checks/adb.sh # (adb, contains, check, check_result, host_path, push_changed, arm64_library, asset_download, kit_download, kit_matches: the shared helpers)
DIR=/data/local/tmp/whiterecomp-build
CACHE=${CACHE:-${TMPDIR:-/tmp}/whiterecomp-device-build}
ODIN_SRC=../launcher_src
clean=0 interrupt=0 flags_only=0 only=""
while [[ $# -gt 0 ]]; do
	case $1 in
		--clean) clean=1 ;;
		--interrupt) interrupt=${2:?--interrupt needs SECONDS}; shift ;;
		--flags-only) flags_only=1 ;;
		--hooks | --keep) only=$1 ;;
		*) echo "usage: device-checks/on-device-build.sh [--clean] [--interrupt SECONDS] | --hooks | --keep | --flags-only"; exit 2 ;;
	esac
	shift
done
dev() { adb shell "cd $DIR && $1" | tr -d '\r'; } # dev <command line>: run in the build folder
objects() { dev "ls obj/*.o 2> /dev/null | grep -vc pgo_probe || true"; } # how many units' objects it holds
log_value() { sed -n "s/^@$2 //p" "$1" | tail -1; } # log_value LOG KEY: the rest of the last "@KEY ..." line

no_build_running() { # (it would race this one's objects)
	[[ -z "$(dev "pgrep -f '[g]ame_build.sh' || true")" ]] && return 0
	echo "a Build is already running in $DIR: wait for it, or stop it (adb shell pkill -f '[g]ame_build.sh')"
	return 1
}
push_hooks() { # game_build.sh and the fork's C files; a hook deleted here goes there too
	adb push device-checks/game_build.sh "$DIR/" > /dev/null
	adb shell "rm -rf $DIR/hooks && mkdir $DIR/hooks"
	adb push game-hooks/*.c "$DIR/hooks/" > /dev/null
}
hooks_only() {
	local built out
	built=$(on_device "$DIR/obj/libmain.so")
	[[ "$built" == there ]] || { echo "no Build in $DIR yet: run device-checks/on-device-build.sh first"; exit 1; }
	no_build_running || exit 1
	if [[ $only == --keep ]]; then
		need "the library as it is now is kept as before.so" dev "cp obj/libmain.so before.so"
		return
	fi
	no_game_running || { echo "the game is running on the device: close it first"; exit 1; }
	push_hooks
	dev "test -e before.so || cp obj/libmain.so before.so"
	out=$(dev "OPT=${OPT:-} CPU=${CPU:-} PGO=${PGO:-} JOBS=${JOBS:-} sh game_build.sh $DIR 2>&1; echo \"exit \$?\"")
	grep -v '^  probe:' <<<"$out" | indent
	need "the Build succeeds" test "$(tail -1 <<<"$out")" == "exit 0"
	check "the library is in the App's private folder" library_into_app
}

# (the run is one function, read whole before it starts, and the call ends the file with exit on its line: an
# edit to this file during a run can't change what the running copy does next)
main() {
	[[ -z "$only" ]] || { hooks_only; check_result; exit 0; }
	echo "== the flags match Upstream's Odin sources"
	# odin_flags FILE ANCHOR [LINES]: the quoted words on the line holding ANCHOR (and the LINES after it), less the
	# formats Upstream fills in (-O%d, -mcpu=%s, --ld-path=%s): what an Android Build of Upstream's passes literally
	odin_flags() {
		local found
		# (a moved anchor: one space-free word that names it, so it survives the word-splitting below)
		found=$(grep -F -A "${3:-0}" -- "$2" "$ODIN_SRC/$1") || { echo "MISSING-ANCHOR:$1:${2// /_}"; return; }
		grep -o '"[^"]*"' <<<"$found" | tr -d '"' | grep -v '%' || true
	}
	dashed() { grep '^-' || true; } # (the flags of a line whose other words are path parts: pjoin({src, "vulkan", ...}))
	flags=$(sh device-checks/game_build.sh --print-flags)
	missing="" checked=0
	expect() { # expect SET FLAG...: every FLAG is a word of game_build.sh's SET flags
		local set f
		set=" $(sed -n "s/^$1 //p" <<<"$flags") "
		for f in "${@:2}"; do
			checked=$((checked + 1))
			[[ "$set" == *" $f "* ]] || missing+="$1: $f"$'\n'
		done
	}
	android_anchor='spec.cross != nil && spec.cross.android { 	// (a shared library'
	common=$(odin_flags options.odin 'append(&f, "-ffast-math"'; odin_flags options.odin 'append(&f, "-fno-reciprocal-math")'
		odin_flags options.odin 'append(&f, "-fsigned-zeros"'; odin_flags options.odin "$android_anchor" 1 | dashed)
	target="--target=$(grep -F -A2 'key = "android_arm64"' "$ODIN_SRC/cross.odin" | sed -n 's/.*triple = "\([^"]*\)".*/\1/p' || true)"
	wrap=$(sed -n 's/^ANDROID_APKFS_WRAP :: "\(.*\)"$/\1/p' "$ODIN_SRC/options.odin")
	builtins=$(grep -o 'libclang_rt\.builtins-aarch64-android\.a' "$ODIN_SRC/build_game.odin" | head -1 || true)
	# shellcheck disable=SC2046,SC2086 # (one flag a word: none holds a space)
	{
		for set in page match runtime glue; do expect $set "$target" $common; done
		expect page $(odin_flags options.odin 'append(&f, "-w", "-fno-strict-aliasing", "-fwrapv")') $(odin_flags options.odin 'append(&f, "-fno-addrsig")')
		expect match $(odin_flags options.odin 'append(&f, "-w", "-fno-strict-aliasing", "-fwrapv")')
		expect runtime $(odin_flags options.odin '"-DXRC_FRAME_LIMIT=60"') $(odin_flags options.odin 'append(&f, "-DXRC_NO_TOOLS")') \
			$(odin_flags options.odin 'append(&f, "-fno-addrsig")') $(odin_flags build_game.odin 'append(&rt_flags, "-DXRC_VULKAN"' | dashed) \
			$(odin_flags build_game.odin '"-include", pjoin({rt, "xrc_alloc.h"}' | dashed)
		expect glue $(odin_flags build_game.odin 'append(&glue_flags, "-fvisibility=default")')
		# (the builtins by the path game_build.sh --print-flags gives them: the Bundle's sysroot under /ROOT)
		expect link "$target" $(odin_flags options.odin 'append(&f, "-shared", "-fuse-ld=lld"' 1) "${wrap:-ANDROID_APKFS_WRAP?}" \
			$(odin_flags deps.odin 'CROSS_ANDROID_SYS_LIBS :=') "/ROOT/bundle/cross/android_arm64/sysroot/builtins/${builtins:-builtins?}"
	}
	# (link-time optimization, the App's option: off by default, so its flag is on neither line above)
	lto=$(grep -F 'lto_flag :: proc' "$ODIN_SRC/options.odin" | grep -o '"-flto=[a-z]*"' | head -1 | tr -d '"' || true)
	flags=$(LTO=1 sh device-checks/game_build.sh --print-flags)
	for set in page runtime link; do expect $set "${lto:-lto_flag?}"; done
	# (every flag the anchors gave, all at once: a missing anchor is reported among them)
	anchors=$(grep -o 'MISSING-ANCHOR:[^ ]*' <<<"$common$missing" | sort -u || true)
	missing=$(grep -v 'MISSING-ANCHOR' <<<"$missing" || true)
	check "game_build.sh passes each of the $checked flags Upstream's Odin sources give an Android Build" test -z "$missing$anchors"
	[[ -z "$missing$anchors" ]] || printf '%s\n' "$anchors" "$missing" | grep . | indent
	[[ $flags_only == 0 ]] || { check_result; exit 0; } # (scripts/check.sh: no device, no downloads)

	echo "== the inputs, on the PC ($CACHE)"
	mkdir -p "$CACHE"
	if [[ -n "${ASSET:-}" ]]; then
		asset=$ASSET
		check "the asset ASSET names is there (${asset##*/}; its SHA-256 is the caller's)" test -f "$asset"
	else
		asset=$(asset_download "$CACHE")
		check "the PC command fetched the pinned Upstream asset, its SHA-256 checked (${asset##*/})" test -f "$asset"
	fi
	kit=${KIT:-$(kit_download "$CACHE")}
	check "the Toolchain kit matches its SHA-256 (${kit##*/})" kit_matches "$kit"
	rm -f "$CACHE/pc-dex.zip"
	if [[ -n "${PC_DEX:-}" ]]; then
		cp "$PC_DEX" "$CACHE/pc-dex.zip"
	else
		./gradlew -q :pc:installDist
		d8=$(ls "$ANDROID_HOME"/build-tools/*/d8{,.bat} 2> /dev/null | sort -V | tail -1 || true) # (d8.bat on Windows)
		[[ -n "$d8" ]] || { echo "no d8 under $ANDROID_HOME/build-tools: install a build-tools package"; exit 1; }
		"$d8" --release --min-api 29 --output "$(host_path "$CACHE/pc-dex.zip")" pc/build/install/pc/lib/*.jar
	fi
	check "the PC command converts to Android bytecode (d8)" test -s "$CACHE/pc-dex.zip"
	[[ $failed == 0 ]] || check_result

	echo "== push to $DIR"
	adb shell mkdir -p "$DIR/tmp"
	# (a Build still running there, from a run whose PC side died. The Build runs detached on purpose, run_build, so only
	# this guard keeps two apart)
	no_build_running || exit 1
	push_changed "$asset" "$DIR/${asset##*/}"
	push_changed "$kit" "$DIR/kit.zip"
	adb push "$(host_path "$CACHE/pc-dex.zip")" "$DIR/" > /dev/null
	push_hooks
	[[ $clean == 1 ]] && adb shell rm -rf "$DIR/obj" "$DIR/build.log" "$DIR/build.exit"

	echo "== the Bundle, unpacked on the device"
	unpacked=$(dev "CLASSPATH=$DIR/pc-dex.zip app_process -Djava.io.tmpdir=$DIR/tmp /system/bin io.whiterecomp.android.pc.UpstreamBundleCommand unpack ${asset##*/} bundle 2>&1" || true)
	printf '%s\n' "$unpacked" | indent
	check "the device unpacks the Bundle's Build parts" contains "$unpacked" "files written into $DIR/bundle"
	netfilter=bundle/cross/android_arm64/sysroot/usr/include/linux/netfilter
	check "both sysroot headers whose names differ only by case are kept" \
		contains "$(dev "ls $netfilter/xt_connmark.h $netfilter/xt_CONNMARK.h 2>&1")" "$netfilter/xt_CONNMARK.h"$'\n'"$netfilter/xt_connmark.h"
	# (a call the hook doesn't stand in for, given an asset the hook opened, would crash the game. The names are all of
	# the Bundle's C at v0.0.43: a new one fails here. AAsset_getLength is there for WhiteRecomp.cfg alone; using it on
	# Turnip's files too would not show here: docs/upstream-touchpoints.md, "Turnip hook")
	check "the Runtime makes no AssetManager call the Turnip hook doesn't know (game-hooks/turnip_assets.c)" test \
		"$(dev "grep -rohE '[A-Za-z0-9_]*AAsset[A-Za-z0-9_]*' bundle/runtime bundle/gen/src/overrides bundle/cross/android_arm64/sysroot/glue | grep _ | sort -u" | paste -sd' ')" \
		== "AAssetManager_open AAsset_close AAsset_getLength AAsset_getLength64 AAsset_read"
	# (gone altogether, it would fail the link; no longer called, or called from its own file, where --wrap doesn't reach, the
	# game would run and the Dock would lose its FPS and its Pause)
	check "the Runtime hands each frame to xrc_android_frame, from another file (game-hooks/frames.c, dock.c)" test \
		"$(dev "grep -lE '^void xrc_android_frame\(void\) \{' bundle/runtime/*.c; grep -lE '^[[:space:]]+xrc_android_frame\(\);' bundle/runtime/*.c" | paste -sd' ')" \
		== "bundle/runtime/xrc_android.c bundle/runtime/vk_d3d9.c"
	check "the device unpacks the kit" contains "$(dev "rm -rf $DIR/kit && unzip -q kit.zip -d kit && chmod 755 kit/bin/* && kit/bin/clang --version")" "clang version"

	echo "== the device before the Build"
	setting() { adb shell settings get system "$1" | tr -d '\r'; }
	before="model $(adb shell getprop ro.product.model | tr -d '\r'), Android $(adb shell getprop ro.build.version.release | tr -d '\r')"
	battery() { echo "battery $(dev "cat /sys/class/power_supply/battery/capacity")% $(dev "cat /sys/class/power_supply/battery/status")"; }
	before+=", $(battery)"
	before+=", fan_mode $(setting fan_mode), performance_mode $(setting performance_mode)"
	echo "      $before"

	# still_connected: adb still reaches the device; a wireless one that dropped (it did, once, mid-Build: the PC's adb
	# server restarted) is connected again by its address. The Build runs on regardless, detached (run_build)
	serial=$(adb get-serialno | tr -d '\r')
	still_connected() {
		adb get-state > /dev/null 2>&1 && return 0
		[[ "$serial" == *:* ]] && adb connect "$serial" > /dev/null 2>&1
		adb get-state > /dev/null 2>&1
	}
	# run_build LOG [SECONDS]: game_build.sh, detached on the device; followed until it ends (or killed SECONDS in)
	run_build() {
		# (the braces put only setsid in the background: "a && b && c &" backgrounds the whole list as a subshell that
		# holds adb's output open until the Build ends, so adb shell wouldn't return)
		adb shell "cd $DIR && rm -f build.exit && { setsid nohup sh -c 'OPT=${OPT:-} CPU=${CPU:-} PGO=${PGO:-} JOBS=${JOBS:-} sh game_build.sh $DIR > build.log 2>&1; echo \$? > build.exit' < /dev/null > /dev/null 2>&1 & }"
		local start=$SECONDS next=60
		while :; do
			sleep "${POLL:-10}"
			still_connected || { echo "      (adb lost the device; trying again)"; continue; }
			if [[ -n "${2:-}" && $((SECONDS - start)) -ge $2 ]]; then
				adb shell "pkill -f '[g]ame_build.sh'; pkill -x clang; pkill -x ld.lld" || true
				while adb shell "pgrep -f '[g]ame_build.sh'" > /dev/null; do sleep 1; done
				echo "      (killed $2 s in, with $(objects) objects built)"
				killed=1
				break
			fi
			[[ -n "$(dev "cat build.exit 2> /dev/null || true")" ]] && break
			if [[ $((SECONDS - start)) -ge $next ]]; then
				echo "      $((next / 60)) min: $(objects) objects"
				next=$((next + 60))
			fi
		done
		adb pull "$DIR/build.log" "$(host_path "$1")" > /dev/null
		grep -v '^  probe:' "$1" | indent
	}
	stamp=$(date +%Y%m%d-%H%M%S)
	killed=0
	if [[ $interrupt -gt 0 ]]; then
		echo "== the Build, killed $interrupt s in"
		run_build "$CACHE/build-$stamp-interrupted.log" "$interrupt"
		built_before=$(objects)
		echo "== the Build again"
	else
		echo "== the Build"
	fi
	log=$CACHE/build-$stamp.log
	run_build "$log"
	check "the Build succeeds" test "$(dev "cat build.exit 2> /dev/null || true")" == 0
	units=$(log_value "$log" units)
	if [[ $interrupt -gt 0 ]]; then
		# (a real interruption: the first Build was killed before it ended, and left work for the rerun: a Build that
		# finished before the kill, or a folder already holding every object, proves nothing)
		todo=$(awk '{ print $3 }' <<<"$units") skipped=$(awk '{ print $5 }' <<<"$units")
		check "the first Build was killed before it ended" test "$killed" == 1
		check "the rerun skips the $built_before objects the killed Build finished, and compiles the other $todo (skipped: $skipped)" \
			test "${skipped:-0}" -gt 0 -a "${skipped:-0}" -eq "$built_before" -a "${todo:-0}" -gt 0
	fi
	if [[ "${PGO:-1}" == 0 ]]; then
		echo "SKIP  the Bundle's PGO profile (PGO=0)"
	else
		check "the Build used the Bundle's PGO profile (the kit's Clang reads it)" eval '[[ "$(log_value "$log" pgo)" == "on "* ]]'
	fi

	echo "== the game library ($DIR/obj/libmain.so)"
	lib=obj/libmain.so
	check "it is an AArch64 shared library" arm64_library "$(dev "readelf -h $lib")"
	check "it exports ANativeActivity_onCreate" contains "$(dev "readelf -s $lib | grep ANativeActivity_onCreate | grep -v UND")" "GLOBAL"
	needed=$(dev "readelf -d $lib")
	for l in libandroid.so liblog.so libaaudio.so libmediandk.so libm.so libdl.so libc.so; do
		check "it needs $l" contains "$needed" "[$l]"
	done
	aligned_16k() { local l; l=$(dev "readelf -l $lib | grep LOAD || true"); [[ -n "$l" ]] && ! grep -v '0x4000$' <<<"$l" > /dev/null; }
	check "every LOAD segment is 16 KB-aligned" aligned_16k

	echo "== platform rows (docs/android-constraints.md)"
	heap=$(adb shell getprop dalvik.vm.heapgrowthlimit | tr -d '\r')
	check "the Java heap growth limit ($heap) is above the unpack's 69 MB dictionary" test "${heap%m}" -gt 69
	# case_names FOLDER [AS]: how many files FOLDER holds after two are made there whose names differ only by case (2: a
	# case-sensitive folder, 1: not), run as AS ("run-as <package>": the App's own user); both are deleted again
	case_names() {
		adb shell "${2:-} sh -c 'mkdir -p $1 && cd $1 && touch wr_case_a wr_case_A && ls wr_case_* | wc -l; rm -f wr_case_a wr_case_A'" | tr -d '\r '
	}
	if adb shell pm path "$PKG" > /dev/null 2>&1; then
		names=$(case_names files "run-as $PKG")
		check "the App's private folder keeps two names that differ only by case" test "$names" == 2
	else
		echo "SKIP  the App's private folder (the debug App isn't installed: run device-checks/loader-check.sh)"
	fi
	shared=$(case_names /sdcard/Download)
	check "shared storage doesn't (/sdcard/Download: $shared name)" test "$shared" == 1

	echo "== the record"
	adb pull "$DIR/obj/samples.txt" "$(host_path "$CACHE/samples-$stamp.txt")" > /dev/null
	{
		echo "device:   $before"
		echo "bundle:   $(sed -n 's/.* in \([0-9.]* s\)$/unpacked in \1/p' <<<"$unpacked")"
		echo "units:    $units"
		echo "jobs:     $(log_value "$log" jobs)"
		echo "time:     $(phase_times < "$log")"
		echo "peak:     $(log_value "$log" peak)"
		echo "library:  $(dev "stat -c %s $lib") bytes"
		echo "after:    $(battery)"
		echo "kept:     $log, $CACHE/samples-$stamp.txt"
	} | indent
	check_result
}
main "$@"; exit
