#!/usr/bin/env bash
# Whether an APK may be released (ticket 21): .github/workflows/app-release.yml publishes none that fails here, and
# scripts/check.sh runs it on an unsigned one, so that a change which would stop a release shows long before it.
#
#   scripts/check-release-apk.sh APK --unsigned   what is in it: steps 1 to 3
#   scripts/check-release-apk.sh APK TAG          that, and that it is TAG's signed release: steps 1 to 4
#   scripts/check-release-apk.sh --sources        no APK: the repo's paths on standard input, and which of them step 3 would refuse. The
#                                                 commit hook runs it (seconds): cp932.bin passed the hook, and main was red (ticket 62)
#
#   1. its size is at most LIMIT. Players download it whole with every update. Its libraries made it 32.1 MB (JavaSteam and what
#      that brings: tickets 16 and 17); a change that needs more raises the limit here, in view
#   2. nothing of the debug APK is in it: it isn't debuggable, only the Launcher can be started by other apps, and no class that
#      app/src/debug/ alone has is in its code
#   3. nothing of the Bundle is in it (ADR 0001): every file in it is of a kind known here, the only libraries are the stub game
#      loader and zstd-jni, no file but the App's code (which reads Bundles, and Runtime logs) has a Bundle's or the Runtime's marks,
#      and a C file is the fork's own hook, byte for byte
#   4. it is signed with the key whose certificate CERTIFICATE names, since Android installs an update only over an App of the
#      same key, and its version is TAG's
#
# Env: JAVA_HOME (JDK 17: jar, apksigner), ANDROID_HOME (aapt2, apksigner). CERTIFICATE (default
# whiterecomp-android/app/release-certificate.txt): a file with the SHA-256 of the release key's certificate. That is no secret;
# without the file no release passes. LIMIT in bytes, for the test (scripts/check-release-apk-test.sh).
set -euo pipefail
repo=$(cd "$(dirname "$0")/.." && pwd)
usage="usage: scripts/check-release-apk.sh APK --unsigned | TAG, or --sources"

# The files that an APK of the App may hold, by their names in it. Add one only if it is the fork's own or a library's
known='^(AndroidManifest\.xml|resources\.arsc|classes[0-9]*\.dex|DebugProbesKt\.bin|res/[A-Za-z0-9_-]+(\.9)?\.(xml|png)'
known+='|META-INF/([A-Za-z0-9._-]+/)*[A-Za-z0-9._-]+\.(version|properties|textproto|txt|MF|SF|RSA)|META-INF/services/[A-Za-z0-9._]+'
known+='|assets/licenses/[a-z0-9-]+\.txt' # (the notices that a license asks for beside the App)
known+='|io/whiterecomp/android/core/archive/cp932\.bin' # (code page 932, generated from the JDK's windows-31j: Ztr.java)
known+='|assets/(dexopt/baseline\.profm?|PublicSuffixDatabase\.list|starter-list\.bin)|assets/([a-z-]+/)?[a-z_]+\.c' # (C files: own_c_files)
known+='|lib/arm64-v8a/(libgameloader|libzstd-jni-[0-9.-]+)\.so'
known+='|(google/protobuf|in/dragonbra/javasteam/protobufs)/([a-z_]+/)*[a-z0-9_.]+\.proto|kotlin/([a-z]+/)*[a-z]+\.kotlin_builtins'
known+='|org/bouncycastle/([a-z0-9]+/)*[A-Za-z0-9_.]+\.properties)$'
if [[ "${1:-}" == --sources ]]; then # (where the sources' assets, resources, pictures and libraries land in the APK)
	others=$(tr -d '\r' | sed -nE 's#^whiterecomp-android/app/src/(main|release)/assets/#assets/#p
		s#^whiterecomp-android/(app|core)/src/(main|release)/resources/##p
		s#^whiterecomp-android/app/src/(main|release)/res/[^/]+/#res/#p
		s#^whiterecomp-android/app/src/(main|release)/jniLibs/#lib/#p' | grep -vE "$known" || true)
	[[ -z "$others" ]] || { echo "these would be in the APK, and a release with them is refused (name one in scripts/check-release-apk.sh only if it is the fork's own or a library's):"; echo "$others"; exit 1; }
	exit 0
fi
apk=${1:?$usage}
tag=${2:?$usage}
LIMIT=${LIMIT:-35000000}
CERTIFICATE=${CERTIFICATE:-$repo/whiterecomp-android/app/release-certificate.txt}
[[ -f "$apk" ]] || { echo "no APK at $apk"; exit 1; }
java=${JAVA_HOME:?set JAVA_HOME to a JDK 17}/bin
tools=$(find "${ANDROID_HOME:?set ANDROID_HOME to the Android SDK}/build-tools" -mindepth 1 -maxdepth 1 -type d | sort -V | tail -1)
native() { if command -v cygpath > /dev/null; then cygpath -m "$1"; else printf '%s' "$1"; fi; } # (what a Windows program can open)
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
apk=$(cd "$(dirname "$apk")" && pwd)/${apk##*/}

failed=0
check() { # check <description> <command...>: what the command prints says why it failed
	local why
	if why=$("${@:2}" 2>&1); then echo "PASS  $1"; else echo "FAIL  $1"; sed 's/^/      /' <<<"$why"; failed=1; fi
}

size=$(($(wc -c < "$apk")))
entries=$("$java/jar" tf "$(native "$apk")" | tr -d '\r')
manifest=$("$tools/aapt2" dump xmltree --file AndroidManifest.xml "$(native "$apk")" | tr -d '\r')
badging=$("$tools/aapt2" dump badging "$(native "$apk")" | tr -d '\r')
(cd "$work" && "$java/jar" xf "$(native "$apk")")
mapfile -t dex < <(find "$work" -maxdepth 1 -name 'classes*.dex')
# (what the checks below look into is really there: an empty answer would pass them)
[[ "$entries" == *AndroidManifest.xml* && "$manifest" == *LauncherActivity* && ${#dex[@]} -gt 0 ]] || { echo "$apk can't be read as the App's APK"; exit 1; }

small_enough() { ((size <= LIMIT)) || { echo "over the limit of $LIMIT bytes, set in scripts/check-release-apk.sh"; return 1; }; }

not_debuggable() { ! grep -E ':debuggable\(.*=true' <<<"$manifest"; }
exported() { # the names of the components that other apps can start
	awk '/E: / {name = ""} /A: [^ ]*:name\(/ && name == "" {name = $0; sub(/^[^"]*"/, "", name); sub(/".*/, "", name)}
		/:exported\(.*=true/ {print name}' <<<"$manifest"
}
only_launcher_exported() {
	local all
	all=$(exported)
	[[ "$all" == io.whiterecomp.android.LauncherActivity ]] || { echo "other apps can start: ${all:-nothing, not even the Launcher}"; return 1; }
}
in_code() { grep -qaF "L$1;" "${dex[@]}"; } # in_code io/whiterecomp/android/Some
no_debug_class() {
	local f class bad=0 seen=0
	in_code io/whiterecomp/android/LauncherActivity || { echo "the Launcher's own class isn't found either: this check can't see classes"; return 1; }
	while IFS= read -r f; do
		class=${f#*/java/}; class=${class%.java}
		seen=1
		[[ ! -f "$repo/whiterecomp-android/app/src/release/java/$class.java" ]] || continue # (each kind of APK has its own of these)
		if in_code "$class"; then echo "$class, of app/src/debug/, is in its code"; bad=1; fi
	done < <(find "$repo/whiterecomp-android/app/src/debug/java" -name '*.java')
	# (GitHub.java, which each has its own of: only the debug one can be led away from GitHub)
	if grep -qaF github-stand-in "${dex[@]}"; then echo "it takes a stand-in for GitHub"; bad=1; fi
	# (EarlierFiles.java, likewise: only the debug one can pretend that Android hides files)
	if grep -qaF earlier-files-hidden "${dex[@]}"; then echo "it can hide an earlier installation's Backups"; bad=1; fi
	[[ $seen == 1 ]] || { echo "no debug classes found to look for"; return 1; }
	return $bad
}

only_known_files() {
	local others
	others=$(grep -vE "$known|/$" <<<"$entries" || true)
	[[ -z "$others" ]] || { echo "files of no kind known here (scripts/check-release-apk.sh lists them; add one only if it is the fork's own or a library's):"; head -20 <<<"$others"; return 1; }
}
own_c_files() {
	local f bad=0
	while IFS= read -r f; do
		cmp -s "$work/$f" "$repo/whiterecomp-android/game-hooks/${f##*/}" || { echo "$f isn't the fork's own whiterecomp-android/game-hooks/${f##*/}"; bad=1; }
	done < <(grep -E '\.c$' <<<"$entries" || true)
	return $bad
}
# (FFBUNDL2 opens a Bundle, the page_ names are the translated code's, and the Runtime logs the rest)
no_bundle_marks() {
	local found
	found=$(cd "$work" && find . -type f ! -name 'classes*.dex' ! -name '*.c' -exec grep -laE 'FFBUNDL2|page_[0-9a-f]{4,}|translated functions|xrc: ' {} + || true)
	[[ -z "$found" ]] || { echo "with marks of the Bundle or the Runtime:"; echo "$found"; return 1; }
}

right_key() {
	local wanted got
	[[ -f "$CERTIFICATE" ]] || { echo "no $CERTIFICATE: the owner makes the release key first (ticket 21 has the steps)"; return 1; }
	wanted=$(tr -d ':[:space:]' < "$CERTIFICATE" | tr '[:upper:]' '[:lower:]')
	[[ "$wanted" =~ ^[0-9a-f]{64}$ ]] || { echo "$CERTIFICATE holds no SHA-256"; return 1; }
	got=$("$java/java" -jar "$(native "$tools/lib/apksigner.jar")" verify --print-certs "$(native "$apk")") || { echo "not signed: $got"; return 1; }
	got=$(sed -n 's/.*certificate SHA-256 digest: //p' <<<"$got" | tr -d '\r' | sort -u)
	[[ "$got" == "$wanted" ]] || { echo "signed with the certificate ${got:-(none)}, not $wanted"; return 1; }
}
right_version() {
	local name code wanted
	name=$(sed -n "s/^package:.* versionName='\([^']*\)'.*/\1/p" <<<"$badging")
	code=$(sed -n "s/^package:.* versionCode='\([^']*\)'.*/\1/p" <<<"$badging")
	: > "$work/no-tags"
	wanted=$(cd "$repo/whiterecomp-android" && ./gradlew -q :pc:appRelease --args="version $tag $(native "$work/no-tags")") || { echo "$wanted"; return 1; }
	[[ "$wanted" == *"NAME=$name"$'\n'"CODE=$code"$'\n'* ]] || { echo "it is $name, version code $code, but $tag is:"; echo "$wanted"; return 1; }
}

check "its size, $size bytes" small_enough
check "it isn't debuggable" not_debuggable
check "other apps can start only the Launcher" only_launcher_exported
check "no class of the debug APK alone" no_debug_class
check "only files of the App and its libraries" only_known_files
check "every C file in it is the fork's own" own_c_files
check "no marks of the Bundle or the Runtime" no_bundle_marks
if [[ "$tag" != --unsigned ]]; then
	check "signed with the release key" right_key
	check "its version is $tag's" right_version
fi
exit $failed
