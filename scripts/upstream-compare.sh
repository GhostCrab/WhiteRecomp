#!/usr/bin/env bash
# What a new Upstream release changes under the App, in under a minute: the two releases' unpacked Bundles held against each other at the
# places the App relies on. It judges nothing: every line it prints is one to read in the new Bundle, with the row of
# docs/upstream-touchpoints.md that names it. docs/agents/upstream-sync.md has the steps around it.
#
#   scripts/upstream-compare.sh OLD NEW     two folders that the PC command `unpack` made (outside the repo: docs/adr/0001)
#
# Its sections:
#   files       those that came or went, and how many lines changed in each of the Runtime's (other systems' files left out)
#   wraps       each function that the Build's --wrap flags take: gone, or used by other files than before. One that is only used in its own
#               file any more is no longer caught by the linker
#   functions   those the App's hooks rely on (FUNCTIONS below): the same, changed, or gone
#   keys        the settings the Runtime reads (XRC_*): new and gone
#   log lines   the words the App and the device checks look for in ff13.log (LINES below) that the new Runtime no longer writes
#   shaders     the combinations' format, and whether the Runtime makes other code of the game's shaders
# A hook that comes to rely on another function or line adds it here, with its row in the ledger.
# shellcheck disable=SC2329 # (the sections are called by their names, out of parts)
set -euo pipefail
[[ $# == 2 && -d "$1/runtime" && -d "$2/runtime" ]] || { sed -n '/^#   scripts/p' "$0"; exit 2; }
old=$(cd "$1" && pwd) new=$(cd "$2" && pwd)
cd "$(git rev-parse --show-toplevel)"
OTHERS='^(xrc_ios|xrc_cocoa|xrc_mac_|xrc_wasm|xrc_ps4|vk_dlss|ngx_|wg_|sdl_static|host_movie_ios)'

# FILE:FUNCTION, the file below runtime/ or, for ovr_game.c, gen/src/overrides/
FUNCTIONS="ovr_game.c:bst_read ovr_game.c:bst_update ovr_game.c:bst_osd ovr_game.c:ngp_title ovr_game.c:bt_update ovr_game.c:px_units
	ovr_game.c:hard_opts ovr_game.c:xrc_airship_can_return ovr_game.c:xrc_airship_return
	xrc_android.c:apply_cfgs xrc_android.c:cfg_apply xrc_android.c:find_game xrc_android.c:is_game_dir xrc_android.c:log_start xrc_android.c:tn_copy
	xrc_android.c:xrc_android_vulkan_lib xrc_android.c:xrc_android_player xrc_android.c:pad_button xrc_android.c:pad_key xrc_android.c:on_input
	xrc_android.c:on_cmd xrc_android.c:end_now xrc_android.c:xrc_android_exit xrc_android.c:xrc_android_frame
	xrc_rt.c:xrc_exit_now xrc_rt.c:on_crash xrc_rt.c:xrc_boost_on xrc_rt.c:xrc_osd_show xrc_menu.c:xrc_menu_show xrc_menu.c:xrc_menu_key
	xrc_menu.c:change xrc_menu.c:cfg_write xrc_touch.c:xrc_touch_show xrc_touch.c:xrc_touch_init xrc_touch.c:xrc_touch_pad
	hle_dinput.c:a_axis hle_dinput.c:a_button hle_dinput.c:kind_by_name hle_dinput.c:xrc_input_release_all hle_xaudio2.c:mix_end
	host_steam.c:host_steam_cloud_sync host_steam.c:take_in host_steam.c:keep_copy hle_kernel32_io.c:mod_overlay hle_kernel32_io.c:mod_attach
	hle_kernel32_io.c:mod_read hle_kernel32_io.c:hd_overlay hle_d3d9.c:bbi_init hle_d3d9.c:xrc_movie_mark xrc_bink_dll.c:bink_here
	xrc_bink_dll.c:xrc_bink_add xrc_bink_dll.c:xrc_bink_bind xrc_bink_dll.c:xrc_bink_attach xrc_bink_dll.c:xrc_bink_export xrc_rt.c:xrc_call_guest
	vk_d3d9.c:d3_be_init vk_d3d9.c:be_draw2 vk_d3d9.c:be_present vk_d3d9.c:shader_of vk_d3d9.c:shader_build vk_d3d9.c:pl_shader_new vk_d3d9.c:pl_valid
	vk_d3d9.c:pl_init vk_d3d9.c:pj_await vk_d3d9.c:pc_path vk_d3d9.c:pc_write vk_d3d9.c:vk_pick_gpu"
# (a line's fixed words, as the format string in the source has them)
LINES="the app's folder
the game:
translated functions
vulkan: swap chain
the APK's WhiteRecomp.cfg applied
Vulkan through Mesa's Turnip driver
xrc: vulkan: GPU %
the best score
are cut down
no whole movie files
xrc: gamepads: 
xrc: menu: open
frame limiter: on
the F1 menu
vibration:
the window was closed: the game goes on without it
xrc: hd: 
xrc: hd textures: 
xrc: button icons: imported ones 
 not loaded
Bink2 made a source voice
archives changed
with its mods
 read with 
: not used
is missing
is not for this archive
no game-data mods
 hashes (
the new game marked HARD
battle tables made hard
achievements: "

in_game() { { grep -rwlE --include='*.c' --include='*.h' "$2" "$1/runtime" "$1/gen/src/overrides" "$1/cross/android_arm64/sysroot/glue" 2> /dev/null || true; } \
	| { grep -v /mimalloc/ || true; } | sed 's#.*/##' | { grep -vE "$OTHERS" || true; } | sort -u | paste -sd' '; }
path_of() { if [[ "$2" == ovr_game.c ]]; then echo "$1/gen/src/overrides/$2"; else echo "$1/runtime/$2"; fi; }
body() { # body FILE FUNCTION: its definition, from the line that names it to the first } at a line's start
	[[ -f "$1" ]] || return 0
	# (a line that ends in ; before any { is a prototype, whatever comment stands behind it)
	awk -v name="$2" '{code = $0; sub(/\/\*.*/, "", code)} !on && /^[A-Za-z_]/ && (code ~ /\{/ || code !~ /;[ \t]*$/) && $0 ~ "(^|[^A-Za-z0-9_])" name "\\(" {on = 1} on {print} on && (/^}/ || /^[^ \t].*}[ \t]*(\/\*.*)?$/) {exit}' "$1"
}
struct() { awk -v end="^} $2;" '/^typedef struct/ {b = ""} {b = b "\n" $0} $0 ~ end {print b; found = 1; exit} END {if (!found) print FILENAME ": no struct"}' "$1"; }
keys() { grep -rhoE --include='*.c' --include='*.h' '"XRC_[A-Z0-9_]+"' "$1/runtime" "$1/gen/src/overrides" | tr -d '"' | sort -u; } # (every name in quotes: they are read through many helpers)

files() {
	echo "== files"
	{ diff -rq "$old" "$new" || true; } | sed "s#$old#OLD#g; s#$new#NEW#g" | { grep -vE '/gen/src: page_|gen/src/page_|/runtime/[^/]*[.][ch] differ$' || true; }
	local f n
	for f in "$new"/runtime/*.[ch]; do
		f=${f##*/}
		[[ -f "$old/runtime/$f" && ! "$f" =~ $OTHERS ]] || continue
		n=$(diff "$old/runtime/$f" "$new/runtime/$f" | grep -c '^[<>]' || true)
		[[ "$n" == 0 ]] || printf '%6d lines  runtime/%s\n' "$n" "$f"
	done | sort -rn
}
wraps() {
	echo; echo "== wraps"
	local w a b all n=0
	all=$(grep -ohE -- '--wrap=[A-Za-z0-9_]+' whiterecomp-android/device-checks/game_build.sh | sed 's/.*=//' | sort -u)
	for w in $all; do
		a=$(in_game "$old" "$w") b=$(in_game "$new" "$w"); n=$((n + 1))
		if [[ -z "$b" ]]; then echo "GONE     $w (was in: $a)"
		elif [[ "$b" != *" "* && "$a" == *" "* ]]; then echo "ONE FILE $w is used in $b alone now (was: $a)"
		elif [[ "$a" != "$b" ]]; then echo "changed  $w, in: $b"; echo "                was: $a"; fi
	done
	echo "($n looked at)"
}
functions() {
	echo; echo "== functions"
	local one file name a b same=0
	for one in $FUNCTIONS; do
		file=${one%%:*} name=${one#*:}
		a=$(body "$(path_of "$old" "$file")" "$name") b=$(body "$(path_of "$new" "$file")" "$name")
		if [[ -z "$b" ]]; then echo "GONE     $file $name$([[ -n "$a" ]] || echo ' (not found in the old one either: this list is wrong)')"
		elif [[ "$a" != "$b" ]]; then echo "changed  $file $name ($(diff <(echo "$a") <(echo "$b") | grep -c '^[<>]') lines)"
		else same=$((same + 1)); fi
	done
	echo "($same the same)"
}
settings() { echo; echo "== keys (< gone, > new)"; { diff <(keys "$old") <(keys "$new") || true; } | { grep '^[<>]' || echo "(the same)"; }; }
log_lines() {
	echo; echo "== log lines"
	local line n=0
	while IFS= read -r line; do
		n=$((n + 1))
		grep -rqF --include='*.c' --include='*.h' -- "$line" "$new/runtime" "$new/gen/src/overrides" || echo "GONE     \"$line\"$(grep -rqF --include='*.c' --include='*.h' -- "$line" "$old/runtime" "$old/gen/src/overrides" || echo ' (nor in the old one)')"
	done <<< "$LINES"
	echo "($n looked for)"
}
shaders() {
	echo; echo "== shaders"
	if [[ "$(struct "$old/runtime/vk_d3d9.c" PKey)" == "$(struct "$new/runtime/vk_d3d9.c" PKey)" ]]; then echo "the combinations' format (PKey) is the same"
	else echo "CHANGED  PKey: ShaderList, prepare.c and the starter list go with it"; fi
	if cmp -s "$old/runtime/vk_sm3.c" "$new/runtime/vk_sm3.c"; then echo "the translator (vk_sm3.c) is the same"
	else echo "changed  vk_sm3.c: the packs are made anew, which the App does by itself (ShaderPack.Version.under)"; fi
	if diff -rq "$old/cross/android_arm64/turnip" "$new/cross/android_arm64/turnip" > /dev/null; then echo "Turnip is the same"; else echo "changed  Turnip"; fi
}
# (side by side: each reads both Bundles whole, and none needs another)
work=$(mktemp -d); trap 'rm -rf "$work"' EXIT
parts=(files wraps functions settings log_lines shaders) pids=() bad=0
for part in "${parts[@]}"; do "$part" > "$work/$part" 2>&1 & pids+=($!); done
for i in "${!parts[@]}"; do
	wait "${pids[$i]}" || { bad=1; echo "BROKE OFF: this section isn't whole" >> "$work/${parts[$i]}"; }
	cat "$work/${parts[$i]}"
done
exit $bad
