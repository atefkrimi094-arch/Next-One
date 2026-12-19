"""Paths and the optional configuration file.

    ~/.config/blackleg/config.json

Environment variables win over the file, and the file wins over the defaults.
Nothing here is required: without a file BlackLeg talks to Ollama on localhost.

    {
      "provider": "ollama",
      "providers": {
        "ollama": {"base_url": "http://localhost:11434/v1", "model": "llama3.1"},
        "work":   {"base_url": "https://api.example.com/v1", "model": "gpt-4o-mini",
                   "api_key_env": "WORK_API_KEY"}
      },
      "mcp": {"servers": {"files": {"command": ["npx", "-y", "@modelcontextprotocol/server-filesystem", "/tmp"]}}}
    }
"""

from __future__ import annotations

import json
import os
from pathlib import Path

from .llm import LLMConfig


class ConfigError(Exception):
    """The configuration file is unreadable or not shaped like a config."""


DEFAULTS: dict = {
    "provider": "ollama",
    "providers": {
        "ollama": {
            "base_url": "http://localhost:11434/v1",
            "model": "llama3.1",
            "api_key_env": "",
        }
    },
    "mcp": {"servers": {}},
}


def home() -> Path:
    """Where sessions, plugins and MCP configuration live."""
    return Path(os.environ.get("BLACKLEG_HOME", Path.home() / ".local" / "share" / "blackleg"))


def config_path() -> Path:
    return Path(os.environ.get("BLACKLEG_CONFIG", Path.home() / ".config" / "blackleg" / "config.json"))


def load() -> dict:
    data = json.loads(json.dumps(DEFAULTS))
    path = config_path()
    if path.exists():
        try:
            user = json.loads(path.read_text(encoding="utf-8"))
        except (OSError, json.JSONDecodeError) as exc:
            raise ConfigError(f"{path}: {exc}") from exc
        if not isinstance(user, dict):
            raise ConfigError(f"{path}: the top level must be an object")
        merge(data, user)
    return data


def merge(base: dict, extra: dict) -> None:
    for key, value in extra.items():
        if isinstance(value, dict) and isinstance(base.get(key), dict):
            merge(base[key], value)
        else:
            base[key] = value


def save(data: dict) -> Path:
    path = config_path()
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")
    return path


def providers() -> dict[str, dict]:
    return load().get("providers", {})


def llm(provider: str | None = None) -> LLMConfig:
    """Build a client config from the file, then let the environment win."""
    data = load()
    name = provider or data.get("provider", "ollama")
    entry = data.get("providers", {}).get(name)
    if entry is None:
        known = ", ".join(sorted(data.get("providers", {}))) or "none"
        raise ConfigError(f"no provider called {name!r}; configured: {known}")

    api_key = ""
    key_env = entry.get("api_key_env") or ""
    if key_env:
        api_key = os.environ.get(key_env, "")

    return LLMConfig(
        base_url=os.environ.get("BLACKLEG_LLM_BASE_URL", entry.get("base_url", "")),
        model=os.environ.get("BLACKLEG_LLM_MODEL", entry.get("model", "")),
        api_key=os.environ.get("BLACKLEG_LLM_API_KEY", api_key),
        timeout=int(os.environ.get("BLACKLEG_LLM_TIMEOUT", "90")),
    )


def mcp_servers() -> dict[str, dict]:
    servers = load().get("mcp", {}).get("servers", {})
    return servers if isinstance(servers, dict) else {}
