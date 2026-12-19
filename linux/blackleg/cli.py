"""Command line entry point.

    blackleg doctor
    blackleg tools
    blackleg scope new scope.json
    blackleg ask "check the TLS setup" --scope scope.json
    blackleg ask "check the TLS setup" --scope scope.json --execute
"""

from __future__ import annotations

import argparse
import json
import os
import platform
import sys
from datetime import datetime, timezone
from pathlib import Path

from . import __version__, registry, report
from .executor import Blocked, Executor
from .llm import LLM, LLMConfig
from .planner import plan
from .registry import ToolError
from .scope import Scope, ScopeError, template

DEFAULT_HOME = Path(os.environ.get("BLACKLEG_HOME", Path.home() / ".local" / "share" / "blackleg"))


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(
        prog="blackleg",
        description="Scope-guarded reconnaissance, planned by a local or cloud model.",
    )
    parser.add_argument("--version", action="version", version=f"blackleg {__version__}")
    sub = parser.add_subparsers(dest="command", required=True)

    sub.add_parser("doctor", help="check the environment and the tools on PATH")

    tools_cmd = sub.add_parser("tools", help="list the tool catalogue")
    tools_cmd.add_argument("--risk", choices=["passive", "active", "intrusive"])

    scope_cmd = sub.add_parser("scope", help="create or check a scope file")
    scope_sub = scope_cmd.add_subparsers(dest="scope_command", required=True)
    scope_new = scope_sub.add_parser("new", help="write a blank scope file")
    scope_new.add_argument("path", nargs="?", default="scope.json")
    scope_check = scope_sub.add_parser("check", help="validate a scope file")
    scope_check.add_argument("path")

    ask = sub.add_parser("ask", help="plan work for an objective and optionally run it")
    ask.add_argument("objective")
    ask.add_argument("--scope", required=True, help="path to the scope file")
    ask.add_argument("--target", help="target to use; defaults to the first in scope")
    ask.add_argument("--execute", action="store_true", help="actually run the steps")
    ask.add_argument("--allow-intrusive", action="store_true", help="permit intrusive tools")
    ask.add_argument("--no-ai", action="store_true", help="skip the model and use a playbook")
    ask.add_argument("--yes", action="store_true", help="do not ask for confirmation")
    ask.add_argument("--json", action="store_true", help="print the plan as JSON")

    args = parser.parse_args(argv)

    if args.command == "doctor":
        return doctor()
    if args.command == "tools":
        return list_tools(args.risk)
    if args.command == "scope":
        return scope_command(args)
    if args.command == "ask":
        return ask_command(args)
    return 2


def doctor() -> int:
    config = LLMConfig.from_env()
    available = [tool for tool in registry.catalogue() if tool.available()]
    missing = [tool for tool in registry.catalogue() if not tool.available()]

    print(f"blackleg {__version__}")
    print(f"python    {platform.python_version()} on {platform.system()}")
    print(f"data      {DEFAULT_HOME}")
    print(f"model     {config.model} at {config.base_url}")
    print(f"tools     {len(available)} of {len(registry.TOOLS)} installed")
    if missing:
        print("missing   " + ", ".join(tool.name for tool in missing))
    print()
    print("On Kali everything is present. Elsewhere: sudo apt install nmap whois dnsutils \\")
    print("  whatweb sslscan nikto gobuster dnsrecon traceroute")
    return 0


def list_tools(risk: str | None) -> int:
    tools = registry.catalogue()
    if risk:
        tools = [tool for tool in tools if tool.risk == risk]
    for tool in tools:
        mark = "ok " if tool.available() else "-- "
        print(f"{mark}{tool.name:<14} {tool.risk:<9} {tool.summary}")
    return 0


def scope_command(args: argparse.Namespace) -> int:
    if args.scope_command == "new":
        path = Path(args.path)
        if path.exists():
            print(f"{path} already exists; not overwriting it", file=sys.stderr)
            return 1
        path.write_text(json.dumps(template(), indent=2) + "\n", encoding="utf-8")
        print(f"wrote {path}")
        print("Edit it before use: name who authorised the work and why.")
        return 0

    try:
        scope = Scope.load(args.path)
    except ScopeError as exc:
        print(f"scope is not usable: {exc}", file=sys.stderr)
        return 1

    print(f"authorised by {scope.authorized_by}")
    print(f"reason        {scope.reason}")
    print(f"targets       {', '.join(scope.targets)}")
    print(f"intrusive     {'allowed' if scope.allow_intrusive else 'not allowed'}")
    return 0


def ask_command(args: argparse.Namespace) -> int:
    try:
        scope = Scope.load(args.scope)
    except ScopeError as exc:
        print(f"scope is not usable: {exc}", file=sys.stderr)
        return 1

    target = (args.target or scope.targets[0]).strip().lower()
    if not scope.permits(target):
        print(f"{target} is not covered by {args.scope}", file=sys.stderr)
        return 1

    allow_intrusive = args.allow_intrusive and scope.allow_intrusive
    if args.allow_intrusive and not scope.allow_intrusive:
        print("the scope file does not allow intrusive tools; ignoring --allow-intrusive", file=sys.stderr)

    llm = None if args.no_ai else LLM(LLMConfig.from_env())
    steps, source = plan(args.objective, target, scope, allow_intrusive, llm)

    if args.json:
        print(
            json.dumps(
                {
                    "objective": args.objective,
                    "planner": source,
                    "target": target,
                    "steps": [{"tool": step.tool, "target": step.target, "why": step.why} for step in steps],
                },
                indent=2,
            )
        )
    else:
        print(f"planner: {source}")
        for index, step in enumerate(steps, start=1):
            print(f"  {index}. {step.tool:<14} {step.target:<28} {step.why}")

    if not args.execute:
        print("\nNothing has run. Add --execute to run these steps.")
        return 0

    if not steps:
        print("no steps to run", file=sys.stderr)
        return 1

    if not args.yes:
        answer = input(f"\nRun {len(steps)} step(s) against {target}? [y/N] ").strip().lower()
        if answer not in {"y", "yes"}:
            print("cancelled")
            return 1

    session = DEFAULT_HOME / "sessions" / datetime.now(timezone.utc).strftime("%Y%m%dT%H%M%SZ")
    session.mkdir(parents=True, exist_ok=True)
    executor = Executor(scope, session, allow_intrusive=allow_intrusive)

    results = []
    blocked: list[tuple[str, str, str]] = []
    for step in steps:
        try:
            result = executor.run(step)
        except Blocked as exc:
            blocked.append((step.tool, step.target, str(exc)))
            print(f"refused {step.tool}: {exc}", file=sys.stderr)
            continue
        except ToolError as exc:
            blocked.append((step.tool, step.target, str(exc)))
            print(f"refused {step.tool}: {exc}", file=sys.stderr)
            continue
        results.append(result)
        print(f"{step.tool:<14} exit {result.returncode:<4} {result.seconds}s")

    markdown = report.render(args.objective, scope, results, blocked, source)
    report_path = session / "report.md"
    report_path.write_text(markdown, encoding="utf-8")

    print(f"\n{len(results)} step(s) ran, {len(blocked)} refused")
    print(f"report  {report_path}")
    print(f"log     {session / 'steps.jsonl'}")
    return 0
