#!/usr/bin/env bash
# The fork's one check command: run locally, by the pre-commit hook and by CI (.github/workflows/checks.yml).
#
#   scripts/check.sh            everything (what CI runs)
#   scripts/check.sh --staged   what the staged change needs (the pre-commit hook): forbidden files and the doc
#                               guards always; the Odin checks only when staged files touch launcher_src/, the
#                               App's Gradle build only when they touch whiterecomp-android/
#
# Steps:
#   1. no forbidden files in git's index (scripts/check-no-sources.sh)
#   2. relative links in the agent docs resolve, and backticked paths they name exist
#   3. the launcher type-checked for every target it ships on (odin check: no link, so a placeholder bundle.bin does)
#   4. the tests of the shared/ libraries (odin test)
#   5. the Android App (whiterecomp-android/, Gradle): the core's JVM tests, Android lint and the debug APK
#
# Env: ODIN (default: odin on PATH; use Odin dev-2026-12, the commit macos-launcher.yml pins as ODIN_COMMIT).
# Linux targets need Odin's stb libraries to exist (vendor/stb/lib/stb_truetype.a, stb_rect_pack.a); a check never
# links them, so CI puts empty placeholders there. Locally they are skipped when missing.
# The App's build needs JAVA_HOME at a JDK 17 and ANDROID_HOME at an Android SDK; Gradle fetches the SDK packages it
# lacks, the NDK among them (whiterecomp-android/README.md).
# Enable the hook once per clone: git config core.hooksPath .githooks
set -uo pipefail
cd "$(git rev-parse --show-toplevel)"
staged=0
[[ "${1:-}" == "--staged" ]] && staged=1
ODIN=${ODIN:-odin}
# Tests that fail upstream too: reported, not fatal. iv_i18n: static_load_points_into_the_text expects a removed key's
# German text back after only its English text is set again (upstream bug; launcher_src/ is mirrored, not ours to fix)
KNOWN_FAILING="iv_i18n"
fail=0
step() { printf '\n== %s\n' "$1"; }
# (captured before grep reads it: under pipefail, grep -q exiting at its first match would fail the git it cut off)
staged_files=$([[ $staged == 1 ]] && git diff --cached --name-only)

step "no forbidden files"
sh scripts/check-no-sources.sh || fail=1

agent_docs() { git ls-files --cached --others --exclude-standard -- CLAUDE.md CODING_STANDARDS.md GLOSSARY.md 'docs/**.md' "$@"; }

step "relative links in agent docs resolve"
broken=""
while IFS= read -r doc; do
	dir=$(dirname "$doc")
	while IFS= read -r target; do
		target=${target%%#*}
		[[ -z "$target" || "$target" =~ ^[a-z]+: ]] && continue
		[[ -e "$dir/$target" ]] || broken+="$doc -> $target"$'\n'
	done < <(grep -o '](\([^)]*\))' "$doc" | sed -E 's/^\]\((.*)\)$/\1/')
done < <(agent_docs '.scratch/**.md')
if [[ -n "$broken" ]]; then
	echo "broken links (fix the doc that points at a moved or deleted file):"; printf '%s' "$broken"; fail=1
else
	echo "ok"
fi

step "paths named in agent docs exist"
# A backticked path (ending in / or a source extension) resolves from the repo root, from the doc's folder, or as the
# tail of a tracked file's path. Named but not expected to exist here: paths in Upstream's private ff13decomp2
# project (launcher/...), folders inside the Bundle (gen/, runtime/, include/, pgo/, cross/...), a multi-context repo's
# map and an issue map.
all_files=$(git ls-files --cached --others --exclude-standard)
named_only='^(launcher/|(gen|runtime|include|pgo|cross)/|GLOSSARY-MAP\.md$|map\.md$)'
stale=""
while IFS= read -r doc; do
	dir=$(dirname "$doc")
	while IFS= read -r p; do
		[[ "$p" =~ $named_only || -e "$p" || -e "$dir/$p" ]] && continue
		git check-ignore -q -- "$p" && continue # ignored (built or local files): absent from a fresh clone
		grep -qF -- "/$p" <<<"$all_files" && continue
		stale+="$doc: $p"$'\n'
	done < <(grep -o '`[^` ]*`' "$doc" | tr -d '`' \
		| grep -E '(/$|\.(odin|java|md|sh|yml|json|txt|py|c|h)$)' \
		| grep -v -E '^(/|\.[a-z]+$|[a-z]+:)|[*<%]' | sort -u)
done < <(agent_docs)
if [[ -n "$stale" ]]; then
	echo "paths that no longer exist (update the doc that names a moved or deleted file):"; printf '%s' "$stale"; fail=1
else
	echo "ok"
fi

if [[ $staged == 1 ]] && ! grep -q '^launcher_src/' <<<"$staged_files"; then
	printf '\n== odin check and tests: skipped (no staged change under launcher_src/)\n'
else
	# bundle.odin #loads bundle.bin, which only ff13decomp2's build makes (gitignored)
	[[ -f launcher_src/bundle.bin ]] || : > launcher_src/bundle.bin
	ROOT=$("$ODIN" root 2>/dev/null | tr -d '\r')
	for t in windows_amd64 linux_amd64 linux_arm64 darwin_arm64 darwin_amd64; do
		if [[ $t == linux_* ]] && { [[ ! -f "$ROOT/vendor/stb/lib/stb_truetype.a" ]] || [[ ! -f "$ROOT/vendor/stb/lib/stb_rect_pack.a" ]]; }; then
			step "odin check $t: skipped (no stb .a libraries in $ROOT/vendor/stb/lib)"; continue
		fi
		step "odin check $t"
		"$ODIN" check launcher_src -collection:shared=launcher_src/shared -target:$t || fail=1
	done
	for p in iv_anim iv_datafile iv_debug iv_i18n iv_input iv_ui iv_text iv_system/ren iv_system/platform iv_system/tests; do
		step "odin test $p"
		if ! (cd launcher_src/shared && "$ODIN" test "$p" -collection:shared=. -define:ODIN_TEST_THREADS=1); then
			if [[ " $KNOWN_FAILING " == *" $p "* ]]; then echo "(known upstream failure: $p; not fatal)"; else fail=1; fi
		fi
	done
fi

if [[ $staged == 1 ]] && ! grep -q '^whiterecomp-android/' <<<"$staged_files"; then
	printf '\n== the App (Gradle): skipped (no staged change under whiterecomp-android/)\n'
else
	step "the App: core tests, lint and debug APK (Gradle)"
	(cd whiterecomp-android && ./gradlew --quiet test lintDebug assembleDebug) || fail=1
fi

if [[ $fail -ne 0 ]]; then
	printf '\nCHECK FAILED\n'; exit 1
fi
printf '\nCHECK PASSED\n'
