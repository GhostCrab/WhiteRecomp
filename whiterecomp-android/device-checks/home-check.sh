#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Seam 2 for the Launcher (ticket 10): Home, Settings and Builds on a connected handheld, worked with injected
# controller keys and taps (both reach the Launcher's Views, though not the game), judged by what the screen shows.
#   1. installs the debug APK (built first) and opens it as its icon does: Home's next action is Play, and no game starts
#      by itself. The device needs the game files and a game library (game-start-check.sh puts them there)
#   2. by controller: D-pad, A, B and L1/R1 through Home, Builds, Settings and back, but never into Saves, which would ask Steam. Where a press moves the focus, exactly
#      one control has it, whole on the screen
#   3. by touch: Builds, Settings, a tab and Back by taps; and through all of these pages no file has held up the screen (SlowWork.java)
#   4. Home's other states, and the step of setup each button leads to, by touch and by controller: the library moved aside (Build), an empty game folder
#      (Download), none (Set up). The game folder is renamed and the library moved within its own storage, never copied
#      or deleted, and both come back at the end, also when the run is cut short. After a run whose device went away,
#      the next run puts them back first. What the App knows of the last game is moved aside the same way, and so is game_dir.txt
#      where the game is on an SD card or in another folder. Where setup's Prepare step was never done, it downloads and unpacks what
#      a Build needs first (112 MB, internet needed), and that is deleted again at the end
#      (a run cut short leaves it: the App's next use of the step takes it up). In setup the Build follows that step by itself (ticket 35):
#      this check takes it back while the step runs, since it takes minutes and stays in the Builds' history
#   5. a screen narrower than 600dp (the display density raised for a moment): Settings has its tabs in a row. Android
#      makes the Launcher again for that, here on a setup whose last step is done by then: it says so
#   6. A on Play starts the game, which is then stopped
# One device takes one check at a time, and Android takes 2 s to read its screen out: all of it is about 90 s on the Nova.
# After a change, one half alone answers sooner. Saves a screenshot of each page to CACHE. Prints PASS or FAIL per check; exits non-zero when any check fails.
#
#   device-checks/home-check.sh             all of the above   (from whiterecomp-android/)
#   device-checks/home-check.sh --pages     1 to 3 alone
#   device-checks/home-check.sh --states    1 and 4 to 6 alone
# Env: CACHE (default ${TMPDIR:-/tmp}/whiterecomp-home). ANDROID_SERIAL and ADB: see adb.sh. Needs JAVA_HOME (JDK 17)
# and ANDROID_HOME.
set -euo pipefail
cd "$(dirname "$0")/.."
. device-checks/adb.sh # (adb, check, open_app, press, read_screen, ...: the shared helpers)
CACHE=${CACHE:-${TMPDIR:-/tmp}/whiterecomp-home}
APPDIR=/sdcard/Android/data/$PKG/files
GAMEDIR="$APPDIR/FINAL FANTASY XIII" # (or the place chosen in the App: main asks the device)
was_prepared="" # (done, begun or never: setup's Prepare step on this device before this check)
case ${1:-} in
	"" | --pages | --states) half=${1:-} ;;
	*) echo "usage: device-checks/home-check.sh [--pages | --states]"; exit 2 ;;
esac

picked_is() { # picked_is <name>: that tab is the picked one
	local picked
	read_screen || return 1
	picked=$(grep -F 'selected="true"' <<<"$SCREEN" | grep -F 'clickable="true"' | described)
	[[ "$picked" == "$1" ]] || { echo "      (picked: ${picked:-nothing})"; return 1; }
}
tabs_in_a_row() { # tabs_in_a_row: Settings' first two tabs stand beside each other, not above
	local a b
	read_screen || return 1
	a=$(grep -F 'content-desc="Options"' <<<"$SCREEN" | sed -E 's/.*bounds="\[[0-9]+,([0-9]+)\].*/\1/')
	b=$(grep -F 'content-desc="Storage"' <<<"$SCREEN" | sed -E 's/.*bounds="\[[0-9]+,([0-9]+)\].*/\1/')
	[[ -n "$a" && "$a" == "$b" ]]
}
tabs_in_a_sidebar() { ! tabs_in_a_row && screen_has "Options"; }
wait_for_game() { for _ in 1 2 3 4 5 6 7 8 9 10; do in_front GameActivity && return 0; sleep 1; done; return 1; }

no_build_wanted() { adb shell "run-as $PKG rm -f files/builds/wanted.txt"; } # (as the App does after a no to a metered connection)
game_folder_aside() { adb shell "test ! -e '$GAMEDIR' || test -e '$GAMEDIR.aside' || mv '$GAMEDIR' '$GAMEDIR.aside'"; }
game_folder_back() { # (rmdir, never rm: only the empty folder this script made may go)
	adb shell "test ! -e '$GAMEDIR.aside' || { rmdir '$GAMEDIR' 2> /dev/null; test ! -e '$GAMEDIR' && mv '$GAMEDIR.aside' '$GAMEDIR'; }"
}
place_aside() { adb shell "test ! -e '$APPDIR/game_dir.txt' || mv '$APPDIR/game_dir.txt' '$APPDIR/game_dir.aside'"; }
place_back() { adb shell "test ! -e '$APPDIR/game_dir.aside' || mv '$APPDIR/game_dir.aside' '$APPDIR/game_dir.txt'"; }
find_place() { # GAMEDIR as the App has it: the folder game_dir.txt names, if there is one
	local chosen
	chosen=$(adb shell "cat '$APPDIR/game_dir.txt' 2> /dev/null || true" | tr -d '\r' | head -1)
	[[ -z "$chosen" ]] || GAMEDIR=$chosen
	echo "      (the game's place: $GAMEDIR)"
}
narrow_density() { # a density at which this screen, held sideways, is 512dp wide: 400 on the Nova, 600 on the Thor Max
	local size
	size=$(adb shell wm size | tr -d '\r' | sed -n 's/.*Physical size: //p')
	echo $(( (${size%x*} > ${size#*x} ? ${size%x*} : ${size#*x}) * 160 / 512 ))
}
put_back() {
	adb shell am force-stop "$PKG" || true
	adb shell wm density reset || true
	adb shell "run-as $PKG sh -c 'if grep -qx home-check files/setup-welcomed.txt 2> /dev/null; then rm files/setup-welcomed.txt; fi'" || true
	[[ "$was_prepared" != never ]] || adb shell "run-as $PKG rm -rf files/build" || true # (this check's own)
	[[ "$was_prepared" != never && "$was_prepared" != begun ]] || no_build_wanted || true
	game_folder_back && place_back && library_back && last_game_back || echo "NOT PUT BACK: the game's files, library or last game's marks are still aside; run this script again with the device connected"
}
state() { # state <action> <line> <text> <screenshot>: opened afresh, Home shows the first two, and the button leads to setup at the
	# step that has the text
	open_app
	check "Home's next action is $1" wait_for_log "Home's next action: $1"
	check "Home says: $2" screen_has "$2"
	shot "$4"
	check "$1 can be pressed" press "$1"
	check "it leads to setup: $3" screen_has "$3"
	shot "$4-step"
}

# (the run is one function, read whole before it starts, and the call ends the file with exit on its line: an
# edit to this file during a run can't change what the running copy does next)
main() {
	mkdir -p "$CACHE"
	echo "== build and install"
	./gradlew -q :app:assembleDebug
	if game_process_up; then echo "the game is running on the device: close it first"; exit 1; fi
	install_app
	trap put_back EXIT
	place_back; find_place; game_folder_back; library_back # (what a cut-off run left aside)
	last_game_aside

	echo "== Home, ready to play"
	open_app
	if ! wait_for_log "Home's next action: Play"; then
		echo "Home doesn't say Play: this device lacks the game files or a library (device-checks/game-start-check.sh)"; exit 1
	fi
	sleep 2
	check "opening the App starts no game by itself" no_game_running
	check "Home says that it is ready" screen_has "Ready to play."

	[[ "$half" == --states ]] || pages
	[[ "$half" == --pages ]] || states
	check "no crash logged" no_crash_logged
	echo "(screenshots: $(host_path "$CACHE"))"
	check_result
}
pages() {
	echo "== by controller"
	check "Builds can be tapped" press "Builds" # (after a touch Android shows no focus until a key is pressed)
	key BUTTON_B BUTTON_A
	check "after a touch, A only shows the focus, on Builds where the Player was" focus_is "Builds"
	key DPAD_RIGHT; check "right: Settings" focus_is "Settings"
	key DPAD_DOWN; check "down: Play" focus_is "Play"
	shot home-play
	key DPAD_UP DPAD_LEFT BUTTON_A
	check "A opens Builds, on Now" picked_is "Now"; check "with the focus there" focus_is "Now"
	shot builds-now
	key BUTTON_R1; check "R1: History" picked_is "History"; check "with the focus there" focus_is "History"
	shot builds-history
	key BUTTON_R1 BUTTON_R1 BUTTON_L1; check "R1 stays at the last tab, and L1 goes back: Now" picked_is "Now"
	key BUTTON_B; check "B goes back to Home, on Builds" focus_is "Builds"
	key DPAD_RIGHT BUTTON_A
	check "A opens Settings, on Options" picked_is "Options"; check "with the focus there" focus_is "Options"
	check "Settings has its sidebar" tabs_in_a_sidebar
	shot settings-options
	key DPAD_DOWN; check "down: Storage has the focus" focus_is "Storage"; check "Options is still the one shown" picked_is "Options"
	key BUTTON_A; check "A picks Storage" picked_is "Storage"
	key BUTTON_R1; check "R1: Steam" picked_is "Steam"
	# (past Saves by the focus alone, which picks nothing: opened, that tab asks Steam for the owner's list. It did on 2026-12-24)
	key DPAD_DOWN DPAD_DOWN DPAD_DOWN DPAD_DOWN DPAD_DOWN; need "down five times: Help has the focus" focus_is "Help"; check "Steam is still the one shown" picked_is "Steam"
	key BUTTON_A; check "A picks Help" picked_is "Help"; check "with the focus there" focus_is "Help"
	shot settings-help
	key BUTTON_B; check "B goes back to Home, on Settings" focus_is "Settings"

	echo "== by touch"
	check "Settings can be tapped" press "Settings"
	check "a tab can be tapped" press "Steam"
	check "and is picked" picked_is "Steam"
	check "Back can be tapped" press "Back"
	check "it goes back to Home" screen_has "Ready to play."
	check "no file held up the screen on the way through the pages" screen_not_held_up

}
states() {
	echo "== Home's other states"
	library_aside
	was_prepared=$(adb shell "run-as $PKG sh -c 'if [ ! -e files/build ]; then echo never; elif [ -e files/build/download ] || [ \$(grep -c = files/build/prepared.txt) != 2 ]; then echo begun; else echo done; fi'" | tr -d '\r')
	open_app
	check "Build can be pressed" press "Build"
	# (setup's Prepare step runs by itself the first time: 112 MB from GitHub, 12 s on the Thor Max. The Build would follow by itself, and
	# is taken back meanwhile. With the step done before, setup waits at the Build for a press)
	if [[ "$was_prepared" != "done" ]]; then
		check "setup prepares the Build by itself" wait_for_log "Prepare: "
		no_build_wanted
		check "and gets it done" wait_for_log "Prepare is done" 180
	fi
	state Build "The game's files are here. Next comes the Build for this device." "Build the game" home-build
	key BUTTON_B
	check "B goes back to Home" screen_has "The game's files are here. Next comes the Build for this device."
	key DPAD_DOWN BUTTON_A
	check "by controller, Build leads there too, on its button" focus_is "Build"
	shot home-build-later
	key DPAD_UP; check "up: Back" focus_is "Back"
	key BUTTON_A; check "A on Back goes to Home" press "Build"
	game_folder_aside
	adb shell "mkdir '$GAMEDIR'"
	local due="Sign in to Steam" # (the next step, unless the device is signed in already)
	[[ "$(adb shell "run-as $PKG grep -c '^token=.' files/steam-account.txt 2>/dev/null" | tr -d '\r')" != 1 ]] || due="Download the game"
	state Download "The game's files are missing." "$due" home-download
	adb shell "rmdir '$GAMEDIR'"
	place_aside
	# (as after Start on the Welcome step; taken away again at the end where it wasn't there)
	adb shell "run-as $PKG sh -c 'test -e files/setup-welcomed.txt || echo home-check > files/setup-welcomed.txt'"
	state "Set up" "The game isn't on this device yet." "Where the game goes" home-set-up
	check "App storage has the focus, to be chosen with A" focus_starts "App storage: "
	place_back
	game_folder_back
	library_back

	echo "== a screen narrower than 600dp"
	SCREEN=""
	adb shell wm density "$(narrow_density)"
	check "the Launcher, made again, is still in setup, which is done" screen_has "Step 8 of 8: Done"
	check "Go to Home can be tapped" press "Go to Home"
	check "it goes to Home" screen_has "Ready to play."
	check "no crash logged" no_crash_logged
	check "Home fits: Play can be reached" focus_after_key "Play"
	shot narrow-home
	check "Settings can be tapped" press "Settings"
	check "its tabs stand in a row" tabs_in_a_row
	key BUTTON_R1 BUTTON_R1 BUTTON_R1 BUTTON_R1 BUTTON_R1 BUTTON_R1 BUTTON_R1
	check "R1 reaches the last tab, which is scrolled into view" focus_is "Help"
	shot narrow-settings
	adb shell wm density reset

	echo "== Play, by controller"
	open_app
	check "everything is back in place" wait_for_log "Home's next action: Play"
	key DPAD_DOWN
	check "Play has the focus" focus_is "Play"
	key BUTTON_A
	check "A starts the game" wait_for_game
}
focus_starts() { # focus_starts <text>: the name of what has the focus begins so
	local name
	key DPAD_DOWN # (after a touch the first press only shows the focus)
	read_screen || return 1
	name=$(grep -F 'focused="true"' <<<"$SCREEN" | described)
	[[ "$name" == "$1"* ]] || { echo "      (the focus is on \"$name\")"; return 1; }
}
focus_after_key() { key DPAD_DOWN; focus_is "$1"; }
main "$@"; exit
