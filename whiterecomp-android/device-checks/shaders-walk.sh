#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# What pops in, on a graphics driver that has compiled nothing yet: the newest save loaded, and a fixed way walked, with the device's own
# list of shader combinations and its Shader packs put aside. Do it once without and once with what is to be judged, and compare. First
# done in ticket 68, whose Comments have its numbers.
#
#   device-checks/shaders-walk.sh NAME [KEY=VALUE,...]          with these lines in ff13.cfg; a minute and a half (from whiterecomp-android/)
#   device-checks/shaders-walk.sh --load NAME [KEY=VALUE,...]   up to the area's appearing, where most of it happens; a minute
#   device-checks/shaders-walk.sh --counters                    first, for the numbers of what came late or was left out: the App plays with a
#                                                               changed copy of the Runtime's vk_d3d9.c (runtime-copy.sh; its "back" afterwards)
#   without the starter list: XRC_VK_PLIST_SEED=                the game waiting: XRC_VK_PIPE_WAIT_MS=100,XRC_VK_PIPE_BURST_MS=0
#
# It prints how much the device's list grew, and leaves NAME-list.bin, NAME.log and the film NAME.mp4 in CACHE. A list that has been where
# the walk goes grows by nothing whatever else is true: that shows the list works, not how much it covers. The save is the owner's:
# loaded, never written. List, packs, ff13.cfg and the last game's marks come back at the end, also when the run is cut short.
# With WHITERECOMP_PACK=keep the packs stay in place and the list alone is put aside: the walk on what has been prepared.
# Env: CACHE (default ${TMPDIR:-/tmp}/whiterecomp-walk), WHITERECOMP_BUNDLE for --counters. ANDROID_SERIAL and ADB: see adb.sh.
set -euo pipefail
cd "$(dirname "$0")/.."
. device-checks/adb.sh # (adb, nova_only, cfg_back, last_game_aside, no_game_running, host_path)
CACHE=${CACHE:-${TMPDIR:-/tmp}/whiterecomp-walk}
FILES=/sdcard/Android/data/$PKG/files
FILM=/sdcard/whiterecomp-walk.mp4

# (the packs are in the App's private folder, which run-as reaches; vk_pipelines.bin beside the Runtime's files is what an App before them left)
lists_back() {
	adb shell "for f in vk_pipelist.bin vk_pipelines.bin; do test ! -e $FILES/\$f.aside || mv $FILES/\$f.aside $FILES/\$f; done" &&
		adb shell "run-as $PKG sh -c 'test ! -e files/shaders.aside || { rm -rf files/shaders && mv files/shaders.aside files/shaders; }'"
}
put_back() {
	adb shell "am force-stop $PKG; rm -f $FILM" || true
	lists_back && cfg_back && last_game_back || echo "NOT PUT BACK: the device's shader list, cache or ff13.cfg is still beside it as .aside; run this script again with the device connected"
}
counters() { # a copy of vk_d3d9.c that logs its own counters every tenth frame
	local from=${WHITERECOMP_BUNDLE:?set it to the unpacked Bundle}/runtime/vk_d3d9.c copy anchor
	mkdir -p "$CACHE"
	copy=$CACHE/vk_d3d9.c
	for anchor in 'static unsigned long long pw_frame, n_pipe_waited;' 'if (e->ahead) {' 'if (vlog && frame_no % 600 == 0) {'; do
		[[ "$(grep -cF "$anchor" "$from")" == 1 ]] || { echo "vk_d3d9.c has changed: \"$anchor\" isn't there once"; exit 1; }
	done
	LC_ALL=C sed -e 's/static unsigned long long pw_frame, n_pipe_waited;/& static unsigned long long walk_late;/' -e 's/if (e->ahead) {/& walk_late++;/' \
		-e 's/if (vlog && frame_no % 600 == 0) {/if (frame_no % 10 == 0) xrc_log("walk: %.0f ms, new %llu, begun ahead %llu, still to make %d, listed but late %llu, draws left out %llu, waited %.0f ms\\n", now_ms(), pl_recorded, pl_warmed, (int)pj_pending, walk_late, n_pipe_waits, xrc_pw_total_ms);\n\t&/' \
		"$from" > "$copy"
	bash device-checks/runtime-copy.sh build "$copy" || { rm -f "$copy"; exit 1; }
	rm -f "$copy"
	bash device-checks/runtime-copy.sh in
}
summary() { # summary LOG: from the counters' lines, if the game had them
	awk '/^walk: / { gsub(/[a-z,:]+/, " "); t = $1; new = $2; late = $5; left = $6; waited = $7
			if (n++ && left - before >= 30) { if (!from) from = last; to = t }
			last = t; before = left }
		END { if (!n) { print "no counters in this game (--counters, first)"; exit }
			printf "new %d, listed but late %d, draws left out %d, waited %d ms; things missing for about %.1f s\n", new, late, left, waited, (to - from) / 1000 }' "$1"
}
main() {
	local walk=1 name film grown
	if [[ "${1:-}" == --counters ]]; then nova_only; no_game_running || { echo "a game is running"; exit 1; }; counters; exit; fi
	if [[ "${1:-}" == --load ]]; then walk=0; shift; fi
	name=${1:-}
	[[ -n "$name" && "$name" != -* && $# -le 2 ]] || { sed -n '/^#   device-checks/,/^#   without/p' device-checks/shaders-walk.sh; exit 2; }
	nova_only
	no_real_sync
	no_game_running || { echo "a game is running"; exit 1; }
	mkdir -p "$CACHE"
	trap put_back EXIT
	lists_back # (what a cut-off run left aside)
	last_game_aside
	adb shell "for f in vk_pipelist.bin vk_pipelines.bin; do test ! -e $FILES/\$f || mv $FILES/\$f $FILES/\$f.aside; done"
	[[ "${WHITERECOMP_PACK:-}" == keep ]] || adb shell "run-as $PKG sh -c 'test ! -e files/shaders || mv files/shaders files/shaders.aside'"
	bash device-checks/play.sh "start${2:+:$2}"
	adb shell screenrecord --size 640x480 --bit-rate 6000000 --time-limit 120 "$FILM" & film=$!
	bash device-checks/play.sh load wait:3
	[[ $walk == 0 ]] || bash device-checks/play.sh stick:0,-100,8 stick:60,-80,4 stick:0,-100,8 stick:-60,-80,4 stick:0,-100,6
	adb shell pkill -INT screenrecord || true
	wait $film || true
	bash device-checks/play.sh quit
	adb pull "$FILES/vk_pipelist.bin" "$(host_path "$CACHE/$name-list.bin")" > /dev/null 2>&1
	adb pull "$APPLOG" "$(host_path "$CACHE/$name.log")" > /dev/null 2>&1
	adb pull "$FILM" "$(host_path "$CACHE/$name.mp4")" > /dev/null 2>&1
	grown=$(( ($(wc -c < "$CACHE/$name-list.bin") - 12) / 272 ))
	echo "$name: the device's list grew by $grown; $(summary "$CACHE/$name.log")"
	echo "$(host_path "$CACHE")/$name.mp4"
}
main "$@"; exit
