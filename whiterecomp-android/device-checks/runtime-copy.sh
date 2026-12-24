#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# The game with one changed file of Upstream's Runtime, for a measurement: a line that logs what a Player's Build keeps silent
# (xrc_quiet.h in the Bundle; print with xrc_log), or a try of something. In seconds, not a Build: the file is compiled on the PC by the
# NDK's Clang with the Build's flags, and linked on the device with the objects of the App's last Build. The changed copy is Upstream's
# code: keep it outside the repo (ADR 0001; scripts/check-no-sources.sh refuses it).
#
#   device-checks/runtime-copy.sh build FILE.c   FILE.c is named as in the Bundle's runtime/ (from whiterecomp-android/)
#   device-checks/runtime-copy.sh in             the App plays with it from now on; its own game library is kept aside
#   device-checks/runtime-copy.sh back           its own library back, and what this made removed. Always the last step
#
# It needs a Build made in the App (its objects in files/build/). Changes to headers don't count: only FILE.c is compiled again.
# Env: WHITERECOMP_BUNDLE (the unpacked Bundle on the PC, of the release that the App Built), ANDROID_HOME. ANDROID_SERIAL and ADB: see adb.sh.
set -euo pipefail
cd "$(dirname "$0")/.."
. device-checks/adb.sh # (adb, ndk_clang, library_aside, library_back, host_path)
ROOT=/data/user/0/$PKG/files/build
OURS=/data/user/0/$PKG/files/runtime-copy
PUSHED=/data/local/tmp/whiterecomp-runtime-copy
work="" # (the trap below looks at it after build() has ended)

as_app() { adb shell "run-as $PKG sh -c '$1'" | tr -d '\r'; }
flags() { # flags KIND ROOT: the Build's own flags, for a Bundle and kit under ROOT
	sh device-checks/game_build.sh --print-flags | sed -n "s/^$1 //p" | sed "s#/ROOT#$2#g"
}
build() {
	local file=$1 name bundle record
	name=$(basename "$file" .c)
	[[ -f "${WHITERECOMP_BUNDLE:?set it to the unpacked Bundle}/runtime/$name.c" && -f "$file" ]] || { echo "$file: no such file, or none of that name in the Runtime"; exit 1; }
	record=$(as_app "cat files/game/build-record.txt; ls files/build/obj/rt_$name.o files/build/obj/link.rsp" 2>&1) || true
	[[ "$record" == *"rt_$name.o"*link.rsp* || "$record" == *link.rsp*"rt_$name.o"* ]] && ! contains "$record" "No such file" || { echo "no whole Build in the App: $record"; exit 1; }
	contains "$record" optimization=2 && contains "$record" lto=0 || { echo "the App's Build has other options than this knows (-O2, no link-time optimization): $record"; exit 1; }
	work=$(mktemp -d)
	trap 'rm -rf "$work"' EXIT
	bundle=$(host_path "$WHITERECOMP_BUNDLE")
	# (flags() is for a folder that holds bundle/: the PC's has another name)
	# shellcheck disable=SC2046 # (words, as the Build passes them)
	"$(ndk_clang)" $(flags runtime /ROOT | sed "s#/ROOT/bundle#$bundle#g") -c "$(host_path "$file")" -o "$(host_path "$work/copy.o")"
	# (through run-as clang starts ld.lld by itself; the App alone has to go round that: game_build.sh)
	cat > "$work/link.sh" <<-LINK
		set -e
		mkdir -p $OURS
		cat $PUSHED/copy.o > $OURS/copy.o
		sed "s#$ROOT/obj/rt_$name.o#$OURS/copy.o#" $ROOT/obj/link.rsp > $OURS/link.rsp
		grep -q $OURS/copy.o $OURS/link.rsp
		export LD_LIBRARY_PATH=$ROOT/kit/lib
		/system/bin/linker64 $ROOT/kit/bin/clang -no-canonical-prefixes $(flags link "$ROOT" | sed 's# [^ ]*/libclang_rt.*##') -o $OURS/libmain.so @$OURS/link.rsp $(flags link "$ROOT" | grep -o '[^ ]*/libclang_rt.*')
		echo linked
	LINK
	adb shell "mkdir -p $PUSHED"
	adb push "$(host_path "$work/copy.o")" "$(host_path "$work/link.sh")" "$PUSHED/" > /dev/null 2>&1
	[[ "$(as_app "sh $PUSHED/link.sh" | tail -1)" == linked ]] || { echo "it doesn't link"; exit 1; }
	adb shell "rm -f $PUSHED/copy.o $PUSHED/link.sh; rmdir $PUSHED"
	echo "Built. Next: device-checks/runtime-copy.sh in"
}
main() {
	case ${1:-} in
		build) [[ $# == 2 ]] || exit 2; build "$2" ;;
		in)
			no_game_running || { echo "a game is running"; exit 1; }
			[[ "$(as_app "ls files/runtime-copy/libmain.so 2>&1")" == files/runtime-copy/libmain.so ]] || { echo "nothing Built yet"; exit 1; }
			library_aside
			as_app "mkdir -p files/game && cp files/game.aside/build-record.txt files/game/ && cp files/runtime-copy/libmain.so files/game/libmain.so && echo in, until: device-checks/runtime-copy.sh back" ;;
		back)
			no_game_running || { echo "a game is running"; exit 1; }
			library_back
			as_app "rm -f files/runtime-copy/copy.o files/runtime-copy/link.rsp files/runtime-copy/libmain.so; test ! -e files/runtime-copy || rmdir files/runtime-copy; ls -l files/game/libmain.so" ;;
		*) sed -n '/^#   device-checks/p' device-checks/runtime-copy.sh; exit 2 ;;
	esac
}
main "$@"; exit
