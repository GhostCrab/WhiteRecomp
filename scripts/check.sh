#!/bin/sh
# The fork's checks, run locally and by CI (.github/workflows/checks.yml):
#   1. no forbidden files in git's index (scripts/check-no-sources.sh)
#   2. the launcher type-checked for every target it ships on (odin check: no link, so a placeholder bundle.bin does)
#   3. the tests of the shared/ libraries (odin test)
# Env: ODIN (default: odin on PATH; use Odin dev-2026-12, the commit macos-launcher.yml pins as ODIN_COMMIT).
# Linux targets need Odin's stb libraries to exist (vendor/stb/lib/stb_truetype.a, stb_rect_pack.a); a check never
# links them, so CI puts empty placeholders there. Locally they are skipped when missing.
set -u
cd "$(dirname "$0")/.."
ODIN=${ODIN:-odin}
# Tests that fail upstream too: reported, not fatal. iv_i18n: static_load_points_into_the_text expects a removed key's
# German text back after only its English text is set again (upstream bug; launcher_src/ is mirrored, not ours to fix)
KNOWN_FAILING="iv_i18n"
fail=0

echo "== no forbidden files"
sh scripts/check-no-sources.sh || fail=1

# bundle.odin #loads bundle.bin, which only ff13decomp2's build makes (gitignored)
[ -f launcher_src/bundle.bin ] || : > launcher_src/bundle.bin
ROOT=$("$ODIN" root 2>/dev/null | tr -d '\r')
for t in windows_amd64 linux_amd64 linux_arm64 darwin_arm64 darwin_amd64; do
	case $t in linux_*)
		if [ ! -f "$ROOT/vendor/stb/lib/stb_truetype.a" ] || [ ! -f "$ROOT/vendor/stb/lib/stb_rect_pack.a" ]; then
			echo "== odin check $t: skipped (no stb .a libraries in $ROOT/vendor/stb/lib)"; continue
		fi ;;
	esac
	echo "== odin check $t"
	"$ODIN" check launcher_src -collection:shared=launcher_src/shared -target:$t || fail=1
done

cd launcher_src/shared
for p in iv_anim iv_datafile iv_debug iv_i18n iv_input iv_ui iv_text iv_system/ren iv_system/platform iv_system/tests; do
	echo "== odin test $p"
	if ! "$ODIN" test "$p" -collection:shared=. -define:ODIN_TEST_THREADS=1; then
		case " $KNOWN_FAILING " in
			*" $p "*) echo "(known upstream failure: $p; not fatal)" ;;
			*) fail=1 ;;
		esac
	fi
done

[ $fail = 0 ] && echo "== all checks passed" || echo "== CHECKS FAILED"
exit $fail
