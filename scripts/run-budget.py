#!/usr/bin/env python3
"""The owner's budget for agents, held by a hook (.claude/settings.json: before each Agent, SendMessage and CronCreate).

  python scripts/run-budget.py set MILLION MODEL[,MODEL] [AGENTS]   a budget from now on, on the owner's word alone: million tokens
                                                                    of every kind, the models agents may use, how many at once (1)
  python scripts/run-budget.py show                                 what is used of it
  python scripts/run-budget.py hook                                 judges the call on its standard input: 2 refuses, and says why

The cutscenes run used 498 million tokens and no one had to agree to any (2026-12-29). So the hook refuses an Agent without a budget,
a named model or room for one more; a SendMessage to an agent with a long history (a fresh one goes on from the commit); everything
once the budget is used; CronCreate always. Used is what Claude Code's logs of this project say since the budget was set, the
main session and other sessions here included. Whatever goes wrong in here refuses too.
"""
import json
import os
import re
import sys
import tempfile
import time
from datetime import datetime, timezone
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
BUDGET = Path(os.environ.get("RUN_BUDGET", ROOT / ".claude" / "run-budget.json"))
MOST_CALLS, MOST_CONTEXT = 40, 150_000
FULL = "{} agent(s) at once is the budget, and that many work already. Wait until one has ended."


class Refused(Exception):
    pass


def context(usage):
    return sum(usage.get(k) or 0 for k in ("input_tokens", "cache_creation_input_tokens", "cache_read_input_tokens"))


def calls(log, since=""):
    """The usage of each call to the model in a log, in order (a call is logged once for each block of its answer)."""
    found = {}
    with open(log, encoding="utf-8", errors="replace") as lines:
        for line in lines:
            if '"usage"' not in line:
                continue
            try:
                entry = json.loads(line)
            except ValueError:
                continue  # (a line that is being written)
            message = entry.get("message")
            if isinstance(message, dict) and message.get("usage") and message.get("id") and entry.get("timestamp", "") >= since:
                found[message["id"]] = message["usage"]
    return list(found.values())


def logs(project, since):
    start = datetime.fromisoformat(since.replace("Z", "+00:00")).timestamp()
    return [p for p in project.rglob("*.jsonl") if p.stat().st_mtime >= start]


def used(project, since):
    return sum(context(u) + (u.get("output_tokens") or 0) for log in logs(project, since) for u in calls(log, since))


def budget():
    if not BUDGET.exists():
        return None
    b = json.loads(BUDGET.read_text(encoding="utf-8"))
    return {"million": float(b["million"]), "models": list(b["models"]), "agents": int(b["agents"]), "since": str(b["since"])}


def running(session):
    """The agents of this session that work now: their record says "finished" once they are done."""
    records = [{**json.loads(p.read_text(encoding="utf-8")), "agent": p.name[:-len(".meta.json")]}
               for p in session.glob("subagents/**/*.meta.json")]
    return [r for r in records if not r.get("finished")], {r.get("toolUseId") for r in records}


def take_place(session, me, most):
    """Two calls in one message are judged at the same moment, before either has a record: each leaves a note here first."""
    working, known = running(session)
    notes = Path(tempfile.gettempdir()) / "whiterecomp-run-budget" / session.name
    notes.mkdir(parents=True, exist_ok=True)
    mine = notes / re.sub(r"\W", "_", me)
    mine.write_text(me, encoding="utf-8")
    starting = []
    for note in notes.iterdir():
        try:
            if time.time() - note.stat().st_mtime > 60 or note.read_text(encoding="utf-8") in known:
                note.unlink()  # (it has its record by now, or never began)
            else:
                starting.append((note.stat().st_mtime, note.name))
        except FileNotFoundError:
            pass
    if len(working) + [name for _, name in sorted(starting)].index(mine.name) >= most:
        mine.unlink()
        raise Refused(FULL.format(most))


def judge(call):
    tool, given = call["tool_name"], call.get("tool_input") or {}
    if tool not in ("Agent", "Task", "SendMessage", "CronCreate"):
        return
    if tool == "CronCreate":
        raise Refused("No wake-ups: a usage limit ends the run with a note, and the owner starts it again.")
    transcript = Path(call["transcript_path"])
    project = next(p.parent for p in [transcript, *transcript.parents] if p.stem == call["session_id"])
    session = project / call["session_id"]
    b = budget()
    if tool != "SendMessage":
        if b is None:
            raise Refused("No budget is set. Ask the owner how many million tokens, which models and how many agents at once, then: "
                          "python scripts/run-budget.py set MILLION MODEL[,MODEL] [AGENTS]")
        model = given.get("model")
        if given.get("subagent_type") == "fork":
            raise Refused("A fork takes this session's whole history and model with it: start a fresh agent.")
        if model not in b["models"]:
            raise Refused(f"The model has to be named, one of: {', '.join(b['models'])} (it was: {model or 'none'}).")
    if b is not None:
        million = used(project, b["since"]) / 1e6
        if million >= b["million"]:
            raise Refused(f"The budget is used: {million:.1f} of {b['million']:g} million tokens. Commit, write the note, ask the owner.")
    if tool == "SendMessage":
        to = re.sub(r" \[\w+\]$", "", str(given.get("to", "")))  # (its id, or the name that ListAgents gives it)
        log = next((p for p in session.glob("subagents/**/agent-*.meta.json") if to == p.name[len("agent-"):-len(".meta.json")]
                    or to in (json.loads(p.read_text(encoding="utf-8")).get(k) for k in ("name", "description"))), None)
        if log is None:
            return  # (another session, not an agent of this one)
        log = log.with_name(log.name.replace(".meta.json", ".jsonl"))
        made = calls(log)
        if len(made) > MOST_CALLS or made and context(made[-1]) > MOST_CONTEXT:
            raise Refused(f"That agent has made {len(made)} calls and holds {context(made[-1]):,} tokens (the limits: {MOST_CALLS}, "
                          f"{MOST_CONTEXT:,}). A fresh one goes on from the commit.")
        most = b["agents"] if b else 1
        if len([r for r in running(session)[0] if r.get("agent") != log.stem]) >= most:
            raise Refused(FULL.format(most))
    else:
        take_place(session, call["tool_use_id"], b["agents"])


def main(args):
    if args == ["hook"]:
        try:
            judge(json.loads(sys.stdin.buffer.read().decode("utf-8")))
        except Refused as why:
            print(why, file=sys.stderr)
            return 2
        except Exception as e:  # (any other exit code than 2 would let the call through)
            print(f"scripts/run-budget.py failed, so nothing is let through: {type(e).__name__}: {e}", file=sys.stderr)
            return 2
        return 0
    if args[:1] == ["set"] and len(args) in (3, 4):
        now = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%S.000Z")
        b = {"million": float(args[1]), "models": args[2].split(","), "agents": int(args[3]) if len(args) == 4 else 1, "since": now}
        BUDGET.write_text(json.dumps(b, indent=2) + "\n", encoding="utf-8")
    elif args != ["show"]:
        print(__doc__)
        return 2
    b = budget()
    if b is None:
        print("no budget is set: agents are refused")
        return 0
    project = Path.home() / ".claude" / "projects" / re.sub(r"[^A-Za-z0-9]", "-", str(ROOT))
    if not project.is_dir():  # (the drive's letter comes in both cases)
        project = next(p for p in project.parent.iterdir() if p.name.lower() == project.name.lower())
    print(f"{used(project, b['since']) / 1e6:.1f} of {b['million']:g} million tokens used since {b['since']}; "
          f"models {', '.join(b['models'])}; {b['agents']} agent(s) at once")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
