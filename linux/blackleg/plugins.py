"""Tools the operator writes themselves.

A plugin is a Python file in the plugin directory that defines TOOLS, a list of
registry.Tool objects. It is imported once at start-up and its tools join the
catalogue, which means they pass through the same scope, risk and availability
checks as the built-in ones.

    from blackleg.registry import Tool, ACTIVE

    TOOLS = [
        Tool(
            name="whois_lite",
            binary="whois",
            category="registration",
            risk=ACTIVE,
            summary="Registration record, trimmed to the registrar",
            accepts="domain",
            build=lambda target: ["whois", target],
        )
    ]

A plugin is code. Only load plugins you have read.
"""

from __future__ import annotations

import importlib.util
import re
from dataclasses import dataclass, field
from pathlib import Path

from . import config, registry

NAME_RE = re.compile(r"^[a-z][a-z0-9_]{1,31}$")


@dataclass
class Plugin:
    name: str
    path: Path
    tools: list[str] = field(default_factory=list)
    errors: list[str] = field(default_factory=list)


def directory() -> Path:
    return config.home() / "plugins"


def validate(tool: object) -> str:
    """Return an empty string when the tool is usable, otherwise the reason."""
    if not isinstance(tool, registry.Tool):
        return f"not a Tool: {type(tool).__name__}"
    if not NAME_RE.match(tool.name):
        return f"bad name {tool.name!r}: lowercase letters, digits and underscore"
    if tool.name in registry.TOOLS:
        return f"{tool.name} already exists in the catalogue"
    if tool.risk not in registry.RISK_ORDER:
        return f"bad risk {tool.risk!r}: passive, active or intrusive"
    if not callable(tool.build):
        return f"{tool.name}: build is not callable"
    return ""


_LOADED: dict[Path, Plugin] = {}


def load() -> list[Plugin]:
    """Import every plugin file and add its tools to the catalogue.

    Loading twice in one process is a no-op, so `doctor`, `tools` and
    `plugins list` can each ask without reporting false collisions.
    """
    found: list[Plugin] = []
    folder = directory()
    if not folder.is_dir():
        return found

    for path in sorted(folder.glob("*.py")):
        if path.name.startswith("_"):
            continue
        if path in _LOADED:
            found.append(_LOADED[path])
            continue

        plugin = Plugin(name=path.stem, path=path)
        found.append(plugin)
        _LOADED[path] = plugin

        module_name = f"blackleg_plugin_{path.stem}"
        spec = importlib.util.spec_from_file_location(module_name, path)
        if spec is None or spec.loader is None:
            plugin.errors.append("not a Python module")
            continue
        module = importlib.util.module_from_spec(spec)
        try:
            spec.loader.exec_module(module)
        except Exception as exc:  # a broken plugin must not stop the tool
            plugin.errors.append(f"{type(exc).__name__}: {exc}")
            continue

        tools = getattr(module, "TOOLS", [])
        if not isinstance(tools, (list, tuple)):
            plugin.errors.append("TOOLS is not a list")
            continue
        for tool in tools:
            reason = validate(tool)
            if reason:
                plugin.errors.append(reason)
                continue
            registry.TOOLS[tool.name] = tool
            plugin.tools.append(tool.name)
    return found


def report() -> str:
    """The text behind `blackleg plugins list`."""
    folder = directory()
    if not folder.is_dir():
        return f"{folder} does not exist; create it and drop a .py file in it"

    plugins = load()
    if not plugins:
        return f"{folder} holds no plugins"

    lines = [str(folder)]
    for plugin in plugins:
        state = f"{len(plugin.tools)} tool(s)" if plugin.tools else "no tools"
        lines.append(f"  {plugin.name:<20} {state}")
        for name in plugin.tools:
            lines.append(f"      + {name}")
        for error in plugin.errors:
            lines.append(f"      ! {error}")
    return "\n".join(lines)
