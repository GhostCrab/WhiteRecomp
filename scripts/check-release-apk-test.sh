#!/usr/bin/env bash
# Tests check-release-apk.sh, and that a release is never built without its key, on a real release build of the App signed with
# a key made here and thrown away. scripts/check.sh runs it (not in the commit hook). It takes about a minute, and leaves the
# signed test APK out of the way of the unsigned one, which check.sh looks at itself.
# Env: JAVA_HOME, ANDROID_HOME.
set -euo pipefail
cd "$(dirname "$0")/.."
java=${JAVA_HOME:?set JAVA_HOME to a JDK 17}/bin
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
native() { if command -v cygpath > /dev/null; then cygpath -m "$1"; else printf '%s' "$1"; fi; }

failed=0
says() { # says <description> <pass|fail> <text the check has to print> <check-release-apk.sh's arguments...>
	local out result=pass
	out=$(bash scripts/check-release-apk.sh "${@:4}" 2>&1) || result=fail
	if [[ $result == "$2" && "$out" == *"$3"* ]]; then echo "ok    $1"; else echo "WRONG $1: $result"; sed 's/^/      /' <<<"$out"; failed=1; fi
}
key() { # key NAME: a keystore, and its certificate's SHA-256 beside it
	"$java/keytool" -genkeypair -keystore "$(native "$work/$1.p12")" -storetype PKCS12 -storepass throwaway -alias whiterecomp -keyalg RSA -keysize 2048 \
		-validity 2 -dname "CN=a test key" 2>&1 | { grep -i error || true; }
	"$java/keytool" -list -v -keystore "$(native "$work/$1.p12")" -storepass throwaway 2> /dev/null | sed -n 's/.*SHA256: //p' | head -1 > "$work/$1.txt"
}
signed_build() { (cd whiterecomp-android && ./gradlew -q :app:assembleRelease -PsignedRelease "$@"); }
with() { # with NAME ENTRY <content on stdin>: the test APK with one more file in it, as NAME; prints its path
	mkdir -p "$work/$1.d/$(dirname "$2")"
	cat > "$work/$1.d/$2"
	cp "$apk" "$work/$1.apk"
	(cd "$work/$1.d" && "$java/jar" uf "$(native "$work/$1.apk")" "$2")
	echo "$work/$1.apk"
}

no_build() { # no_build <description> KEYSTORE PASSWORD
	local out
	if out=$(RELEASE_KEYSTORE=$2 RELEASE_KEYSTORE_PASSWORD=$3 signed_build 2>&1) || [[ "$out" != *"A signed release needs its key"* ]]; then
		echo "WRONG $1: it isn't refused"; echo "$out"; failed=1
	else
		echo "ok    $1 is refused"
	fi
}
: > "$work/empty.p12"
no_build "a release with neither secret set" "" ""
no_build "a release without a keystore" "$(native "$work/none.p12")" x
no_build "a release with an empty one, which is what a missing secret decodes to" "$(native "$work/empty.p12")" x
no_build "a release without its password" "$(native "$0")" ""

key release
key other
out=whiterecomp-android/app/build/outputs/apk/release
RELEASE_KEYSTORE=$(native "$work/release.p12") RELEASE_KEYSTORE_PASSWORD=throwaway signed_build -PappVersionName=0.9.0-beta.2 -PappVersionCode=900002
apk=$work/signed.apk
mv "$out/app-release.apk" "$apk"
export CERTIFICATE="$work/release.txt"

says "the signed release of its tag" pass "PASS  its version is v0.9.0-beta.2's" "$apk" v0.9.0-beta.2
says "another tag's" fail "FAIL  its version is v0.9.0's" "$apk" v0.9.0
CERTIFICATE="$work/other.txt" says "signed with another key" fail "FAIL  signed with the release key" "$apk" v0.9.0-beta.2
CERTIFICATE="$work/none.txt" says "before the owner has made the key" fail "the owner makes the release key first" "$apk" v0.9.0-beta.2
LIMIT=1000000 says "too big" fail "over the limit" "$apk" --unsigned
changed=$(echo "a change" | with changed res/a.xml)
says "changed after it was signed" fail "FAIL  signed with the release key" "$changed" v0.9.0-beta.2
says "a file of no known kind" fail "FAIL  only files of the App" "$(echo x | with bundle assets/bundle.bin)" --unsigned
says "another native library" fail "lib/arm64-v8a/libmain.so" "$(echo x | with library lib/arm64-v8a/libmain.so)" --unsigned
says "a Bundle under a known name" fail "FAIL  no marks of the Bundle" "$(echo FFBUNDL2xx | with disguised assets/PublicSuffixDatabase.list)" --unsigned
says "Upstream's C under a hook's name" fail "isn't the fork's own" "$(echo "int x;" | with code assets/hooks/dock.c)" --unsigned
says "the fork's own hook" pass "PASS  every C file" "$(with hook assets/hooks/dock.c < whiterecomp-android/game-hooks/dock.c)" --unsigned
debug=whiterecomp-android/app/build/outputs/apk/debug/app-debug.apk
if [[ -f "$debug" ]]; then
	says "the debug APK: debuggable" fail "FAIL  it isn't debuggable" "$debug" --unsigned
	says "the debug APK: its service, which adb can start" fail "io.whiterecomp.android.KitCheckService" "$debug" --unsigned
	says "the debug APK: its stand-in for GitHub" fail "it takes a stand-in for GitHub" "$debug" --unsigned
	says "the debug APK: its class" fail "KitCheckService, of app/src/debug/" "$debug" --unsigned
else
	echo "WRONG no debug APK at $debug: build it first (./gradlew :app:assembleDebug)"; failed=1
fi
exit $failed
