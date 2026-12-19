"""Model Context Protocol client over stdio.

Servers are declared in config.json:

    {"mcp": {"servers": {"files": {"command": ["npx", "-y", "@modelcontextprotocol/server-filesystem", "/tmp"]}}}}

Only the three calls BlackLeg needs are implemented: initialize, tools/list and
tools/call. Messages are newline-delimited JSON, the framing the specification
uses for the stdio transport.

An MCP tool is offered to the planner only when its input schema names a
property BlackLeg can fill from the scope: target, host, domain, url or query.
Everything else is listed but never proposed, because a step has to carry one
target and nothing else.
"""

from __future__ import annotations

import json
import os
import queue
import subprocess
import threading
import time
from dataclasses import dataclass

from . import __version__, config

PROTOCOL = "2024-11-05"
TARGET_KEYS = ("target", "host", "domain", "url", "query")


class MCPError(Exception):
    """A server could not be started, or answered with an error."""


@dataclass(frozen=True)
class ToolInfo:
    server: str
    name: str
    description: str
    argument: str | None

    @property
    def qualified(self) -> str:
        return f"mcp:{self.server}:{self.name}"


def servers() -> dict[str, dict]:
    return config.mcp_servers()


def argument_key(schema: dict | None) -> str | None:
    properties = (schema or {}).get("properties") or {}
    for key in TARGET_KEYS:
        if key in properties:
            return key
    return None


class Client:
    def __init__(self, name: str, server: dict, timeout: int = 30) -> None:
        self.name = name
        self.server = server
        self.timeout = timeout
        self._id = 0
        self._queue: queue.Queue = queue.Queue()
        self._proc: subprocess.Popen | None = None

    def __enter__(self) -> "Client":
        self.start()
        return self

    def __exit__(self, *exc: object) -> None:
        self.close()

    def start(self) -> None:
        command = self.server.get("command")
        if not command:
            raise MCPError(f"{self.name}: no command in the configuration")
        env = {**os.environ, **(self.server.get("env") or {})}
        try:
            self._proc = subprocess.Popen(
                command,
                stdin=subprocess.PIPE,
                stdout=subprocess.PIPE,
                stderr=subprocess.DEVNULL,
                text=True,
                bufsize=1,
                env=env,
            )
        except OSError as exc:
            raise MCPError(f"{self.name}: could not start {command[0]}: {exc}") from exc
        threading.Thread(target=self._pump, daemon=True).start()
        self.request(
            "initialize",
            {
                "protocolVersion": PROTOCOL,
                "capabilities": {},
                "clientInfo": {"name": "blackleg", "version": __version__},
            },
        )
        self.notify("notifications/initialized")

    def _pump(self) -> None:
        stream = self._proc.stdout if self._proc else None
        if stream is None:
            return
        for line in stream:
            line = line.strip()
            if not line:
                continue
            try:
                self._queue.put(json.loads(line))
            except json.JSONDecodeError:
                continue

    def _write(self, message: dict) -> None:
        if self._proc is None or self._proc.stdin is None:
            raise MCPError(f"{self.name}: not started")
        self._proc.stdin.write(json.dumps(message) + "\n")
        self._proc.stdin.flush()

    def notify(self, method: str, params: dict | None = None) -> None:
        self._write({"jsonrpc": "2.0", "method": method, "params": params or {}})

    def request(self, method: str, params: dict | None = None, timeout: int | None = None) -> dict:
        self._id += 1
        wanted = self._id
        self._write({"jsonrpc": "2.0", "id": wanted, "method": method, "params": params or {}})

        deadline = time.monotonic() + (timeout or self.timeout)
        while True:
            remaining = deadline - time.monotonic()
            if remaining <= 0:
                raise MCPError(f"{self.name}: no reply to {method} within {timeout or self.timeout}s")
            try:
                message = self._queue.get(timeout=remaining)
            except queue.Empty:
                raise MCPError(f"{self.name}: no reply to {method} within {timeout or self.timeout}s") from None
            if message.get("id") != wanted:
                continue
            if "error" in message:
                error = message["error"] or {}
                raise MCPError(f"{self.name}: {error.get('message', 'request failed')}")
            return message.get("result") or {}

    def tools(self) -> list[dict]:
        return self.request("tools/list").get("tools", [])

    def call(self, tool: str, arguments: dict) -> str:
        result = self.request("tools/call", {"name": tool, "arguments": arguments}, timeout=self.timeout * 4)
        text = _flatten(result)
        if result.get("isError"):
            raise MCPError(f"{self.name}/{tool}: {text}")
        return text

    def close(self) -> None:
        if self._proc is None:
            return
        try:
            if self._proc.stdin:
                self._proc.stdin.close()
            self._proc.wait(timeout=5)
        except (OSError, subprocess.TimeoutExpired):
            self._proc.kill()
        finally:
            if self._proc.stdout:
                self._proc.stdout.close()
            self._proc = None


def _flatten(result: dict) -> str:
    parts = []
    for item in result.get("content") or []:
        if isinstance(item, dict) and item.get("type") == "text":
            parts.append(str(item.get("text", "")))
        elif isinstance(item, dict):
            parts.append(json.dumps(item))
    return "\n".join(parts).strip()


def collect(timeout: int = 20) -> tuple[list[ToolInfo], list[str]]:
    """Every tool every configured server offers, plus the servers that failed."""
    found: list[ToolInfo] = []
    problems: list[str] = []
    for name, server in servers().items():
        try:
            with Client(name, server, timeout=timeout) as client:
                for tool in client.tools():
                    schema = tool.get("inputSchema") or {}
                    found.append(
                        ToolInfo(
                            server=name,
                            name=str(tool.get("name", "")),
                            description=str(tool.get("description", "")).strip(),
                            argument=argument_key(schema),
                        )
                    )
        except MCPError as exc:
            problems.append(str(exc))
    return found, problems


def call_target(server: str, tool: str, target: str, timeout: int = 30) -> str:
    """Call a tool with the scope target in whichever property it names."""
    entry = servers().get(server)
    if entry is None:
        raise MCPError(f"no MCP server called {server!r}")

    with Client(server, entry, timeout=timeout) as client:
        for item in client.tools():
            if item.get("name") != tool:
                continue
            key = argument_key(item.get("inputSchema"))
            if key is None:
                raise MCPError(f"{server}/{tool} takes no target")
            return client.call(tool, {key: target})
    raise MCPError(f"{server} has no tool called {tool!r}")
