#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# What the Metrics display costs in frames: off and Full in turn within one running game on the Nova, standing in the field where the
# newest save is, with the graphics chip as the limit. One start for all of it, and neighbouring stretches share the device's warmth: about
# four minutes, where frames-check.sh takes nine for four starts. That one is for two game libraries, or options read at the start alone.
# The stretches run on the device by themselves, so a busy PC doesn't touch them. The display's options are the default ones; the
# device's own ff13.cfg is kept aside and comes back, also when the run is cut short.
#
#   device-checks/display-cost.sh      (from whiterecomp-android/; in the background)
# It prints a line a stretch (the Runtime's 5 s windows, and the processor time of the App's own threads in the game's process), then the
# mean of each and how far the stretches without the display are apart by themselves. What that means is for a person to say.
# Env: PAIRS (default 3), SECONDS_EACH (default 20), LINES_ADDED (lines of ff13.cfg over these, between commas:
# WHITERECOMP_METRICS_STYLE=pill). ANDROID_SERIAL and ADB: see adb.sh.
set -euo pipefail
cd "$(dirname "$0")/.."
. device-checks/adb.sh # (adb, need, on_pad, cfg_back, pc_lock, ...: the shared helpers)
PAIRS=${PAIRS:-3}
SECONDS_EACH=${SECONDS_EACH:-20}
GAME=XRC_RESOLUTION=4096x3072,XRC_FRAME_STATS_S=5,XRC_BOOST=0,WHITERECOMP_BUTTONS=metrics=k101,WHITERECOMP_METRICS=off

# (on the device: 309 is the Nova's extra button k101. Three presses go from off to Full, one from there to off)
STRETCHES=$(cat <<'EOS'
game=$(pidof $pkg:game); files=/sdcard/Android/data/$pkg/files
press() { sendevent $e 1 309 1; sendevent $e 0 0 0; sleep 0.15; sendevent $e 1 309 0; sendevent $e 0 0 0; sleep 0.5; }
level() { sed -n 's/^WHITERECOMP_METRICS=//p' $files/ff13.cfg; }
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
	sleep $seconds
	after=$(cpu)
	fps=$(windows | tail -n +$((had + 2)) | sed -nE 's/.*\(([0-9.]+) fps.*/\1/p' | tr '\n' ' ')
	echo "$1 $(level) fps $fps cpu $((after - before)) gpu $(tr -d ' %' < /sys/class/kgsl/kgsl-3d0/gpu_busy_percentage)"
}
for i in $(seq $pairs); do
	stretch off
	press; press; press
	stretch full
	press
done
EOS
)
judge() { # of the stretches on its input
	awk '{ sum = n = cpu = 0; for (i = 4; $i != "cpu"; i++) { sum += $i; n++ }
			if (n == 0 || $1 != $2) { print "      not measured: " $0; bad = 1; next }
			fps = sum / n; cpu = $(i + 1); gpu = $(i + 3)
			printf "      %-4s %.2f fps, %d ms of the processor, GPU %s%%\n", $1, fps, cpu, gpu
			if (gpu < 95) idle = 1
			runs[$1]++; all[$1] += fps; work[$1] += cpu
			if (!($1 in low) || fps < low[$1]) low[$1] = fps; if (fps > high[$1]) high[$1] = fps }
		END { if (bad || !runs["off"] || !runs["full"]) exit 1
			printf "      Full has %+.2f fps; the stretches without it differ by %.2f\n", all["full"] / runs["full"] - all["off"] / runs["off"], high["off"] - low["off"]
			printf "      the App'"'"'s threads: %.1f%% of one core at Full\n", work["full"] / runs["full"] / seconds / 10
			if (idle) print "      the graphics chip was not the limit all the time" }' seconds="$SECONDS_EACH"
}
put_back() {
	pc_unlock
	# (by the Dock: a game that is killed is one that Home reports as closed by Android)
	no_game_running || bash device-checks/play.sh quit || true
	adb shell am force-stop "$PKG" || true
	cfg_back || true
}

# (the run is one function, read whole before it starts, and the call ends the file with exit on its line: an
# edit to this file during a run can't change what the running copy does next)
main() {
	local said
	nova_only
	no_game_running || { echo "the game is running on the device: close it first"; exit 1; }
	pc_lock
	trap put_back EXIT
	need "the game stands in the field" bash device-checks/play.sh "start:$GAME${LINES_ADDED:+,$LINES_ADDED}" load wait:8
	pc_unlock
	said=$(on_pad "pkg=$PKG; pairs=$PAIRS; seconds=$SECONDS_EACH; $STRETCHES" | tr -d '\r')
	need "every stretch had the display as it should" judge <<<"$said"
}
main "$@"; exit
