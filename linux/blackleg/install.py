"""How to obtain every tool in the catalogue.

BlackLeg never installs anything on its own. `blackleg setup` prints the command
that fits the platform, `--script` writes a reviewable installer, and `--run`
executes it only because the operator asked for that in the same breath.

Package names are the ones the distributions actually ship. Where no Windows
package exists, the entry says so and points at WSL instead of pretending.
"""

from __future__ import annotations

import platform
import shlex
import subprocess
from dataclasses import dataclass

from . import registry

BUILTIN = "builtin"
WSL = "wsl"


@dataclass(frozen=True)
class Package:
    manager: str
    command: str
    note: str = ""

    @property
    def is_command(self) -> bool:
        return bool(self.command)


@dataclass(frozen=True)
class Install:
    url: str
    linux: tuple[Package, ...]
    windows: tuple[Package, ...]


WSL_NOTE = "no native build; install Kali in WSL and run blackleg there"

INSTALLS: dict[str, Install] = {
    "whois": Install(
        url="https://www.kali.org/tools/whois/",
        linux=(Package("apt", "sudo apt install -y whois"),),
        windows=(Package(WSL, "wsl --install -d kali-linux", WSL_NOTE),),
    ),
    "dig": Install(
        url="https://www.kali.org/tools/dnsutils/",
        linux=(Package("apt", "sudo apt install -y dnsutils"),),
        windows=(Package(WSL, "wsl --install -d kali-linux", WSL_NOTE),),
    ),
    "host": Install(
        url="https://www.kali.org/tools/dnsutils/",
        linux=(Package("apt", "sudo apt install -y dnsutils"),),
        windows=(Package(WSL, "wsl --install -d kali-linux", WSL_NOTE),),
    ),
    "nmap_top": Install(
        url="https://nmap.org/download",
        linux=(Package("apt", "sudo apt install -y nmap"),),
        windows=(Package("winget", "winget install --id Insecure.Nmap -e --accept-source-agreements"),),
    ),
    "nmap_web": Install(
        url="https://nmap.org/download",
        linux=(Package("apt", "sudo apt install -y nmap"),),
        windows=(Package("winget", "winget install --id Insecure.Nmap -e --accept-source-agreements"),),
    ),
    "curl_headers": Install(
        url="https://curl.se/download.html",
        linux=(Package("apt", "sudo apt install -y curl"),),
        windows=(Package(BUILTIN, "", "curl.exe ships with Windows 10 1803 and later"),),
    ),
    "whatweb": Install(
        url="https://github.com/urbanadventurer/WhatWeb",
        linux=(Package("apt", "sudo apt install -y whatweb"),),
        windows=(Package(WSL, "wsl --install -d kali-linux", WSL_NOTE),),
    ),
    "sslscan": Install(
        url="https://github.com/rbsec/sslscan",
        linux=(Package("apt", "sudo apt install -y sslscan"),),
        windows=(Package(WSL, "wsl --install -d kali-linux", WSL_NOTE),),
    ),
    "traceroute": Install(
        url="https://www.kali.org/tools/traceroute/",
        linux=(Package("apt", "sudo apt install -y traceroute"),),
        windows=(Package(BUILTIN, "", "tracert.exe is built in; it is not the same binary"),),
    ),
    "dnsrecon": Install(
        url="https://github.com/darkoperator/dnsrecon",
        linux=(Package("apt", "sudo apt install -y dnsrecon"),),
        windows=(Package("pip", "python -m pip install --user dnsrecon"),),
    ),
    "nikto": Install(
        url="https://github.com/sullo/nikto",
        linux=(Package("apt", "sudo apt install -y nikto"),),
        windows=(Package(WSL, "wsl --install -d kali-linux", WSL_NOTE),),
    ),
    "gobuster_dir": Install(
        url="https://github.com/OJ/gobuster",
        linux=(Package("apt", "sudo apt install -y gobuster"),),
        windows=(Package("go", "go install github.com/OJ/gobuster/v3@latest", "needs Go and %USERPROFILE%\\go\\bin on PATH"),),
    ),
}


def system() -> str:
    """'windows' or 'linux'. Everything else is treated as linux."""
    return "windows" if platform.system().lower().startswith("win") else "linux"


def packages(name: str, on: str | None = None) -> tuple[Package, ...]:
    entry = INSTALLS.get(name)
    if entry is None:
        return ()
    return entry.windows if (on or system()) == "windows" else entry.linux


def url(name: str) -> str:
    entry = INSTALLS.get(name)
    return entry.url if entry else ""


def missing() -> list[str]:
    return [tool.name for tool in registry.catalogue() if not tool.available()]


def rows(on: str | None = None) -> list[tuple[str, str, bool, tuple[Package, ...]]]:
    """(tool, risk, installed, packages) for every tool in the catalogue."""
    return [
        (tool.name, tool.risk, tool.available(), packages(tool.name, on))
        for tool in registry.catalogue()
    ]


def script(on: str | None = None) -> str:
    """A reviewable installer for this platform, deduplicated and commented."""
    target = on or system()
    lines: list[str] = []
    if target == "windows":
        lines.append("# BlackLeg: tools the catalogue uses. Read it before running it.")
        lines.append("# Run in PowerShell. Some tools have no native build and are skipped.")
        seen: set[str] = set()
        for name in (row[0] for row in rows("windows")):
            for package in packages(name, "windows"):
                if package.manager in {BUILTIN, WSL}:
                    lines.append(f"# {name}: {package.note}")
                    continue
                if package.command in seen:
                    continue
                seen.add(package.command)
                if package.note:
                    lines.append(f"# {name}: {package.note}")
                lines.append(package.command)
        lines.append("")
        lines.append("# Then check what is left: blackleg doctor")
        return "\n".join(lines) + "\n"

    lines.append("#!/usr/bin/env bash")
    lines.append("# BlackLeg: tools the catalogue uses. Read it before running it.")
    lines.append("set -u")
    apt: list[str] = []
    seen_commands: set[str] = set()
    for name in (row[0] for row in rows("linux")):
        for package in packages(name, "linux"):
            if package.manager == "apt":
                for word in package.command.split()[-1:]:
                    if word not in apt:
                        apt.append(word)
            elif package.command and package.command not in seen_commands:
                seen_commands.add(package.command)
                lines.append(package.command)
    if apt:
        lines.append("sudo apt update")
        lines.append("sudo apt install -y " + " ".join(sorted(apt)))
    lines.append("")
    lines.append("# Then check what is left: blackleg doctor")
    return "\n".join(lines) + "\n"


def run(names: list[str] | None = None, yes: bool = False) -> int:
    """Run the install commands. Returns the number that failed."""
    wanted = names or missing()
    commands: list[str] = []
    for name in wanted:
        for package in packages(name):
            if package.is_command and package.manager != WSL:
                commands.append(package.command)

    seen: set[str] = set()
    failures = 0
    for command in commands:
        if command in seen:
            continue
        seen.add(command)
        if not yes:
            answer = input(f"\n$ {command}\nrun this? [y/N] ").strip().lower()
            if answer not in {"y", "yes"}:
                continue
        argv = shlex.split(command)
        print(f"$ {command}")
        completed = subprocess.run(argv, check=False)
        if completed.returncode != 0:
            failures += 1
            print(f"  failed with exit {completed.returncode}")
    return failures
