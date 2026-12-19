"""Minimal OpenAI-compatible client.

Works with Ollama (http://localhost:11434/v1), llama.cpp, LM Studio, vLLM or a
hosted provider. Only the chat completions endpoint is used and only the standard
library, so installing BlackLeg never pulls in a vendor SDK.
"""

from __future__ import annotations

import json
import os
import urllib.error
import urllib.request
from dataclasses import dataclass
from typing import Iterator


class LLMError(Exception):
    """The model endpoint was unreachable or answered with something unusable."""


@dataclass
class LLMConfig:
    base_url: str = "http://localhost:11434/v1"
    model: str = "llama3.1"
    api_key: str = ""
    timeout: int = 90

    @classmethod
    def from_env(cls) -> "LLMConfig":
        return cls(
            base_url=os.environ.get("BLACKLEG_LLM_BASE_URL", cls.base_url),
            model=os.environ.get("BLACKLEG_LLM_MODEL", cls.model),
            api_key=os.environ.get("BLACKLEG_LLM_API_KEY", ""),
            timeout=int(os.environ.get("BLACKLEG_LLM_TIMEOUT", "90")),
        )


class LLM:
    def __init__(self, config: LLMConfig | None = None) -> None:
        self.config = config or LLMConfig.from_env()

    def chat(self, messages: list[dict], temperature: float = 0.2) -> str:
        url = self.config.base_url.rstrip("/") + "/chat/completions"
        payload = json.dumps(
            {
                "model": self.config.model,
                "messages": messages,
                "temperature": temperature,
                "stream": False,
            }
        ).encode("utf-8")

        headers = {"Content-Type": "application/json"}
        if self.config.api_key:
            headers["Authorization"] = f"Bearer {self.config.api_key}"

        request = urllib.request.Request(url, data=payload, headers=headers, method="POST")
        try:
            with urllib.request.urlopen(request, timeout=self.config.timeout) as response:
                body = json.load(response)
        except urllib.error.URLError as exc:
            raise LLMError(f"could not reach the model at {self.config.base_url}: {exc.reason}") from exc
        except (json.JSONDecodeError, OSError) as exc:
            raise LLMError(f"the model endpoint did not return usable JSON: {exc}") from exc

        try:
            return body["choices"][0]["message"]["content"]
        except (KeyError, IndexError, TypeError) as exc:
            raise LLMError("unexpected response shape from the model") from exc

    def stream(self, messages: list[dict], temperature: float = 0.2) -> Iterator[str]:
        """Yield text as the endpoint produces it.

        Server-sent events, the shape every OpenAI-compatible endpoint uses for
        stream=true. An endpoint that ignores the flag sends plain JSON, which
        yields nothing; the caller then falls back to chat().
        """
        url = self.config.base_url.rstrip("/") + "/chat/completions"
        payload = json.dumps(
            {
                "model": self.config.model,
                "messages": messages,
                "temperature": temperature,
                "stream": True,
            }
        ).encode("utf-8")

        headers = {"Content-Type": "application/json", "Accept": "text/event-stream"}
        if self.config.api_key:
            headers["Authorization"] = f"Bearer {self.config.api_key}"

        request = urllib.request.Request(url, data=payload, headers=headers, method="POST")
        try:
            response = urllib.request.urlopen(request, timeout=self.config.timeout)
        except urllib.error.URLError as exc:
            raise LLMError(f"could not reach the model at {self.config.base_url}: {exc.reason}") from exc

        with response:
            for raw in response:
                line = raw.decode("utf-8", "replace").strip()
                if not line.startswith("data:"):
                    continue
                data = line[5:].strip()
                if data == "[DONE]":
                    return
                try:
                    chunk = json.loads(data)
                except json.JSONDecodeError:
                    continue
                try:
                    delta = chunk["choices"][0].get("delta", {}).get("content")
                except (KeyError, IndexError, TypeError):
                    continue
                if delta:
                    yield delta

    def models(self) -> list[str]:
        url = self.config.base_url.rstrip("/") + "/models"
        headers = {}
        if self.config.api_key:
            headers["Authorization"] = f"Bearer {self.config.api_key}"

        request = urllib.request.Request(url, headers=headers, method="GET")
        try:
            with urllib.request.urlopen(request, timeout=self.config.timeout) as response:
                body = json.load(response)
        except urllib.error.URLError as exc:
            raise LLMError(f"could not reach the model at {self.config.base_url}: {exc.reason}") from exc
        except (json.JSONDecodeError, OSError) as exc:
            raise LLMError(f"the endpoint did not return usable JSON: {exc}") from exc

        data = body.get("data") if isinstance(body, dict) else None
        if not isinstance(data, list):
            raise LLMError("the endpoint listed no models")
        return [str(item.get("id")) for item in data if isinstance(item, dict) and item.get("id")]
