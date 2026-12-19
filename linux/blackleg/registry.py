"""The tool catalogue.

Each entry knows its binary, its risk tier, how to turn a validated target into
an argv list, and what kind of target it accepts. Commands are built as lists,
never as shell strings, so a target can never turn into a second command.
"""

from __future__ import annotations

import ipaddress
import re
import shutil
from dataclasses import dataclass
from typing import Callable

HOST_RE = re.compile(r"^[a-z0-9]([a-z0-9._-]*[a-z0-9])?$")

PASSIVE = "passive"
ACTIVE = "active"
INTRUSIVE = "intrusive"

RISK_ORDER = {PASSIVE: 0, ACTIVE: 1, INTRUSIVE: 2}


class ToolError(Exception):
    """Unknown tool, unusable target, or a tool that is not installed."""


@dataclass(frozen=True)
class Tool:
    name: str
    binary: str
    category: str
    risk: str
    summary: str
    accepts: str
    build: Callable[[str], list[str]]

    def available(self) -> bool:
        return shutil.which(self.binary) is not None

    def command(self, target: str) -> list[str]:
        return self.build(check_target(target))


def check_target(target: str) -> str:
    """Reject anything that is not a plain host name or IP address."""
    value = target.strip().lower().rstrip(".")
    if not value or len(value) > 253:
        raise ToolError(f"not a usable target: {target!r}")
    if value.startswith("-"):
        raise ToolError("a target may not start with a dash")
    try:
        ipaddress.ip_address(value)
        return value
    except ValueError:
        pass
    if not HOST_RE.match(value):
        raise ToolError(f"not a usable target: {target!r}")
    return value


def _url(target: str) -> str:
    return f"https://{target}"


TOOLS: dict[str, Tool] = {}


def _register(tool: Tool) -> Tool:
    TOOLS[tool.name] = tool
    return tool


_register(
    Tool(
        name="whois",
        binary="whois",
        category="registration",
        risk=PASSIVE,
        summary="Registration record for a domain or IP network",
        accepts="domain or ip",
        build=lambda t: ["whois", t],
    )
)

_register(
    Tool(
        name="dig",
        binary="dig",
        category="dns",
        risk=PASSIVE,
        summary="Resolver query in short form",
        accepts="domain or ip",
        build=lambda t: ["dig", "+short", t],
    )
)

_register(
    Tool(
        name="host",
        binary="host",
        category="dns",
        risk=PASSIVE,
        summary="Forward and reverse lookups through the system resolver",
        accepts="domain or ip",
        build=lambda t: ["host", t],
    )
)

_register(
    Tool(
        name="nmap_top",
        binary="nmap",
        category="network",
        risk=ACTIVE,
        summary="TCP connect scan of the 100 most common ports",
        accepts="domain or ip",
        build=lambda t: ["nmap", "-sT", "--top-ports", "100", "-T3", "-Pn", t],
    )
)

_register(
    Tool(
        name="nmap_web",
        binary="nmap",
        category="network",
        risk=ACTIVE,
        summary="TCP connect scan of common web ports with light service detection",
        accepts="domain or ip",
        build=lambda t: [
            "nmap", "-sT", "-sV", "--version-light",
            "-p", "80,443,8000,8080,8443", "-T3", "-Pn", t,
        ],
    )
)

_register(
    Tool(
        name="curl_headers",
        binary="curl",
        category="web",
        risk=ACTIVE,
        summary="Response headers over HTTPS",
        accepts="domain or ip",
        build=lambda t: ["curl", "-sS", "-I", "--max-time", "15", _url(t)],
    )
)

_register(
    Tool(
        name="whatweb",
        binary="whatweb",
        category="web",
        risk=ACTIVE,
        summary="Technology fingerprint of the homepage",
        accepts="domain or ip",
        build=lambda t: ["whatweb", "-q", "--no-errors", "--color=never", _url(t)],
    )
)

_register(
    Tool(
        name="sslscan",
        binary="sslscan",
        category="tls",
        risk=ACTIVE,
        summary="TLS versions, ciphers and certificate details",
        accepts="domain or ip",
        build=lambda t: ["sslscan", "--no-colour", t],
    )
)

_register(
    Tool(
        name="traceroute",
        binary="traceroute",
        category="network",
        risk=ACTIVE,
        summary="Path to the host, numeric only",
        accepts="domain or ip",
        build=lambda t: ["traceroute", "-n", "-m", "20", "-w", "2", t],
    )
)

_register(
    Tool(
        name="dnsrecon",
        binary="dnsrecon",
        category="dns",
        risk=ACTIVE,
        summary="Standard DNS enumeration, no brute force",
        accepts="domain",
        build=lambda t: ["dnsrecon", "-d", t, "-t", "std"],
    )
)

_register(
    Tool(
        name="nikto",
        binary="nikto",
        category="web",
        risk=INTRUSIVE,
        summary="Web server misconfiguration scan, time capped at two minutes",
        accepts="domain or ip",
        build=lambda t: ["nikto", "-host", _url(t), "-nointeractive", "-maxtime", "120s", "-ask", "no"],
    )
)

_register(
    Tool(
        name="gobuster_dir",
        binary="gobuster",
        category="web",
        risk=INTRUSIVE,
        summary="Directory brute force with a small wordlist and ten threads",
        accepts="domain or ip",
        build=lambda t: [
            "gobuster", "dir",
            "-u", _url(t),
            "-w", "/usr/share/wordlists/dirb/common.txt",
            "-t", "10",
            "-q",
            "--timeout", "10s",
        ],
    )
)


def get(name: str) -> Tool:
    try:
        return TOOLS[name]
    except KeyError as exc:
        raise ToolError(f"no such tool: {name}") from exc


def catalogue() -> list[Tool]:
    return sorted(TOOLS.values(), key=lambda tool: (RISK_ORDER[tool.risk], tool.name))


def describe() -> str:
    lines = []
    for tool in catalogue():
        marker = "" if tool.available() else "   (not installed)"
        lines.append(f"{tool.name:<14} {tool.risk:<9} {tool.summary}{marker}")
    return "\n".join(lines)
