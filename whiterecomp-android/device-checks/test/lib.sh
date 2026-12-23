# SPDX-License-Identifier: GPL-3.0-or-later
# shellcheck shell=bash
# Shared helpers for the device checks' fake-device tests (on-device-build-test.sh, game-start-test.sh): source this
# after `set -euo pipefail`. A test calls expect and refuse on a run's output, then test_result as its last line.
# shellcheck disable=SC2034 # (failed and broken are read by the tests that source this)
failed=0
# (output that means the script itself broke, whatever its checks said)
broken='command not found|unbound variable|syntax error|No such file or directory$|integer expression|bad substitution'
expect() { # expect <output> <line>: the output holds the line
	grep -qxF -- "$2" <<<"$1" && return 0
	echo "FAIL  expected the line: $2"; failed=1
}
refuse() { # refuse <output> <regex>: no line of the output matches
	local hit
	hit=$(grep -E -- "$2" <<<"$1" || true)
	[[ -z "$hit" ]] && return 0
	echo "FAIL  unexpected: $hit"; failed=1
}
run_parts() { # run_parts <test script> <part>...: "<script> --<part>" for every part at once, each with a work folder and a
	# fake device of its own; prints their output in order and exits, non-zero when any part failed
	local script=$1 out p i=0 pids=() bad=0
	shift
	out=$(mktemp -d)
	for p in "$@"; do bash "$script" "--$p" > "$out/$p" 2>&1 & pids+=($!); done
	for p in "$@"; do wait "${pids[i++]}" || bad=1; cat "$out/$p"; done
	rm -rf "$out"
	exit $bad
}
build_units() { # how many units the fake device's Build has: the C files stubs/app_process unpacks, and the fork's hooks
	echo $(( $(grep -ohE '(gen|runtime|cross)/[A-Za-z0-9_/]+\.c\b' device-checks/test/stubs/app_process | sort -u | wc -l) + $(find game-hooks -name '*.c' | wc -l) ))
}
test_result() { # the test's last line: exits non-zero when any expectation failed
	[[ $failed == 0 ]] && echo "ALL PASSED" || { echo "SOME CHECKS FAILED"; exit 1; }
}
