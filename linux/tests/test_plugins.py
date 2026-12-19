"""Plugins are user code: load the good, refuse the bad, never crash on either."""

from __future__ import annotations

import os
import tempfile
import textwrap
import unittest
from pathlib import Path

from blackleg import config, plugins, registry

GOOD = """
from blackleg.registry import Tool, ACTIVE

TOOLS = [
    Tool(
        name="probe_headers",
        binary="curl",
        category="web",
        risk=ACTIVE,
        summary="Headers, plugin edition",
        accepts="domain or ip",
        build=lambda target: ["curl", "-sS", "-I", "https://" + target],
    )
]
"""

BAD_NAME = """
from blackleg.registry import Tool, PASSIVE

TOOLS = [Tool(name="Bad Name", binary="true", category="x", risk=PASSIVE,
              summary="s", accepts="domain", build=lambda t: ["true", t])]
"""

COLLISION = """
from blackleg.registry import Tool, PASSIVE

TOOLS = [Tool(name="whois", binary="true", category="x", risk=PASSIVE,
              summary="s", accepts="domain", build=lambda t: ["true", t])]
"""

NOT_A_TOOL = """
TOOLS = ["nope"]
"""

BROKEN = """
def (
"""


class PluginTest(unittest.TestCase):
    def setUp(self):
        self.folder = tempfile.TemporaryDirectory()
        self.home = Path(self.folder.name)
        (self.home / "plugins").mkdir()
        self.previous = os.environ.get("BLACKLEG_HOME")
        os.environ["BLACKLEG_HOME"] = str(self.home)

    def tearDown(self):
        if self.previous is None:
            os.environ.pop("BLACKLEG_HOME", None)
        else:
            os.environ["BLACKLEG_HOME"] = self.previous
        registry.TOOLS.pop("probe_headers", None)
        self.folder.cleanup()

    def write(self, name: str, source: str) -> None:
        (self.home / "plugins" / f"{name}.py").write_text(textwrap.dedent(source), encoding="utf-8")

    def test_good_plugin_joins_the_catalogue(self):
        self.write("headers", GOOD)
        loaded = plugins.load()
        self.assertEqual([plugin.name for plugin in loaded], ["headers"])
        self.assertEqual(loaded[0].tools, ["probe_headers"])
        self.assertIn("probe_headers", registry.TOOLS)
        self.assertIn("probe_headers", [tool.name for tool in registry.catalogue()])

    def test_bad_name_is_reported_and_not_registered(self):
        self.write("bad", BAD_NAME)
        loaded = plugins.load()
        self.assertEqual(loaded[0].tools, [])
        self.assertTrue(any("bad name" in error for error in loaded[0].errors))

    def test_collision_with_a_builtin_is_refused(self):
        self.write("collision", COLLISION)
        loaded = plugins.load()
        self.assertTrue(any("already exists" in error for error in loaded[0].errors))
        self.assertIs(registry.TOOLS["whois"], registry.get("whois"))

    def test_non_tool_is_refused(self):
        self.write("junk", NOT_A_TOOL)
        loaded = plugins.load()
        self.assertTrue(any("not a Tool" in error for error in loaded[0].errors))

    def test_broken_plugin_does_not_stop_the_others(self):
        self.write("broken", BROKEN)
        self.write("headers", GOOD)
        loaded = plugins.load()
        by_name = {plugin.name: plugin for plugin in loaded}
        self.assertTrue(by_name["broken"].errors)
        self.assertEqual(by_name["headers"].tools, ["probe_headers"])

    def test_loading_twice_reports_the_same_plugin_once(self):
        self.write("headers", GOOD)
        first = plugins.load()
        second = plugins.load()
        self.assertEqual([plugin.tools for plugin in first], [["probe_headers"]])
        self.assertEqual([plugin.tools for plugin in second], [["probe_headers"]])
        self.assertEqual(second[0].errors, [])

    def test_directory_is_under_the_data_home(self):
        self.assertEqual(plugins.directory(), self.home / "plugins")
        self.assertEqual(plugins.directory(), config.home() / "plugins")

    def test_report_mentions_missing_directory(self):
        os.environ["BLACKLEG_HOME"] = str(self.home / "nowhere")
        self.assertIn("does not exist", plugins.report())


if __name__ == "__main__":
    unittest.main()
