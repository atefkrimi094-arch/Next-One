"""The MCP client, against a real server process over pipes.

The server below is a small, honest implementation of the three calls BlackLeg
makes. Nothing is mocked: the client starts a process, writes JSON-RPC to its
stdin and reads the replies from its stdout.
"""

from __future__ import annotations

import json
import os
import sys
import tempfile
import textwrap
import unittest
from pathlib import Path

from blackleg import mcp
from blackleg.executor import Blocked, Executor, Step
from blackleg.scope import Scope

SERVER = '''
import json
import sys

TOOLS = [
    {
        "name": "echo_target",
        "description": "Echo the target back",
        "inputSchema": {
            "type": "object",
            "properties": {"target": {"type": "string"}},
            "required": ["target"],
        },
    },
    {
        "name": "read_file",
        "description": "Read a file; takes no target",
        "inputSchema": {"type": "object", "properties": {"path": {"type": "string"}}},
    },
]

for line in sys.stdin:
    line = line.strip()
    if not line:
        continue
    message = json.loads(line)
    if "id" not in message:
        continue
    method = message.get("method")
    if method == "initialize":
        result = {"protocolVersion": "2024-11-05", "capabilities": {},
                  "serverInfo": {"name": "fake", "version": "1"}}
    elif method == "tools/list":
        result = {"tools": TOOLS}
    elif method == "tools/call":
        arguments = message["params"]["arguments"]
        if message["params"]["name"] == "boom":
            print(json.dumps({"jsonrpc": "2.0", "id": message["id"],
                              "result": {"isError": True,
                                         "content": [{"type": "text", "text": "no"}]}}), flush=True)
            continue
        result = {"content": [{"type": "text", "text": "echo: " + arguments.get("target", "")}]}
    else:
        result = {}
    print(json.dumps({"jsonrpc": "2.0", "id": message["id"], "result": result}), flush=True)
'''


class MCPTest(unittest.TestCase):
    def setUp(self):
        self.folder = tempfile.TemporaryDirectory()
        root = Path(self.folder.name)
        self.script = root / "server.py"
        self.script.write_text(textwrap.dedent(SERVER), encoding="utf-8")

        config = root / "config.json"
        config.write_text(
            json.dumps({"mcp": {"servers": {"fake": {"command": [sys.executable, str(self.script)]}}}}),
            encoding="utf-8",
        )
        self.previous = os.environ.get("BLACKLEG_CONFIG")
        os.environ["BLACKLEG_CONFIG"] = str(config)

    def tearDown(self):
        if self.previous is None:
            os.environ.pop("BLACKLEG_CONFIG", None)
        else:
            os.environ["BLACKLEG_CONFIG"] = self.previous
        self.folder.cleanup()

    def test_servers_come_from_the_config(self):
        self.assertEqual(list(mcp.servers()), ["fake"])

    def test_collect_reads_the_tool_list(self):
        tools, problems = mcp.collect(timeout=20)
        self.assertEqual(problems, [])
        by_name = {tool.name: tool for tool in tools}
        self.assertEqual(set(by_name), {"echo_target", "read_file"})
        self.assertEqual(by_name["echo_target"].argument, "target")
        self.assertEqual(by_name["echo_target"].qualified, "mcp:fake:echo_target")
        self.assertIsNone(by_name["read_file"].argument)

    def test_call_puts_the_target_in_the_named_argument(self):
        self.assertEqual(mcp.call_target("fake", "echo_target", "example.com"), "echo: example.com")

    def test_error_results_raise(self):
        with self.assertRaises(mcp.MCPError):
            mcp.call_target("fake", "boom", "example.com")

    def test_unknown_server_raises(self):
        with self.assertRaises(mcp.MCPError):
            mcp.call_target("nope", "echo_target", "example.com")

    def test_unknown_tool_raises(self):
        with self.assertRaises(mcp.MCPError):
            mcp.call_target("fake", "nope", "example.com")

    def test_tool_without_a_target_argument_is_refused(self):
        with self.assertRaises(mcp.MCPError):
            mcp.call_target("fake", "read_file", "example.com")

    def test_dead_server_is_reported_not_hung(self):
        config = Path(os.environ["BLACKLEG_CONFIG"])
        config.write_text(
            json.dumps({"mcp": {"servers": {"gone": {"command": ["/nonexistent/binary"]}}}}),
            encoding="utf-8",
        )
        tools, problems = mcp.collect(timeout=5)
        self.assertEqual(tools, [])
        self.assertTrue(problems)
        self.assertIn("could not start", problems[0])


class ExecutorTest(unittest.TestCase):
    def setUp(self):
        self.folder = tempfile.TemporaryDirectory()
        root = Path(self.folder.name)
        self.script = root / "server.py"
        self.script.write_text(textwrap.dedent(SERVER), encoding="utf-8")

        config = root / "config.json"
        config.write_text(
            json.dumps({"mcp": {"servers": {"fake": {"command": [sys.executable, str(self.script)]}}}}),
            encoding="utf-8",
        )
        self.previous = os.environ.get("BLACKLEG_CONFIG")
        os.environ["BLACKLEG_CONFIG"] = str(config)

        self.scope = Scope.from_dict(
            {"authorized_by": "lab", "reason": "training", "targets": ["example.com"]}
        )
        self.session = root / "session"

    def tearDown(self):
        if self.previous is None:
            os.environ.pop("BLACKLEG_CONFIG", None)
        else:
            os.environ["BLACKLEG_CONFIG"] = self.previous
        self.folder.cleanup()

    def test_mcp_step_runs_through_the_executor(self):
        result = Executor(self.scope, self.session).run(
            Step(tool="mcp:fake:echo_target", target="example.com")
        )
        self.assertEqual(result.returncode, 0)
        self.assertEqual(result.stdout, "echo: example.com")
        self.assertEqual(result.argv, ["mcp", "fake", "echo_target", "example.com"])
        self.assertTrue((self.session / "steps.jsonl").exists())

    def test_out_of_scope_target_is_blocked_before_the_call(self):
        with self.assertRaises(Blocked):
            Executor(self.scope, self.session).prepare(
                Step(tool="mcp:fake:echo_target", target="elsewhere.test")
            )

    def test_unknown_server_is_blocked(self):
        with self.assertRaises(Blocked):
            Executor(self.scope, self.session).prepare(
                Step(tool="mcp:gone:echo_target", target="example.com")
            )

    def test_malformed_name_is_blocked(self):
        with self.assertRaises(Blocked):
            Executor(self.scope, self.session).prepare(
                Step(tool="mcp:fake", target="example.com")
            )


class ArgumentKeyTest(unittest.TestCase):
    def test_prefers_target_then_host_then_domain(self):
        self.assertEqual(mcp.argument_key({"properties": {"host": {}, "target": {}}}), "target")
        self.assertEqual(mcp.argument_key({"properties": {"host": {}}}), "host")
        self.assertEqual(mcp.argument_key({"properties": {"domain": {}}}), "domain")
        self.assertEqual(mcp.argument_key({"properties": {"url": {}}}), "url")
        self.assertEqual(mcp.argument_key({"properties": {"query": {}}}), "query")

    def test_none_when_nothing_matches(self):
        self.assertIsNone(mcp.argument_key({"properties": {"path": {}}}))
        self.assertIsNone(mcp.argument_key({}))
        self.assertIsNone(mcp.argument_key(None))


if __name__ == "__main__":
    unittest.main()
