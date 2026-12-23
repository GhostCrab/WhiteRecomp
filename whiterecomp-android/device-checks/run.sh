#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Runs several device checks one after the other, and ends with one line for each: PASS, or FAIL with what failed. Some leave the game
# running (game-start-check.sh) and the others refuse to start then, so it closes the game after each. The device's own
# ff13.cfg, which game-start-check.sh changes, comes back at the end, also when the run is cut short.
# Its time is the checks' own (README.md, "Device checks"): name those the change needs, or run it in the background.
#
#   device-checks/run.sh                                        the set below, about 13 minutes   (from whiterecomp-android/)
#   device-checks/run.sh "options-check.sh --game" home-check.sh   those, each with its options in one argument
# Env: CACHE (default ${TMPDIR:-/tmp}/whiterecomp-run: each check's output), and the checks' own. ANDROID_SERIAL and ADB:
# see adb.sh.
set -euo pipefail
cd "$(dirname "$0")/.."
. device-checks/adb.sh # (adb, game_process_up: the shared helpers)
LOGS=${CACHE:-${TMPDIR:-/tmp}/whiterecomp-run}
ALL=("home-check.sh --pages" "home-check.sh --states" "loader-check.sh --loading" "loader-check.sh --endings" "options-check.sh --screen"
	"options-check.sh --game" "options-check.sh --touch" "buttons-check.sh --hook" "buttons-check.sh --page" "buttons-check.sh --controller"
	"buttons-check.sh --refused" "buttons-check.sh --game" "dock-check.sh --hook" "dock-check.sh --game" "dock-check.sh --touch" "game-end-check.sh" "game-start-check.sh --no-push")

own_cfg_back() { adb shell "test ! -e '$CFG.run' || mv '$CFG.run' '$CFG'"; }
put_back() {
	adb shell am force-stop "$PKG" || true
	own_cfg_back || echo "NOT PUT BACK: the device's own ff13.cfg is beside it as ff13.cfg.run; run this script again with the device connected"
}

# (the run is one function, read whole before it starts, and the call ends the file with exit on its line: an
# edit to this file during a run can't change what the running copy does next)
main() {
	local one name log started results="" words
	[[ $# -gt 0 ]] || set -- "${ALL[@]}"
	for one in "$@"; do
		[[ -f "device-checks/${one%% *}" ]] || { echo "no device-checks/${one%% *}"; exit 2; }
	done
	mkdir -p "$LOGS"
	if game_process_up; then echo "the game is running on the device: close it first"; exit 1; fi
	trap put_back EXIT
	own_cfg_back # (what a cut-off run left)
	adb shell "test ! -e '$CFG' || cp '$CFG' '$CFG.run'"
	for one in "$@"; do
		name=${one// /}
		log=$LOGS/${name//.sh/}.log
		started=$SECONDS
		read -ra words <<<"$one"
		echo "== $one"
		if bash "device-checks/${words[0]}" "${words[@]:1}" > "$log" 2>&1; then
			results+="PASS  $one ($((SECONDS - started)) s)"$'\n'
		else
			failed=1
			results+="FAIL  $one ($((SECONDS - started)) s): $(host_path "$log")"$'\n'
			results+=$({ grep -a '^FAIL' "$log" || tail -2 "$log"; } | indent)$'\n'
		fi
		adb shell am force-stop "$PKG"
	done
	echo; printf '%s' "$results"
	check_result
}
main "$@"; exit
