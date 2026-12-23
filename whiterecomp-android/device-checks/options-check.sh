#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Seam 2 for the options (tickets 12, 25): Settings' Options tab, the Runtime's ff13.cfg and the Dock's options tell the same
# story. On the Nova with the game files and a game library (game-start-check.sh puts them there).
#   --screen  the tab alone, with an ff13.cfg of the check's own: it shows what the file says, a value picked and a booster
#             switched on by controller are in the file at once, every line the App doesn't know is still there, B goes back
#             through Advanced, and what is changed in the file meanwhile shows the next time the tab opens
#   --game    a graphics option (frame rate) and a booster (game speed) set by touch in the App take effect in the game, by
#             the Runtime's own log lines; a booster and a graphics option changed in the Dock count at once and show in the App; and the
#             anti-aliasing the game is given at Play is the one that the App shows
#   --touch   On-screen buttons, in three starts: Auto has them until a button of the built-in controller is pressed, Always on
#             keeps them then, which is the Build's own hook (game-hooks/touch_controls.c), and Off never shows them
# No save is loaded or written. The device's own ff13.cfg, and what the App knows of the last game, are moved aside and come back at the end,
# also when the run is cut short. About a minute per part.
# Prints PASS or FAIL per check; exits non-zero when any check fails.
#
#   device-checks/options-check.sh [--screen | --game | --touch]      (all without an argument; from whiterecomp-android/)
# Env: CACHE (default ${TMPDIR:-/tmp}/whiterecomp-options: the screenshots). ANDROID_SERIAL and ADB: see adb.sh. Needs
# JAVA_HOME (JDK 17) and ANDROID_HOME.
set -euo pipefail
cd "$(dirname "$0")/.."
. device-checks/adb.sh # (adb, check, need, open_app, press, focus_is, ...: the shared helpers)
CACHE=${CACHE:-${TMPDIR:-/tmp}/whiterecomp-options}
case ${1:-} in
	"" | --screen | --game | --touch) part=${1:-} ;;
	*) echo "usage: device-checks/options-check.sh [--screen | --game | --touch]"; exit 2 ;;
esac

# (the run is one function, read whole before it starts, and the call ends the file with exit on its line: an
# edit to this file during a run can't change what the running copy does next)
main() {
	mkdir -p "$CACHE"
	nova_only
	if game_process_up; then echo "the game is running on the device: close it first"; exit 1; fi
	echo "== build and install"
	./gradlew -q :app:assembleDebug
	adb install -r app/build/outputs/apk/debug/app-debug.apk > /dev/null
	trap own_state_back EXIT
	own_state_aside
	case $part in
		"") screen; game; touch_buttons ;;
		--screen) screen ;;
		--game) game ;;
		--touch) touch_buttons ;;
	esac
	check "no crash logged" no_crash_logged
	echo "(screenshots: $(host_path "$CACHE"))"
	check_result
}
buttons_are() { # buttons_are shown|hidden: by the red of a point on the on-screen A, where the bar under the opening movie is
	# black without it. A screenshot that can't be read is neither
	local red
	red=$(red_at 1087 895) || return 1
	[[ "$(( red > 20 ? 1 : 0 ))" == "$([[ $1 == shown ]] && echo 1 || echo 0)" ]] || { echo "      (the point's red is $red)"; return 1; }
}
start_with() { # start_with TOUCH: the game started with that XRC_TOUCH, on its opening movie
	write_cfg "XRC_VK_DRIVER=turnip" "XRC_MOVIES=bink" "XRC_TOUCH=$1"
	adb shell "rm -f $APPLOG"
	open_app
	wait_for_log "Home's next action: Play" && press Play && applog_says "xrc: gamepads: " 30
	sleep 2
}
touch_buttons() {
	echo "== the on-screen buttons"
	need "the game starts, on Auto" start_with 1
	check "the buttons are there" buttons_are shown
	pad_press 310; sleep 1
	check "a press of the controller hides them" buttons_are hidden
	need "the game starts, on Always on" start_with 2
	check "the buttons are there" buttons_are shown
	pad_press 310; sleep 1
	check "a press of the controller leaves them (a game library Built without the hook fails here)" buttons_are shown
	shot always-on
	need "the game starts, on Off" start_with 0
	check "there are no buttons" buttons_are hidden
	check "and the game is on the screen" in_front GameActivity
}
screen() {
	echo "== the tab shows the file"
	write_cfg "# mine" "XRC_FPS=30" "XRC_UNKNOWN=x y" "XRC_FXAA=2" "XRC_BOOST=1" "XRC_BOOST_GIL=1" "XRC_MENU_KEYS=XRC_FPS"
	need "the Options tab opens" open_options
	check "with what the file says" shows "Resolution: 1280 x 960" "Frame rate: 30" "Anti-aliasing: FXAA 2x"
	check "and says when a change applies" screen_has "A change applies the next time the game starts."
	shot options
	page_down
	check "the boosters too" shows "Boosters: On" "Max gil: On" "Max CP: Off"
	page_up

	echo "== by controller"
	key BUTTON_A DPAD_RIGHT DPAD_UP DPAD_UP DPAD_UP DPAD_DOWN DPAD_RIGHT # (up to the Back button, and from the tabs into the list)
	focus_is "Resolution: 1280 x 960" || key DPAD_RIGHT
	need "the first option has the focus" focus_is "Resolution: 1280 x 960"
	key BUTTON_A
	check "A opens the resolutions, on the default, the screen's own size" focus_is "1280 x 960 (default)"
	check "none of another shape is there" none_shown "1280 x 720"
	key DPAD_DOWN DPAD_DOWN DPAD_DOWN DPAD_DOWN DPAD_DOWN BUTTON_A
	check "the button after the last shows the other shapes too, and goes to them" focus_is "640 x 360"
	shot resolutions
	key BUTTON_B
	check "B leaves them, back on the option" focus_is "Resolution: 1280 x 960"
	key DPAD_DOWN BUTTON_A
	check "A opens the frame rates, on the one picked" focus_is "30"
	shot values
	key BUTTON_B
	check "B leaves them, back on the option" focus_is "Frame rate: 30"
	key BUTTON_A DPAD_DOWN DPAD_DOWN BUTTON_A
	check "a value picked shows, with the focus on its option" focus_is "Frame rate: 90"
	key DPAD_DOWN DPAD_DOWN DPAD_DOWN DPAD_DOWN DPAD_DOWN BUTTON_A
	check "A switches a booster on" focus_is "Max stats: On"
	check "both are in ff13.cfg, and every other line is as it was" cfg_is "# mine" "XRC_FPS=90" "XRC_UNKNOWN=x y" "XRC_FXAA=2" "XRC_BOOST=1" \
		"XRC_BOOST_GIL=1" "XRC_MENU_KEYS=XRC_FPS" "XRC_BOOST_STATS=1"
	check "Advanced can be pressed" press_below "Advanced"
	check "it shows the rest" shows "Graphics driver: Turnip" "Anisotropic filtering: 16x"
	shot advanced
	key BUTTON_B
	check "B goes back to the first options" shows "Frame rate: 90"
	key BUTTON_B
	check "and once more to Home" screen_has "FINAL FANTASY XIII"

	echo "== changed meanwhile, as an older game's menu does"
	write_cfg "XRC_FPS=60" "XRC_NO_SHADOWS=1" "XRC_MENU_KEYS=XRC_FPS,XRC_NO_SHADOWS"
	check "Settings can be pressed" press Settings
	check "the tab shows the change, with the App open all along" shows "Frame rate: 60" "Shadows: Off"
	page_down
	check "and the boosters are off again" shows "Boosters: Off" "Max stats: Off"
}
game() {
	echo "== set in the App, by touch"
	write_cfg "XRC_VK_DRIVER=turnip"
	need "the Options tab opens" open_options
	check "Frame rate can be pressed" press "Frame rate: 60"
	check "30 can be picked" press "30"
	page_down
	check "Game speed can be pressed" press "Game speed: 1x"
	check "1.5x can be picked" press "1.5x"
	check "the App shows both, and Boosters on with them" shows "Boosters: On" "Game speed: 1.5x"
	key BUTTON_B
	need "Play can be pressed" press Play

	echo "== in the game"
	need "the game takes input" applog_says "xrc: gamepads: " 30
	check "the graphics option took effect: the 30 fps limit" applog_says "xrc: frame limiter: on (a 30 fps limit)" 1
	check "the booster took effect: speed 150%, all the others off" applog_says "xrc: boosters (the F1 menu): game speed 150%, CP x1, item drops default" 1
	check "ff13.cfg gives the game the anti-aliasing the App shows" cfg_has "XRC_FXAA=4"
	check "and the screen's own size" cfg_has "XRC_RESOLUTION=1280x960"
	check "and no MSAA under it" cfg_has "XRC_GAME_ARGS=-MSAA=0"
	sleep 2
	need "the Dock shows the options" open_dock_options
	check "with what the App picked" scroll_to "Frame rate: 30"
	check "Frame rate can be pressed" press "Frame rate: 30"
	check "60 can be picked" press "60 (default)"
	check "the game goes over to it at once" applog_last_says "xrc: frame limiter: on" " (no FIFO"
	check "the boosters are further down" scroll_to "Max gil: Off"
	check "Max gil can be pressed" press "Max gil: Off"
	check "the game has it at once" applog_last_says "xrc: boosters: speed 1.50x, max stats off, max gil" " on"
	shot dock-options
	touch_at 300 500
	need "a tap beside it closes the Dock" dock_says "is closed"
	clear_log
	need "Quit is pressed in the Dock, twice" quit_from_dock
	need "the game ends, and Home is back" wait_for_log "Home's next action: Play" 10

	echo "== back in the App"
	need "Settings can be pressed" press Settings
	check "the App shows the frame rate picked in the game" shows "Frame rate: 60"
	check "the speed picked before" scroll_to "Game speed: 1.5x"
	check "and the booster" scroll_to "Max gil: On"
}
main "$@"; exit
