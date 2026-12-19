"""Reference data that ships with the program.

The catalogue says which tool to run. This module says what the output means,
and the same file is read by the app, so both surfaces explain a finding with
the same words.
"""

from __future__ import annotations

import json
from functools import lru_cache
from importlib import resources

FILE = "data/knowledge.json"


@lru_cache(maxsize=1)
def base() -> dict:
    try:
        text = resources.files(__package__).joinpath(FILE).read_text(encoding="utf-8")
    except (FileNotFoundError, ModuleNotFoundError) as exc:
        raise LookupError(
            "the reference data is missing from this installation; "
            "reinstall the package or run blackleg from a source checkout"
        ) from exc
    return json.loads(text)


def topics() -> list[dict]:
    return base()["topics"]


def topic(topic_id: str) -> dict | None:
    for item in topics():
        if item["id"] == topic_id:
            return item
    return None


def lists() -> dict:
    return base()["lists"]


def items(name: str) -> list[str]:
    return lists().get(name, {}).get("items", [])


def entries(topic_id: str | None = None) -> list[tuple[str, dict]]:
    chosen = [topic(topic_id)] if topic_id else topics()
    found = []
    for item in chosen:
        if item:
            found.extend((item["id"], entry) for entry in item["entries"])
    return found


def recommended() -> list[dict]:
    return [entry for entry in (topic("headers") or {}).get("entries", []) if entry.get("recommended")]


def find(query: str, topic_id: str | None = None) -> list[tuple[str, dict]]:
    needle = query.strip().lower()
    if not needle:
        return []
    return [
        (tid, entry)
        for tid, entry in entries(topic_id)
        if needle in entry["term"].lower()
        or needle in entry["meaning"].lower()
        or needle in entry["matters"].lower()
    ]


def for_tool(tool: str) -> list[dict]:
    return [item for item in topics() if tool in item.get("tools", [])]


def _line(entry: dict, full: bool) -> str:
    line = f"- {entry['term']}: {entry['meaning']}"
    if full:
        line += f" Why it matters: {entry['matters']}"
    return line


def brief(limit: int = 2600, full: bool = False, per_topic: int = 3) -> str:
    """Compact reference text for a system prompt, trimmed to limit characters.

    Every topic is named, then a few entries from each, so a small model sees
    the whole vocabulary instead of only the first topic in the file.
    """
    lines = ["Reference material, authoritative for this program:"]
    size = len(lines[0])
    for item in topics():
        head = f"\n{item['title']} - {item['summary']}"
        if size + len(head) > limit:
            return "\n".join(lines)
        lines.append(head)
        size += len(head) + 1
    for item in topics():
        for entry in item["entries"][:per_topic]:
            line = _line(entry, full)
            if size + len(line) > limit:
                return "\n".join(lines)
            lines.append(line)
            size += len(line) + 1
    return "\n".join(lines)


def brief_for(tools: list[str], limit: int = 2500) -> str:
    """Full entries for the topics behind these tools, trimmed to limit characters."""
    seen: set[str] = set()
    lines = ["Reference material for the tools below, authoritative for this program:"]
    for tool in tools:
        for item in for_tool(tool):
            if item["id"] in seen:
                continue
            seen.add(item["id"])
            lines.append(f"\n{item['title']} - {item['summary']}")
            for entry in item["entries"]:
                line = _line(entry, full=True)
                if sum(len(part) + 1 for part in lines) + len(line) > limit:
                    lines.append("- ...")
                    return "\n".join(lines)
                lines.append(line)
    return "\n".join(lines)


def count() -> tuple[int, int]:
    return len(topics()), sum(len(item["entries"]) for item in topics())
