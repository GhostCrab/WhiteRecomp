#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# What the Metrics display, or the Companion on a second screen, costs in frames: without it and with it in turn within one running
# game, with the graphics chip as the limit. One start for all of it, and neighbouring stretches share the device's warmth: about
# four minutes, where frames-check.sh takes nine for four starts. That one is for two game libraries, or options read at the start alone.
# The stretches run on the device by themselves, so a busy PC doesn't touch them. The device's own ff13.cfg is kept aside and comes
# back, also when the run is cut short.
#
#   device-checks/display-cost.sh                      the Metrics display, off and Full, on the Nova: standing in the field where the
#                                                      newest save is, with the display's default options
#   device-checks/display-cost.sh companion SAVE       the Companion, switched off and up, on the Thor Max: in a battle that stands
#                                                      still. SAVE is the chapter 7 test copy on the PC (saves-*/steam/ff13-01.dat)
#      (from whiterecomp-android/; in the background)
#
# It prints a line a stretch (the Runtime's 5 s windows, the processor time of the App's own threads in the game's process and the
# graphics chip's mean load), then the mean of each and how far the stretches without it are apart by themselves. What that means is
# for a person to say.
# companion: SAVE goes into the Shared save folder as ff13-12.dat and is loaded. Both that folder and the game's are asked for the
# name first: a copy there that is SAVE (by its SHA-1) is used and left, any other file of that name ends the run. What the run
# itself put there is removed afterwards; the game's achievements file is put back. The game runs at speed 1.5x, for which the walk to the battle is timed. The Companion is switched by the Dock's "Hide second screen" and "Show second
# screen", and the game's screen is otherwise the same in both. A picture of the second screen in the battle is kept, to see which page
# was up.
# Env: PAIRS (default 3), SECONDS_EACH (default 20), LINES_ADDED (lines of ff13.cfg over these, between commas:
# WHITERECOMP_METRICS_STYLE=pill), OUT (the picture; default ${TMPDIR:-/tmp}/whiterecomp-companion.png). ANDROID_SERIAL and ADB: see
# adb.sh.
set -euo pipefail
cd "$(dirname "$0")/.."
. device-checks/adb.sh # (adb, need, on_pad, cfg_back, pc_lock, ...: the shared helpers)
PAIRS=${PAIRS:-3}
SECONDS_EACH=${SECONDS_EACH:-20}
OUT=${OUT:-${TMPDIR:-/tmp}/whiterecomp-companion.png}
NUMBER=12 # (the test copy's: no save of the owner's has it)
COPY="/sdcard/WhiteRecomp Saves/ff13-$NUMBER.dat"
ACHIEVEMENTS=$SAVES_DIR/../xrc_achievements.txt
GAME=XRC_RESOLUTION=4096x3072,XRC_FRAME_STATS_S=5,XRC_BOOST=0,WHITERECOMP_BUTTONS=metrics=k101,WHITERECOMP_METRICS=off
WIDE_GAME=XRC_RESOLUTION=4608x2592,XRC_FRAME_STATS_S=5,XRC_BOOST=0,XRC_BOOST_SPEED=1.5,WHITERECOMP_METRICS=off,WHITERECOMP_SECOND_SCREEN=1

# (on the device. A stretch: its name, what level says, the windows' fps, the threads' time and the graphics chip's mean load)
STRETCHES=$(cat <<'EOS'
game=$(pidof $pkg:game); files=/sdcard/Android/data/$pkg/files
windows() { grep -a 'xrc: android: the last 5 s' $files/ff13.log; }
cpu() {
	for t in /proc/$game/task/*; do
		case "$(cat $t/comm 2> /dev/null)" in metrics | RenderThread) cat $t/stat ;; esac
		[ ${t##*/} != $game ] || cat $t/stat
	done | sed 's/.*) //' | awk '{ ticks += $12 + $13 } END { print ticks * 10 }'
}
stretch() {
	sleep 3
	had=$(windows | wc -l); before=$(cpu)
	busy=0; n=0
	while [ $n -lt $seconds ]; do
		sleep 1
		busy=$((busy + $(tr -d ' %' < /sys/class/kgsl/kgsl-3d0/gpu_busy_percentage))); n=$((n + 1))
	done
	after=$(cpu)
	fps=$(windows | tail -n +$((had + 2)) | sed -nE 's/.*\(([0-9.]+) fps.*/\1/p' | tr '\n' ' ')
	echo "$1 $(level) fps $fps cpu $((after - before)) gpu $((busy / n))"
}
EOS
)
# (309 is the Nova's extra button k101. Three presses go from off to Full, one from there to off)
METRICS_TURNS=$(cat <<'EOS'
press() { sendevent $e 1 309 1; sendevent $e 0 0 0; sleep 0.15; sendevent $e 1 309 0; sendevent $e 0 0 0; sleep 0.5; }
level() { sed -n 's/^WHITERECOMP_METRICS=//p' $files/ff13.cfg; }
for i in $(seq $pairs); do
	stretch off
	press; press; press
	stretch full
	press
done
EOS
)
# (Start + Select opens the Dock, two down is "Hide second screen" or "Show second screen", A takes it and B closes the Dock. The
# App's log says that the Dock is open, which the presses in it wait for, and what the Companion did)
COMPANION_TURNS=$(cat <<'EOS'
key() { sendevent $e 1 $1 $2; sendevent $e 0 0 0; }
press() { key $1 1; sleep 0.1; key $1 0; sleep 0.3; }
down() { sendevent $e 3 17 1; sendevent $e 0 0 0; sleep 0.1; sendevent $e 3 17 0; sendevent $e 0 0 0; sleep 0.3; }
dock() { logcat -d -s 'WhiteRecomp:*' | grep -E 'the Dock is (open|closed)$' | tail -1; }
opened() { # opened LINE: the log has a line newer than LINE that says the Dock is open, within 10 s
	for t in $(seq 20); do
		now=$(dock)
		[ "$now" = "$1" ] || [ "${now% is open}" = "$now" ] || return 0
		sleep 0.5
	done
	return 1
}
switch() { before=$(dock); key 315 1; key 314 1; sleep 0.15; key 314 0; key 315 0; opened "$before" || return; down; down; press 304; sleep 0.5; press 305; sleep 0.5; }
level() { logcat -d -s 'WhiteRecomp:*' | grep -oE 'the Companion is (up|off)' | tail -1 | sed 's/.* //'; }
for i in $(seq $pairs); do
	switch
	stretch off
	switch
	stretch up
done
EOS
)
judge() { # judge WITH NAME: of the stretches on its input, "off" against those called WITH, which the lines call NAME
	awk -v with="$1" -v name="$2" '{ sum = n = 0; for (i = 4; $i != "cpu"; i++) { sum += $i; n++ }
			if (n == 0 || $1 != $2) { print "      not measured: " $0; bad = 1; next }
			fps = sum / n; cpu = $(i + 1); gpu = $(i + 3)
			printf "      %-4s %.2f fps, %d ms of the processor, GPU %s%%\n", $1, fps, cpu, gpu
			if (gpu < 95) idle = 1
			runs[$1]++; all[$1] += fps; work[$1] += cpu
			if (!($1 in low) || fps < low[$1]) low[$1] = fps; if (fps > high[$1]) high[$1] = fps }
		END { if (bad || !runs["off"] || !runs[with]) exit 1
			printf "      %s has %+.2f fps; the stretches without it differ by %.2f\n", name, all[with] / runs[with] - all["off"] / runs["off"], high["off"] - low["off"]
			printf "      the App'"'"'s threads: %.1f%% of one core without it, %.1f%% with it\n", work["off"] / runs["off"] / seconds / 10, work[with] / runs[with] / seconds / 10
			if (idle) print "      the graphics chip was not the limit all the time" }' seconds="$SECONDS_EACH"
}
achievements_keep() { # into $kept on the PC, or nothing where there is none
	local there
	there=$(adb shell "run-as $PKG sh -c 'test -f $ACHIEVEMENTS && echo there || echo none'" | tr -d '\r')
	[[ "$there" == there || "$there" == none ]] || return 1
	[[ "$there" == none ]] || adb exec-out "run-as $PKG cat $ACHIEVEMENTS" > "$kept/achievements"
}
copy_there() { # copy_there SHA1 COMMAND: "none", "same" (a file with that SHA-1) or "other", for what COMMAND says of a folder;
	# fails when the device says nothing clear. COMMAND prints "none" or sha1sum's line
	local said
	said=$(adb shell "$2" < /dev/null | tr -d '\r')
	case $said in
		none) echo none ;;
		"$1 "*) echo same ;;
		*) [[ "$said" =~ ^[0-9a-f]{40}\  ]] && echo other || return 1 ;;
	esac
}
copy_in() { # copy_in SAVE: the test copy in the Shared save folder, as the newest; sets what is this run's to remove
	local want shared game
	want=$(sha1sum < "$1" | cut -d' ' -f1)
	shared=$(copy_there "$want" "if test -e '$COPY'; then sha1sum '$COPY'; else echo none; fi") || { echo "the device doesn't say what is in the Shared save folder"; return 1; }
	game=$(copy_there "$want" "run-as $PKG sh -c 'if test -e $SAVES_DIR/ff13-$NUMBER.dat; then sha1sum $SAVES_DIR/ff13-$NUMBER.dat; else echo none; fi'") ||
		{ echo "the device doesn't say what is in the game's save folder"; return 1; }
	[[ $shared != other && $game != other ]] || { echo "there is another ff13-$NUMBER.dat on the device already"; return 1; }
	[[ $game != none ]] || ours_game=1 # (the game takes the Shared folder's copy into its own)
	if [[ $shared == none ]]; then
		ours_shared=1
		adb push "$(host_path "$1")" "$COPY" > /dev/null || return 1
	fi
	adb shell "touch '$COPY'" # (the newest is the first of the game's list; push keeps the PC's time)
}
companion_back() { # the test copy out of where this run put it, and the achievements file as it was
	[[ -z "$ours_shared" ]] || adb shell "rm -f '$COPY'" || echo "NOT REMOVED: $COPY"
	[[ -z "$ours_game" ]] || adb shell "run-as $PKG rm -f $SAVES_DIR/ff13-$NUMBER.dat" || echo "NOT REMOVED: ff13-$NUMBER.dat in the game's folder"
	if [[ -f "$kept/achievements" ]]; then
		adb shell "run-as $PKG sh -c 'cat > $ACHIEVEMENTS'" < "$kept/achievements" || { echo "NOT PUT BACK: $kept/achievements"; return; }
	else
		adb shell "run-as $PKG rm -f $ACHIEVEMENTS" || true
	fi
	rm -rf "$kept"
}
put_back() {
	pc_unlock
	# (by the Dock: a game that is killed is one that Home reports as closed by Android)
	no_game_running || bash device-checks/play.sh quit || true
	adb shell am force-stop "$PKG" || true
	cfg_back || true
	[[ -z "$kept" ]] || companion_back
}

# (the run is one function, read whole before it starts, and the call ends the file with exit on its line: an
# edit to this file during a run can't change what the running copy does next)
main() {
	local said turns=$METRICS_TURNS with=full name=Full save=${2:-} lines
	kept="" ours_shared="" ours_game=""
	case ${1:-} in
		"")
			nova_only
			;;
		companion)
			[[ -f "$save" ]] || { echo "companion needs the test copy: device-checks/display-cost.sh companion SAVE"; exit 2; }
			wide_screen || { echo "companion is measured on the Thor Max"; exit 1; }
			turns=$COMPANION_TURNS with=up name="the Companion" ;;
		*) echo "no mode $1 (see this script's header)"; exit 2 ;;
	esac
	no_game_running || { echo "the game is running on the device: close it first"; exit 1; }
	pc_lock
	trap put_back EXIT
	if [[ $with == full ]]; then
		need "the game stands in the field" bash device-checks/play.sh "start:$GAME${LINES_ADDED:+,$LINES_ADDED}" load wait:8
	else
		kept=$(mktemp -d)
		need "the achievements file is kept" achievements_keep
		need "the test copy is on the device" copy_in "$save"
		lines=$WIDE_GAME${LINES_ADDED:+,$LINES_ADDED}
		need "the game stands in a battle" bash device-checks/play.sh "start:$lines" "load:$NUMBER" fight wait:8
		adb exec-out "screencap -p -d \$(dumpsys SurfaceFlinger --display-id | sed -n '2s/^Display \([0-9]*\).*/\1/p')" > "$OUT"
		echo "      the second screen in the battle: $(host_path "$OUT")"
	fi
	pc_unlock
	said=$(on_pad "pkg=$PKG; pairs=$PAIRS; seconds=$SECONDS_EACH; $STRETCHES
$turns
" | tr -d '\r')
	need "every stretch had it as it should" judge "$with" "$name" <<<"$said"
}
main "$@"; exit
