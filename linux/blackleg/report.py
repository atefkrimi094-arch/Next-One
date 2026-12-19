"""Markdown report for a finished session.

The report is the deliverable an engineer hands to a client, so it records the
authorisation, every command exactly as it ran, and every refusal.
"""

from __future__ import annotations

from datetime import datetime, timezone

from . import knowledge
from .executor import Result
from .scope import Scope

MAX_OUTPUT_LINES = 60


def _fence(text: str, limit: int = MAX_OUTPUT_LINES) -> str:
    lines = [line.rstrip() for line in text.strip().splitlines() if line.strip()]
    if not lines:
        return "_no output_"
    if len(lines) > limit:
        lines = lines[:limit] + [f"... {len(lines) - limit} more lines in steps.jsonl"]
    return "```\n" + "\n".join(lines) + "\n```"


def _headers_seen(results: list[Result]) -> set[str]:
    seen = set()
    for result in results:
        if result.step.tool != "curl_headers":
            continue
        for line in (result.stdout or "").splitlines():
            name, colon, _ = line.partition(":")
            if colon and name.strip() and " " not in name.strip():
                seen.add(name.strip().lower())
    return seen


def _header_table(results: list[Result]) -> list[str]:
    seen = _headers_seen(results)
    if not seen:
        return []
    try:
        rows = [(entry, entry["term"].lower() in seen) for entry in knowledge.recommended()]
    except LookupError:
        return []
    if not rows:
        return []
    parts = [
        "## What the headers mean",
        "",
        "From the reference data inside BlackLeg. A missing header is a question, not a verdict.",
        "",
        "| Header | State | Why it matters |",
        "| --- | --- | --- |",
    ]
    parts += [
        f"| {entry['term']} | {'present' if present else 'missing'} | {entry['matters']} |"
        for entry, present in rows
    ]
    parts.append("")
    return parts


def render(
    objective: str,
    scope: Scope,
    results: list[Result],
    blocked: list[tuple[str, str, str]],
    source: str,
) -> str:
    now = datetime.now(timezone.utc).strftime("%Y-%m-%d %H:%M UTC")
    parts = [
        "# BlackLeg session",
        "",
        f"- Objective: {objective}",
        f"- Planner: {source}",
        f"- Finished: {now}",
        f"- Authorised by: {scope.authorized_by}",
        f"- Reason: {scope.reason}",
        f"- Targets: {', '.join(scope.targets)}",
        f"- Intrusive tools allowed: {'yes' if scope.allow_intrusive else 'no'}",
        "",
    ]

    if blocked:
        parts += ["## Refused before running", "", "| Tool | Target | Why |", "| --- | --- | --- |"]
        parts += [f"| {tool} | {target} | {reason} |" for tool, target, reason in blocked]
        parts.append("")

    for index, result in enumerate(results, start=1):
        parts += [
            f"## {index}. {result.step.tool} on {result.step.target}",
            "",
            f"`{' '.join(result.argv)}`",
            "",
            f"Exit code {result.returncode} in {result.seconds}s"
            + (f" - {result.step.why}" if result.step.why else ""),
            "",
            _fence(result.stdout or result.stderr),
            "",
        ]

    if not results:
        parts += ["## Nothing ran", "", "No step passed the guard rails.", ""]

    parts += _header_table(results)

    parts += [
        "---",
        "",
        "For education only. The creator of BlackLeg is not responsible for anything done with it.",
        "",
    ]
    return "\n".join(parts)
