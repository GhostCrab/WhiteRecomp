#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Seam 2 for the device-built game in the App (tickets 05 and 08): FINAL FANTASY XIII, Built on the handheld by
# on-device-build.sh, started with Play on the App's Home, and judged by the Runtime's own log (ff13.log in the App's folder).
#   1. the debug APK's manifest (read from the built APK with the SDK's aapt2): Vulkan 1.1 required, the App marked as
#      a game, VIBRATE declared, no storage permission, and only one copy of the game Activity (singleTask)
#   2. builds and installs the debug APK, and opens it once: the Launcher makes the App's folder
#      (/sdcard/Android/data/io.whiterecomp.android/files, where the Runtime reads and writes everything)
#   3. pushes the game files from the PC's Steam install into that folder's "FINAL FANTASY XIII", files already there
#      skipped (adb push --sync): everything but white_data/movie whole; of the movies, the .wmp files named in
#      WHOLE_MOVIES whole (pushed when the device's copy isn't that size), the game's own 16-byte placeholders as they are, and every other .wmp as its first 4 KB
#      (Upstream's stand-in for a cutscene left out: docs/upstream-touchpoints.md, "Cutscene playback"). No MP4s. Then
#      checks the device's folder has as many files and bytes as that plan
#   4. copies the device-built game library from ticket 04's Build folder (BUILD) into the App's private folder
#      (files/game/libmain.so), through run-as, unless it is already the same bytes
#   5. sets two lines of the App folder's ff13.cfg, and keeps the others (XRC_MOVIES=bink: the movies the plan keeps whole play from their .wmp, the
#      rest are skipped; with DRIVER=system also XRC_VK_DRIVER=system), deletes the last ff13.log, opens the App the
#      way its icon does, checks that no game starts by itself, and presses Home's button, which must say Play. With no
#      driver in ff13.cfg, the App itself adds XRC_VK_DRIVER=turnip then (the core's OptionsTable)
#   6. waits up to WAIT seconds for the Runtime's swap chain, then judges ff13.log: the App's own folder found, the
#      game executable loaded with its translated function count, a Vulkan swap chain, the .cfg taken from the App's
#      folder and not from an APK asset, the graphics driver ff13.cfg names in use (Turnip: served from the Bundle by
#      the Build's hook, game-hooks/turnip_assets.c), the game process still up and no crash. Android's log must show nothing refused to the App but
#      reads of the settings its graphics driver looks at (EXPECTED below; SELinux: the Nova only logs a refusal, another
#      device would enforce it). Prints the lines a person
#      records (the Shared save folder, controllers, rumble, cutscenes, the frame rate) and saves a screenshot to CACHE
#   7. goes Home and opens the App again, as its icon does and as a game frontend does: the same game comes back, and no
#      second copy of it starts
# The App, the game files and the library stay on the device. Prints PASS or FAIL per check; exits non-zero when
# any check fails.
#
#   device-checks/game-start-check.sh                  all of the above   (from whiterecomp-android/)
#   device-checks/game-start-check.sh --no-push        skips step 3 (the game files already there are checked)
#   device-checks/game-start-check.sh --judge          step 6's judgement of the current ff13.log, nothing started:
#                                                      for after a person has played (a cutscene, a save)
#   device-checks/game-start-check.sh --manifest-only  step 1 alone, no device (scripts/check.sh runs it)
# Env: GAME (the PC's FINAL FANTASY XIII folder, default Steam's), WHOLE_MOVIES (default the first cutscene, z000,
# in both voice languages), DRIVER (turnip, the default: left to the App; or system, the phone's own), BUILD (ticket 04's Build folder on the device, default /data/local/tmp/whiterecomp-build),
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
DRIVER=${DRIVER:-turnip}
[[ "$DRIVER" == turnip || "$DRIVER" == system ]] || { echo "DRIVER is turnip or system, not $DRIVER"; exit 2; }
WAIT=${WAIT:-180}
SETTLE=${SETTLE:-10}
CACHE=${CACHE:-${TMPDIR:-/tmp}/whiterecomp-game-start}
build_apk=0
[[ -n "${APK:-}" ]] || { APK=app/build/outputs/apk/debug/app-debug.apk; build_apk=1; }
APPDIR=/sdcard/Android/data/$PKG/files # (the shell's name for it; the Runtime logs /storage/emulated/0/...)
GAMEDIR="$APPDIR/FINAL FANTASY XIII"
POLL=${POLL:-2} # (seconds between looks at the log while waiting for the swap chain)
PAUSE=${PAUSE:-2} # (seconds Android gets to open an app or bring it forward)
STANDIN=4096 # (bytes kept of a cutscene left out: Upstream's packer keeps a .wmp's first 4 KB)

# What Android's rules refuse the game and it doesn't need, by SELinux type: system settings a graphics driver reads as it
# loads. A refused one reads as empty, as an unset one does (Android's C library, docs/android-constraints.md; ticket 07). Turnip asks for some by name, one of them a vendor's; the phone's
# own Adreno driver lists every setting there is (property_list), so which ones the log shows varies
case $DRIVER in
	turnip) EXPECTED='vendor_default_prop' ;;
	system) EXPECTED='[a-z0-9_]+_prop' ;;
esac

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
read_manifest() { # read_manifest APK: its manifest as aapt2's text tree, into manifest_tree
	local tool
	tool=$(aapt2_bin)
	[[ -n "$tool" ]] || { echo "      (no aapt2 under $ANDROID_HOME/build-tools)"; return 1; }
	manifest_tree=$("$tool" dump xmltree --file AndroidManifest.xml "$(host_path "$1")" | tr -d '\r')
	[[ -n "$manifest_tree" ]]
}
element() { # element TAG TEXT: the lines of the last <TAG> with TEXT in one of its attributes, up to the next element
	awk -v tag="E: $1 " -v text="$2" '/E: / {if (hit) found = block; inside = index($0, tag) > 0; hit = 0; block = ""}
		inside {block = block $0 "\n"} inside && index($0, text) {hit = 1}
		END {if (hit) found = block; printf "%s", found}' <<<"$manifest_tree"
}
vulkan_required() { # a <uses-feature> for android.hardware.vulkan.version, required, 1.1 or newer
	local feature version
	feature=$(element uses-feature '"android.hardware.vulkan.version"')
	[[ -n "$feature" ]] || { echo "      (no uses-feature android.hardware.vulkan.version)"; return 1; }
	# (a uses-feature is required unless it says required=false; the version is 0x00MMmmpp: major, minor, patch)
	if grep -q 'required.*=false' <<<"$feature"; then echo "      (declared, but not required)"; return 1; fi
	version=$(sed -n 's/.*:version([^)]*)=\(0x[0-9a-fA-F]*\).*/\1/p' <<<"$feature" | head -1)
	[[ -n "$version" ]] || { echo "      (declared with no version)"; return 1; }
	(( version >= 0x401000 )) || { echo "      (version $version is below Vulkan 1.1)"; return 1; }
}
marked_as_game() {
	local app
	app=$(element application "")
	grep -q ':isGame(.*=true' <<<"$app" || { echo "      (no isGame=true)"; return 1; }
	grep -q ':appCategory(.*=0$' <<<"$app" || { echo "      (its category isn't game)"; return 1; } # (0: CATEGORY_GAME)
}
declares_vibrate() {
	[[ -n "$(element uses-permission '"android.permission.VIBRATE"')" ]] && return 0
	echo "      (no uses-permission android.permission.VIBRATE)"; return 1
}
no_storage_permission() { # (ticket 05, open decisions settled: the Shared save folder without one)
	local asked
	asked=$(grep -oE '"android\.permission\.((READ|WRITE|MANAGE)_EXTERNAL_STORAGE|READ_MEDIA_[A-Z_]+)"' <<<"$manifest_tree" | tr -d '"' | sort -u | paste -sd' ')
	[[ -z "$asked" ]] || { echo "      (it asks for $asked)"; return 1; }
}
one_game_copy() {
	grep -q ':launchMode(.*=2$' <<<"$(element activity '.GameActivity"')" && return 0 # (2: singleTask)
	echo "      (GameActivity isn't singleTask)"; return 1
}
judge_manifest() { # judge_manifest APK
	check "the APK's manifest can be read ($1)" read_manifest "$1"
	check "the APK's manifest declares Vulkan 1.1 as required" vulkan_required
	check "the APK's manifest marks the App as a game (isGame, the game category)" marked_as_game
	check "the APK's manifest declares VIBRATE" declares_vibrate
	check "the APK's manifest asks for no storage permission" no_storage_permission
	check "the APK's manifest lets only one copy of the game run (singleTask)" one_game_copy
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
		sleep "$POLL"; waited=$(( waited + POLL ))
	done
	echo "      (none within $WAIT s)"; return 1
}
cfg_driver() { # the driver ff13.cfg names (the first line with the key: the Runtime keeps a key's first value)
	adb shell "cat '$APPDIR/ff13.cfg' 2>/dev/null" | tr -d '\r' | sed -n 's/^XRC_VK_DRIVER=//p' | head -1
}
turnip_served() { # the Build's hook answered for each of the four files the Runtime asks for
	local f
	for f in libadrenotools.so libhook_impl.so libmain_hook.so libvulkan_freedreno.so; do
		log_matches "^whiterecomp: Turnip: turnip/$f served from the Bundle \(" || { echo "      (not turnip/$f)"; return 1; }
	done
}
chosen_gpu() { # the name of the GPU the Runtime chose: it logs "GPU N: NAME (...)" for each, then "GPU N, the best score"
	# (or "GPU N, as chosen", "GPU N (XRC_VK_DEVICE)")
	local n
	n=$(sed -nE 's/^xrc: vulkan: GPU ([0-9]+)(, | \().*/\1/p' "$LOG" | tail -1)
	[[ -z "$n" ]] || sed -nE "s/^xrc: vulkan: GPU $n: (.*) \([0-9a-f]+:[0-9a-f]+, .*/\1/p" "$LOG" | tail -1
}
draws_on() { # draws_on turnip|system: the chosen GPU's name is Turnip's ("Turnip Adreno (TM) 740"), or another
	local gpu
	gpu=$(chosen_gpu)
	[[ -n "$gpu" ]] || { echo "      (the log names no chosen GPU)"; return 1; }
	[[ "$1" == turnip && "$gpu" == Turnip* ]] || [[ "$1" == system && "$gpu" != Turnip* ]] || { echo "      (it draws on $gpu)"; return 1; }
}
judge_driver() { # by what ff13.cfg asks for, so --judge fits whichever run left the log
	local driver
	driver=$(cfg_driver)
	case $driver in
		turnip)
			check "the hook served Turnip's files from the Bundle" turnip_served
			check "Turnip loaded as the Vulkan driver" log_matches "^xrc: android: Vulkan through Mesa's Turnip driver"
			check "the game draws on Turnip" draws_on turnip ;;
		system) check "the game draws on the phone's own driver" draws_on system ;;
		*) check "ff13.cfg names a graphics driver (it says: ${driver:-nothing})" false ;;
	esac
}
frame_rate() { # the log's 30 s windows summed up, for comparing two runs
	sed -nE 's/^xrc: android: the last [0-9]+ s: [0-9]+ frames \(([0-9.]+) fps, the worst ([0-9.]+) ms\).*/\1 \2/p' "$LOG" \
		| awk 'NR == 1 {min = max = $1} {if ($1 < min) min = $1; if ($1 > max) max = $1; if ($2 > worst) worst = $2}
			END {if (NR) printf "      the frame rate, over %d windows: %.1f to %.1f fps, the worst frame %.1f ms\n", NR, min, max, worst}'
}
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
	judge_driver
	check "the game process is up" game_process_up
	check "no crash logged" no_crash_logged
	echo "== for the record"
	record "the game executable" 'loaded, [0-9]+ translated functions' 1
	record "the swap chain" 'xrc: vulkan: swap chain' 2
	record "the graphics driver" 'xrc: (android: Turnip|android: Vulkan through|vulkan: GPU )|^whiterecomp: Turnip' 12
	record "the Shared save folder" 'xrc: saves: '
	record "saves copied out to it" 'xrc: saves: .* copied to the shared save folder' 4
	record "rumble" 'vibration' 4
	record "controllers" 'xrc: android: (game controller|input device|controller )'
	record "cutscenes" 'xrc: (Bink2|movies|cutscenes|bink2w32|BinkOpen)' 12
	frame_rate
}

# ---- 7. the icon while the game runs
game_pid() { adb shell pidof "$PKG:game" | tr -d '\r' || true; }
back_to_game() { # back_to_game COMMAND...: from Home, COMMAND brings the same game forward, still the only one
	local before after copies
	before=$(game_pid)
	[[ -n "$before" ]] || { echo "      (the game isn't running)"; return 1; }
	adb shell input keyevent KEYCODE_HOME
	sleep "$PAUSE"
	! in_front GameActivity || { echo "      (Home didn't take the game out of the front, so this shows nothing)"; return 1; }
	"$@"
	sleep "$PAUSE"
	[[ "$(game_pid)" == "$before" ]] || { echo "      (the game's process changed)"; return 1; }
	after=$(activities)
	copies=$(grep -c 'Hist .*/\.GameActivity[ }]' <<<"$after" || true)
	[[ "$copies" == 1 ]] || { echo "      ($copies copies of the game Activity)"; return 1; }
	in_front GameActivity "$after" || { echo "      (the game isn't in front)"; return 1; }
}

# (the run is one function, read whole before it starts, and the call ends the file with exit on its line: an
# edit to this file during a run can't change what the running copy does next)
main() {
	if [[ $mode == manifest ]]; then
		judge_manifest "$APK"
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
	judge_manifest "$APK"
	adb install -r "$(host_path "$APK")" > /dev/null
	check "installed as $PKG" adb shell pm path "$PKG"

	echo "== the App's folder"
	had_folder=$(on_device "$APPDIR")
	open_app
	sleep "$PAUSE"
	if [[ "$had_folder" == there ]]; then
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

	echo "== start from the App's icon and Home's button"
	local lines="'XRC_MOVIES=bink'"
	[[ "$DRIVER" == turnip ]] || lines+=" 'XRC_VK_DRIVER=$DRIVER'" # (turnip: the App's own default, left to it)
	# (every other line stays: they are the Player's options, set in the App or the game's menu)
	adb shell "cd '$APPDIR' && touch ff13.cfg && { grep -v -e '^XRC_MOVIES=' -e '^XRC_VK_DRIVER=' ff13.cfg; printf '%s\n' $lines; } > ff13.cfg.new && mv ff13.cfg.new ff13.cfg"
	adb shell "rm -f '$APPDIR/ff13.log'"
	open_app
	check "Home's next action is Play" wait_for_log "Home's next action: Play"
	sleep "$PAUSE"
	check "opening the App starts no game by itself" no_game_running
	check "Home's Play button is there to press" press Play
	check "the stub loader starts the game library" wait_for_log "starting the game library /data/user/0/$PKG/files/game/libmain.so"
	check "ff13.cfg names the $DRIVER driver" test "$(cfg_driver)" == "$DRIVER"
	check "the Runtime's swap chain comes up within $WAIT s" wait_for_swap_chain
	sleep "$SETTLE" # (the title screen's first seconds: a crash right after the swap chain shows here)
	pull_log
	judge
	# (not in judge: --judge may come long after the start, when Android's log no longer holds it)
	check "Android's rules refuse the game nothing it needs (SELinux)" only_expected_refusals "$EXPECTED" "read|open|getattr|map"
	adb exec-out screencap -p > "$CACHE/screen.png"
	echo "      (the screen now: $CACHE/screen.png; the log: $LOG)"

	echo "== the App opened again while the game runs"
	check "the App's icon goes back to the running game, no second copy" back_to_game tap_icon
	check "opening the App another way (a game frontend) goes back to it too" back_to_game open_plainly

	check_result
}
main "$@"; exit
