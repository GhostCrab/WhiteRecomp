#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Walks the App's own pages on a handheld with nobody at it: each argument is a step, done in order, and the first that can't be done
# ends the walk and says where it stands. For the running game there is play.sh.
#
#   device-checks/pages.sh open tap:Settings tap:Mods tap:"Hard Mode" key:DOWN key:RIGHT go:DOWN:"Faster enemy ATB" shot      (from whiterecomp-android/)
#   device-checks/pages.sh --test open tap:Settings tap:Saves shot                                          the test App (-PtestApp)
# Steps (NAME is how a control's name begins, as "screen" lists them: rows have their value behind it):
#   open                 the App from a stopped state, on a woken screen
#   go:DIRECTION:NAME[:MOST]   the D-pad that way (UP DOWN LEFT RIGHT) until NAME has the focus, at most MOST presses (10)
#   a:NAME               A, if NAME has the focus; else nothing is pressed and the walk ends
#   key:NAME             another button: B, X, Y, L1, R1, UP, DOWN, LEFT, RIGHT
#   tap:NAME             a finger on that control. After it the D-pad begins in Settings' sidebar,
#                        whatever was tapped: key:DOWN key:RIGHT goes over to the page
#   text:TEXT            a finger on that text, on Android's own pages too, such as the file picker
#   wait:SECONDS         (each press already waits for the page to stand still)
#   focus, screen        what has the focus; all texts and controls that are visible
#   shot                 a screenshot into OUT, numbered
#   close                the App ended, and Android's home page in front
# A key goes out only while the App is in front. By hand, B on Home left the App, and the presses after it opened three of the owner's
# other apps (ticket 58). Saves is never opened in the real App: it asks the owner's Steam account for their list.
# Env: OUT (a folder; default ${TMPDIR:-/tmp}/whiterecomp-pages). ANDROID_SERIAL and ADB: see adb.sh.
set -euo pipefail
cd "$(dirname "$0")/.."
. device-checks/adb.sh # (adb, open_app, key, press_starting, tap_text, on_screen, read_screen, described)
OUT=${OUT:-${TMPDIR:-/tmp}/whiterecomp-pages}
TEST=0

ends() { echo "STOPPED at the step $step: $1"; exit 1; }
app_in_front() { grep -qE "ResumedActivity: .* $PKG/" <<<"$(activities)"; }
focused() { # the name of what has the focus, read afresh; nothing after a touch
	SCREEN=""
	read_screen || return 1
	grep -F 'focused="true"' <<<"$SCREEN" | described || true
}
presses() { # presses KEYCODE: one key into the App
	app_in_front || ends "the App isn't in front, so no key is sent. In front: $(sed -nE 's/^ *ResumedActivity: .* ([^ ]+\/[^ }]+).*/\1/p' <<<"$(activities)")"
	key "$1"
}
may_open() { [[ $TEST == 1 || "$1" != Sav* ]] || ends "the real App's Saves page asks the owner's Steam account (use --test)"; }
goes() { # goes DIRECTION NAME MOST
	local at="" before still=0 way="" _
	for _ in $(seq 0 "$3"); do
		before=$at
		at=$(focused) || ends "the screen can't be read"
		if [[ -n "$at" && "$at" == "$2"* ]]; then echo "focus: $at"; return 0; fi
		way+=" > ${at:-nothing}"
		# (two presses that move nothing: the end of the page. One can: the first after a touch only shows the focus)
		if [[ "$at" == "$before" ]]; then still=$((still + 1)); else still=0; fi
		[[ $still -lt 2 ]] || ends "$2 isn't $1 of here. The focus went:${way# >}"
		presses "DPAD_$1"
	done
	ends "$2 isn't reached in $3 presses $1. The focus went:${way# >}"
}
main() {
	local step what rest at n=0
	if [[ "${1:-}" == --test ]]; then
		TEST=1 PKG=$PKG.test SAVES_OK=1
		export SYNC_OK=1 # (its Steam is a folder of its own or none: README.md)
		shift
	fi
	[[ $# -gt 0 ]] || { sed -n 's/^#   \(device-checks\/pages\)/\1/p' device-checks/pages.sh; exit 2; }
	mkdir -p "$OUT"
	for step in "$@"; do
		what=${step%%:*} rest=${step#*:}
		case $what in
			open) open_app; soon app_in_front || ends "the App didn't come to the front" ;;
			go) [[ "$rest" == *:* ]] || ends "go:DIRECTION:NAME"
				at=${rest#*:}
				if [[ "$at" =~ ^(.*):([0-9]+)$ ]]; then goes "${rest%%:*}" "${BASH_REMATCH[1]}" "${BASH_REMATCH[2]}"; else goes "${rest%%:*}" "$at" 10; fi ;;
			a) may_open "$rest"
				at=$(focused) || ends "the screen can't be read"
				[[ -n "$rest" && "$at" == "$rest"* ]] || ends "the focus is on \"$at\", so A isn't pressed"
				presses BUTTON_A; sleep 0.7 ;;
			key) case $rest in
					UP | DOWN | LEFT | RIGHT) presses "DPAD_$rest" ;;
					B | X | Y | L1 | R1) presses "BUTTON_$rest"; sleep 0.5 ;;
					*) ends "no such key (A is the step a:NAME)" ;;
				esac ;;
			tap) may_open "$rest"; app_in_front || ends "the App isn't in front"
				SCREEN=""; press_starting "$rest" || ends "no $rest to press"; sleep 0.7 ;;
			text) SCREEN=""; tap_text "$rest" || ends "no such text"; sleep 1 ;;
			wait) sleep "$rest" ;;
			focus) echo "focus: $(focused)" ;;
			screen) on_screen || ends "the screen can't be read" ;;
			shot) n=$((n + 1)); adb exec-out screencap -p > "$OUT/$n.png"; echo "shot: $(host_path "$OUT/$n.png")" ;;
			close) adb shell am force-stop "$PKG"; adb shell input keyevent KEYCODE_HOME ;;
			*) ends "no such step" ;;
		esac
	done
}
main "$@"; exit
