#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Plays the game running on the Nova with nobody at it: each argument is a step, done in order. It presses the Runtime's
# on-screen buttons (Android's injected gamepad keys don't reach the game; adb.sh's pad_press does, for a check of a controller's button), so a real controller stays untested here, and it
# knows only the Nova's 1280x960 screen. Start the game first: device-checks/game-start-check.sh --no-push.
#
#   device-checks/play.sh START wait:4 A wait:5 shot      (from whiterecomp-android/)
# Steps:
#   A B X Y L1 R1 L2 R2 START SELECT   a button (SELECT skips a paused cutscene: START wait:2 SELECT)
#   stick:DX,DY,SECONDS                the left stick held: DX right, DY down, 150 is all the way (stick:0,-150,5 runs on)
#   wait:SECONDS
#   shot                               a screenshot; all of a run's are joined side by side in OUT (half size; needs
#                                      Python with Pillow)
#   gpu                                the GPU's load and clock over 20 s
#   frames                             the Runtime's last six 30 s windows
# The saves are the owner's: take a shot before every A on a save screen, and save only into a new slot.
# Env: OUT (default ${TMPDIR:-/tmp}/whiterecomp-play.png). ANDROID_SERIAL and ADB: see adb.sh.
set -euo pipefail
cd "$(dirname "$0")/.."
. device-checks/adb.sh # (adb, host_path)
OUT=${OUT:-${TMPDIR:-/tmp}/whiterecomp-play.png}

press() { adb shell input swipe "$1" "$2" "$1" "$2" 150; } # (held 150 ms: a tap can fall between two of the game's looks)
stick() { # stick DX DY SECONDS
	local x=$((250 + $1)) y=$((700 + $2))
	adb shell "input motionevent DOWN 250 700; input motionevent MOVE $((250 + $1 / 2)) $((700 + $2 / 2)); input motionevent MOVE $x $y; sleep $3; input motionevent UP $x $y"
}
gpu() {
	adb shell 'g=/sys/class/kgsl/kgsl-3d0; for i in 1 2 3 4 5 6 7 8 9 10 11 12 13 14 15 16 17 18 19 20; do echo "$(cat $g/gpu_busy_percentage) $(cat $g/gpuclk)"; sleep 1; done' \
		| tr -d '\r%' | awk '{b += $1; c += $NF} END {printf "GPU busy %.0f%%, clock %.0f MHz (%d s)\n", b / NR, c / NR / 1e6, NR}'
}
frames() {
	local windows
	windows=$(adb shell "grep 'xrc: android: the last' /sdcard/Android/data/$PKG/files/ff13.log | tail -6" | tr -d '\r')
	[[ -n "$windows" ]] || { echo "no 30 s window yet"; return; }
	sed -E 's/^xrc: android: //; s/; the main thread busy ([^ ]+).*; frames: /; main thread \1; /; s/; the main thread.s core.*; at /; at /' <<<"$windows"
}
join_shots() { # join_shots FILE...: side by side at half size, into OUT
	python - "$(host_path "$OUT")" "$@" <<'PY'
import sys
from PIL import Image
shots = [Image.open(p).convert('RGB') for p in sys.argv[2:]]
shots = [s.resize((s.width // 2, s.height // 2)) for s in shots]
row = Image.new('RGB', (sum(s.width for s in shots), shots[0].height))
x = 0
for s in shots:
    row.paste(s, (x, 0))
    x += s.width
row.save(sys.argv[1])
PY
}

# (the run is one function, read whole before it starts, and the call ends the file with exit on its line: an
# edit to this file during a run can't change what the running copy does next)
main() {
	local step a shots=()
	[[ $# -gt 0 ]] || { sed -n '4,20p' "device-checks/play.sh"; exit 2; }
	contains "$(adb shell wm size)" "960x1280" || contains "$(adb shell wm size)" "1280x960" \
		|| { echo "not the Nova's 1280x960 screen: the buttons would be elsewhere"; exit 1; }
	adb shell pidof "$PKG:game" > /dev/null || { echo "the game isn't running"; exit 1; }
	work=$(mktemp -d)
	trap 'rm -rf "$work"' EXIT
	for step in "$@"; do
		case $step in
			A) press 1087 850 ;; B) press 1207 730 ;; X) press 967 730 ;; Y) press 1087 610 ;;
			L1) press 66 95 ;; R1) press 1213 95 ;; L2) press 66 235 ;; R2) press 1213 235 ;;
			START) press 740 85 ;; SELECT) press 540 85 ;;
			stick:*,*,*) IFS=, read -ra a <<<"${step#stick:}"; stick "${a[@]}" ;;
			wait:*) sleep "${step#wait:}" ;;
			shot) adb exec-out screencap -p > "$work/${#shots[@]}.png"; shots+=("$(host_path "$work/${#shots[@]}.png")") ;;
			gpu) gpu ;;
			frames) frames ;;
			*) echo "no step $step (they are in this script's header)"; exit 2 ;;
		esac
	done
	(( ${#shots[@]} == 0 )) || { join_shots "${shots[@]}"; echo "$(host_path "$OUT")"; }
}
main "$@"; exit
