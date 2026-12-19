"""Command line entry point.

    blackleg guide
    blackleg doctor
    blackleg setup
    blackleg tools
    blackleg scope new scope.json
    blackleg ask "check the TLS setup" --scope scope.json --execute
    blackleg models
    blackleg chat
    blackleg plugins list
    blackleg mcp tools
"""

from __future__ import annotations

import argparse
import json
import platform
import sys
from datetime import datetime, timezone
from pathlib import Path

from . import __version__, chat, config, guide, install, knowledge, mcp, plugins, registry, report
from .executor import Blocked, Executor
from .llm import LLM, LLMError
from .planner import plan
from .registry import ToolError
from .scope import Scope, ScopeError, template


def build_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(
        prog="blackleg",
        description="Scope-guarded reconnaissance, planned by a local or cloud model.",
        epilog="The full manual is inside the program: blackleg guide",
    )
    parser.add_argument("--version", action="version", version=f"blackleg {__version__}")
    sub = parser.add_subparsers(dest="command", required=True)

    sub.add_parser("guide", help="the manual, printed in full")
    sub.add_parser("doctor", help="check the environment and the tools on PATH")

    tools_cmd = sub.add_parser("tools", help="list the tool catalogue")
    tools_cmd.add_argument("--risk", choices=["passive", "active", "intrusive"])

    setup = sub.add_parser(
        "setup",
        help="how to install the tools this needs",
        epilog="Nothing is installed unless you pass --run.",
    )
    setup.add_argument("--script", choices=["bash", "powershell"], help="print an installer for that shell")
    setup.add_argument("--write", metavar="PATH", help="write the installer to a file")
    setup.add_argument("--run", action="store_true", help="run the install commands, one confirmation each")
    setup.add_argument("--yes", action="store_true", help="with --run, do not ask")
    setup.add_argument("--tool", action="append", metavar="NAME", help="limit to one tool; repeatable")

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
    ask.add_argument("--mcp", action="store_true", help="offer MCP tools to the planner as well")
    ask.add_argument("--provider", help="provider from config.json")
    ask.add_argument("--yes", action="store_true", help="do not ask for confirmation")
    ask.add_argument("--json", action="store_true", help="print the plan as JSON")

    plug = sub.add_parser("plugins", help="tools from your own directory")
    plug_sub = plug.add_subparsers(dest="plugins_command", required=True)
    plug_sub.add_parser("list", help="what loaded, and what failed")
    plug_sub.add_parser("dir", help="print the plugin directory")

    mcp_cmd = sub.add_parser("mcp", help="Model Context Protocol servers")
    mcp_sub = mcp_cmd.add_subparsers(dest="mcp_command", required=True)
    mcp_sub.add_parser("servers", help="what is configured")
    mcp_tools = mcp_sub.add_parser("tools", help="every tool the servers offer")
    mcp_tools.add_argument("--server")
    mcp_call = mcp_sub.add_parser("call", help="call one tool against a scope target")
    mcp_call.add_argument("server")
    mcp_call.add_argument("tool")
    mcp_call.add_argument("--scope", required=True)
    mcp_call.add_argument("--target", required=True)

    models = sub.add_parser("models", help="what the endpoint serves")
    models.add_argument("--provider")

    chat_cmd = sub.add_parser("chat", help="talk to the model; nothing here runs")
    chat_cmd.add_argument("--provider")
    chat_cmd.add_argument("--system", help="replace the system prompt")
    chat_cmd.add_argument("--no-stream", action="store_true")

    know = sub.add_parser("knowledge", help="what the output means: the reference data inside the program")
    know.add_argument("topic", nargs="?", help="one topic, for example headers")
    know.add_argument("term", nargs="?", help="narrow a topic to entries matching this text")
    know.add_argument("--find", metavar="TEXT", help="search every topic")
    know.add_argument("--list", metavar="NAME", help="print a list: subdomains, paths or ports")
    know.add_argument("--json", action="store_true", help="machine readable output")

    return parser


def main(argv: list[str] | None = None) -> int:
    args = build_parser().parse_args(argv)

    if args.command == "guide":
        print(guide.text())
        return 0
    if args.command == "setup":
        return setup_command(args)
    if args.command == "knowledge":
        return knowledge_command(args)

    plugins.load()

    if args.command == "doctor":
        return doctor()
    if args.command == "tools":
        return list_tools(args.risk)
    if args.command == "scope":
        return scope_command(args)
    if args.command == "ask":
        return ask_command(args)
    if args.command == "plugins":
        return plugins_command(args)
    if args.command == "mcp":
        return mcp_command(args)
    if args.command == "models":
        return models_command(args)
    if args.command == "chat":
        return chat_command(args)
    return 2


def knowledge_command(args: argparse.Namespace) -> int:
    try:
        return _knowledge(args)
    except LookupError as exc:
        print(f"blackleg: {exc}", file=sys.stderr)
        return 1


def _knowledge(args: argparse.Namespace) -> int:
    if args.list:
        if args.list not in knowledge.lists():
            names = ", ".join(knowledge.lists())
            print(f"no list named {args.list}; available: {names}", file=sys.stderr)
            return 2
        if args.json:
            print(json.dumps({"name": args.list, **knowledge.lists()[args.list]}, indent=2))
        else:
            print("\n".join(knowledge.items(args.list)))
        return 0

    if args.find:
        hits = knowledge.find(args.find, args.topic)
        if args.json:
            print(json.dumps([{"topic": tid, **entry} for tid, entry in hits], indent=2))
            return 0
        if not hits:
            print(f"nothing matches {args.find!r}")
            return 1
        for tid, entry in hits:
            _print_entry(entry, tid)
        return 0

    if args.topic and knowledge.topic(args.topic) is None:
        names = ", ".join(item["id"] for item in knowledge.topics())
        print(f"no topic named {args.topic}; available: {names}", file=sys.stderr)
        return 2

    if not args.topic:
        return _knowledge_topics(args.json)

    item = knowledge.topic(args.topic)
    chosen = item["entries"]
    if args.term:
        chosen = [entry for _, entry in knowledge.find(args.term, item["id"])]
        if not chosen:
            print(f"nothing in {item['id']} matches {args.term!r}")
            return 1
    if args.json:
        print(json.dumps({**item, "entries": chosen}, indent=2))
        return 0
    print(item["title"])
    print(item["summary"])
    print()
    for entry in chosen:
        _print_entry(entry, None)
    return 0


def _print_entry(entry: dict, topic_id: str | None) -> None:
    suffix = f"  [{topic_id}]" if topic_id else ""
    print(f"{entry['term']}{suffix}")
    print(f"  what    {entry['meaning']}")
    print(f"  why     {entry['matters']}")
    print(f"  fix     {entry['defender']}")
    print(f"  source  {entry['source']}")
    print()


def _knowledge_topics(as_json: bool) -> int:
    data = knowledge.base()
    if as_json:
        summary = [
            {key: item[key] for key in ("id", "title", "summary", "tools")} | {"entries": len(item["entries"])}
            for item in knowledge.topics()
        ]
        print(json.dumps({"version": data["version"], "updated": data["updated"], "topics": summary}, indent=2))
        return 0

    total_topics, total_entries = knowledge.count()
    print(f"Reference data {data['version']}, updated {data['updated']}: {total_entries} entries in {total_topics} topics")
    print()
    for item in knowledge.topics():
        tools = ", ".join(item["tools"]) or "the workflow"
        print(f"{item['id']:<12} {item['title']:<32} {len(item['entries']):>2} entries  {tools}")
    print()
    counts = ", ".join(f"{name} ({len(item['items'])})" for name, item in knowledge.lists().items())
    print(f"lists        {counts}")
    print(f"             blackleg knowledge --list subdomains")
    print()
    print("Read one     blackleg knowledge headers")
    print("Search all   blackleg knowledge --find dmarc")
    return 0


def doctor() -> int:
    available = [tool for tool in registry.catalogue() if tool.available()]
    missing = [tool for tool in registry.catalogue() if not tool.available()]
    loaded = plugins.load()
    tool_count = sum(len(plugin.tools) for plugin in loaded)

    print(f"blackleg  {__version__}")
    frozen = " (frozen: carries its own Python)" if getattr(sys, "frozen", False) else ""
    print(f"python    {platform.python_version()} on {platform.system()}{frozen}")
    print(f"data      {config.home()}")
    print(f"plugins   {len(loaded)} file(s), {tool_count} tool(s)   blackleg plugins list")

    try:
        topic_count, entry_count = knowledge.count()
        print(f"reference {entry_count} entries in {topic_count} topics   blackleg knowledge")
    except LookupError:
        print("reference missing: reinstall the package   blackleg knowledge")

    servers = config.mcp_servers()
    print(f"mcp       {len(servers)} server(s)                 blackleg mcp tools")

    path = config.config_path()
    state = "in use" if path.exists() else "not written, defaults in use"
    print(f"config    {path} ({state})")

    try:
        llm_config = config.llm()
        provider = config.load().get("provider", "ollama")
        print(f"provider  {provider}: {llm_config.model} at {llm_config.base_url}")
    except config.ConfigError as exc:
        print(f"provider  unusable: {exc}")

    print(f"tools     {len(available)} of {len(registry.TOOLS)} installed")
    if missing:
        print("missing   " + ", ".join(tool.name for tool in missing))
        print("          blackleg setup prints the command for each")
    return 0


def list_tools(risk: str | None) -> int:
    tools = registry.catalogue()
    if risk:
        tools = [tool for tool in tools if tool.risk == risk]
    for tool in tools:
        mark = "ok " if tool.available() else "-- "
        print(f"{mark}{tool.name:<14} {tool.risk:<9} {tool.summary}")
    gone = [tool.name for tool in tools if not tool.available()]
    if gone:
        print(f"\n{len(gone)} missing: blackleg setup")
    return 0


def setup_command(args: argparse.Namespace) -> int:
    if args.script or args.write:
        shell = args.script or ("powershell" if install.system() == "windows" else "bash")
        text = install.script("windows" if shell == "powershell" else "linux")
        if args.write:
            path = Path(args.write)
            path.write_text(text, encoding="utf-8")
            path.chmod(0o755)
            print(f"wrote {path}")
            print("Read it before running it.")
        else:
            print(text, end="")
        return 0

    if args.run:
        failures = install.run(args.tool, yes=args.yes)
        print()
        if failures:
            print(f"{failures} command(s) failed; blackleg doctor shows what is still missing")
            return 1
        print("done; blackleg doctor shows what is still missing")
        return 0

    rows = install.rows()
    if args.tool:
        rows = [row for row in rows if row[0] in args.tool]
    width = max((len(row[0]) for row in rows), default=8) + 2

    for name, risk, installed, packages in rows:
        state = "installed" if installed else "missing  "
        print(f"{state} {name:<{width}} {risk}")
        if installed:
            continue
        for package in packages:
            if package.command:
                print(f"          $ {package.command}")
            if package.note:
                print(f"            {package.note}")
        url = install.url(name)
        if url:
            print(f"            {url}")

    print()
    print("Nothing above has run.")
    print("  blackleg setup --run          run these commands, one confirmation each")
    print("  blackleg setup --script bash  print an installer to read first")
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


def plugins_command(args: argparse.Namespace) -> int:
    if args.plugins_command == "dir":
        print(plugins.directory())
        return 0
    print(plugins.report())
    return 0


def mcp_command(args: argparse.Namespace) -> int:
    if args.mcp_command == "servers":
        servers = config.mcp_servers()
        if not servers:
            print("no MCP servers configured; see `blackleg guide`, section MCP SERVERS")
            return 0
        for name, entry in servers.items():
            command = " ".join(entry.get("command") or []) or "(no command)"
            print(f"{name:<16} {command}")
        return 0

    if args.mcp_command == "tools":
        found, problems = mcp.collect()
        if args.server:
            found = [tool for tool in found if tool.server == args.server]
        for tool in found:
            mark = f"({tool.argument})" if tool.argument else "(no target argument)"
            print(f"{tool.qualified:<34} {mark:<20} {tool.description[:60]}")
        for problem in problems:
            print(f"! {problem}", file=sys.stderr)
        if not found and not problems:
            print("no servers answered; blackleg mcp servers shows what is configured")
        return 0

    try:
        scope = Scope.load(args.scope)
    except ScopeError as exc:
        print(f"scope is not usable: {exc}", file=sys.stderr)
        return 1
    target = args.target.strip().lower()
    if not scope.permits(target):
        print(f"{target} is not covered by {args.scope}", file=sys.stderr)
        return 1

    try:
        print(mcp.call_target(args.server, args.tool, target))
    except mcp.MCPError as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 1
    return 0


def models_command(args: argparse.Namespace) -> int:
    try:
        for name in LLM(config.llm(args.provider)).models():
            print(name)
    except (config.ConfigError, LLMError) as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 1
    return 0


def chat_command(args: argparse.Namespace) -> int:
    try:
        llm = LLM(config.llm(args.provider))
    except config.ConfigError as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 1
    return chat.repl(
        llm,
        args.provider or "",
        stream=not args.no_stream,
        system=args.system or chat.grounded(),
    )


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

    mcp_tools = None
    if args.mcp:
        mcp_tools, problems = mcp.collect()
        for problem in problems:
            print(f"mcp: {problem}", file=sys.stderr)

    llm = None
    if not args.no_ai:
        try:
            llm = LLM(config.llm(args.provider))
        except config.ConfigError as exc:
            print(f"model: {exc}; using the playbook", file=sys.stderr)

    steps, source = plan(args.objective, target, scope, allow_intrusive, llm, mcp_tools)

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
        print("For education only; the creator is not responsible for how this is used.")
        return 0

    if not steps:
        print("no steps to run", file=sys.stderr)
        return 1

    if not args.yes:
        answer = input(f"\nRun {len(steps)} step(s) against {target}? [y/N] ").strip().lower()
        if answer not in {"y", "yes"}:
            print("cancelled")
            return 1

    session = config.home() / "sessions" / datetime.now(timezone.utc).strftime("%Y%m%dT%H%M%SZ")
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
