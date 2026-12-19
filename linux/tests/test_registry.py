import unittest

from blackleg import registry
from blackleg.registry import ToolError


class RegistryTest(unittest.TestCase):
    def test_every_builder_starts_with_its_binary(self):
        for tool in registry.catalogue():
            argv = tool.command("example.com")
            self.assertIsInstance(argv, list)
            self.assertEqual(argv[0], tool.binary)
            self.assertTrue(all(isinstance(part, str) and part for part in argv))

    def test_every_tool_accepts_an_ip(self):
        for tool in registry.catalogue():
            if tool.accepts == "domain":
                continue
            argv = tool.command("192.0.2.10")
            self.assertTrue(any("192.0.2.10" in part for part in argv), tool.name)

    def test_dash_target_is_rejected(self):
        for tool in registry.catalogue():
            with self.assertRaises(ToolError):
                tool.command("-rf")

    def test_shell_metacharacters_are_rejected(self):
        for tool in registry.catalogue():
            for hostile in ("example.com; rm -rf /", "example.com && id", "example.com | sh", "$(id)"):
                with self.assertRaises(ToolError):
                    tool.command(hostile)

    def test_url_is_rejected(self):
        with self.assertRaises(ToolError):
            registry.get("whois").command("https://example.com")

    def test_unknown_tool(self):
        with self.assertRaises(ToolError):
            registry.get("metasploit")

    def test_no_tool_shells_out(self):
        for tool in registry.catalogue():
            argv = tool.command("example.com")
            self.assertNotIn("sh", argv[0])
            self.assertNotIn("bash", argv[0])

    def test_catalogue_is_sorted_by_risk(self):
        risks = [tool.risk for tool in registry.catalogue()]
        self.assertEqual(risks, sorted(risks, key=lambda risk: registry.RISK_ORDER[risk]))


if __name__ == "__main__":
    unittest.main()
