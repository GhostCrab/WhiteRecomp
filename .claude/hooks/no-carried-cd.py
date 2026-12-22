"""PreToolUse hook for the Bash tool (.claude/settings.json): refuses a command whose cd would carry over.

A cd outside parentheses moves every later Bash call, those sent in the same message included, so calls written for the
repo root fail with "No such file or directory" (tickets 10 and 11). Going to the repo root itself is allowed.
Reads the tool call as JSON on stdin; exit code 2 refuses it and shows stderr to the agent.
"""
import json
import os
import re
import sys


def top_level(command):
    """The command without comments, here-documents and anything in parentheses; separators inside quotes made harmless."""
    command = re.sub(r"<<-?\s*(['\"]?)(\w+)\1([^\n]*)\n.*?\n\s*\2(?=\n|$)", r"\3", command, flags=re.S)
    out, quote, depth, i = [], "", 0, 0
    while i < len(command):
        c = command[i]
        if c == "\\" and quote != "'":
            i += 2
            continue
        if quote:
            if c == quote:
                quote = ""
            elif depth == 0:
                out.append("_" if c in ";&|\n" else c)
        elif c in "'\"":
            quote = c
        elif c == "#" and (i == 0 or command[i - 1] in " \t\n;"):
            while i < len(command) and command[i] != "\n":
                i += 1
            continue
        elif c == "(":
            depth += 1
        elif c == ")":
            depth = max(0, depth - 1)
        elif depth == 0:
            out.append(c)
        i += 1
    return "".join(out)


def same_folder(a, b):
    def plain(path):
        path = re.sub(r"^/([a-zA-Z])/", r"\1:/", path.replace("\\", "/"))
        return path.rstrip("/").lower()

    return plain(a) == plain(b)


def carried(command, root):
    """The first cd that would carry over to the next call, or None."""
    for target in re.findall(r"(?:^|[;&|\n{]|\b(?:then|do|else)\b)[ \t]*cd(?:[ \t]+([^;&|\n]*))?", top_level(command)):
        if not same_folder(target.split(" >")[0].strip(), root):
            return target.strip()
    return None


if __name__ == "__main__":
    call = json.load(sys.stdin)
    target = carried(call.get("tool_input", {}).get("command", ""), os.environ.get("CLAUDE_PROJECT_DIR") or call.get("cwd", ""))
    if target is not None:
        print(f"This cd ({target or 'home'}) would carry over to every later Bash call, parallel ones included. "
              f"Write it in parentheses, (cd {target or 'FOLDER'} && ...), or use paths from the repo root.", file=sys.stderr)
        sys.exit(2)
