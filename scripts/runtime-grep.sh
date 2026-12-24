#!/usr/bin/env bash
# Searches Upstream's Runtime as an Android Build has it: the unpacked Bundle that WHITERECOMP_BUNDLE names (this PC only; nothing of
# it may be committed: docs/adr/0001). It looks in runtime/, the overrides (gen/src/overrides/) and the NativeActivity glue, leaves
# out the files that are other systems' alone (iPhone, Mac, browser, PlayStation, DLSS, WebGPU), and prints short names
# and lines cut to 200 characters. A plain grep there returned 25,000 characters at a time, a third of it folder names (ticket 13).
#
# A log line that a Player's Build never prints is marked "[silent in a Player's Build]": its flag XRC_NO_TOOLS turns printf, fprintf to
# stderr and the like into nothing in every file that xrc_quiet.h reaches. There only xrc_log prints. A spec and a ticket relied on such a
# line (ticket 68).
#
#   scripts/runtime-grep.sh [GREP OPTION...] PATTERN     extended regular expression, as grep -E
#   scripts/runtime-grep.sh -A 20 'void xrc_menu_show'   a function's body
set -euo pipefail
[[ $# -gt 0 ]] || { sed -n '/^#   /p' "$0"; exit 2; }
cd "${WHITERECOMP_BUNDLE:?set it to the unpacked Bundle (.claude/settings.local.json)}"
# (the files that xrc_quiet.h reaches, through any header)
silent=" xrc_quiet.h "
reached=xrc_quiet.h
while [[ -n "$reached" ]]; do
	names=$(sed 's/[.]/[.]/g' <<<"$reached" | paste -sd'|')
	reached=""
	while IFS= read -r f; do
		[[ "$silent" == *" ${f##*/} "* ]] || { silent+="${f##*/} "; reached+="${reached:+$'\n'}${f##*/}"; }
	done < <(grep -lE "#[[:space:]]*include[[:space:]]+\"([^\"]*/)?($names)\"" runtime/*.[ch] gen/src/overrides/*.[ch] 2> /dev/null || true)
done
grep -nE "$@" -r --include='*.c' --include='*.h' \
	--exclude='xrc_ios*' --exclude='xrc_cocoa*' --exclude='xrc_mac_compat.c' --exclude='xrc_wasm.c' --exclude='xrc_ps4*' --exclude='vk_dlss*' \
	--exclude='ngx_msvc_shim.c' --exclude='wg_*' --exclude='sdl_static.c' --exclude-dir=wasm --exclude-dir=mimalloc --exclude-dir=libdeflate \
	--exclude-dir=zlib --exclude-dir=ffx_api \
	runtime gen/src/overrides cross/android_arm64/sysroot/glue \
	| sed -E 's#^(runtime|gen/src/overrides|cross/android_arm64/sysroot/glue)/##' \
	| awk -v silent="$silent" '{
		file = $0; sub(/[:-][0-9]+[:-].*/, "", file); sub(/.*\//, "", file)
		quiet = index(silent, " " file " ") && match($0, /(^|[^a-z_(])(fprintf\((stderr|stdout)|printf\(|perror\(|puts\(|LOG\()/)
		print substr($0, 1, 200) (quiet ? "  [silent in a Player\047s Build]" : "")
	}'
