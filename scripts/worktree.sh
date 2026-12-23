#!/usr/bin/env bash
# Make a linked worktree for a ticket built side by side with others (docs/agents/ticket-workflow.md).
#
#   scripts/worktree.sh <branch> [base] [--device ADDRESS]   ../whiterecomp-wt-<branch> on a new <branch> from base (default HEAD)
#
# It points the new worktree at this clone's hooks, so its commits run scripts/check.sh --staged too, and copies what git
# ignores but the work needs: this PC's tool paths (.claude/settings.local.json) and the linters (.tools/, else the checks skip them).
# --device gives it a handheld of its own, by its Wi-Fi address (192.168.1.153, port 5555 unless given): the device scripts there
# reach only that one (device-checks/device.env, read by adb.sh), through an adb server of its own on port 5038, so the sessions
# in other folders never see a second device. It connects it too, and says so when that fails.
# .tmp/ in it is its own place for scripts, logs and pictures of the work, ignored by git: the agents of one session share one
# scratchpad folder, where a script of one was overwritten by another's of the same name.
# Remove one with: git worktree remove ../whiterecomp-wt-<branch>
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"
usage="usage: scripts/worktree.sh <branch> [base] [--device ADDRESS]"
port=5038

device="" names=()
while [[ $# -gt 0 ]]; do
	case $1 in
		--device) device=${2:?$usage}; shift ;;
		-*) echo "$usage"; exit 2 ;;
		*) names+=("$1") ;;
	esac
	shift
done
branch=${names[0]:?$usage}
base=${names[1]:-HEAD}
dir="../whiterecomp-wt-$branch"

git worktree add -b "$branch" "$dir" "$base"
git -C "$dir" config core.hooksPath .githooks
if [[ -f .claude/settings.local.json ]]; then cp .claude/settings.local.json "$dir/.claude/"; fi
if [[ -d .tools ]]; then cp -R .tools "$dir/"; fi
mkdir -p "$dir/.tmp"
if [[ -n "$device" ]]; then
	[[ "$device" == *:* ]] || device+=:5555
	printf '%s\n' "ANDROID_SERIAL=$device" "ANDROID_ADB_SERVER_PORT=$port" "ADB_MDNS_AUTO_CONNECT=0" > "$dir/whiterecomp-android/device-checks/device.env"
	(
		export ANDROID_ADB_SERVER_PORT=$port ADB_MDNS_AUTO_CONNECT=0
		"${ADB:-adb}" connect "$device" > /dev/null 2>&1 || true
		model=$("${ADB:-adb}" -s "$device" shell getprop ro.product.model 2> /dev/null | tr -d '\r') || true
		if [[ -n "$model" ]]; then echo "its handheld: $model at $device"; else echo "its handheld doesn't answer at $device: wake it, and see that its Wi-Fi is on"; fi
	)
fi
echo "ready: $(cd "$dir" && pwd) on $branch from $base"
