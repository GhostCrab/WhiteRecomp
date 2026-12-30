#!/usr/bin/env bash
# The fork's one check command: run locally, by the pre-commit hook and by CI (.github/workflows/checks.yml).
#
#   scripts/check.sh            everything (what CI runs)
#   scripts/check.sh --part PART   one of the four parts of that, which CI runs on a machine each: repo (steps 1 to 6 but for the fake
#                               device), device (step 4's scripts against a fake device), app (7) or release (8)
#   scripts/check.sh --staged   what the staged change needs (the pre-commit hook): forbidden files, the doc
#                               guards, the files a release's APK may hold, the on-device Build's flags, the options' keys and the operations' names always; the linters only when staged files
#                               touch a workflow or a shell script, the fake-device tests only when they touch
#                               device-checks/, game-hooks/ or launcher_src/, the Odin checks only when they touch launcher_src/,
#                               the App's core tests and compiling (lint, the APK and the hooks' compile checks are CI's) only when they touch what Gradle builds (whiterecomp-android/,
#                               but not its device-checks/ or Markdown). Fake-device tests and a Gradle build that already passed
#                               on the very same files are not run again (the last pass is kept in .git). It ends with a warning when the last
#                               finished CI run on main failed (gh, when it is there and online)
#   scripts/check.sh --message FILE   the commit-msg hook: a commit whose message begins with "Retro" (or "<Word> retro") takes out
#                               at least as many words of steering text as it puts in: the agent docs, the ledgers and the App's README
#
# Steps:
#   1. no forbidden files in git's index (scripts/check-no-sources.sh), and that check refuses what it should (scripts/check-no-sources-test.sh); with --staged also that the commit names GitHub's private
#      address (scripts/check-author.sh; .githooks/pre-push looks at every commit that is pushed), and the App's assets and resources are
#      files that a release's APK may hold (scripts/check-release-apk.sh --sources); and with --staged the size of the change
#   2. relative links in the agent docs resolve, backticked paths they name exist, every agent doc is UTF-8, and none has grown past its
#      limit in words; with --staged also no ticket's Comments
#   3. the fork's workflows and shell scripts linted: actionlint (with shellcheck on their run: blocks) on the
#      fork-owned workflows (macos-launcher.yml is Upstream's, mirrored), shellcheck on scripts/, .githooks/ and the
#      App's device checks (their test and its stubs too)
#   4. every device check run from the PC ends in `main "$@"; exit` (its run one function, so an edit during a run
#      can't change what the running copy does next), none takes a failed adb for "not on the device" or for "nothing found", none installs the App over a running game or sends a file through adb shell's input, those that press
#      fixed places run on the Nova alone, the on-device Build's flags hold every flag Upstream's Odin
#      sources give an Android Build, no hook touches the game's memory but by its checked reader
#      (whiterecomp-android/device-checks/on-device-build.sh --flags-only: an Upstream sync that changes one fails
#      here), the App's options have or name as left out every key Upstream's launcher writes for the game (cfg_game_lines),
#      the core and the buttons' hook name the same operations, and the device checks' scripts run end to end against a fake device
#      (whiterecomp-android/device-checks/test/on-device-build-test.sh for the on-device Build,
#      device-checks/test/game-start-test.sh for starting the game in the App,
#      device-checks/test/cutscene-test.sh for putting cutscenes on a device and off again)
#   5. the launcher type-checked for every target it ships on (odin check: no link, so a placeholder bundle.bin does)
#   6. the tests of the shared/ libraries (odin test)
#   7. the Android App (whiterecomp-android/, Gradle): the core's JVM tests (PcSenderTest, which builds the Mod Sender,
#      is skipped where Windows' C# compiler csc.exe isn't, CI's Linux among them), the PC commands (pc/) compiled, Android lint,
#      the debug APK, and Animal Sniffer on the core and pc/ (no Java library call Android 10, the App's minSdk, lacks:
#      Android lint doesn't check plain Java modules, and pc/ runs on the device too: device-checks/on-device-build.sh);
#      then the debug APK's manifest (device-checks/game-start-check.sh --manifest-only: Vulkan 1.1 required, a game,
#      VIBRATE, no storage permission but All files access, one copy of the game), and the fork's C files the Build links into the game, with
#      the tests of the Turnip hook, the buttons' hook, the Dock's and the Companion's reading of the game, compiled by the NDK (device-checks/turnip-hook-check.sh,
#      device-checks/buttons-check.sh, device-checks/dock-check.sh, device-checks/game-state-check.sh and
#      device-checks/prepare-check.sh and device-checks/smaller-check.sh, --compile-only)
#   8. a release of the App could be made of this (scripts/check-release-apk.sh: its size, nothing of the debug APK or the Bundle in
#      it), and that check refuses what it should (scripts/check-release-apk-test.sh). Not in the commit hook: it takes over a minute
#
# Env: SIZE_OK=1 lets a change over the size limits pass: the owner's word, for one commit. ODIN (default: odin on PATH; use Odin dev-2026-12, the commit macos-launcher.yml pins as ODIN_COMMIT).
# Linux targets need Odin's stb libraries to exist (vendor/stb/lib/stb_truetype.a, stb_rect_pack.a); a check never
# links them, so CI puts empty placeholders there. Locally they are skipped when missing.
# ACTIONLINT and SHELLCHECK (default: on PATH, else .tools/lint/, where scripts/fetch-linters.sh puts the versions
# checks.yml pins) name the linters. Locally the lint step is skipped without them; in CI (CI set) it fails instead, so
# CI never passes unlinted (checks.yml downloads pinned versions).
# The fake-device test and the App's build need JAVA_HOME at a JDK 17 (checked first: a shell that predates the JDK install finds Java 1.6 in
# system32, which fails deep in Gradle) and ANDROID_HOME at an Android SDK; Gradle fetches the SDK packages it
# lacks, the NDK among them (whiterecomp-android/README.md).
# Enable the hook once per clone: git config core.hooksPath .githooks
set -uo pipefail
cd "$(git rev-parse --show-toplevel)" || exit 1
if [[ "${1:-}" == "--message" ]]; then
	subject=$(awk '!/^#/ && NF { print; exit }' "$2")
	grep -qE '^([A-Za-z]+ )?[Rr]etro\b' <<<"$subject" || exit 0
	grown=$(git diff --cached --no-renames --no-ext-diff -U0 HEAD -- CLAUDE.md CODING_STANDARDS.md GLOSSARY.md docs whiterecomp-android/README.md | awk '
		/^@@/ { hunk = 1; next }
		/^diff --git/ { hunk = 0 }
		hunk { n = split(substr($0, 2), words); grown += /^\+/ ? n : /^-/ ? -n : 0 }
		END { print grown + 0 }')
	echo "the retro's steering text: $grown words more than before"
	[[ $grown -le 0 ]] || { echo "a retro may not make it longer (the owner, 2026-12-29): take out as many words"; exit 1; }
	exit 0
fi
staged=0 part=""
case "$*" in
	"") ;;
	--staged) staged=1 ;;
	"--part repo" | "--part device" | "--part app" | "--part release") part=$2 ;;
	*) sed -n 's/^#   \(scripts\/check\)/\1/p' "$0"; exit 2 ;;
esac
runs() { [[ -z "$part" || "$part" == "$1" ]]; } # runs PART: whether that part was asked for
ODIN=${ODIN:-odin}
# Tests that fail upstream too: reported, not fatal. iv_i18n: static_load_points_into_the_text expects a removed key's
# German text back after only its English text is set again (upstream bug; launcher_src/ is mirrored, not ours to fix)
KNOWN_FAILING="iv_i18n"
fail=0
current=""
failed_steps=""
step() { current=$1; printf '\n== %s\n' "$1"; }
flunk() { fail=1; [[ "$failed_steps" == *"  $current"$'\n'* ]] || failed_steps+="  $current"$'\n'; } # (the current step failed)
# (captured before grep reads it: under pipefail, grep -q exiting at its first match would fail the git it cut off)
staged_files=$([[ $staged == 1 ]] && git diff --cached --name-only)

# (the three steps that every commit waits for, seconds each and none needing another: begun here at once, judged at their places below)
aside=$(mktemp -d)
trap 'rm -rf "$aside"' EXIT
declare -A began
begin() { "$1" > "$aside/$1" 2>&1 & began[$1]=$!; }
judge() { local passed=0; wait "${began[$1]}" || passed=1; cat "$aside/$1"; [[ $passed == 0 ]] || flunk; }

forbidden_files() {
	local said ok=0
	sh scripts/check-no-sources.sh || ok=1
	if said=$(bash scripts/check-no-sources-test.sh 2>&1); then echo "ok, and it refuses what it should"; else printf '%s\n' "$said"; ok=1; fi
	return "$ok"
}

agent_docs() { git ls-files --cached --others --exclude-standard -- CLAUDE.md CODING_STANDARDS.md GLOSSARY.md 'docs/**.md' "$@"; }

links_resolve() {
	local broken="" doc dir target
	while IFS= read -r doc; do
		dir=$(dirname "$doc")
		while IFS= read -r target; do
			target=${target%%#*}
			[[ -z "$target" || "$target" =~ ^[a-z]+: ]] && continue
			[[ -e "$dir/$target" ]] || broken+="$doc -> $target"$'\n'
		done < <(grep -o '](\([^)]*\))' "$doc" | sed -E 's/^\]\((.*)\)$/\1/')
	done < <(agent_docs '.scratch/**.md')
	if [[ -n "$broken" ]]; then
		echo "broken links (fix the doc that points at a moved or deleted file):"; printf '%s' "$broken"; return 1
	fi
	echo "ok"
}

# A backticked path (ending in / or a source extension) resolves from the repo root, from the doc's folder, or as the
# tail of a tracked file's path. Named but not expected to exist here: paths in Upstream's private ff13decomp2
# project (launcher/...), folders inside the Bundle (gen/, runtime/, include/, pgo/, cross/...), a multi-context repo's
# map and an issue map.
# (the files' names in a file, not a here-string: Git Bash stands still for good at one just over 64 KB, and they were 48 KB in 2026)
paths_exist() {
	local all_files=$aside/all-files stale="" doc dir p
	git ls-files --cached --others --exclude-standard > "$all_files"
	local named_only='^(launcher/|(gen|runtime|include|pgo|cross)/|GLOSSARY-MAP\.md$|map\.md$)'
	while IFS= read -r doc; do
		dir=$(dirname "$doc")
		while IFS= read -r p; do
			[[ "$p" =~ $named_only || -e "$p" || -e "$dir/$p" ]] && continue
			git check-ignore -q -- "$p" && continue # ignored (built or local files): absent from a fresh clone
			grep -qF -- "/$p" "$all_files" && continue
			stale+="$doc: $p"$'\n'
		done < <(grep -o '`[^` ]*`' "$doc" | tr -d '`' \
			| grep -E '(/$|\.(odin|java|md|sh|yml|json|txt|py|c|h)$)' \
			| grep -v -E '^(/|\.[a-z]+$|[a-z]+:)|[*<%]' | sort -u)
	done < <(agent_docs)
	if [[ -n "$stale" ]]; then
		echo "paths that no longer exist (update the doc that names a moved or deleted file; a path on the device or in an"
		echo "APK isn't a repo path: write it with a placeholder, e.g. \`<app folder>/game_dir.txt\`):"; printf '%s' "$stale"; return 1
	fi
	echo "ok"
}

# (a release's build takes over a minute, so the hook leaves it out: this finds a file of a new kind before that)
apk_files() {
	local said
	if printf '%s\n' whiterecomp-android/core/src/main/resources/some/table.bin | bash scripts/check-release-apk.sh --sources > /dev/null; then
		echo "a file that no one named passes: the check can't see"; return 1
	fi
	said=$(git ls-files | bash scripts/check-release-apk.sh --sources) || { printf '%s\n' "$said"; return 1; }
	echo "ok"
}

# The owner's limits (2026-12-29, after a run that added 17,545 lines): 3,000 added lines against main, and no more growth in
# tests than in what they test (up to 100 lines of it pass: a mended bug's own test). Upstream's mirrored files don't count.
size_of_change() {
	local base other added tests product
	base=$(git merge-base HEAD main 2> /dev/null) || { echo "skipped: no main here"; return 0; }
	# (main being merged into a branch: what came with it is not the branch's)
	if other=$(git rev-parse -q --verify MERGE_HEAD) && other=$(git merge-base "$other" main) && git merge-base --is-ancestor "$base" "$other"; then base=$other; fi
	read -r added tests product < <(git diff --cached --numstat -M "$base" -- . ':!launcher_src' ':!README.md' ':!recomplauncher.json' \
		':!THIRD_PARTY_LICENSES.txt' ':!.github/workflows/macos-launcher.yml' | awk -F'\t' '
		$1 == "-" { next }
		{ added += $1 }
		$3 ~ /\/src\/test\/|device-checks\/test\/|-test\.sh$/ { tests += $1 - $2; next }
		$3 ~ /\.(java|c|h|cs|sh|py|gradle|xml|yml)$/ { product += $1 - $2 }
		END { print added + 0, tests + 0, product + 0 }')
	echo "$added lines added against main; tests grew by $tests, code by $product"
	if [[ $added -gt 3000 || ( $tests -gt 100 && $tests -gt $product ) ]]; then
		if [[ "${SIZE_OK:-}" == 1 ]]; then echo "over the limits, let through by SIZE_OK=1"; return 0; fi
		echo "over the limits (3,000 added lines; no more test than code): make it smaller, or ask the owner, whose word SIZE_OK=1 is"; return 1
	fi
}

# The owner's limits in words (2026-12-29: the retros of five days had added 6,880 words to what every agent reads). The two ledgers have none yet.
word_limits() {
	local limit doc words had over=""
	while read -r limit doc; do
		words=$(wc -w < "$doc")
		[[ $words -le $limit ]] || over+="$doc: $words words, limit $limit"$'\n'
	done <<-EOF
		1500 whiterecomp-android/README.md
		1350 CODING_STANDARDS.md
		1450 docs/agents/ticket-workflow.md
		950 CLAUDE.md
	EOF
	# (a ticket's Comments: those of before the limit stay as they are, but don't grow)
	if [[ $staged == 1 ]]; then
		while IFS= read -r doc; do
			words=$(git show ":$doc" | comment_words)
			[[ $words -gt 150 ]] || continue
			had=$(git show "HEAD:$doc" 2> /dev/null | comment_words)
			[[ $words -le $had ]] || over+="$doc: $words words of Comments, limit 150"$'\n'
		done < <(git diff --cached --name-only --diff-filter=d -- '.scratch/*/issues/*.md')
	fi
	if [[ -n "$over" ]]; then echo "too long: take out more than you put in"; printf '%s' "$over"; return 1; fi
	echo "ok"
}
comment_words() { awk '/^## /{on = /^## Comments/} on && !/^## /{n += NF} END{print n + 0}'; }

if runs repo; then # (as far as "the on-device Build's flags", not indented)
begin forbidden_files
begin apk_files
begin word_limits
begin links_resolve
begin paths_exist
step "no forbidden files"
judge forbidden_files
if [[ $staged == 1 ]]; then
	step "the commit's address is GitHub's private one"
	bash scripts/check-author.sh || flunk
	step "the size of the change (the owner's limits)"
	size_of_change || flunk
fi
step "a release's APK may hold the App's assets and resources"
judge apk_files
step "relative links in agent docs resolve"
judge links_resolve
step "paths named in agent docs exist"
judge paths_exist

step "agent docs and tickets within their limits in words"
judge word_limits

if [[ $staged == 1 ]] && ! grep -qE '^\.github/workflows/|^\.githooks/|\.sh$|device-checks/test/stubs/' <<<"$staged_files"; then
	printf '\n== linters: skipped (no staged workflow or shell script)\n'
else
	step "workflows and shell scripts linted (actionlint, shellcheck)"
	ACTIONLINT=${ACTIONLINT:-$(command -v actionlint || echo .tools/lint/actionlint.exe)}
	SHELLCHECK=${SHELLCHECK:-$(command -v shellcheck || echo .tools/lint/shellcheck.exe)}
	if ! command -v "$ACTIONLINT" > /dev/null || ! command -v "$SHELLCHECK" > /dev/null; then
		if [[ -n "${CI:-}" ]]; then echo "no actionlint or shellcheck in CI"; flunk; else echo "skipped: no actionlint or shellcheck here (scripts/fetch-linters.sh fetches CI's; CI runs them)"; fi
	else
		# (-P SCRIPTDIR/..: the device checks source device-checks/adb.sh from whiterecomp-android/)
		lint_ok=1
		"$ACTIONLINT" -shellcheck "$(command -v "$SHELLCHECK")" .github/workflows/checks.yml .github/workflows/toolchain-kit.yml .github/workflows/app-release.yml || lint_ok=0
		"$SHELLCHECK" --severity=warning -x -P SCRIPTDIR/.. scripts/*.sh .githooks/commit-msg .githooks/pre-commit .githooks/pre-push whiterecomp-android/device-checks/*.sh \
			whiterecomp-android/device-checks/test/*.sh whiterecomp-android/device-checks/test/stubs/* || lint_ok=0
		if [[ $lint_ok == 1 ]]; then echo "ok"; else flunk; fi
	fi
fi

step "agent docs are UTF-8"
# (a doc mixing encodings defeats every scripted edit's exact match: ticket 05's retro)
not_utf8=""
while IFS= read -r doc; do
	iconv -f UTF-8 -t UTF-8 "$doc" > /dev/null 2>&1 || not_utf8+="$doc"$'\n'
done < <(agent_docs)
if [[ -n "$not_utf8" ]]; then
	echo "agent docs that aren't valid UTF-8 (convert them):"; printf '%s' "$not_utf8"; flunk
else
	echo "ok"
fi

step "device checks end in main \"\$@\"; exit"
# (bash reads a script as it runs, so an edit during a device run reached the running copy and broke it after a
# 20-minute push: ticket 05's retro. adb.sh is sourced, game_build.sh runs on the device from a pushed copy)
unwrapped=""
for f in whiterecomp-android/device-checks/*.sh; do
	case ${f##*/} in adb.sh | game_build.sh) continue ;; esac
	[[ "$(tail -n 1 "$f" | tr -d '\r')" == 'main "$@"; exit' ]] || unwrapped+="$f"$'\n'
done
if [[ -n "$unwrapped" ]]; then
	echo "device checks whose last line isn't main \"\$@\"; exit (put the run in a main function):"; printf '%s' "$unwrapped"; flunk
else
	echo "ok"
fi

step "device checks ask the device what it has"
# (a dropped connection fails "adb shell test" as a missing file does: ticket 10's review. A check "..." line may: there a
# failure is a FAIL. adb.sh's on_device tells the two apart)
guessed=$(grep -nE '(^|[[:space:];])(if|elif|while|until)( !)? adb shell "?(test|\[) |^[[:space:]]*adb shell ("(test|\[) [^"]*"|(test|\[) [^"&|]*) *(&&|\|\|)' \
	whiterecomp-android/device-checks/*.sh | grep -vE '^[^:]*:[0-9]+:[[:space:]]*#' || true)
if [[ -n "$guessed" ]]; then
	echo "\"adb shell test\" decides what a script does next (use adb.sh's on_device):"; printf '%s\n' "$guessed"; flunk
else
	echo "ok"
fi

step "device checks take no silence for an answer"
# ("! adb ... | grep X" passes when the device didn't answer at all: four such checks in ticket 13's review. Read the answer
# into a variable, see that it holds what it always holds, then look for X.)
silent=$(grep -nE '!( command)? *adb |! *[a-z_]+ \| *grep' whiterecomp-android/device-checks/*.sh | grep -vE '^[^:]*:[0-9]+:[[:space:]]*#' || true)
if [[ -n "$silent" ]]; then
	echo "a check that passes when adb fails:"; printf '%s\n' "$silent"; flunk
else
	echo "ok"
fi

step "device checks send files by adb push"
# (through adb shell's standard input Windows drops a \r before a \n: the owner's options came back with a byte less)
piped=$(grep -nE '\badb shell .*[^<]< *["$]' whiterecomp-android/device-checks/*.sh | grep -vE '^[^:]*:[0-9]+:[[:space:]]*#' || true)
if [[ -n "$piped" ]]; then
	echo "a file sent through adb shell's standard input (adb push it to /data/local/tmp, then cat it into place):"; printf '%s\n' "$piped"; flunk
else
	echo "ok"
fi

step "device checks install through install_app"
# (it refuses while a game runs, which an install would end with whatever its player hasn't saved: the owner plays on the same handhelds)
installs=$(grep -nE '\badb install\b' whiterecomp-android/device-checks/*.sh | grep -vE '^[^:]*/adb\.sh:|^[^:]*:[0-9]+:[[:space:]]*#' || true)
if [[ -n "$installs" ]]; then
	echo "an install that doesn't look for a running game (use adb.sh's install_app):"; printf '%s\n' "$installs"; flunk
else
	echo "ok"
fi

step "device checks at fixed places run on the Nova alone"
# (they would press beside the buttons of another screen, and FAIL for nothing: the Thor Max is free to use since ticket 13)
anywhere=""
# (adb.sh's helpers that need its screen: those with a place of their own in them, and those that call
# them. A typed list of names went stale as two were renamed: ticket 25)
novas_helpers=$(awk '
	/^[a-z_0-9]+\(\) \{/ { name = $1; sub(/\(.*/, "", name); names[++n] = name; body[name] = "" }
	name != "" { line = $0; sub(/(^|[ \t;])# .*/, "", line); body[name] = body[name] "\n" line }
	/^\}/ || /^[a-z_0-9]+\(\) \{.*\}( #.*)?$/ { name = "" }
	END {
		for (i = 1; i <= n; i++) if (body[names[i]] ~ /input (swipe|tap) [0-9]|1280/ || names[i] == "touch_at") nova[names[i]] = 1
		do {
			more = 0
			for (i = 1; i <= n; i++) for (h in nova)
				if (!(names[i] in nova) && body[names[i]] ~ ("(^|[^a-z_0-9])" h "([^a-z_0-9]|$)")) { nova[names[i]] = 1; more = 1; break }
		} while (more)
		for (h in nova) print h
	}' whiterecomp-android/device-checks/adb.sh | sort | paste -sd'|')
if [[ "$novas_helpers" != *red_at* || "$novas_helpers" != *touch_at* ]]; then echo "adb.sh's helpers can't be told apart any more: $novas_helpers"; flunk; fi
for f in whiterecomp-android/device-checks/*.sh; do
	[[ "${f##*/}" != adb.sh ]] || continue
	grep -qE '^[[:space:]]*([^#[:space:]].*)?\b('"$novas_helpers"')\b' "$f" || continue
	grep -qE '^[[:space:]]*nova_only$' "$f" || anywhere+="$f"$'\n'
done
if [[ -n "$anywhere" ]]; then
	echo "device checks that use fixed places without nova_only (adb.sh):"; printf '%s' "$anywhere"; flunk
else
	echo "ok"
fi

step "hooks reach the game's memory by its checked reader"
# (a wrong address read directly ends the game, and a write could spoil a Save. Allowed: the reader itself, take(), and clearing a
# block of our own from xrc_alloc: the names scratch and iterator; prepare.c alone filling one with a shader, own_block; and in smaller.c, in
# whose mode no game runs either, ours(), which answers for the hook's own blocks alone)
direct=$(grep -nE '\bxrc_mem\b' whiterecomp-android/game-hooks/*.c | grep -vE '^[^:]*:[0-9]+:[[:space:]]*//' |
	grep -vE ':extern unsigned char \*xrc_mem;|^whiterecomp-android/game-hooks/prepare\.c:[0-9]+:.*memcpy\(xrc_mem \+ own_block, code, size\);|^whiterecomp-android/game-hooks/smaller\.c:[0-9]+:[[:space:]]*return xrc_mem \+ own_block;|ssize_t in = write\(pipe_end\[1\], xrc_mem \+ addr, n\);|memset\(xrc_mem \+ (scratch|iterator), 0, 32\);' || true)
if [[ -n "$direct" ]]; then
	echo "the game's memory used directly (use game_state.c's take, word or follow; CODING_STANDARDS.md):"; printf '%s\n' "$direct"; flunk
else
	echo "ok"
fi

step "the App's options know every key Upstream's launcher writes"
# (three were left out unnoticed: ticket 12's review. Read from cfg_game_lines and the *cfg* functions it calls)
odin_proc() { awk -v start="$1 :: proc" 'index($0, start) == 1 {on = 1} on {print} on && /^}/ {exit}' launcher_src/*.odin; }
cfg_source=$(odin_proc cfg_game_lines)
for f in $(grep -oE '[a-z0-9_]*cfg[a-z0-9_]*\(' <<<"$cfg_source" | tr -d '(' | sort -u); do cfg_source+=$'\n'$(odin_proc "$f"); done
cfg_keys=$(grep -oE 'XRC_[A-Z0-9_]+=' <<<"$cfg_source" | tr -d = | sort -u)
# (their keys alone, not the files whole: Git Bash stands still for good at a here-string just over 64 KB, which the four together reached)
core_keys=$(grep -ohwE 'XRC_[A-Z0-9_]+' whiterecomp-android/core/src/main/java/io/whiterecomp/android/core/{OptionsTable,OptionLines,RuntimeConfig,ButtonMap}.java | sort -u)
unknown=""
for k in $cfg_keys; do grep -qxF "$k" <<<"$core_keys" || unknown+="$k "; done
if [[ $(wc -w <<<"$cfg_keys") -lt 40 ]]; then
	echo "only $(wc -w <<<"$cfg_keys") keys found: cfg_game_lines moved or changed its form (launcher_src/build_game.odin)"; flunk
elif [[ -n "$unknown" ]]; then
	echo "keys the core doesn't know: $unknown"; echo "(add the option to OptionsTable.java, or its key and the reason to the list of what is left out in its header)"; flunk
else
	echo "ok ($(wc -w <<<"$cfg_keys") keys)"
fi

step "the buttons' operations have the same names in the core and in the hook"
# (WHITERECOMP_BUTTONS in ff13.cfg: a name that only one of them has would be dropped without a word)
core_names=$(grep -oE '\b(game|onTheMap|booster|Operation)\("[a-z_]+"' whiterecomp-android/core/src/main/java/io/whiterecomp/android/core/ButtonMap.java \
	| grep -oE '"[a-z_]+"' | sort)
hook_names=$(grep -oE '\{"[a-z_]+"' whiterecomp-android/game-hooks/buttons.c | grep -oE '"[a-z_]+"' | sort)
if [[ $(wc -l <<<"$core_names") -lt 24 || "$core_names" != "$hook_names" ]]; then
	echo "the core's (ButtonMap.java) and the hook's (game-hooks/buttons.c) differ:"; diff <(echo "$core_names") <(echo "$hook_names"); flunk
else
	echo "ok ($(wc -l <<<"$core_names") operations)"
fi

step "the on-device Build's flags match Upstream's"
bash whiterecomp-android/device-checks/on-device-build.sh --flags-only | tail -n +2 || flunk
fi # (runs repo)

java_major=$("${JAVA_HOME:-/nonexistent}/bin/java" -version 2>&1 | sed -n 's/.*version "\([0-9]*\).*/\1/p' | head -1)
java_ok() { # JAVA_HOME is a JDK 17 or newer; says so when not
	[[ -n "$java_major" && "$java_major" -ge 17 ]] && return 0
	echo "JAVA_HOME (${JAVA_HOME:-unset}) is not a JDK 17 or newer: set it to one (whiterecomp-android/README.md)"; return 1
}
# (what those tests read, as it is on disk now: they run the scripts, Upstream's Odin sources and the hooks, and nothing
# Gradle builds)
fake_tests_passed=$(git rev-parse --git-path fake-device-tests-passed)
fake_tests_key=$(git ls-files -z --cached --others --exclude-standard -- whiterecomp-android/device-checks whiterecomp-android/game-hooks \
	whiterecomp-android/app/build.gradle launcher_src scripts/check.sh | xargs -0 sha1sum 2> /dev/null | sha1sum | cut -d' ' -f1)
if ! runs device; then
	:
elif [[ $staged == 1 ]] && ! grep -qE '^whiterecomp-android/(device-checks|game-hooks)/|^launcher_src/' <<<"$staged_files"; then
	printf '\n== the device checks against a fake device: skipped (no staged change under device-checks/, game-hooks/ or launcher_src/)\n'
elif [[ $staged == 1 && "$(cat "$fake_tests_passed" 2> /dev/null)" == "$fake_tests_key" ]]; then
	printf '\n== the device checks against a fake device: skipped (they passed on these same files)\n'
else
	step "the device checks on-device-build.sh, game-start-check.sh and cutscene.sh against a fake device"
	if ! java_ok; then
		flunk
	else # (side by side: each test has its own fake device and folder)
		outs=$(mktemp -d)
		fake_ok=1
		bash whiterecomp-android/device-checks/test/on-device-build-test.sh > "$outs/build" 2>&1 & build_test=$!
		bash whiterecomp-android/device-checks/test/game-start-test.sh > "$outs/start" 2>&1 & start_test=$!
		bash whiterecomp-android/device-checks/test/cutscene-test.sh > "$outs/cutscene" 2>&1 & cutscene_test=$!
		if wait $build_test; then echo "on-device-build ok"; else cat "$outs/build"; fake_ok=0; fi
		if wait $start_test; then echo "game-start ok"; else cat "$outs/start"; fake_ok=0; fi
		if wait $cutscene_test; then echo "cutscene ok"; else cat "$outs/cutscene"; fake_ok=0; fi
		rm -rf "$outs"
		if [[ $fake_ok == 1 ]]; then echo "$fake_tests_key" > "$fake_tests_passed"; else flunk; rm -f "$fake_tests_passed"; fi
	fi
fi

if ! runs repo; then
	:
elif [[ $staged == 1 ]] && ! grep -q '^launcher_src/' <<<"$staged_files"; then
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
		"$ODIN" check launcher_src -collection:shared=launcher_src/shared -target:$t || flunk
	done
	for p in iv_anim iv_datafile iv_debug iv_i18n iv_input iv_ui iv_text iv_system/ren iv_system/platform iv_system/tests; do
		step "odin test $p"
		if ! (cd launcher_src/shared && "$ODIN" test "$p" -collection:shared=. -define:ODIN_TEST_THREADS=1); then
			if [[ " $KNOWN_FAILING " == *" $p "* ]]; then echo "(known upstream failure: $p; not fatal)"; else flunk; fi
		fi
	done
fi

# (what Gradle builds: the App's folder, less the adb scripts and the Markdown, which no Gradle task reads; captured
# first, so no grep -q cuts a pipe short)
gradle_files=$(grep -E '^whiterecomp-android/' <<<"$staged_files" | grep -vE '^whiterecomp-android/device-checks/|\.md$' || true)
# (what the step reads: Gradle's files, the hooks, and the scripts that compile those)
app_passed=$(git rev-parse --git-path app-build-passed)
app_key=$(git ls-files -z --cached --others --exclude-standard -- whiterecomp-android ':!whiterecomp-android/**/*.md' ':!whiterecomp-android/device-checks/test' scripts/check.sh \
	| xargs -0 sha1sum 2> /dev/null | sha1sum | cut -d' ' -f1)
if ! runs app; then
	:
elif [[ $staged == 1 && -z "$gradle_files" ]]; then
	printf '\n== the App (Gradle): skipped (no staged change Gradle builds)\n'
elif [[ $staged == 1 && "$(cat "$app_passed" 2> /dev/null)" == "$app_key" ]]; then
	printf '\n== the App (Gradle): skipped (it passed on these same files)\n'
else
	step "the App: core tests$([[ $staged == 1 ]] && echo " and compiling" || echo ", lint and debug APK") (Gradle)"
	failed_before=$fail
	rm -f "$app_passed"
	if ! java_ok; then
		flunk
	elif [[ $staged == 1 ]]; then
		if (cd whiterecomp-android && ./gradlew --quiet :core:test :pc:classes :app:compileDebugJavaWithJavac); then echo "$app_key" > "$app_passed"; else flunk; fi
	else
		# (the manifest check only on a fresh APK: after a failed build it would judge an old one; the hook's compile
		# after it too, since Gradle fetches the NDK)
		if (cd whiterecomp-android && ./gradlew --quiet test lintDebug assembleDebug :core:animalsnifferMain :pc:animalsnifferMain); then
			bash whiterecomp-android/device-checks/game-start-check.sh --manifest-only || flunk
			bash whiterecomp-android/device-checks/turnip-hook-check.sh --compile-only || flunk
			bash whiterecomp-android/device-checks/buttons-check.sh --compile-only || flunk
			bash whiterecomp-android/device-checks/dock-check.sh --compile-only || flunk
			bash whiterecomp-android/device-checks/game-state-check.sh --compile-only || flunk
			bash whiterecomp-android/device-checks/prepare-check.sh --compile-only || flunk
			bash whiterecomp-android/device-checks/smaller-check.sh --compile-only || flunk
			[[ $fail != "$failed_before" ]] || echo "$app_key" > "$app_passed"
		else
			flunk
		fi
	fi
fi

if ! runs release; then
	:
elif [[ $staged == 1 ]]; then
	printf '\n== the App as a release: skipped in the commit hook (CI runs it)\n'
else
	step "the App as a release: size, nothing of the debug APK or the Bundle"
	if ! java_ok; then
		flunk
	elif (cd whiterecomp-android && ./gradlew --quiet assembleRelease assembleDebug); then
		bash scripts/check-release-apk.sh whiterecomp-android/app/build/outputs/apk/release/app-release-unsigned.apk --unsigned || flunk
		bash scripts/check-release-apk-test.sh || flunk
	else
		flunk
	fi
fi

if [[ $fail -ne 0 ]]; then
	printf '\nCHECK FAILED in:\n%s' "$failed_steps"; exit 1
fi
printf '\nCHECK PASSED%s\n' "${part:+ (the part $part)}"

# (last, where a commit's output is read: CI failed five runs in a row, tickets 04 to 08, with nobody looking)
if [[ $staged == 1 ]]; then
	red=$(gh run list --workflow checks.yml --branch main --status completed --limit 1 --json conclusion,databaseId,displayTitle \
		-q '.[] | select(.conclusion != "success") | "\(.databaseId) (\(.displayTitle))"' 2> /dev/null || true)
	[[ -z "$red" ]] || printf '\nWARNING: CI IS RED on main: run %s. Read it: gh run view %s --log-failed\n' "$red" "${red%% *}"
fi
exit 0
