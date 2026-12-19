"""The install table has to cover every tool, or `setup` quietly lies."""

from __future__ import annotations

import unittest

from blackleg import install, registry


class InstallTableTest(unittest.TestCase):
    def test_every_tool_is_covered(self):
        missing = [tool.name for tool in registry.catalogue() if tool.name not in install.INSTALLS]
        self.assertEqual(missing, [], "tools with no install entry")

    def test_every_entry_has_a_linux_route(self):
        for name, entry in install.INSTALLS.items():
            self.assertTrue(entry.linux, f"{name} has no linux package")
            self.assertTrue(entry.url.startswith("https://"), f"{name} has no https url")

    def test_apt_entries_install_a_package(self):
        for name, entry in install.INSTALLS.items():
            for package in entry.linux:
                if package.manager == "apt":
                    self.assertTrue(package.command.startswith("sudo apt install -y "), name)

    def test_windows_routes_exist(self):
        for name, entry in install.INSTALLS.items():
            self.assertTrue(entry.windows, f"{name} has no windows route")


class ScriptTest(unittest.TestCase):
    def test_bash_script_deduplicates_packages(self):
        text = install.script("linux")
        self.assertIn("sudo apt update", text)
        install_line = next(line for line in text.splitlines() if line.startswith("sudo apt install -y"))
        packages = install_line.split()[4:]
        self.assertEqual(len(packages), len(set(packages)))
        self.assertIn("nmap", packages)
        self.assertIn("dnsutils", packages)

    def test_bash_script_is_executable_text(self):
        text = install.script("linux")
        self.assertTrue(text.startswith("#!/usr/bin/env bash"))
        self.assertIn("blackleg doctor", text)

    def test_powershell_script_names_the_winget_package(self):
        text = install.script("windows")
        self.assertIn("winget install --id Insecure.Nmap", text)
        self.assertIn("python -m pip install --user dnsrecon", text)

    def test_windows_script_says_what_it_cannot_install(self):
        text = install.script("windows")
        self.assertIn("no native build", text)


class LookupTest(unittest.TestCase):
    def test_packages_follow_the_platform(self):
        linux = install.packages("nmap_top", "linux")
        windows = install.packages("nmap_top", "windows")
        self.assertEqual(linux[0].manager, "apt")
        self.assertEqual(windows[0].manager, "winget")

    def test_unknown_tool_has_no_packages(self):
        self.assertEqual(install.packages("nope"), ())

    def test_builtin_packages_carry_no_command(self):
        curl = install.packages("curl_headers", "windows")[0]
        self.assertEqual(curl.manager, install.BUILTIN)
        self.assertFalse(curl.is_command)
        self.assertIn("Windows 10", curl.note)


if __name__ == "__main__":
    unittest.main()
