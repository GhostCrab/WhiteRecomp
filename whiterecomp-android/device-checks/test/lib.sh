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
test_result() { # the test's last line: exits non-zero when any expectation failed
	[[ $failed == 0 ]] && echo "ALL PASSED" || { echo "SOME CHECKS FAILED"; exit 1; }
}
