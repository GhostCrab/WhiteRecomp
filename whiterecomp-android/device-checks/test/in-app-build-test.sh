#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# in-app-build.sh run end to end on the PC, against a fake device (fake-adb.sh; stubs/am plays KitCheckService, the App's
# side), so a bug in the script's own logic fails here in seconds. scripts/check.sh runs it. With no argument it runs its
# parts side by side; --few (1), --full (2), --wrong (3 and 4) or --devices (5) runs
# one alone. It checks:
#   1. the small Build passes every check: one page (the largest) and one Runtime source, and leaves no test folder
#      Here and in 2 the fake device is permissive, as the Nova is
#   2. --full Builds every source; --keep leaves the test folder; JOBS reaches the Build
#   3. a service Android stopped fails its step rather than being waited for
#   4. a Build that fails in the App fails here
#   5. each of these fails, since the run would prove nothing about other devices: a service in adb shell's SELinux
#      domain, a kit program started directly with no refusal logged, one of the App's files refused during the Build, a
#      policy without the loader's rule. A device that enforces its policy passes
# What it can't fake: the linker's flags (-z undefs, which lets the small Build's library link), Android's refusal, its loader, the App's Java and the CPU cores it gets: the device check proves
# those, on the handheld.
# Needs JAVA_HOME (jar makes the fake kit's zip: Git Bash has no zip).
set -euo pipefail
cd "$(dirname "$0")/../.." # (whiterecomp-android/)
# shellcheck source=SCRIPTDIR/lib.sh
. device-checks/test/lib.sh # (expect, refuse, broken, run_parts, test_result)
[[ $# != 0 ]] || run_parts device-checks/test/in-app-build-test.sh few full wrong devices
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

export FAKE_ROOT=$work/device
mkdir -p "$FAKE_ROOT/data/local/tmp" "$FAKE_ROOT/sdcard" "$FAKE_ROOT/system/etc/selinux" "$work/kit/bin"
policy=$FAKE_ROOT/system/etc/selinux/plat_sepolicy.cil # (two of the Nova's lines)
cat > "$policy" <<'END'
(allow untrusted_app_all app_data_file (file (ioctl read getattr lock map execute open watch watch_reads)))
(allow untrusted_app_all system_linker_exec (file (execute_no_trans)))
END
cp device-checks/test/stubs/clang "$work/kit/bin/clang"
cp device-checks/test/stubs/clang "$work/kit/bin/ld.lld"
"${JAVA_HOME:?set JAVA_HOME to a JDK: jar makes the fake kit}/bin/jar" cfM "$(cygpath -m "$work/kit.zip" 2> /dev/null || echo "$work/kit.zip")" -C "$work/kit" bin
(cd "$work" && sha256sum kit.zip > kit.zip.sha256)
echo "a fake asset" > "$work/WhiteRecomp-fake.tar.gz"
echo "a fake APK" > "$work/fake.apk"
export ADB=$PWD/device-checks/test/fake-adb.sh KIT=$work/kit.zip ASSET=$work/WhiteRecomp-fake.tar.gz APK=$work/fake.apk
export CACHE=$work/cache POLL=0
run() { device-checks/in-app-build.sh "$@" 2>&1 | tr -d '\r' || true; }
folder=$FAKE_ROOT/appdata/files/kit-check

part_few() {
echo "== 1. a page and a Runtime source"
out=$(run)
refuse "$out" "$broken"
refuse "$out" '^FAIL'
for line in "PASS  the App's service runs in its :build process, for an app targeting API 29 or newer" \
	"PASS  in an app's SELinux domain, not adb shell's" "PASS  the App unpacks both into its private folder" \
	"PASS  the App's Build of one page (page_0001.c) and one Runtime source succeeds" \
	"PASS  it compiled one page (page_0001.c) and one Runtime source" "PASS  the library it linked is an ARM64 shared library" \
	"PASS  the device's policy lets an app start the loader" "PASS  and lets it load code from its own storage" \
	"PASS  nothing the Build needs was refused" \
	"      (SELinux permissive: logged as refused, and run)" \
	"PASS  Android's policy refuses to start the kit's Clang directly" "PASS  the App's test folder is deleted" "ALL PASSED"; do
	expect "$out" "$line"
done
[[ ! -e "$FAKE_ROOT/sdcard/Android/data/io.whiterecomp.android/files/kit-check" ]] || { echo "FAIL  the pushed files are left"; failed=1; }
}
part_full() {
echo "== 2. the whole game, the folder kept"
out=$(JOBS=3 run --full --keep)
refuse "$out" "$broken"
expect "$out" "PASS  it compiled the whole game, each of its $((10 + $(find game-hooks -name '*.c' | wc -l))) sources" # (the fake Bundle's 10, and the fork's hooks)
expect "$out" "ALL PASSED"
grep -q '^      jobs:     3 ' <<<"$out" || { echo "FAIL  JOBS=3 didn't reach the Build"; failed=1; }
[[ -f "$folder/obj/libmain.so" ]] || { echo "FAIL  --keep deleted the test folder"; failed=1; }
}
part_wrong() {
echo "== 3. a service that Android stopped"
out=$(FAKE_SERVICE=dead run)
refuse "$out" "$broken"
expect "$out" "FAIL  the App's service runs in its :build process, for an app targeting API 29 or newer"
expect "$out" "SOME CHECKS FAILED"
echo "== 4. a Build that fails in the App"
out=$(FAKE_CLANG_FAILS=1 run)
refuse "$out" "$broken"
expect "$out" "FAIL  the App's Build of one page (page_0001.c) and one Runtime source succeeds"
expect "$out" "PASS  the App's test folder is deleted"
expect "$out" "SOME CHECKS FAILED"
}
part_devices() {
echo "== 5. runs that prove nothing about other devices"
out=$(FAKE_SERVICE=shell run)
expect "$out" "FAIL  in an app's SELinux domain, not adb shell's"
out=$(FAKE_SERVICE=unguarded run)
expect "$out" "FAIL  Android's policy refuses to start the kit's Clang directly"
out=$(FAKE_SERVICE=denied run)
expect "$out" "      (refused: { execute_no_trans } app_data_file by pool-3-thread-1)"
expect "$out" "FAIL  nothing the Build needs was refused"
out=$(FAKE_SERVICE=enforcing run)
expect "$out" "      (SELinux enforcing)"
expect "$out" "ALL PASSED"
sed -i /system_linker_exec/d "$policy"
out=$(run)
expect "$out" "FAIL  the device's policy lets an app start the loader"
}

"part_${1#--}"
test_result
