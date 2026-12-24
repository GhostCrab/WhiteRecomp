#!/usr/bin/env bash
# One heavy job on the PC at a time, across every worktree of this clone (docs/agents/ticket-workflow.md, "Several tickets at once").
#
#   scripts/pc-lock.sh <who> <command...>     waits for its turn, runs the command, passes its exit code on
#
# Heavy: ./gradlew, scripts/check.sh, git commit (its hook runs check.sh --staged), an NDK compile, a device check script, and
# whatever is timed on a handheld: a busy PC makes adb time out and spoils the figure. frames-check.sh and display-cost.sh take it
# themselves, for the parts that need it (adb.sh's pc_lock): start those two without. A walk through the App's pages for screenshots
# is light: it runs without the lock, and only its ./gradlew takes it.
# Who waits is told how long the job has run, and again every 10 minutes: one that long has probably lost a child process. See what it
# does (ps -ef), and tell the orchestrator.
# The lock is a folder in the clone's own .git, which all worktrees share. One whose holder has died is taken over. Called inside
# a job that holds it, it runs the command at once: a script that queued itself again hung every agent for ten minutes once.
set -uo pipefail
[[ $# -ge 2 ]] || { echo "usage: scripts/pc-lock.sh <who> <command...>"; exit 2; }
who=$1; shift
if [[ -n "${PC_LOCK_HELD:-}" ]]; then exec "$@"; fi
lock=$(cd "$(git rev-parse --git-common-dir)" && pwd)/pc-lock || exit 1
said=0 told=0
held() { # for how many minutes the lock has been held
	local since
	since=$(cat "$lock/since" 2> /dev/null || true)
	[[ -n "$since" ]] && echo $(( ($(date +%s) - since) / 60 )) || echo 0
}
until mkdir "$lock" 2> /dev/null; do
	pid=$(cat "$lock/pid" 2> /dev/null || true)
	if [[ -n "$pid" ]] && ! kill -0 "$pid" 2> /dev/null; then
		echo "pc-lock: its holder has died, taken over from $(cat "$lock/who" 2> /dev/null)" >&2
		rm -rf "$lock"
		continue
	fi
	minutes=$(held)
	if [[ $said == 0 ]]; then
		echo "pc-lock: waiting for $(cat "$lock/who" 2> /dev/null) ($minutes min so far)" >&2
	elif (( minutes >= told + 10 )); then
		told=$minutes
		echo "pc-lock: STILL waiting: $(cat "$lock/who" 2> /dev/null) has run for $minutes min (pid $pid). Does it still work?" >&2
	fi
	said=1
	sleep 3
done
trap 'rm -rf "$lock"' EXIT
date +%s > "$lock/since"; echo $$ > "$lock/pid"; echo "$who: $*" > "$lock/who"
export PC_LOCK_HELD=1
"$@"
