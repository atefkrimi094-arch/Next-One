"""Plans for when no model is configured.

A small deterministic set of sensible sequences, chosen by keyword. They are the
fallback so the tool is useful offline, and the baseline the model has to beat.
"""

from __future__ import annotations

from .executor import Step

FULL = ("whois", "dig", "nmap_top", "curl_headers", "whatweb", "sslscan")

RULES: list[tuple[tuple[str, ...], tuple[str, ...]]] = [
    (("tls", "ssl", "certificate", "cert", "cipher"), ("sslscan", "curl_headers")),
    (("dns", "nameserver", "zone", "subdomain"), ("dig", "host", "dnsrecon")),
    (("web", "http", "site", "website", "header", "tech"), ("curl_headers", "whatweb", "nmap_web")),
    (("port", "service", "scan", "network", "host"), ("nmap_top", "nmap_web")),
    (("whois", "registration", "registrar", "owner"), ("whois", "dig")),
    (("path", "route", "trace", "hop"), ("traceroute", "nmap_top")),
]


def choose(objective: str) -> list[str]:
    text = objective.lower()
    for keywords, tools in RULES:
        if any(word in text for word in keywords):
            return list(tools)
    return list(FULL)


def steps(objective: str, target: str, allow_intrusive: bool = False) -> list[Step]:
    chosen = choose(objective)
    if allow_intrusive and any(word in objective.lower() for word in ("directory", "content", "files")):
        chosen.append("gobuster_dir")

    unique: list[str] = []
    for name in chosen:
        if name not in unique:
            unique.append(name)
    return [Step(tool=name, target=target, why="playbook") for name in unique]
