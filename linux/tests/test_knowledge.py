"""The reference data that ships with the program.

The data is only useful if it is complete, if both surfaces carry the same
file, and if the model actually receives it.
"""

from __future__ import annotations

import io
import json
import unittest
from contextlib import redirect_stderr, redirect_stdout
from pathlib import Path

from blackleg import chat, cli, knowledge, planner, registry
from blackleg.scope import Scope

REPO = Path(__file__).resolve().parents[2]
APP_FILE = REPO / "android/app/src/main/assets/knowledge.json"


def run(*argv: str) -> tuple[int, str, str]:
    out, err = io.StringIO(), io.StringIO()
    with redirect_stdout(out), redirect_stderr(err):
        code = cli.main(list(argv))
    return code, out.getvalue(), err.getvalue()


class ShapeTest(unittest.TestCase):
    def test_every_entry_is_complete(self):
        for topic_id, entry in knowledge.entries():
            with self.subTest(topic=topic_id, term=entry["term"]):
                for key in ("term", "meaning", "matters", "defender", "source"):
                    self.assertTrue(entry[key].strip(), f"{topic_id}/{entry['term']} has no {key}")
                self.assertTrue(entry["source"].startswith("https://"))

    def test_terms_are_unique_inside_a_topic(self):
        for topic in knowledge.topics():
            terms = [entry["term"].lower() for entry in topic["entries"]]
            self.assertEqual(len(terms), len(set(terms)), topic["id"])

    def test_every_catalogue_tool_is_explained(self):
        for tool in registry.catalogue():
            with self.subTest(tool=tool.name):
                self.assertTrue(knowledge.for_tool(tool.name), f"no topic covers {tool.name}")

    def test_every_app_lookup_is_explained(self):
        for name in ("dns_lookup", "http_headers", "tls_certificate", "certificate_logs", "email_security", "ip_info"):
            with self.subTest(tool=name):
                self.assertTrue(knowledge.for_tool(name), f"no topic covers the app lookup {name}")

    def test_lists_are_not_empty(self):
        for name in ("subdomains", "paths", "ports"):
            self.assertGreaterEqual(len(knowledge.items(name)), 20, name)

    def test_ports_list_has_no_duplicates(self):
        ports = knowledge.items("ports")
        self.assertEqual(len(ports), len(set(ports)))


class LookupTest(unittest.TestCase):
    def test_find_reaches_the_email_topic(self):
        hits = knowledge.find("dmarc")
        self.assertTrue(any(topic == "email" for topic, _ in hits))

    def test_find_is_case_insensitive(self):
        self.assertEqual(
            [entry["term"] for _, entry in knowledge.find("HSTS")],
            [entry["term"] for _, entry in knowledge.find("hsts")],
        )

    def test_an_unknown_topic_is_none(self):
        self.assertIsNone(knowledge.topic("nonsense"))

    def test_recommended_headers_are_the_ones_a_report_checks(self):
        terms = {entry["term"] for entry in knowledge.recommended()}
        self.assertIn("Content-Security-Policy", terms)
        self.assertIn("Strict-Transport-Security", terms)
        self.assertGreaterEqual(len(terms), 5)


class PromptTest(unittest.TestCase):
    def test_the_brief_stays_within_its_budget(self):
        self.assertLessEqual(len(knowledge.brief()), 2600)
        self.assertLessEqual(len(knowledge.brief_for(["curl_headers", "dig"])), 2500)

    def test_the_brief_names_a_topic_and_an_entry(self):
        text = knowledge.brief()
        self.assertIn("HTTP response headers", text)
        self.assertIn("Content-Security-Policy", text)

    def test_chat_grounds_the_model(self):
        grounded = chat.grounded()
        self.assertTrue(grounded.startswith(chat.SYSTEM))
        self.assertIn("Reference material", grounded)

    def test_the_planner_receives_the_reference_data(self):
        scope = Scope(targets=["example.com"], authorized_by="me", reason="test")
        text = planner.prompt("check the headers", scope)
        self.assertIn("Reference material", text)
        self.assertIn("curl_headers", text)


class CommandTest(unittest.TestCase):
    def test_no_arguments_lists_topics(self):
        code, out, _ = run("knowledge")
        self.assertEqual(code, 0)
        self.assertIn("entries in 10 topics", out)
        self.assertIn("headers", out)

    def test_one_topic_prints_its_entries(self):
        code, out, _ = run("knowledge", "headers", "--json")
        self.assertEqual(code, 0)
        data = json.loads(out)
        self.assertEqual(data["id"], "headers")
        self.assertTrue(data["entries"])

    def test_a_term_narrows_a_topic(self):
        code, out, _ = run("knowledge", "headers", "hsts")
        self.assertEqual(code, 0)
        self.assertIn("Strict-Transport-Security", out)
        self.assertNotIn("X-Frame-Options", out)

    def test_find_searches_every_topic(self):
        code, out, _ = run("knowledge", "--find", "dmarc")
        self.assertEqual(code, 0)
        self.assertIn("DMARC", out)

    def test_a_list_prints_one_item_per_line(self):
        code, out, _ = run("knowledge", "--list", "ports")
        self.assertEqual(code, 0)
        lines = out.strip().splitlines()
        self.assertIn("443", lines)
        self.assertEqual(len(lines), len(knowledge.items("ports")))

    def test_an_unknown_topic_is_refused(self):
        code, _, err = run("knowledge", "nonsense")
        self.assertEqual(code, 2)
        self.assertIn("no topic named nonsense", err)

    def test_an_unknown_list_is_refused(self):
        code, _, err = run("knowledge", "--list", "nonsense")
        self.assertEqual(code, 2)
        self.assertIn("no list named nonsense", err)


class SharedFileTest(unittest.TestCase):
    def test_the_app_carries_the_same_file(self):
        cli_copy = Path(knowledge.__file__).with_name("data") / "knowledge.json"
        self.assertEqual(
            cli_copy.read_bytes(),
            APP_FILE.read_bytes(),
            "run tools/sync-knowledge.py after editing the reference data",
        )
