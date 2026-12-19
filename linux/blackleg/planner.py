"""Turns an objective into steps.

The model is a planner, not a shell: it may only choose a tool name, a target
from the scope, and a sentence of reasoning. Anything else is discarded before a
process is built, and the executor re-checks every step anyway.
"""

from __future__ import annotations

import json
import re

from . import playbooks, registry
from . import knowledge
from .executor import Step
from .llm import LLM, LLMError
from .scope import Scope

SYSTEM = """You plan reconnaissance work for a security engineer who holds written
authorisation for the targets listed in the request.

Rules:
- Only use tools from the catalogue. Never invent a tool, a flag or an option.
- Only use targets from the allowed list, written exactly as they appear.
- Answer with JSON only: a list of objects with the keys "tool", "target" and "why".
- Use at most six steps. Put cheap, passive checks before active ones.
- MCP tools are named mcp:<server>:<tool>; use them only when they are listed.
"""

MAX_STEPS = 6


def _catalogue_text() -> str:
    return "\n".join(
        f"- {tool.name} ({tool.risk}, accepts {tool.accepts}): {tool.summary}"
        for tool in registry.catalogue()
    )


def _mcp_text(mcp_tools: list) -> str:
    lines = []
    for tool in mcp_tools:
        if tool.argument is None:
            continue
        lines.append(f"- {tool.qualified} (active, the target goes in \"{tool.argument}\"): {tool.description}")
    return "\n".join(lines)


def prompt(objective: str, scope: Scope, allow_intrusive: bool = False, mcp_tools: list | None = None) -> str:
    risk = "passive, active and intrusive" if allow_intrusive else "passive and active only"
    text = (
        f"Objective: {objective}\n"
        f"Allowed targets: {', '.join(scope.targets)}\n"
        f"Allowed risk: {risk}\n\n"
        f"Catalogue:\n{_catalogue_text()}"
    )
    extra = _mcp_text(mcp_tools or [])
    if extra:
        text += f"\n\nMCP tools (name them exactly):\n{extra}"
    try:
        text += "\n\n" + knowledge.brief_for([tool.name for tool in registry.catalogue()])
    except LookupError:
        pass
    return text


def parse(text: str) -> list[Step]:
    """Pull the first JSON list out of a model answer and keep usable steps."""
    match = re.search(r"\[.*\]", text, re.DOTALL)
    if not match:
        raise LLMError("the model returned no JSON list")
    try:
        data = json.loads(match.group(0))
    except json.JSONDecodeError as exc:
        raise LLMError(f"the model returned invalid JSON: {exc}") from exc
    if not isinstance(data, list):
        raise LLMError("the model returned JSON that is not a list")

    steps: list[Step] = []
    for item in data:
        if not isinstance(item, dict):
            continue
        tool = str(item.get("tool", "")).strip()
        target = str(item.get("target", "")).strip()
        why = str(item.get("why", "")).strip()[:200]
        if tool and target:
            steps.append(Step(tool=tool, target=target, why=why))
    return steps[:MAX_STEPS]


def plan(
    objective: str,
    target: str,
    scope: Scope,
    allow_intrusive: bool = False,
    llm: LLM | None = None,
    mcp_tools: list | None = None,
) -> tuple[list[Step], str]:
    """Return the steps and where they came from: "model" or "playbook"."""
    if llm is not None:
        try:
            answer = llm.chat(
                [
                    {"role": "system", "content": SYSTEM},
                    {"role": "user", "content": prompt(objective, scope, allow_intrusive, mcp_tools)},
                ]
            )
            steps = parse(answer)
            if steps:
                return steps, "model"
        except LLMError:
            pass

    return playbooks.steps(objective, target, allow_intrusive), "playbook"
