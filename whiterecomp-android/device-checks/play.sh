#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Plays the game running on a handheld with nobody at it: each argument is a step, done in order. It presses the Runtime's on-screen
# buttons, or with pad: the handheld's own controller. The on-screen buttons know only the Nova's 1280x960 screen, and fight only the
# Thor Max's 1920x1080; every other step works on both. The step start starts the game.
#
#   device-checks/play.sh START wait:4 A wait:5 shot      (from whiterecomp-android/)
#   device-checks/play.sh start:XRC_BOOST=0 load dock options advanced down:12 pad:A shot log:'whiterecomp: options' quit
# Steps:
#   A B X Y L1 R1 L2 R2 START SELECT   a button (SELECT skips a paused cutscene: START wait:2 SELECT)
#   pad:BUTTON[,SECONDS]               the same on the controller, or L3 R3 UP DOWN LEFT RIGHT, or the kernel's number of any
#                                      other (306 and 309 are the Nova's extra ones), held that long (0.15 s)
#   hold:BUTTON,SECONDS                pad: that lets the next steps go on meanwhile (a shot of what holding it does)
#   stick:X,Y,SECONDS                  the left stick held, which walks: X right, Y down, in percent (stick:0,-100,5 runs on)
#   camera:X,Y,SECONDS                 the right one, which turns the camera (camera:40,0,1)
#   start[:KEY=VALUE,...]              the App opened and Play pressed, until the game takes input. The device's own ff13.cfg is kept aside
#                                      first, and the game gets a copy with these lines in place of its own
#   quit                               Quit in the Dock, and the device's own ff13.cfg back (any later check brings it back too)
#   load[:NUMBER]                      from the game's start to the field, with the newest save, which is the owner's: loaded, not written.
#                                      With a number, refused unless ff13-NUMBER.dat is the newest: load:12 for a test copy just pushed
#   fight                              Thor Max, from load of the chapter 7 test copy (saves-*/steam/ff13-01.dat): into its first battle,
#                                      with the paradigm in which nobody does damage, so it stands until someone acts. The walk is timed at speed 1.5x:
#                                      start:XRC_BOOST_SPEED=1.5
#   dock                               Start + Select, which opens the Dock
#   options                            from the game: the Dock, and Options in it. The first row has the focus
#   advanced                           from there: its Advanced page, the first row again
#   down:ROWS up:ROWS                  that many quick presses of the D-pad. A row of the options by counting takes a third of a second,
#                                      by its name (adb.sh's scroll_to) two seconds a look. After a touch, the first only shows the focus
#   wait:SECONDS
#   shot                               a screenshot; all of a run's are joined in OUT, three to a row (half size;
#                                      needs Python with Pillow)
#   log:PATTERN                        the last ten lines of the game's log with that (grep -E)
#   gpu                                the GPU's load and clock over 20 s
#   frames                             the Runtime's last six 30 s windows
# The saves are the owner's: take a shot before every A on a save screen, and save only into a new slot. In the game's lists of saves
# Y is Delete, LEFT and RIGHT go through them, and the newest comes first.
# Env: OUT (default ${TMPDIR:-/tmp}/whiterecomp-play.png). ANDROID_SERIAL and ADB: see adb.sh.
set -euo pipefail
cd "$(dirname "$0")/.."
. device-checks/adb.sh # (adb, host_path)
OUT=${OUT:-${TMPDIR:-/tmp}/whiterecomp-play.png}

pad_code() { # pad_code BUTTON: its number to the kernel (input-event-codes.h)
	case $1 in
		A) echo 304 ;; B) echo 305 ;; X) echo 307 ;; Y) echo 308 ;; L1) echo 310 ;; R1) echo 311 ;; L2) echo 312 ;; R2) echo 313 ;;
		SELECT) echo 314 ;; START) echo 315 ;; L3) echo 317 ;; R3) echo 318 ;;
		[0-9]*) echo "$1" ;;
		*) echo "no button $1 (they are in this script's header)" >&2; return 1 ;;
	esac
}
start_game() { # start_game KEY=VALUE...
	local line
	no_game_running || { echo "a game is running already"; return 1; }
	cfg_back # (what a cut-off run left aside)
	[[ "$(on_device "$CFG")" == there ]] || { echo "no ff13.cfg on the device: run device-checks/game-start-check.sh first"; return 1; }
	adb shell "cp '$CFG' '$CFG.aside' && rm -f '$APPLOG'"
	for line in "$@"; do adb shell "sed -i '/^${line%%=*}=/d' '$CFG' && echo '$line' >> '$CFG'"; done
	open_app
	wait_for_log "Home's next action: Play" && press Play && applog_says "xrc: gamepads: " 30 || { echo "the game doesn't start"; return 1; }
}
quit_game() {
	if quit_from_dock && no_game_process; then cfg_back; return; fi
	echo "the game didn't quit: it runs on, with the device's own ff13.cfg still aside (quit again, or the next start brings it back)"
	return 1
}
rows() { for _ in $(seq "$2"); do pad_dpad "$1" 0.06; done; } # rows UP|DOWN COUNT
pad() { # pad BUTTON[,SECONDS]
	local code seconds=0.15
	case ${1%%,*} in UP | DOWN | LEFT | RIGHT) pad_dpad "${1%%,*}" "$([[ "$1" != *,* ]] || echo "${1#*,}")"; return ;; esac
	code=$(pad_code "${1%%,*}")
	[[ "$1" != *,* ]] || seconds=${1#*,}
	pad_press "$code" "$seconds"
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
join_shots() { # join_shots FILE...: three to a row at half size, into OUT
	python - "$(host_path "$OUT")" "$@" <<'PY'
import sys
from PIL import Image
shots = [Image.open(p).convert('RGB') for p in sys.argv[2:]]
shots = [s.resize((s.width // 2, s.height // 2)) for s in shots]
width, height = shots[0].size
sheet = Image.new('RGB', (min(3, len(shots)) * width, (len(shots) + 2) // 3 * height))
for i, s in enumerate(shots):
    sheet.paste(s, (i % 3 * width, i // 3 * height))
sheet.save(sys.argv[1])
PY
}

# (the run is one function, read whole before it starts, and the call ends the file with exit on its line: an
# edit to this file during a run can't change what the running copy does next)
main() {
	local step a lines shots=()
	[[ $# -gt 0 ]] || { sed -n '/^# Steps:/,/^set /p' device-checks/play.sh; exit 2; }
	for step in "$@"; do
		case $step in A | B | X | Y | L[12] | R[12] | START | SELECT)
			nova_only
			break ;;
		esac
	done
	[[ "$1" == start* ]] || game_process_up || { echo "the game isn't running (the step start starts it)"; exit 1; }
	work=$(mktemp -d)
	trap 'rm -rf "$work"' EXIT
	for step in "$@"; do
		case $step in
			A) touch_at 1087 850 ;; B) touch_at 1207 730 ;; X) touch_at 967 730 ;; Y) touch_at 1087 610 ;;
			L1) touch_at 66 95 ;; R1) touch_at 1213 95 ;; L2) touch_at 66 235 ;; R2) touch_at 1213 235 ;;
			START) touch_at 740 85 ;; SELECT) touch_at 540 85 ;;
			pad:*) pad "${step#pad:}" ;;
			hold:*,*) pad "${step#hold:}" & sleep 0.6 ;;
			stick:*,*,*) IFS=, read -ra a <<<"${step#stick:}"; pad_stick LEFT "${a[@]}" ;;
			camera:*,*,*) IFS=, read -ra a <<<"${step#camera:}"; pad_stick RIGHT "${a[@]}" ;;
			load) load_newest_save || exit 1 ;;
			load:*) load_newest_save "${step#load:}" || exit 1 ;;
			fight) fight_wide || exit 1 ;;
			start | start:*) IFS=, read -ra lines <<<"${step#start}"; start_game "${lines[@]#:}" || exit 1 ;;
			quit) quit_game || exit 1 ;;
			dock) start_and_select ;;
			options) start_and_select; dock_says "is open" || exit 1; pad_dpad DOWN; pad_dpad DOWN; pad_press 304; soon log_has "the Dock shows the options" || exit 1 ;;
			advanced) pad_dpad DOWN 2.5; pad_press 304; sleep 0.3 ;;
			down:*) rows DOWN "${step#down:}" ;;
			up:*) rows UP "${step#up:}" ;;
			log:*) adb shell "grep -aE '${step#log:}' '$APPLOG' | tail" | cut -c1-200 ;;
			wait:*) sleep "${step#wait:}" ;;
			shot) adb exec-out screencap -p > "$work/${#shots[@]}.png"; shots+=("$(host_path "$work/${#shots[@]}.png")") ;;
			gpu) gpu ;;
			frames) frames ;;
			*) echo "no step $step (they are in this script's header)"; exit 2 ;;
		esac
	done
	wait # (for what is still held)
	(( ${#shots[@]} == 0 )) || { join_shots "${shots[@]}"; echo "$(host_path "$OUT")"; }
}
main "$@"; exit
