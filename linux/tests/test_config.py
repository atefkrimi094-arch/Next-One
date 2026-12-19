"""Configuration file, environment precedence, and provider selection."""

from __future__ import annotations

import json
import os
import tempfile
import unittest
from pathlib import Path

from blackleg import config


class ConfigTest(unittest.TestCase):
    def setUp(self):
        self.folder = tempfile.TemporaryDirectory()
        self.path = Path(self.folder.name) / "config.json"
        self.saved = {key: os.environ.get(key) for key in
                      ("BLACKLEG_CONFIG", "BLACKLEG_LLM_BASE_URL", "BLACKLEG_LLM_MODEL",
                       "BLACKLEG_LLM_API_KEY", "WORK_KEY")}
        for key in self.saved:
            os.environ.pop(key, None)
        os.environ["BLACKLEG_CONFIG"] = str(self.path)

    def tearDown(self):
        for key, value in self.saved.items():
            if value is None:
                os.environ.pop(key, None)
            else:
                os.environ[key] = value
        self.folder.cleanup()

    def write(self, data: dict) -> None:
        self.path.write_text(json.dumps(data), encoding="utf-8")

    def test_defaults_without_a_file(self):
        self.assertEqual(config.load()["provider"], "ollama")
        self.assertEqual(config.llm().model, "llama3.1")
        self.assertEqual(config.llm().base_url, "http://localhost:11434/v1")

    def test_file_overrides_defaults(self):
        self.write({"providers": {"ollama": {"model": "qwen2.5"}}})
        self.assertEqual(config.llm().model, "qwen2.5")

    def test_environment_beats_the_file(self):
        self.write({"providers": {"ollama": {"model": "qwen2.5"}}})
        os.environ["BLACKLEG_LLM_MODEL"] = "from-env"
        self.assertEqual(config.llm().model, "from-env")

    def test_second_provider_is_selectable(self):
        self.write({"providers": {"work": {"base_url": "https://api.example.com/v1", "model": "gpt-4o-mini"}}})
        chosen = config.llm("work")
        self.assertEqual(chosen.base_url, "https://api.example.com/v1")
        self.assertEqual(chosen.model, "gpt-4o-mini")

    def test_api_key_is_read_from_the_named_variable(self):
        self.write({"providers": {"work": {"base_url": "https://x/v1", "model": "m", "api_key_env": "WORK_KEY"}}})
        os.environ["WORK_KEY"] = "secret-value"
        self.assertEqual(config.llm("work").api_key, "secret-value")

    def test_unknown_provider_names_the_known_ones(self):
        with self.assertRaises(config.ConfigError) as raised:
            config.llm("missing")
        self.assertIn("ollama", str(raised.exception))

    def test_broken_file_is_reported(self):
        self.path.write_text("{not json", encoding="utf-8")
        with self.assertRaises(config.ConfigError):
            config.load()

    def test_mcp_servers_round_trip(self):
        self.write({"mcp": {"servers": {"files": {"command": ["npx", "x"]}}}})
        self.assertEqual(config.mcp_servers(), {"files": {"command": ["npx", "x"]}})

    def test_save_writes_what_load_reads(self):
        data = config.load()
        data["providers"]["ollama"]["model"] = "saved"
        config.save(data)
        self.assertEqual(config.load()["providers"]["ollama"]["model"], "saved")


if __name__ == "__main__":
    unittest.main()
