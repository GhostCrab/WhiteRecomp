#!/usr/bin/env bash
# Searches Upstream's Runtime as an Android Build has it: the unpacked Bundle that WHITERECOMP_BUNDLE names (this PC only; nothing of
# it may be committed: docs/adr/0001). It looks in runtime/, the overrides (gen/src/overrides/) and the NativeActivity glue, leaves
# out the files that are other systems' alone (iPhone, Mac, browser, PlayStation, DLSS, WebGPU), and prints short names
# and lines cut to 200 characters. A plain grep there returned 25,000 characters at a time, a third of it folder names (ticket 13).
#
#   scripts/runtime-grep.sh [GREP OPTION...] PATTERN     extended regular expression, as grep -E
#   scripts/runtime-grep.sh -A 20 'void xrc_menu_show'   a function's body
set -euo pipefail
[[ $# -gt 0 ]] || { sed -n '/^#   /p' "$0"; exit 2; }
cd "${WHITERECOMP_BUNDLE:?set it to the unpacked Bundle (.claude/settings.local.json)}"
grep -nE "$@" -r --include='*.c' --include='*.h' \
	--exclude='xrc_ios*' --exclude='xrc_cocoa*' --exclude='xrc_mac_compat.c' --exclude='xrc_wasm.c' --exclude='xrc_ps4*' --exclude='vk_dlss*' \
	--exclude='ngx_msvc_shim.c' --exclude='wg_*' --exclude='sdl_static.c' --exclude-dir=wasm --exclude-dir=mimalloc --exclude-dir=libdeflate \
	--exclude-dir=zlib --exclude-dir=ffx_api \
	runtime gen/src/overrides cross/android_arm64/sysroot/glue \
	| sed -E 's#^(runtime|gen/src/overrides|cross/android_arm64/sysroot/glue)/##' | cut -c1-200
