#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# What a change costs in frames: the real game on the Nova one way and then another (two game libraries, or two lines of ff13.cfg with one library), standing in the field where
# the newest save is, measured by the Runtime's own frame lines and the GPU's load. The order is A B B A, so that a
# device getting warmer weighs on both alike: in ticket 13 the second library always ran on a warmer one, and
# nothing told its few more slow frames from the heat's.
#   A   before.so in the Build folder: on-device-build.sh --hooks keeps the library from before the first change, --keep the present one
#   B   obj/libmain.so there: the one Built now
# To measure an option instead, name the same library as A and B, and the option's line in B_LINES (the Metrics display, ticket 45:
# A=.../obj/libmain.so B=.../obj/libmain.so B_LINES=WHITERECOMP_METRICS=minimal). With that line in A_LINES or B_LINES, a run
# whose Metrics window isn't as its line says ends the check.
# It prints a line a run and one a library, and says whether B's slow frames are within what the runs of A differ by, and its
# frame rate within what theirs differ by: where the graphics chip is the limit, the frame rate is what tells. That
# is for a person to weigh: it isn't a PASS or a FAIL. Two runs of A can be close by chance (ticket 14: 64 more of them against 32,
# then none in the other order), so more than that is decided by a second time with ORDER=BAAB and the first one's output in EARLIER. The device's own ff13.cfg, the App's own library and what the App knows
# of the last game are moved aside and come back at the end, also when the run is cut short.
#
# What can be switched in a running game is measured in half the time by display-cost.sh.
#
#   device-checks/frames-check.sh      (from whiterecomp-android/; in the background: about 2 minutes a run, 8 for the four). It takes
#                                      scripts/pc-lock.sh itself, for one run at a time: start it without
# Env: ORDER (default ABBA), SECONDS_EACH (default 60, in windows of 10), A and B (other libraries, by their paths on the
# device), CFG_LINES (lines of ff13.cfg to add, between spaces; they count over the check's own lines of the same key),
# A_LINES and B_LINES (lines for those runs alone, between spaces; over all of these), EARLIER (a file with the output of a run before, of the same two libraries,
# judged together with this one), A_PRESSES and B_PRESSES (buttons pressed in those runs once the field is reached, by the kernel's numbers, between
# spaces, and the last of them once more before the check that the game is still there: what covers the minimap, which that check
# reads, comes up this way, such as the Metrics display at Full with CFG_LINES=WHITERECOMP_BUTTONS=metrics=k101
# B_PRESSES="309 309 309", ticket 46). ANDROID_SERIAL and ADB: see adb.sh.
set -euo pipefail
EARLIER=${EARLIER:+$(realpath "$EARLIER")} # (before the cd: it may be relative)
cd "$(dirname "$0")/.."
. device-checks/adb.sh # (adb, need, load_newest_save, library_into_app, ...: the shared helpers)
ORDER=${ORDER:-ABBA}
A=${A:-$BUILD/before.so}
B=${B:-$BUILD/obj/libmain.so}
WINDOWS=$(( ${SECONDS_EACH:-60} / 10 ))
SETTLE=2 # (windows left out after the field is reached: it loads on for a while)

windows() { adb shell "grep -a 'xrc: android: the last 10 s' $APPLOG || true" | tr -d '\r'; }
window_count() { windows | grep -c . || true; }
put_back() { library_back || true; own_state_back; }
one_run() { # one_run A|B: its line, "LIBRARY FPS OVER20 OVER34 WORST BUSY GPU", into RUNS
	local library=$A have want gpu
	[[ $1 == A ]] || library=$B
	adb shell am force-stop "$PKG"
	need "library $1 is in the App" library_into_app "$library"
	local own=${A_LINES:-}
	[[ $1 == A ]] || own=${B_LINES:-}
	# shellcheck disable=SC2086 # (a line a word; of two lines with one key the first counts)
	write_cfg $own ${CFG_LINES:-} XRC_VK_DRIVER=turnip XRC_MOVIES=bink XRC_RESOLUTION=1280x960 XRC_FXAA=4 XRC_GAME_ARGS=-MSAA=0 XRC_FPS=60 XRC_TOUCH=0 XRC_FRAME_STATS_S=10
	adb shell "rm -f $APPLOG"
	open_app
	need "the game starts" eval 'wait_for_log "Home'"'"'s next action: Play" && press Play && applog_says "xrc: gamepads: " 40'
	need "the field is on the screen" load_newest_save
	local presses=${A_PRESSES:-} button last=""
	[[ $1 == A ]] || presses=${B_PRESSES:-}
	for button in $presses; do pad_press "$button"; sleep 2; last=$button; done
	have=$(window_count)
	want=$((have + SETTLE + WINDOWS))
	while (( $(window_count) < want )); do in_front GameActivity || need "the game stays in front" false; sleep 5; done
	local over
	over=$(adb shell dumpsys window windows | grep -cE 'Window #[0-9]+ .* Metrics\}' || true)
	echo "      (the Metrics display's window: $over; $(adb shell "grep -a '^WHITERECOMP_METRICS' '$CFG' || echo no line of it" | tr -d '\r' | tr '\n' ' '))" # (what a run for it rests on)
	# (runs told apart by the display rest on it: the first line of the key counts, and without one it is off)
	if [[ " ${A_LINES:-} ${B_LINES:-} " == *" WHITERECOMP_METRICS="* || -n "${A_PRESSES:-}${B_PRESSES:-}" ]]; then
		local line level=off
		# shellcheck disable=SC2086
		for line in $own ${CFG_LINES:-}; do
			[[ $line != WHITERECOMP_METRICS=* ]] || { level=${line#*=}; break; }
		done
		if [[ -n "$last" ]]; then # (buttons have changed it: the App's own line says to what)
			level=$(adb shell "sed -n 's/^WHITERECOMP_METRICS=//p' '$CFG'" | tr -d '\r')
			level=${level:-off}
		fi
		if [[ $level == off ]]; then
			need "no Metrics window in a run with the display off" test "$over" = 0
		else
			need "the Metrics window is there in a run with the display on" test "${over:-0}" -gt 0
		fi
	fi
	gpu=$(adb shell 'for i in 1 2 3 4 5 6; do cat /sys/class/kgsl/kgsl-3d0/gpu_busy_percentage; sleep 0.5; done' | tr -d '\r%' | awk '{ b += $1 } END { printf "%.0f", b / NR }')
	[[ -z "$last" ]] || { pad_press "$last"; sleep 2; }
	need "still in the field" on_the_field
	local device
	device=$(adb shell 'echo "$(cat /sys/class/power_supply/battery/temp) $(cat /sys/class/kgsl/kgsl-3d0/gpuclk) $(cat /sys/class/kgsl/kgsl-3d0/temp)"' | tr -d '\r' |
		awk '{ printf "battery %.1f C, GPU %.0f MHz %.0f C", $1 / 10, $2 / 1e6, $3 / 1000 }')
	RUNS+=$(windows | tail -"$WINDOWS" | sed -nE 's/.*: ([0-9]+) frames \(([0-9.]+) fps, the worst ([0-9.]+) ms\); the main thread busy (-?[0-9]+)%.*, ([0-9]+) over 20 ms, ([0-9]+) over 34 ms.*/\2 \3 \4 \5 \6/p' \
		| awk -v name="$1" -v gpu="$gpu" '{ fps += $1; if ($2 > worst) worst = $2; busy += $3; slow += $4; slower += $5 }
			END { printf "%s %.1f %d %d %.1f %.0f %s\n", name, fps / NR, slow, slower, worst, busy / NR, gpu }')$'\n'
	tail -2 <<<"$RUNS" | head -1 | awk '{ printf "      %s: %s fps, %s frames over 20 ms, %s over 34, the worst %s ms, main thread %s%%, GPU %s%%, ", $1, $2, $3, $4, $5, $6, $7 }'
	echo "$device"
}

earlier_runs() { # the runs' lines in EARLIER, as RUNS has them
	[[ -z "$EARLIER" ]] || sed -nE 's/^ +([AB]): ([0-9.]+) fps, ([0-9]+) frames over 20 ms, ([0-9]+) over 34, the worst ([0-9.]+) ms, main thread (-?[0-9]+)%, GPU ([0-9]+)%.*/\1 \2 \3 \4 \5 \6 \7/p' "$EARLIER"
}
together() { # of RUNS' lines on its input: a line a library, and what they say
	awk 'NF { n[$1]++; fps[$1] += $2; slow[$1] += $3; if (!($1 in low) || $3 < low[$1]) low[$1] = $3; if ($3 > high[$1]) high[$1] = $3
			if (!($1 in least) || $2 < least[$1]) least[$1] = $2; if ($2 > most[$1]) most[$1] = $2 }
		END { for (l in n) printf "      %s: %.2f fps, %.0f frames over 20 ms a run, in %d runs\n", l, fps[l] / n[l], slow[l] / n[l], n[l]
			if (n["A"] < 2 || !n["B"]) exit
			apart = slow["B"] / n["B"] - slow["A"] / n["A"]; spread = high["A"] - low["A"]
			printf "      B has %+.0f of them a run; the runs of A differ by %d\n", apart, spread
			printf "      B has %+.2f fps; the runs of A differ by %.2f\n", fps["B"] / n["B"] - fps["A"] / n["A"], most["A"] - least["A"]
			if (apart <= spread) print "      within what chance does"
			else if (n["A"] < 4) print "      not decided: keep this output in a file, and run it again with ORDER=BAAB EARLIER=<that file>"
			else print "      more than chance does: look for the cause" }'
}

# (the run is one function, read whole before it starts, and the call ends the file with exit on its line: an
# edit to this file during a run can't change what the running copy does next)
main() {
	local i there
	RUNS=""
	nova_only
	[[ -z "$EARLIER" || -n "$(earlier_runs)" ]] || { echo "no runs in $EARLIER"; exit 1; }
	no_game_running || { echo "the game is running on the device: close it first"; exit 1; }
	for i in "$A" "$B"; do
		there=$(on_device "$i")
		[[ "$there" == there ]] || { echo "no $i on the device: on-device-build.sh --hooks or --keep makes it"; exit 1; }
	done
	trap put_back EXIT
	library_back # (what a cut-off run left aside)
	own_state_aside
	library_aside
	for (( i = 0; i < ${#ORDER}; i++ )); do
		echo "== run $((i + 1)) of ${#ORDER}: ${ORDER:i:1}"
		pc_lock
		one_run "${ORDER:i:1}"
		pc_unlock
	done
	echo "== together"
	{ earlier_runs; echo "$RUNS"; } | together
	check_result
}
main "$@"; exit
