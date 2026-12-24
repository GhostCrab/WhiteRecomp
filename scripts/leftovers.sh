#!/usr/bin/env bash
# What still runs in a worktree of this clone: loops, log readers and shells that wait for input and that nobody looks at any more.
# An agent runs it before it reports, the orchestrator before a worktree goes (docs/agents/ticket-workflow.md). A loop of a finished
# agent asked a handheld for its memory every 4 s for three hours once, beside the others' measurements.
#
#   scripts/leftovers.sh [FOLDER]    the processes working in FOLDER (default: this worktree), oldest first: pid, start, command
#   scripts/leftovers.sh --all       those of every worktree of this clone, removed ones too, with their folder
#
# It only lists; exits 1 when there are any. End what is yours by its pid: kill PID. Not listed: the caller's own shells, and Gradle's
# daemon, which every worktree shares.
set -uo pipefail
main() {
	local top where all=0 pid ppid start cwd cmd found=0 mine=" "
	top=$(git rev-parse --show-toplevel) || exit 2
	top=$(cd "$top" && pwd -P)
	where=$top
	case ${1:-} in
		--all) all=1; where=$(dirname "$(cd "$(git rev-parse --git-common-dir)/.." && pwd -P)")/whiterecomp-wt- ;;
		-*) sed -n '/^#   scripts/p' "$0"; exit 2 ;;
		?*) where=$(cd "$1" && pwd -P) || exit 2 ;;
	esac
	pid=$$
	while [[ -n "$pid" && "$pid" != [01] ]]; do mine+="$pid "; pid=$(ps -o ppid= -p "$pid" 2> /dev/null || ps -p "$pid" | awk 'NR > 1 { print $2 }'); pid=${pid// /}; done
	while read -r pid ppid start; do
		[[ "$mine" == *" $pid "* || "$mine" == *" $ppid "* ]] && continue
		cwd=$(readlink "/proc/$pid/cwd" 2> /dev/null) || continue
		[[ "$cwd" == "$where" || "$cwd" == "$where"/* || ($all == 1 && "$cwd" == "$where"*) ]] || continue
		cmd=$(tr '\0\n' '  ' < "/proc/$pid/cmdline" 2> /dev/null) || continue
		[[ "$cmd" == *GradleDaemon* ]] && continue
		[[ $all == 1 ]] && cwd="${cwd#"$(dirname "$where")"/}  " || cwd=""
		printf '%s  %s  %s%.140s\n' "$pid" "$start" "$cwd" "$cmd"
		found=1
	done < <(ps -ef | awk 'NR > 1 { print $2, $3, $5 }')
	[[ $found == 0 ]] && echo "nothing runs there"
	return $found
}
main "$@"; exit
