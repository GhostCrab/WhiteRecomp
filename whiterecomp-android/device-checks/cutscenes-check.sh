#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Seam 2 for cutscenes from MP4s (ticket 80), on the Nova or the Thor Max with the real game: which file each one plays from, whole, with its sound, by
# the Runtime's log. Nothing long is played through (the owner, 2026-12-28): the opening movie is looked at for some seconds, and what
# has to be seen whole is z020 (28 s) under the name of a middle cutscene.
#   --original   the opening movie's original, whole and with no MP4 there, though MP4s come first. Then a new game, whose first cutscene
#                is the second of z016 (at 183886044): its stand-in has no index, which the App writes as it is opened, so its MP4 plays.
#                (Without one the MP4 isn't found and the game stands on black: seen in ticket 80, before the App wrote them)
#   --none       the opening from its MP4, beside its whole original. Then the same middle cutscene with an index and no MP4
#   --short      the middle one's place taken by the short MP4, with the index that fits it: every frame, and the sound to the end
#   --options    the opening's MP4 beside a stand-in with the original's player first, darker and without color. Then the middle
#                cutscene's own MP4, for its subtitles: paused, resumed, and skipped
# Each part is one start of the game, of a minute or two. A new game writes no Save, and none is loaded. The movie folder, ff13.cfg, the
# media volume and what the App knows of the last game come back at the end, also when the run is cut short. The colors are for the eye, or for
# whoever compares the pictures with the MP4's frames.
#
#   device-checks/cutscenes-check.sh [--original | --none | --short | --options]    (all without an argument; from whiterecomp-android/)
#
# Env: CLIPS, a folder outside the repo with z000_us.win32.mp4, z016_us.win32_183886044.mp4 and z020_us.win32.mp4 made from the
# Player's own originals, and z016_us.win32.wmp.heads (cutscene.sh index). CACHE (default ${TMPDIR:-/tmp}/whiterecomp-cutscenes:
# the pictures and each part's log). ANDROID_SERIAL and ADB: see adb.sh.
set -euo pipefail
cd "$(dirname "$0")/.."
. device-checks/adb.sh # (adb, check, need, own_state_aside, title_menu, ...: the shared helpers)
CACHE=${CACHE:-${TMPDIR:-/tmp}/whiterecomp-cutscenes}
MOVIES=""
OPENING=z000_us.win32 MIDDLE=z016_us.win32 PLACE=183886044 SHORT=z020_us.win32 SHORT_FRAMES=848
LOUD=8 # (of 15: Android's record leaves out what is too quiet, which at 3 was a third of the short clip)
BTN_A=304 BTN_START=315 BTN_SELECT=314

log_of_game() { adb shell "cat $APPLOG 2> /dev/null || true" < /dev/null | tr -d '\r' | sed 's#/storage/[^:(]*/white_data/movie/##g'; } # (the folder's name has spaces)
says() { # says REGEX [SECONDS]: a line of the Runtime's log, the folders taken out of it
	local log
	for _ in $(seq $(( ${2:-1} * 2 ))); do
		log=$(log_of_game)
		grep -qE -- "$1" <<<"$log" && return 0
		sleep 0.5
	done
	echo "      (no line of the log is like: $1)"
	return 1
}
says_not() { local log; log=$(log_of_game); [[ -n "$log" ]] && ! grep -E -- "$1" <<<"$log" | indent | grep .; }
start_with() { # start_with KEY=VALUE...: the game with the device's own options, less these, nothing drawn over it, and the
	# controller looked for again and again: with "Once" the game took no press on the Thor Max (2026-12-28)
	local line
	adb shell "cp '$CFG.aside' '$CFG'; rm -f '$APPLOG'"
	for line in "$@" XRC_TOUCH=0 WHITERECOMP_METRICS=off XRC_PAD_ONCE=0; do adb shell "sed -i '/^${line%%=*}=/d' '$CFG' && echo '$line' >> '$CFG'" < /dev/null; done
	open_app
	wait_for_log "Home's next action: Play" && press Play && applog_says "xrc: gamepads: " 30
}
pictures() { # pictures NAME SECONDS...: that long after the opening was opened, taken by the device itself, which is quicker, and raw:
	# screencap -p takes half a minute beside the game
	local name=$1 t
	shift
	adb shell "$MAIN_SCREEN i=0; until grep -aqE 'BinkOpen: .*$OPENING.*(Bink2 \(|the game opened)' $APPLOG; do sleep 0.05; i=\$((i + 1)); [ \$i -lt 600 ] || exit 1; done
		z=\$(date +%s%N); for t in $*; do w=\$((t * 1000 - (\$(date +%s%N) - z) / 1000000)); [ \$w -le 0 ] || sleep \$((w / 1000)).\$(printf %03d \$((w % 1000)))
		screencap \$d /data/local/tmp/whiterecomp-cutscene-\$t; done" < /dev/null || return 1
	for t in "$@"; do fetch "$t" "$name-$t"; done
}
# (for the device's shell: which screen the game is on where there are two, as the Thor Max has)
# shellcheck disable=SC2016
MAIN_SCREEN='d=$(dumpsys SurfaceFlinger --display-id | sed -n "1s/^Display \([0-9]*\).*/-d \1/p");'
fetch() { # fetch T NAME: the device's raw screenshot T as NAME.png
	adb pull "/data/local/tmp/whiterecomp-cutscene-$1" "$(host_path "$CACHE")/$2.raw" > /dev/null 2>&1
	adb shell "rm -f /data/local/tmp/whiterecomp-cutscene-$1" < /dev/null
	python - "$(host_path "$CACHE/$2")" <<'PY'
import os, sys
from PIL import Image
raw = open(sys.argv[1] + '.raw', 'rb').read()
size = tuple(int.from_bytes(raw[at:at + 4], 'little') for at in (0, 4))
Image.frombytes('RGBA', size, raw[16:16 + size[0] * size[1] * 4]).convert('RGB').save(sys.argv[1] + '.png')
os.remove(sys.argv[1] + '.raw')
PY
}
stand_in() { # stand_in NAME.wmp: a stand-in there, with neither index nor MP4 of the check's names: whatever is there is only renamed
	local name aside=()
	(( $(adb shell "stat -c %s '$MOVIES/$1'" < /dev/null | tr -d '\r') <= 1048576 )) || bash device-checks/cutscene.sh cut "$1" || return 1
	for name in "$1.heads" "$OPENING.mp4" "${MIDDLE}_$PLACE.mp4"; do
		[[ "$(on_device "$MOVIES/$name")" == none ]] || aside+=("$name")
	done
	(( ${#aside[@]} == 0 )) || bash device-checks/cutscene.sh away "${aside[@]}"
}
picture() { adb shell "$MAIN_SCREEN screencap \$d /data/local/tmp/whiterecomp-cutscene-now" < /dev/null; fetch now "$1"; }
to_the_title() { # Start skips the opening movie
	at_the_title > /dev/null && return 0
	for _ in $(seq 16); do pad_press $BTN_START; sleep 1.2; at_the_title > /dev/null && return 0; done
	at_the_title
}
wide() { on_pad "$WIDE_LOOK
look; $1; rm -f \$f;" | tr -d '\r'; } # wide COMMAND: said by the Thor Max of its own screen
at_the_title() { if [[ $WIDE == 1 ]]; then [[ "$(wide screen)" == title ]]; else title_menu; fi; }
red_of() { # red_of WIDE_X WIDE_Y NOVA_X NOVA_Y: the same place of the picture on the Thor Max and on the Nova
	if [[ $WIDE == 1 ]]; then wide "at $1 $2; echo \$r"; else red_at "$3" "$4"; fi
}
at_new_game() { local red; red=$(red_of 285 770 190 633) && (( red < 110 )); } # the hand's shadow; left of the hand on the lines below
at_yes() { local red; red=$(red_of 873 602 582 521) && (( red > 150 )); } # the hand itself; before No it stands a line further down
up_until() { # up_until COMMAND: the D-pad up until the hand stands there
	local held
	# (one press can move by several lines: with the owner's speed of 3x on the Thor Max 0.1 s went round all three lines of the title, and
	# 0.05 s by both lines of the question, back to No each time. So each is held for another time than the one before)
	for held in 0.05 0.02 0.1 0.05 0.15 0.02 0.2 0.1 0.05 0.02; do
		sleep 0.7
		! "$1" || return 0
		pad_dpad UP "$held"
	done
	sleep 0.7
	"$1"
}
question_shown() { local red; red=$(red_of 300 870 200 700) && (( red > 50 && red < 150 )); } # (white on the title, black in the list of Saves)
stopped() { # stopped WHY
	picture stopped
	log_of_game > "$CACHE/stopped.log"
	echo "      ($1: stopped.png)"
	! grep -q "in the background" "$CACHE/stopped.log" || echo "      (the game went into the background meanwhile: the screen off, or the lid shut?)"
	return 1
}
new_game() { # NEW GAME is above LOAD GAME, where the title begins when there are Saves; then Normal, and Yes, which is above No. A is
	# pressed only where the hand was seen: LOAD GAME leads to the owner's Saves
	to_the_title || { stopped "the title isn't seen"; return 1; }
	up_until at_new_game || { stopped "the hand isn't seen at NEW GAME"; return 1; }
	pad_press $BTN_A
	sleep 1.5 # (the three modes slide in where the three choices were)
	pad_press $BTN_A
	soon question_shown || { stopped "the question about the difficulty isn't seen"; return 1; }
	up_until at_yes || { stopped "the hand isn't seen at Yes"; return 1; }
	pad_press $BTN_A
	says "BinkOpen: .*$MIDDLE.wmp" 40 || { stopped "no cutscene began"; return 1; }
}
skip_scene() { # pause, and Skip there, until the log has the cutscene closed
	local _
	for _ in 1 2 3; do
		pad_press $BTN_START; sleep 1.2; pad_press $BTN_SELECT
		says "Bink: ${MIDDLE}_$PLACE.mp4 closed after" 4 > /dev/null && return 0
	done
	stopped "it isn't skipped"
}
seconds_open() { log_of_game | sed -n "s/.*Bink: ${MIDDLE}_$PLACE.mp4 closed after \([0-9.]*\) s.*/\1/p" | head -1; }
silent_within() { for _ in $(seq "$1"); do sound_stopped > /dev/null && return 0; sleep 1; done; sound_stopped; } # silent_within SECONDS
heard() { # heard SECONDS [AGO]: Android's record has sound in nine tenths of so many seconds, up to now or so many seconds ago
	sound_history | awk -v want="$1" -v ago="${2:-0}" 'NR == 1 { now = $1 - ago; next } $1 <= now && now - $1 <= want { n++ } END { exit !(n >= want * 2 * 0.9) }' \
		|| { echo "      (it was silent for part of the last $1 s)"; return 1; }
}
end_game() { # end_game PART
	log_of_game > "$CACHE/$1.log"
	# (the Thor Max with its lid shut fell asleep and woke five times in one playback, and presses went nowhere)
	check "the game was in front all along" says_not "xrc: android: in the background"
	adb shell am force-stop "$PKG"
	no_game_process
}

original() {
	echo "== the opening's original, with no MP4 of it; the middle cutscene's MP4 with the index that the App writes"
	need "the middle one's stand-in has no index" stand_in "$MIDDLE.wmp"
	need "its MP4 is put there" bash device-checks/cutscene.sh put "$CLIPS/${MIDDLE}_$PLACE.mp4"
	need "the game starts" start_with XRC_MOVIES=mp4
	check "pictures of the opening" pictures original 6 20
	check "it plays from its original, though MP4s come first" says "BinkOpen: $OPENING.wmp: not from its MP4 \(no MP4"
	need "a new game reaches the middle cutscene" new_game
	check "by the App's own index it plays from its MP4" says "BinkOpen: ${MIDDLE}_$PLACE.mp4 \(the game opened $MIDDLE.wmp at $PLACE\), 1280x720, 6480 frames" 5
	end_game original
}
none() {
	local took
	echo "== the opening's MP4 beside its whole original; the middle cutscene with an index and no MP4"
	need "the middle one is a stand-in" stand_in "$MIDDLE.wmp"
	need "both are put there" bash device-checks/cutscene.sh put "$CLIPS/$OPENING.mp4" "$CLIPS/$MIDDLE.wmp.heads"
	need "the game starts" start_with XRC_MOVIES=mp4
	check "pictures of the opening" pictures mp4 6 20
	check "it plays from its MP4" says "BinkOpen: $OPENING.mp4 \(the game opened $OPENING.wmp at 16\), 1280x720, 5160 frames"
	check "with sound" heard 10
	need "a new game reaches the middle cutscene" new_game
	check "it is skipped for want of its MP4" says "BinkOpen: $MIDDLE.wmp: skipped \(no MP4"
	check "and is over at once" says "Bink: ${MIDDLE}_$PLACE.mp4 closed after" 15
	took=$(seconds_open); echo "      (over after ${took:-more than 15} s)"
	picture index-no-mp4
	check "the opening showed no black frame and left none out" says "Bink: $OPENING.mp4 closed after .* 0 black\), .* 0 skipped"
	end_game none
}
short() {
	echo "== a short MP4 in the middle one's place, from its first frame to its last"
	local work
	work=$(mktemp -d)
	cp "$CLIPS/$SHORT.mp4" "$work/${MIDDLE}_$PLACE.mp4"
	sed "s/^$PLACE .*/$PLACE $SHORT_FRAMES 1280 736 10000000 333667/" "$CLIPS/$MIDDLE.wmp.heads" > "$work/$MIDDLE.wmp.heads"
	need "the middle one is a stand-in" stand_in "$MIDDLE.wmp"
	need "both are put there" bash device-checks/cutscene.sh put "$work/${MIDDLE}_$PLACE.mp4" "$work/$MIDDLE.wmp.heads"
	rm -r "$work"
	need "the game starts" start_with XRC_MOVIES=mp4
	need "a new game reaches the middle cutscene" new_game
	check "with the index it plays from its MP4" says "BinkOpen: ${MIDDLE}_$PLACE.mp4 \(the game opened $MIDDLE.wmp at $PLACE\), 1280x720, $SHORT_FRAMES frames" 5
	sleep 14; picture short
	# (the scene goes on in black for as long as its own cutscene has: the game lets go of a cutscene at the frame it knows as the last. So the
	# rest is skipped once the short one's sound is over, and the line about the frames comes then)
	need "its sound comes to its end" silent_within 25
	sound_history > "$CACHE/short-sound.txt"
	check "with unbroken sound until then" heard 16 4 # (Android's record reaches back some 20 s)
	need "the rest of the scene is skipped" skip_scene
	check "every frame decoded, none black, none left out" says "Bink: ${MIDDLE}_$PLACE.mp4 closed .* at frame $SHORT_FRAMES of $SHORT_FRAMES; .*\($SHORT_FRAMES frames decoded, 0 black\), .* 0 skipped"
	end_game short
}
options() {
	echo "== the opening's MP4 beside a stand-in, with the picture's options; the middle cutscene's own MP4, paused, resumed and skipped"
	need "the middle one is a stand-in" stand_in "$MIDDLE.wmp"
	need "the MP4s and the index are put there" bash device-checks/cutscene.sh put "$CLIPS/$OPENING.mp4" "$CLIPS/${MIDDLE}_$PLACE.mp4" "$CLIPS/$MIDDLE.wmp.heads"
	need "the opening's original is cut down" bash device-checks/cutscene.sh cut "$OPENING.wmp"
	need "the game starts" start_with XRC_MOVIES=bink XRC_MOVIE_BRIGHTNESS=70 XRC_MOVIE_CONTRAST=80 XRC_MOVIE_SATURATION=0 XRC_MOVIE_COLORS=original
	check "pictures of the opening" pictures options 6 20
	check "it plays from its MP4 also when originals come first" says "BinkOpen: $OPENING.mp4 \(the game opened $OPENING.wmp at 16\)"
	check "the options reached the cutscenes' shader" says "movie shader: saturation 0%, contrast 80%, brightness 70%"
	need "a new game reaches the middle cutscene" new_game
	check "with the index it plays from its own MP4" says "BinkOpen: ${MIDDLE}_$PLACE.mp4 \(the game opened $MIDDLE.wmp at $PLACE\), 1280x720, 6480 frames" 5
	sleep 12; picture subtitles
	pad_press $BTN_START; sleep 1; picture paused
	sleep 2; picture still-paused
	check "paused: the same picture" cmp -s "$CACHE/paused.png" "$CACHE/still-paused.png"
	check "and no sound" sound_stopped
	pad_press $BTN_START; sleep 3; picture resumed
	check "resumed: another picture" eval '! cmp -s "$CACHE/still-paused.png" "$CACHE/resumed.png"'
	check "and sound again" heard 2
	check "skipped: it is closed" skip_scene
	sleep 6; picture after-skip
	end_game options
}
volume() { adb shell "cmd media_session volume --stream 3 --get" < /dev/null | sed -n 's/.*volume is \([0-9]*\) .*/\1/p'; }
put_back() {
	adb shell am force-stop "$PKG" || true
	[[ -z "$VOLUME" ]] || adb shell "cmd media_session volume --stream 3 --set $VOLUME" > /dev/null < /dev/null || true
	[[ -z "$VOLUME" || "$(volume)" == "$VOLUME" ]] || echo "NOT PUT BACK: the media volume, which was $VOLUME" # (a device that fell asleep meanwhile kept the louder one)
	no_game_process || true
	[[ ! -d "$KEEP" ]] || bash device-checks/cutscene.sh back || echo "NOT PUT BACK: the movie folder; run device-checks/cutscene.sh back"
	own_state_back
}
main() {
	local part parts=(original none short options) f
	case ${1:-} in
		"") ;;
		--original | --none | --short | --options) parts=("${1#--}") ;;
		*) sed -n '/^#   --/,/^#$/p' device-checks/cutscenes-check.sh; exit 2 ;;
	esac
	: "${CLIPS:?the folder with the MP4s (this script\'s header)}"
	for f in "$OPENING.mp4" "${MIDDLE}_$PLACE.mp4" "$SHORT.mp4" "$MIDDLE.wmp.heads"; do [[ -f "$CLIPS/$f" ]] || { echo "no $CLIPS/$f"; exit 2; }; done
	WIDE=1
	if ! wide_screen; then # (the places on the title are known on the Thor Max's screen and on the Nova's)
		WIDE=0
		nova_only
	fi
	MOVIES=$(bash device-checks/cutscene.sh folder)
	no_game_running || { echo "a game runs on the device: close it first"; exit 1; }
	mkdir -p "$CACHE"
	KEEP=${KEEP:-$(cd .. && pwd)/.tmp/cutscenes-$(adb get-serialno | tr -dc 'A-Za-z0-9.')}
	export KEEP
	[[ ! -d "$KEEP" ]] || { echo "cutscenes of another check are on the device: device-checks/cutscene.sh back first"; exit 1; }
	VOLUME=$(volume)
	[[ -n "$VOLUME" ]] || { echo "the device doesn't say its media volume"; exit 1; }
	trap put_back EXIT
	adb shell "cmd media_session volume --stream 3 --set $LOUD" > /dev/null < /dev/null
	own_state_aside
	for part in "${parts[@]}"; do
		"$part"
		need "the movie folder is as before" bash device-checks/cutscene.sh back
	done
	check "no crash logged" no_crash_logged
	echo "(pictures and logs: $(host_path "$CACHE"))"
	check_result
}
main "$@"; exit
