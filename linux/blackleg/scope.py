"""Authorization and target scoping.

Every action BlackLeg takes must name a target covered by a scope file. The file
is deliberately awkward to fill in: an operator writes down who authorised the
work and why, before any tool runs.
"""

from __future__ import annotations

import ipaddress
import json
import re
from dataclasses import dataclass
from pathlib import Path

HOST_RE = re.compile(r"^[a-z0-9]([a-z0-9._-]*[a-z0-9])?$")


class ScopeError(Exception):
    """A scope file is missing, malformed, or does not cover the target."""


@dataclass(frozen=True)
class Scope:
    authorized_by: str
    reason: str
    targets: tuple[str, ...]
    allow_intrusive: bool = False

    @classmethod
    def from_dict(cls, data: dict) -> "Scope":
        missing = [key for key in ("authorized_by", "reason", "targets") if not data.get(key)]
        if missing:
            raise ScopeError("scope is missing: " + ", ".join(missing))

        targets = tuple(
            str(item).strip().lower().rstrip(".") for item in data["targets"] if str(item).strip()
        )
        if not targets:
            raise ScopeError("scope lists no targets")
        for target in targets:
            _validate(target)

        return cls(
            authorized_by=str(data["authorized_by"]),
            reason=str(data["reason"]),
            targets=targets,
            allow_intrusive=bool(data.get("allow_intrusive", False)),
        )

    @classmethod
    def load(cls, path: str | Path) -> "Scope":
        try:
            raw = Path(path).read_text(encoding="utf-8")
        except FileNotFoundError as exc:
            raise ScopeError(f"no scope file at {path}") from exc
        try:
            data = json.loads(raw)
        except json.JSONDecodeError as exc:
            raise ScopeError(f"scope file is not valid JSON: {exc}") from exc
        if not isinstance(data, dict):
            raise ScopeError("scope file must contain a JSON object")
        return cls.from_dict(data)

    def permits(self, target: str) -> bool:
        candidate = target.strip().lower().rstrip(".")
        if not candidate:
            return False

        address = None
        try:
            address = ipaddress.ip_address(candidate)
        except ValueError:
            pass

        for entry in self.targets:
            if address is not None:
                try:
                    if address in ipaddress.ip_network(entry, strict=False):
                        return True
                except ValueError:
                    if entry == candidate:
                        return True
                continue

            bare = entry[2:] if entry.startswith("*.") else entry
            if candidate == bare or candidate.endswith("." + bare):
                return True

        return False


def _validate(entry: str) -> None:
    bare = entry[2:] if entry.startswith("*.") else entry
    try:
        ipaddress.ip_network(bare, strict=False)
        return
    except ValueError:
        pass
    if not HOST_RE.match(bare):
        raise ScopeError(f"not a host, IP address or network: {entry}")


def template() -> dict:
    """A blank scope file, used by `blackleg scope new`."""
    return {
        "authorized_by": "Your name, or the person who signed off",
        "reason": "What you are testing, under which engagement or ticket",
        "targets": ["example.com"],
        "allow_intrusive": False,
    }
