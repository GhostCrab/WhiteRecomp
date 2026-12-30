# SPDX-License-Identifier: GPL-3.0-or-later
# shellcheck shell=ksh
# The game's Build, run on the handheld itself by the device's own shell (mksh) as `sh game_build.sh ROOT`: through adb
# shell (ticket 04, pushed by on-device-build.sh). The App's own Build is the same in Java (the core's BuildPlanner and BuildRunner,
# ticket 19): a change here is one there too, or BuildPlannerTest fails.
# ROOT holds:
#   bundle/   the Build parts of Upstream's Bundle (gen/, runtime/, include/, vulkan/, pgo/, cross/android_arm64/),
#             unpacked on the device by the core's UpstreamFetch
#   kit/      the Toolchain kit (bin/clang, bin/ld.lld)
#   hooks/    the fork's own C files (game-hooks/), linked into the game
# and gets obj/: the objects, obj/libmain.so (the game library) and obj/samples.txt. Its log is its output, which
# the script that started it keeps on the PC.
#
# It is Upstream's Android Build as launcher_src/ writes it, step for step:
#   1. the PGO probe (build_game.odin pgo_prepare): a one-line file compiled with -fprofile-instr-use; PGO is off for
#      this Build if the kit's Clang can't read the Bundle's profile
#   2. the units, sorted by source path (build_game.odin build_task): gen/src/*.c (the pages), gen/xrc_table.c,
#      gen/match/*.c (m_*), runtime/*.c (rt_*), gen/src/overrides/*.c (ovr_*), and the NDK's NativeActivity glue with
#      its entry left visible; each with its kind's flags (flag_sets below: options.odin common_flags,
#      page_option_flags, runtime_option_flags, with the Android branches)
#   3. compiled JOBS at a time, JOBS being min(cores, MemAvailable / 512 MB) as Upstream's; a unit whose object is
#      newer than its source and its headers, built with the same compiler and flags, is skipped
#   4. linked into obj/libmain.so through a response file (options.odin link_option_flags, then Clang's runtime and
#      CROSS_ANDROID_SYS_LIBS, deps.odin)
# Where it differs from Upstream (each also in ticket 04's Comments):
#   - the flag stamp of a kind (pages.stamp, runtime.stamp) is written before that kind's objects are compiled, and
#     its stale objects deleted at the same time; Upstream writes it only once all are built, so an interrupted first
#     Build there compiles everything again, and here it carries on from the objects it had
#   - the matched functions (m_*) and the glue are stamped with the kind whose flags they extend (pages, runtime);
#     Upstream's pointer test stamps both with the pages
#   - the compiler's output for a unit is its own .err file, shown when the unit fails; the units that stop without a
#     word (most likely out of memory) are retried one at a time after the rest, as Upstream does, and so are those
#     whose only words are the Clang driver's for a killed compiler (Upstream counts those as failures)
#   - OPT defaults to 2 (the spec's BuildPlanner default), Upstream's Options tab to -O1
#   - the link runs ld.lld on one thread (-Wl,--threads=1): threaded, the kit's lld sometimes aborts on the device
#     (flag_sets)
#   - Android 13's toybox xargs has no -P: JOBS workers claim units with mkdir, which only one of them can win
#   - the fork's hooks/*.c (hook_*) are compiled too, with a kind and a stamp of their own, and linked in with -Wl,--wrap
#     on the functions they stand in for. Each one's header says what it does. The Bundle's folder is compiled into turnip_assets.c
#     (ADR 0004), so Turnip needs the Bundle to stay where the Build found it
# Lines starting with @ are for on-device-build.sh to read: @time <phase> <seconds>, @jobs, @units, @pgo, @peak.
#
# Inside the App, KIT_LOADER=/system/bin/linker64. Android refuses to start a program file from an app's own storage, but
# lets Android's loader load one from there and run it (docs/android-constraints.md; ADR 0003), so every program of the
# kit starts as "linker64 PROGRAM ARGUMENTS". Two things follow:
#   - -no-canonical-prefixes: the compiler otherwise looks for its own headers beside the program Android started, which
#     is the loader; with it, beside the path it was called by
#   - the compiler can't start ld.lld either, so it only prints the link command (-###), which then goes through the
#     loader too (link, below)
#
#   sh game_build.sh ROOT              the Build
#   sh game_build.sh --print-flags     the flag sets, for on-device-build.sh to check against Upstream's Odin sources, and for the
#                                      core's BuildPlannerTest, which holds the App's own Build (BuildPlanner.java) to them
#   sh game_build.sh --print-units ROOT  the units, for that test too
# Env: OPT (default 2), LTO (1: link-time optimization, Upstream's -flto=thin; default 0), CPU (-mcpu=, default generic: Upstream's first Android CPU, cross.odin), PGO (0: off),
# JOBS (default: Upstream's rule), KIT_LOADER (above; default none: the kit's programs are started directly), ONLY (a
# regular expression on the units' "KIND SRC OBJ" lines: only those are built, and the library may leave symbols
# undefined, so it proves the compiler and the linker but can't be loaded).
set -u
OPT=${OPT:-2}
LTO=${LTO:-0}
CPU=${CPU:-generic}

# flag_sets ROOT PROFILE: sets page_flags, match_flags, rt_flags, glue_flags, link_flags and link_libs for a bundle
# and kit under ROOT; PROFILE is the PGO profile's path, or empty for no PGO
flag_sets() {
	src=$1/bundle
	sysroot=$src/cross/android_arm64/sysroot
	inc=$src/include
	rt=$src/runtime
	arch="--target=aarch64-linux-android29 --sysroot=$sysroot" # (build_game.odin spec_arch_flags; cross.odin triple)
	# options.odin common_flags: the target CPU, fast math without the parts that change the game's rounding, then the
	# Android branch (a shared library: position-independent, only the activity's entry exported); LTO when asked for (off is the
	# Options tab's default, and the spec's), PGO when the probe passed
	common="-mcpu=$CPU -ffast-math -fno-associative-math -fno-reciprocal-math -fsigned-zeros -fno-finite-math-only -ffp-contract=off"
	common="$common -fPIC -fvisibility=hidden -mbranch-protection=none -fno-stack-protector"
	[ "$LTO" = 1 ] && common="$common -flto=thin"
	[ -n "$2" ] && common="$common -fprofile-instr-use=$2"
	# options.odin page_option_flags, then build_game.odin's include
	page_flags="$arch -O$OPT $common -w -fno-strict-aliasing -fwrapv -fno-addrsig -I $inc"
	match_flags="$page_flags -I $rt"
	# options.odin runtime_option_flags (an Android build: no tools), then build_game.odin's includes and defines
	# (ffmpeg/include is named as Upstream names it, though an Android Build unpacks no ffmpeg/: UpstreamFetch)
	rt_flags="$arch -O$OPT -w $common -fno-addrsig -DXRC_FRAME_LIMIT=60 -DXRC_NO_TOOLS"
	rt_flags="$rt_flags -I $inc -I $rt -I $src/ffmpeg/include -I $rt/mimalloc/include -include $rt/xrc_alloc.h"
	rt_flags="$rt_flags -DXRC_VULKAN -I $src/vulkan/include -I $sysroot/glue"
	glue_flags="$rt_flags -fvisibility=default"
	# (not Upstream's: the fork's hooks, told where the Bundle's Turnip files are; the quotes are part of the define)
	hook_flags="$arch -O$OPT $common -Wall -Wextra -DWHITERECOMP_TURNIP_DIR=\"$src/cross/android_arm64/turnip\""
	# options.odin link_option_flags (Android: no LTO, so no -O at the link) and ANDROID_APKFS_WRAP, which must match
	# the Runtime's xrc_apkfs.c; then the libraries, named outright (build_game.odin; deps.odin CROSS_ANDROID_SYS_LIBS)
	link_flags="$arch -shared -fuse-ld=lld --ld-path=$1/kit/bin/ld.lld -Wl,-z,max-page-size=16384 -Wl,--no-undefined"
	link_flags="$link_flags -u ANativeActivity_onCreate -nodefaultlibs -s"
	link_flags="$link_flags -Wl,--wrap=fopen,--wrap=fopen64,--wrap=stat,--wrap=stat64,--wrap=lstat,--wrap=access,--wrap=opendir,--wrap=readdir,--wrap=readdir64,--wrap=closedir"
	# (not Upstream's: the AssetManager calls the Runtime reads Turnip's files with, xrc_android.c tn_copy, sent to
	# hooks/turnip_assets.c. A name here with no __wrap_ in the hook, or the reverse, fails the link: --no-undefined)
	link_flags="$link_flags -Wl,--wrap=AAssetManager_open,--wrap=AAsset_getLength64,--wrap=AAsset_read,--wrap=AAsset_close"
	# (nor this: the Runtime's hiding of the on-screen buttons, sent to hooks/touch_controls.c)
	link_flags="$link_flags -Wl,--wrap=xrc_touch_show"
	# (nor these: the controller as the game reads it, sent to hooks/buttons.c)
	link_flags="$link_flags -Wl,--wrap=xrc_android_player,--wrap=xrc_touch_pad,--wrap=xrc_input_release_all,--wrap=AKeyEvent_getKeyCode"
	# (nor these: the boosters' states and their main switch, sent to hooks/options.c)
	link_flags="$link_flags -Wl,--wrap=xrc_boost_on,--wrap=xrc_osd_show"
	# (nor these: the ways into the Runtime's menu, its input, its window, its sound and its end, sent to hooks/dock.c; xrc_android_frame for hooks/frames.c too)
	link_flags="$link_flags -Wl,--wrap=xrc_menu_show,--wrap=xrc_menu_key,--wrap=AInputQueue_getEvent,--wrap=xrc_android_frame,--wrap=host_audio_queued_ms"
	link_flags="$link_flags,--wrap=xrc_vk_window_lost,--wrap=xrc_vk_window_new,--wrap=xrc_bench_time,--wrap=xrc_bench_on,--wrap=AAudioStreamBuilder_setDataCallback,--wrap=xrc_exit_now"
	# (nor this: the originals that Upstream's overrides ask for, of which hooks/game_state.c takes two)
	link_flags="$link_flags -Wl,--wrap=xrc_translation_of"
	# (nor these: the graphics started, the way the Runtime looks Vulkan up and the Saves' sync at the start, sent to hooks/prepare.c)
	link_flags="$link_flags -Wl,--wrap=d3_be_init,--wrap=dlsym,--wrap=host_steam_cloud_sync"
	# (nor this: the start of the cutscenes' decoder, before the game's own, sent to hooks/smaller.c)
	link_flags="$link_flags -Wl,--wrap=xrc_bink_attach"
	# (not Upstream's: one linker thread. The kit's ld.lld, threaded, aborted in 2 of 26 links of the same objects on
	# the Nova, in realloc: "Pointer tag ... was truncated", a corrupted heap pointer. With --threads=1 it linked 20 of
	# 20, the same library byte for byte, in 1.7 s)
	link_flags="$link_flags -Wl,--threads=1"
	# (options.odin link_option_flags again. --threads=1 would have the optimizer work on one core too)
	[ "$LTO" = 1 ] && link_flags="$link_flags -flto=thin -O$OPT -Wl,--thinlto-jobs=${JOBS:-4}"
	link_libs="$sysroot/builtins/libclang_rt.builtins-aarch64-android.a -landroid -llog -laaudio -lmediandk -lm -ldl -lc"
}
print_units() {
	for f in "$src"/gen/src/*.c; do b=${f##*/}; echo "page $f $obj/${b%.c}.o"; done
	echo "runtime $src/gen/xrc_table.c $obj/xrc_table.o"
	for f in "$src"/gen/match/*.c; do [ -f "$f" ] && b=${f##*/} && echo "match $f $obj/m_${b%.c}.o"; done
	for f in "$src"/runtime/*.c; do b=${f##*/}; echo "runtime $f $obj/rt_${b%.c}.o"; done
	for f in "$src"/gen/src/overrides/*.c; do [ -f "$f" ] && b=${f##*/} && echo "runtime $f $obj/ovr_${b%.c}.o"; done
	for f in "$ROOT"/hooks/*.c; do [ -f "$f" ] && b=${f##*/} && echo "hook $f $obj/hook_${b%.c}.o"; done
	echo "glue $src/cross/android_arm64/sysroot/glue/android_native_app_glue.c $obj/rt_android_native_app_glue.o"
}

if [ "${1:-}" = --print-flags ]; then
	flag_sets /ROOT /ROOT/bundle/pgo/ff13.profdata
	printf 'page %s\nmatch %s\nruntime %s\nglue %s\nhook %s\nlink %s %s\n' "$page_flags" "$match_flags" "$rt_flags" "$glue_flags" "$hook_flags" "$link_flags" "$link_libs"
	exit 0
fi
if [ "${1:-}" = --print-units ]; then
	ROOT=$2 src=$2/bundle obj=$2/obj
	print_units | LC_ALL=C sort -k2,2
	exit 0
fi

ROOT=${1:?usage: sh game_build.sh ROOT}
cd "$ROOT" || exit 1
ROOT=$(pwd)
KIT_LOADER=${KIT_LOADER:-}
CC=$ROOT/kit/bin/clang # (words, used unquoted: no path under ROOT holds a space)
[ -n "$KIT_LOADER" ] && CC="$KIT_LOADER $CC -no-canonical-prefixes"
obj=$ROOT/obj
mkdir -p "$obj"
now() { date +%s.%N; } # (not /proc/uptime: an app may not read it)
since() { awk -v a="$1" -v b="$(now)" 'BEGIN { printf "%.1f", b - a }'; }
unit() { # unit KIND SRC OBJ: compiles one unit with its kind's flags from obj/KIND.flags
	read -r flags < "$obj/$1.flags"
	rm -f "$3"
	# shellcheck disable=SC2086 # (the flags are words, as CC is)
	$CC $flags -c "$2" -o "$3" > "$3.err" 2>&1 && rm -f "$3.err"
}
link() { # link: obj/libmain.so from the objects in obj/link.rsp; the messages go to obj/link.err
	# shellcheck disable=SC2086
	set -- $link_flags -o "$obj/libmain.so" "@$obj/link.rsp" $link_libs
	if [ -z "$KIT_LOADER" ]; then $CC "$@" > "$obj/link.err" 2>&1; return; fi
	# (the command is printed even beside an error, so the exit status counts too. It is its output's only line that
	# starts with a space and a quote, quoted for a shell)
	$CC '-###' "$@" > "$obj/link.err" 2>&1 || return 1
	lld=$(grep '^ "' "$obj/link.err") || return 1
	case $lld in *\`*) echo "a path with a backtick, which clang doesn't quote" >> "$obj/link.err"; return 1 ;; esac
	eval "set -- $lld"
	"$KIT_LOADER" "$@" > "$obj/link.err" 2>&1
}
t_start=$(now)
src=$ROOT/bundle
[ -x "$ROOT/kit/bin/clang" ] && [ -f "$src/gen/xrc_table.c" ] || { echo "no kit or Bundle under $ROOT"; exit 1; }

# The sampler: every 2 s, the Build's memory (the resident size of every clang and ld.lld, summed; through the loader
# both are named linker64), the device's
# free memory, and the hottest CPU sensor, the battery and the board (xo-therm: the crystal beside the SoC, the
# closest to a skin reading adb shell can read; one an app isn't allowed to read stays 0). Read once at the end for the @peak lines.
cpu_zones="" xo_zone=""
for z in /sys/class/thermal/thermal_zone*; do
	read -r ty 2> /dev/null < "$z/type" || continue
	case $ty in cpu-*) cpu_zones="$cpu_zones $z/temp" ;; xo-therm) xo_zone=$z/temp ;; esac
done
field() { # field FILE NAME: the number after "NAME:" in a /proc file, read by the shell itself (no program started:
	# the sampler runs beside a compiler per core, and an awk per process made each round take 5 s instead of 2)
	while read -r k v _; do [ "$k" = "$2:" ] && { echo "$v"; return; }; done < "$1"
}
sample() {
	while :; do
		rss=0 n=0
		for p in $(pidof clang ld.lld linker64); do
			r=$(field "/proc/$p/status" VmRSS 2> /dev/null) && [ -n "$r" ] && rss=$((rss + r)) && n=$((n + 1))
		done
		hot=0
		for f in $cpu_zones; do read -r t 2> /dev/null < "$f" && [ "$t" -gt "$hot" ] && hot=$t; done
		read -r bat 2> /dev/null < /sys/class/power_supply/battery/temp || bat=0
		xo=0; [ -n "$xo_zone" ] && { read -r xo 2> /dev/null < "$xo_zone" || xo=0; }
		echo "$(now) $n $rss $(field /proc/meminfo MemAvailable) $hot $bat $xo"
		sleep 2
	done
}
echo "# time_s processes build_rss_kB memavailable_kB cpu_max_mC battery_dC xo_mC" > "$obj/samples.txt"
sample >> "$obj/samples.txt" &
sampler=$!
trap 'kill $sampler 2> /dev/null' EXIT

# 1. PGO (build_game.odin pgo_prepare: its probe, compiled with the target flags and the profile only)
profile=""
if [ "${PGO:-1}" != 0 ]; then
	t=$(now)
	echo 'int pgo_probe(int x) { return x + 1; }' > "$obj/pgo_probe.c"
	flag_sets "$ROOT" ""
	# shellcheck disable=SC2086
	if $CC $arch "-fprofile-instr-use=$src/pgo/ff13.profdata" -c "$obj/pgo_probe.c" -o "$obj/pgo_probe.o" > "$obj/pgo_probe.err" 2>&1; then
		profile=$src/pgo/ff13.profdata
		echo "@pgo on $profile"
	else
		echo "@pgo off: this Clang cannot read the profile"
	fi
	sed 's/^/  probe: /' "$obj/pgo_probe.err"
	echo "@time pgo $(since "$t")"
fi
flag_sets "$ROOT" "$profile"
for k in page match runtime glue hook; do
	case $k in page) f=$page_flags ;; match) f=$match_flags ;; runtime) f=$rt_flags ;; glue) f=$glue_flags ;; hook) f=$hook_flags ;; esac
	echo "$f" > "$obj/$k.flags"
done

# 2. the units: "KIND SRC OBJ" lines, sorted by source
print_units | sort -k2,2 | grep -E -- "${ONLY:-.}" > "$obj/units.txt"
[ -n "${ONLY:-}" ] && link_flags="$link_flags -Wl,-z,undefs" # (the last word on undefined symbols wins)

# 3. what to compile. A kind's stamp is the compiler, its flags and the profile's time (build_game.odin page_stamp,
# rt_stamp); a changed stamp deletes that kind's objects and is written at once (see the header). The pages depend on
# include/xrc.h, the hooks on nothing of the Bundle's, the rest on it and the runtime's own headers too.
profile_time=$([ -n "$profile" ] && stat -c %Y "$profile")
stamp_kind() { # stamp_kind NAME FLAGS KIND...: deletes the kinds' objects when the stamp changed, then writes it
	name=$1 stamp="$CC|$2|$profile_time"
	shift 2
	old=$(cat "$obj/$name.stamp" 2> /dev/null)
	[ "$old" = "$stamp" ] && return
	for k in "$@"; do awk -v k="$k" '$1 == k { print $3 }' "$obj/units.txt"; done | xargs rm -f
	echo "$stamp" > "$obj/$name.stamp"
}
stamp_kind pages "$page_flags" page match
stamp_kind runtime "$rt_flags" runtime glue
stamp_kind hooks "$hook_flags" hook
newest_rt_header=$(ls -t "$src"/include/xrc.h "$src"/runtime/*.h | head -1)
: > "$obj/todo.txt"
skipped=0 total=0
while read -r kind s o; do
	total=$((total + 1))
	h=$newest_rt_header
	[ "$kind" = page ] && h=$src/include/xrc.h
	[ "$kind" = hook ] && h=$s # (a hook includes none of the Bundle's headers)
	if [ "$o" -nt "$s" ] && [ "$o" -nt "$h" ]; then skipped=$((skipped + 1)); else echo "$kind $s $o" >> "$obj/todo.txt"; fi
done < "$obj/units.txt"
todo=$((total - skipped))

# (every core, not nproc's count: the Nova's chip parks cores while it is idle, and nproc leaves the parked ones out. It
# said 6 of 8 before a Build and 8 during one, so ticket 04's Builds ran 6 jobs with two cores idle)
cores=$(grep -c ^processor /proc/cpuinfo)
avail_kb=$(awk '/^MemAvailable:/ { print $2 }' /proc/meminfo)
by_mem=$((avail_kb / (512 * 1024)))
jobs=${JOBS:-$((by_mem < cores ? by_mem : cores))}
[ "$jobs" -lt 1 ] && jobs=1
echo "@units $total todo $todo skipped $skipped"
echo "@jobs $jobs (cores $cores; MemAvailable $((avail_kb / 1024)) MB)"

# the workers: each walks the list and compiles every unit it is first to claim (mkdir succeeds for one only)
t=$(now)
claims=$obj/claims
rm -rf "$claims" "$obj/failed" "$obj/retry.txt"
mkdir "$claims"
: > "$obj/retry.txt"
worker() {
	i=0
	while read -r kind s o; do
		i=$((i + 1))
		[ -e "$obj/failed" ] && return
		mkdir "$claims/$i" 2> /dev/null || continue
		unit "$kind" "$s" "$o" && continue
		# (a compiler killed by Android for memory leaves only the driver's own lines: "unable to execute command:
		# Killed", "... failed due to signal". That counts as stopping without a word, as an empty .err does)
		if grep -qv -e 'unable to execute command: Killed' -e 'failed due to signal' "$o.err" 2> /dev/null; then
			echo "$o" > "$obj/failed"
		else
			echo "$kind $s $o" >> "$obj/retry.txt"
		fi
	done < "$obj/todo.txt"
}
pids=""
w=0
while [ $w -lt "$jobs" ]; do worker & pids="$pids $!"; w=$((w + 1)); done
# shellcheck disable=SC2086
wait $pids
if [ ! -e "$obj/failed" ] && [ -s "$obj/retry.txt" ]; then
	echo "units that stopped compiling without a message: $(wc -l < "$obj/retry.txt"); compiling them again, one at a time"
	while read -r kind s o; do
		unit "$kind" "$s" "$o" || { echo "$o" > "$obj/failed"; break; }
	done < "$obj/retry.txt"
fi
if [ -e "$obj/failed" ]; then
	o=$(cat "$obj/failed")
	echo "${o##*/} does not compile:"
	head -30 "$o.err" 2> /dev/null
	[ -s "$o.err" ] || echo "  (the compiler stopped without a message: most likely out of memory)"
	echo "@time compile $(since "$t")"
	exit 1
fi
echo "@time compile $(since "$t")"

# 4. link (build_game.odin: the objects through a response file, quoted, in unit order)
t=$(now)
awk '{ printf "\"%s\"\n", $3 }' "$obj/units.txt" > "$obj/link.rsp"
rm -f "$obj/libmain.so"
if ! link; then
	head -40 "$obj/link.err"
	echo "Linking failed."
	echo "@time link $(since "$t")"
	exit 1
fi
echo "@time link $(since "$t")"
echo "@time total $(since "$t_start")"
kill $sampler 2> /dev/null
awk 'NR > 1 { if ($3 > rss) rss = $3; if (min == "" || $4 < min) min = $4; if ($5 > cpu) cpu = $5; if ($6 > bat) bat = $6; if ($7 > xo) xo = $7 }
	END { printf "@peak build_rss_mb %d memavailable_min_mb %d cpu_c %.1f battery_c %.1f xo_c %.1f\n", rss / 1024, min / 1024, cpu / 1000, bat / 10, xo / 1000 }' "$obj/samples.txt"
echo "Built $obj/libmain.so ($(stat -c %s "$obj/libmain.so") bytes)"
