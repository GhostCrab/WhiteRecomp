#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Seam 2 for the device-built game in the App (ticket 05): FINAL FANTASY XIII, Built on the handheld by ticket 04's
# on-device-build.sh, started from the App's icon, and judged by the Runtime's own log (ff13.log in the App's folder).
#   1. the debug APK's manifest declares Vulkan 1.1 as required (read from the built APK with the SDK's aapt2)
#   2. builds and installs the debug APK, and opens it once: the Launcher makes the App's folder
#      (/sdcard/Android/data/io.whiterecomp.android/files, where the Runtime reads and writes everything)
#   3. pushes the game files from the PC's Steam install into that folder's "FINAL FANTASY XIII", files already there
#      skipped (adb push --sync): everything but white_data/movie whole; of the movies, the .wmp files named in
#      WHOLE_MOVIES whole (pushed when the device's copy isn't that size), the game's own 16-byte placeholders as they are, and every other .wmp as its first 4 KB
#      (Upstream's stand-in for a cutscene left out: docs/upstream-touchpoints.md, "Cutscene playback"). No MP4s. Then
#      checks the device's folder has as many files and bytes as that plan
#   4. copies the device-built game library from ticket 04's Build folder (BUILD) into the App's private folder
#      (files/game/libmain.so), through run-as, unless it is already the same bytes
#   5. writes the App folder's ff13.cfg (XRC_MOVIES=bink: the movies the plan keeps whole play from their .wmp, the
#      rest are skipped), deletes the last ff13.log, and opens the App the way its icon does
#   6. waits up to WAIT seconds for the Runtime's swap chain, then judges ff13.log: the App's own folder found, the
#      game executable loaded with its translated function count, a Vulkan swap chain, the .cfg taken from the App's
#      folder and not from an APK asset, the game process still up and no crash. Prints the lines a person records
#      (the Shared save folder, controllers, cutscenes) and saves a screenshot to CACHE
# The App, the game files and the library stay on the device. Prints PASS or FAIL per check; exits non-zero when
# any check fails.
#
#   device-checks/game-start-check.sh                  all of the above   (from whiterecomp-android/)
#   device-checks/game-start-check.sh --no-push        skips step 3 (the game files already there are checked)
#   device-checks/game-start-check.sh --judge          step 6's judgement of the current ff13.log, nothing started:
#                                                      for after a person has played (a cutscene, a save)
#   device-checks/game-start-check.sh --manifest-only  step 1 alone, no device (scripts/check.sh runs it)
# Env: GAME (the PC's FINAL FANTASY XIII folder, default Steam's), WHOLE_MOVIES (default the first cutscene, z000,
# in both voice languages), BUILD (ticket 04's Build folder on the device, default /data/local/tmp/whiterecomp-build),
# WAIT (default 180), SETTLE (seconds the title screen gets after the swap chain before the judgement, default
# 10), CACHE (default ${TMPDIR:-/tmp}/whiterecomp-game-start: the stand-ins, the push log, the screenshot), APK (an APK to install as it is; default the debug APK, built by Gradle first). ANDROID_SERIAL and
# ADB: see adb.sh.
# Needs JAVA_HOME (JDK 17) and ANDROID_HOME (Gradle, aapt2).
set -euo pipefail
cd "$(dirname "$0")/.."
. device-checks/adb.sh # (adb, check, open_app, contains, host_path, ...: the shared helpers)
GAME=${GAME:-/c/Program Files (x86)/Steam/steamapps/common/FINAL FANTASY XIII}
WHOLE_MOVIES=${WHOLE_MOVIES:-z000.win32.wmp z000_us.win32.wmp}
BUILD=${BUILD:-/data/local/tmp/whiterecomp-build}
WAIT=${WAIT:-180}
SETTLE=${SETTLE:-10}
CACHE=${CACHE:-${TMPDIR:-/tmp}/whiterecomp-game-start}
build_apk=0
[[ -n "${APK:-}" ]] || { APK=app/build/outputs/apk/debug/app-debug.apk; build_apk=1; }
APPDIR=/sdcard/Android/data/$PKG/files # (the shell's name for it; the Runtime logs /storage/emulated/0/...)
GAMEDIR="$APPDIR/FINAL FANTASY XIII"
STANDIN=4096 # (bytes kept of a cutscene left out: Upstream's packer keeps a .wmp's first 4 KB)

mode=all
case ${1:-} in
	"") ;;
	--no-push) mode=no-push ;;
	--judge) mode=judge ;;
	--manifest-only) mode=manifest ;;
	*) echo "usage: device-checks/game-start-check.sh [--no-push | --judge | --manifest-only]"; exit 2 ;;
esac

# ---- 1. the manifest
aapt2_bin() { # the newest build-tools' aapt2
	local found
	found=$(ls -d "${ANDROID_HOME:?set ANDROID_HOME to the Android SDK}"/build-tools/*/ 2>/dev/null | sort -V | tail -1)
	ls "${found}aapt2"{,.exe} 2>/dev/null | head -1
}
vulkan_required() { # vulkan_required APK: a <uses-feature> for android.hardware.vulkan.version, required, 1.1 or newer
	local tool tree feature version
	tool=$(aapt2_bin)
	[[ -n "$tool" ]] || { echo "      (no aapt2 under $ANDROID_HOME/build-tools)"; return 1; }
	tree=$("$tool" dump xmltree --file AndroidManifest.xml "$(host_path "$1")" | tr -d '\r')
	# (the element's lines: from its "E: uses-feature" to the next element)
	feature=$(awk '/E: / {if (vk) found = block; inside = /E: uses-feature/; vk = 0; block = ""}
		inside {block = block $0 "\n"} inside && /vulkan\.version/ {vk = 1}
		END {if (vk) found = block; printf "%s", found}' <<<"$tree")
	[[ -n "$feature" ]] || { echo "      (no uses-feature android.hardware.vulkan.version)"; return 1; }
	# (a uses-feature is required unless it says required=false; the version is 0x00MMmmpp: major, minor, patch)
	if grep -q 'required.*=false' <<<"$feature"; then echo "      (declared, but not required)"; return 1; fi
	version=$(sed -n 's/.*:version([^)]*)=\(0x[0-9a-fA-F]*\).*/\1/p' <<<"$feature" | head -1)
	[[ -n "$version" ]] || { echo "      (declared with no version)"; return 1; }
	(( version >= 0x401000 )) || { echo "      (version $version is below Vulkan 1.1)"; return 1; }
}

# ---- 3. the game files
mkdir -p "$CACHE"
plan_movies() { # writes the movie folder's stand-ins and placeholders into $CACHE/stage/movie; prints each planned
	# .wmp as "NAME SIZE"
	local f name size keep
	rm -rf "$CACHE/stage" && mkdir -p "$CACHE/stage/movie"
	for f in "$GAME"/white_data/movie/*.wmp; do
		name=${f##*/}
		size=$(stat -c %s "$f")
		if [[ " $WHOLE_MOVIES " == *" $name "* ]]; then
			echo "$name $size" # (pushed from the game folder itself)
			continue
		fi
		keep=$(( size < STANDIN ? size : STANDIN ))
		head -c "$keep" "$f" > "$CACHE/stage/movie/$name"
		echo "$name $keep"
	done
}
plan_totals() { # the plan's file count and bytes: every file but the movie folder's, then the planned .wmp files
	local others
	others=$(find "$GAME" -type f -not -path "$GAME/white_data/movie/*" -printf '%s\n' | awk '{n++; s += $1} END {print n + 0, s + 0}')
	awk -v base="$others" 'BEGIN {split(base, b, " "); n = b[1]; s = b[2]} {n++; s += $2} END {print n, s}' "$CACHE/movies.plan"
}
device_totals() { # the device game folder's file count and bytes
	adb shell "find '$GAMEDIR' -type f -exec stat -c %s {} + 2>/dev/null | awk '{n++; s += \$1} END {print n + 0, s + 0}'" | tr -d '\r'
}
make_dirs() { # every folder of the game folder, made on the device by the shell, 50 to a command
	# (adb push from Windows can't make nested folders under Android/data itself: "remote secure_mkdirs failed:
	# Operation not permitted", on the Nova, Android 13)
	local batch=() rel
	while IFS= read -r rel; do
		batch+=("'$GAMEDIR/$rel'")
		(( ${#batch[@]} < 50 )) && continue
		adb shell "mkdir -p ${batch[*]}"; batch=()
	done < <(cd "$GAME" && find . -mindepth 1 -type d | sed 's#^\./##')
	(( ${#batch[@]} == 0 )) || adb shell "mkdir -p ${batch[*]}"
}
push_logged() { # push_logged LABEL ADB-PUSH-ARGS...: adb push's output into the push log, its summary printed
	adb push "${@:2}" >> "$CACHE/push.log" 2>&1
	echo "      $1: $(tail -1 "$CACHE/push.log" | tr -d '\r')"
}
push_game() {
	local item name listing
	echo "      (the push's output goes to $CACHE/push.log)"
	: > "$CACHE/push.log"
	make_dirs
	# (each top-level item of the game folder but white_data, then white_data's folders but movie)
	for item in "$GAME"/* "$GAME"/white_data/*; do
		name=${item#"$GAME"/}
		[[ "$name" == white_data || "$name" == white_data/movie ]] && continue
		push_logged "$name" --sync "$(host_path "$item")" "$GAMEDIR/$(dirname "$name")/"
	done
	listing=$(device_movies)
	for name in $WHOLE_MOVIES; do
		# (by size, not --sync's times: the stand-in an earlier run pushed is newer than the PC's whole file)
		if grep -qxF -- "$name $(stat -c %s "$GAME/white_data/movie/$name")" <<<"$listing"; then
			echo "      white_data/movie/$name: already whole"; continue
		fi
		push_logged "white_data/movie/$name" "$(host_path "$GAME/white_data/movie/$name")" "$GAMEDIR/white_data/movie/$name"
	done
	# (the stand-ins and placeholders are 4 KB at most: pushed every time, without --sync, so a movie whole on the
	# device from an earlier WHOLE_MOVIES is cut down again even when that copy is the newer)
	push_logged "white_data/movie (stand-ins and placeholders)" "$(host_path "$CACHE/stage/movie")" "$GAMEDIR/white_data/"
}
no_mp4s() { # the device's movie folder has no MP4 (one would make the Runtime choose its MP4 player)
	local listing found
	listing=$(adb shell "ls '$GAMEDIR/white_data/movie/'" | tr -d '\r') || { echo "      (the movie folder can't be read)"; return 1; }
	found=$(grep -ci '\.mp4$' <<<"$listing" || true)
	[[ "$found" == 0 ]] || { echo "      ($found MP4 files there)"; return 1; }
}
device_movies() { # the device's .wmp files, one "NAME SIZE" a line (none when the folder is empty or missing)
	adb shell "cd '$GAMEDIR/white_data/movie' && stat -c '%n %s' *.wmp 2>/dev/null" | tr -d '\r' || true
}
movies_as_planned() { # every planned .wmp is on the device at its planned size
	local listing bad=0 name size
	listing=$(device_movies)
	while read -r name size; do
		grep -qxF -- "$name $size" <<<"$listing" || { echo "      ($name is not $size bytes on the device)"; bad=1; }
	done < "$CACHE/movies.plan"
	return $bad
}
totals_match() { # totals_match PLAN DEVICE
	[[ "$1" == "$2" ]] && return 0
	echo "      (planned $1, the device has $2: files, bytes)"; return 1
}

# ---- 4. the game library
build_sha() { adb shell "sha256sum '$BUILD/obj/libmain.so'" | cut -d' ' -f1; }
app_sha() { adb shell "run-as $PKG sha256sum files/game/libmain.so 2>/dev/null" | cut -d' ' -f1 || true; }
copy_library() {
	local want
	want=$(build_sha)
	[[ -n "$want" ]] || { echo "      (no $BUILD/obj/libmain.so: run device-checks/on-device-build.sh first)"; return 1; }
	if [[ "$(app_sha)" == "$want" ]]; then echo "      (already there)"; return 0; fi
	# (read by the shell, written by the App's own user: the App's private folder is the App's alone)
	adb shell "cat '$BUILD/obj/libmain.so' | run-as $PKG sh -c 'mkdir -p files/game && cat > files/game/libmain.so.new && mv files/game/libmain.so.new files/game/libmain.so'"
	[[ "$(app_sha)" == "$want" ]]
}
build_opt_level() { adb shell "cat '$BUILD/obj/pages.stamp' 2>/dev/null" | grep -o ' -O[0-3sz]' | head -1 | tr -d ' ' || true; }

# ---- 6. the judgement
LOG="$CACHE/ff13.log"
pull_log() { adb shell "cat '$APPDIR/ff13.log' 2>/dev/null" | tr -d '\r' > "$LOG" || true; }
log_matches() { grep -qE -- "$1" "$LOG"; } # log_matches <regex>
log_lacks() { ! grep -qF -- "$1" "$LOG"; } # log_lacks <fixed string>
wait_for_swap_chain() { # up to WAIT seconds; the log pulled at the end either way
	local waited=0
	while (( waited < WAIT )); do
		pull_log
		log_matches 'xrc: vulkan: swap chain [0-9]+x[0-9]+' && return 0
		log_matches 'xrc: android: FINAL FANTASY XIII is not in' && { echo "      (the Runtime found no game files)"; return 1; }
		sleep 2; waited=$(( waited + 2 ))
	done
	echo "      (none within $WAIT s)"; return 1
}
game_process_up() { adb shell pidof "$PKG:game" > /dev/null; }
record() { # record <title> <regex> [<lines, default 8>]: the log's first matching lines, for a person to read
	local lines
	lines=$(grep -E -- "$2" "$LOG" | head -${3:-8} || true)
	echo "      $1:"
	if [[ -n "$lines" ]]; then sed 's/^/        /' <<<"$lines"; else echo "        (none)"; fi
}
judge() {
	check "the Runtime logs the App's own folder ($PKG), not Upstream's package" \
		log_matches "xrc: android: API [0-9]+, the app's folder /storage/emulated/0/Android/data/$PKG/files\$"
	check "the Runtime finds the game in the App's folder" \
		log_matches "xrc: android: the game: /storage/emulated/0/Android/data/$PKG/files/FINAL FANTASY XIII\$"
	check "the game executable loaded with its translated function count" log_matches 'loaded, [0-9]+ translated functions'
	check "a Vulkan swap chain created" log_matches 'xrc: vulkan: swap chain [0-9]+x[0-9]+'
	check "no .cfg came from an APK asset" log_lacks "the APK's WhiteRecomp.cfg applied"
	# (XRC_MOVIES=bink is set only by the App folder's ff13.cfg here; the Runtime logs that cut-down movies fall back,
	# or that no movie is whole, only when that key asks for Bink2: its own choice of Bink2 is worded otherwise)
	check "the App folder's ff13.cfg was read (its XRC_MOVIES=bink taken)" \
		log_matches 'xrc: Bink2: .*(are cut down|no whole movie files)'
	check "the game process is up" game_process_up
	check "no crash logged" no_crash_logged
	echo "== for the record"
	record "the game executable" 'loaded, [0-9]+ translated functions' 1
	record "the swap chain" 'xrc: vulkan: swap chain' 2
	record "the Shared save folder" 'xrc: saves: '
	record "controllers" 'xrc: android: (game controller|input device|controller )'
	record "cutscenes" 'xrc: (Bink2|movies|cutscenes|bink2w32|BinkOpen)' 12
	record "the frame rate" 'xrc: android: the last [0-9]+ s: ' 3
}

# (the run is one function, read whole before it starts, and the call ends the file with exit on its line: an
# edit to this file during a run can't change what the running copy does next)
main() {
	if [[ $mode == manifest ]]; then
		check "the APK's manifest declares Vulkan 1.1 as required ($APK)" vulkan_required "$APK"
		check_result
		exit 0
	fi

	if [[ $mode == judge ]]; then
		echo "== the current ff13.log"
		pull_log
		judge
		check_result
		exit 0
	fi

	echo "== build and install"
	(( build_apk == 0 )) || ./gradlew -q :app:assembleDebug
	check "the APK's manifest declares Vulkan 1.1 as required" vulkan_required "$APK"
	adb install -r "$(host_path "$APK")" > /dev/null
	check "installed as $PKG" adb shell pm path "$PKG"

	echo "== the App's folder"
	# (opened with no game library first, so the game can't start before its files are there)
	adb shell run-as "$PKG" rm -f files/game/libmain.so
	had_folder=0
	adb shell "test -d '$APPDIR'" && had_folder=1
	open_app
	sleep 2
	if (( had_folder )); then
		# (kept from an earlier run: it holds the game files, so it isn't deleted to prove the Launcher makes it again)
		check "the App's folder $APPDIR is there (from an earlier run)" adb shell "test -d '$APPDIR'"
	else
		check "opening the App makes its folder $APPDIR" adb shell "test -d '$APPDIR'"
	fi

	echo "== the game files (from $GAME)"
	[[ -f "$GAME/white_data/prog/win/bin/ffxiiiimg.exe" ]] || { echo "no game in GAME=$GAME"; exit 1; }
	plan_movies > "$CACHE/movies.plan"
	planned=$(plan_totals)
	echo "      the plan: $planned (files, bytes); whole movies: $WHOLE_MOVIES"
	if [[ $mode == all ]]; then
		free_kb=$(adb shell "df -k /sdcard | tail -1" | tr -s ' ' | cut -d' ' -f4 | tr -d '\r')
		[[ "$free_kb" =~ ^[0-9]+$ ]] && echo "      free on the device: $(( free_kb / 1024 / 1024 )) GB"
		push_game
	fi
	check "the device's game folder holds the plan's files and bytes" totals_match "$planned" "$(device_totals)"
	check "every planned movie file is its planned size" movies_as_planned
	check "no MP4 in the device's movie folder" no_mp4s

	echo "== the game library (from $BUILD)"
	check "the device-built libmain.so is in the App's private folder" copy_library
	echo "      SHA-256 $(app_sha), Built at $(build_opt_level)"

	echo "== start from the App's icon"
	adb shell "printf '%s\n' '# ff13.cfg, written by whiterecomp-android/device-checks/game-start-check.sh (ticket 05)' 'XRC_MOVIES=bink' > '$APPDIR/ff13.cfg'"
	adb shell "rm -f '$APPDIR/ff13.log'"
	open_app
	check "the stub loader starts the game library" wait_for_log "starting the game library /data/user/0/$PKG/files/game/libmain.so"
	check "the Runtime's swap chain comes up within $WAIT s" wait_for_swap_chain
	sleep "$SETTLE" # (the title screen's first seconds: a crash right after the swap chain shows here)
	pull_log
	judge
	adb exec-out screencap -p > "$CACHE/screen.png"
	echo "      (the screen now: $CACHE/screen.png; the log: $LOG)"

	check_result
}
main "$@"; exit
