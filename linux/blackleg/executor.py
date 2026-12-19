"""Runs planned steps, and is the only place that touches a process.

Three checks happen before anything executes: the target is in scope, the risk
tier is allowed, and the binary exists. Failures are logged as refusals rather
than silently skipped, so a report shows what was denied and why.
"""

from __future__ import annotations

import json
import subprocess
import time
from dataclasses import dataclass
from datetime import datetime, timezone
from pathlib import Path

from . import registry
from .scope import Scope


class Blocked(Exception):
    """A step was refused before it could run."""


@dataclass(frozen=True)
class Step:
    tool: str
    target: str
    why: str = ""


@dataclass
class Result:
    step: Step
    argv: list[str]
    returncode: int
    stdout: str
    stderr: str
    seconds: float
    started_at: str


class Executor:
    def __init__(
        self,
        scope: Scope,
        session_dir: Path,
        allow_intrusive: bool = False,
        timeout: int = 300,
    ) -> None:
        self.scope = scope
        self.session_dir = Path(session_dir)
        self.allow_intrusive = allow_intrusive
        self.timeout = timeout
        self.log_path = self.session_dir / "steps.jsonl"

    def prepare(self, step: Step) -> list[str]:
        tool = registry.get(step.tool)
        if not self.scope.permits(step.target):
            raise Blocked(f"{step.target} is not in scope")
        if tool.risk == registry.INTRUSIVE and not (self.scope.allow_intrusive and self.allow_intrusive):
            raise Blocked(f"{tool.name} is intrusive: both the scope file and the run must allow it")
        if not tool.available():
            raise Blocked(f"{tool.binary} is not installed")
        return tool.command(step.target)

    def run(self, step: Step) -> Result:
        argv = self.prepare(step)
        started_at = datetime.now(timezone.utc).isoformat(timespec="seconds")
        clock = time.monotonic()
        try:
            completed = subprocess.run(
                argv,
                capture_output=True,
                text=True,
                timeout=self.timeout,
                check=False,
            )
            returncode, stdout, stderr = completed.returncode, completed.stdout, completed.stderr
        except subprocess.TimeoutExpired as expired:
            returncode = 124
            stdout = _as_text(expired.stdout)
            stderr = f"timed out after {self.timeout}s"

        result = Result(
            step=step,
            argv=argv,
            returncode=returncode,
            stdout=stdout,
            stderr=stderr,
            seconds=round(time.monotonic() - clock, 2),
            started_at=started_at,
        )
        self._log(result)
        return result

    def _log(self, result: Result) -> None:
        self.session_dir.mkdir(parents=True, exist_ok=True)
        record = {
            "started_at": result.started_at,
            "tool": result.step.tool,
            "target": result.step.target,
            "argv": result.argv,
            "returncode": result.returncode,
            "seconds": result.seconds,
            "stdout_tail": result.stdout[-4000:],
            "stderr_tail": result.stderr[-2000:],
        }
        with self.log_path.open("a", encoding="utf-8") as handle:
            handle.write(json.dumps(record) + "\n")


def _as_text(value: str | bytes | None) -> str:
    if value is None:
        return ""
    return value if isinstance(value, str) else value.decode("utf-8", "replace")
