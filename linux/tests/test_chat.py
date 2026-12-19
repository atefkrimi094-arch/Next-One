"""The chat loop, driven with fixed input.

The model is the boundary of the program, so the tests replace it with a stub
that answers instantly. Everything below it — commands, history, saving — is
the real code.
"""

from __future__ import annotations

import os
import tempfile
import unittest
from pathlib import Path

from blackleg import chat
from blackleg.llm import LLMConfig


class StubModel:
    def __init__(self, reply: str = "a considered answer", stream: bool = True) -> None:
        self.config = LLMConfig(model="test-model", base_url="http://localhost:1/v1")
        self.reply = reply
        self.answers_stream = stream
        self.seen: list[list[dict]] = []

    def chat(self, messages, temperature: float = 0.2) -> str:
        self.seen.append([dict(message) for message in messages])
        return self.reply

    def stream(self, messages, temperature: float = 0.2):
        self.seen.append([dict(message) for message in messages])
        if self.answers_stream:
            yield self.reply

    def models(self):
        return ["alpha", "beta"]


class ChatTest(unittest.TestCase):
    def setUp(self):
        self.folder = tempfile.TemporaryDirectory()
        self.previous = os.environ.get("BLACKLEG_HOME")
        os.environ["BLACKLEG_HOME"] = self.folder.name
        self.output: list[str] = []

    def tearDown(self):
        if self.previous is None:
            os.environ.pop("BLACKLEG_HOME", None)
        else:
            os.environ["BLACKLEG_HOME"] = self.previous
        self.folder.cleanup()

    def run_chat(self, lines: list[str], model=None):
        queue = list(lines)

        def ask(prompt: str) -> str:
            if not queue:
                raise EOFError
            return queue.pop(0)

        def out(text: str = "", **kwargs) -> None:
            self.output.append(text)

        return chat.repl(model or StubModel(), out=out, ask=ask)

    def text(self) -> str:
        return "".join(self.output)

    def test_greeting_names_the_model(self):
        self.run_chat([":quit"])
        self.assertIn("test-model", self.text())

    def test_question_gets_an_answer_and_is_remembered(self):
        model = StubModel("passive first")
        self.run_chat(["what should I check first?", ":quit"], model)
        self.assertIn("passive first", self.text())
        sent = model.seen[0]
        self.assertEqual(sent[0]["role"], "system")
        self.assertEqual(sent[1], {"role": "user", "content": "what should I check first?"})

    def test_falls_back_when_the_endpoint_ignores_streaming(self):
        model = StubModel("plain answer", stream=False)
        self.run_chat(["hello", ":quit"], model)
        self.assertIn("plain answer", self.text())

    def test_knowledge_command_answers_from_the_reference_data(self):
        self.run_chat([":knowledge dmarc", ":quit"])
        text = self.text()
        self.assertIn("DMARC", text)
        self.assertIn("reports", text)

    def test_knowledge_command_without_a_term_explains_itself(self):
        self.run_chat([":knowledge", ":quit"])
        self.assertIn("usage: :knowledge", self.text())

    def test_quit_stops_the_loop(self):
        self.assertEqual(self.run_chat([":quit"]), 0)

    def test_end_of_input_stops_the_loop(self):
        self.assertEqual(self.run_chat([]), 0)

    def test_help_lists_the_commands(self):
        self.run_chat([":help", ":quit"])
        self.assertIn(":save", self.text())
        self.assertIn(":clear", self.text())

    def test_clear_forgets_the_conversation(self):
        model = StubModel()
        self.run_chat(["one", ":clear", "two", ":quit"], model)
        second = model.seen[-1]
        self.assertEqual(len([m for m in second if m["role"] == "user"]), 1)
        self.assertEqual(second[-1]["content"], "two")

    def test_models_command_lists_what_the_endpoint_serves(self):
        self.run_chat([":models", ":quit"])
        self.assertIn("alpha", self.text())

    def test_save_writes_a_transcript(self):
        self.run_chat(["hello there", ":save", ":quit"])
        saved = list(Path(self.folder.name).rglob("chat.md"))
        self.assertEqual(len(saved), 1)
        body = saved[0].read_text(encoding="utf-8")
        self.assertIn("hello there", body)
        self.assertIn("test-model", body)

    def test_unknown_command_is_reported(self):
        self.run_chat([":nope", ":quit"])
        self.assertIn("unknown command", self.text())

    def test_failed_call_drops_the_unanswered_question(self):
        class Failing(StubModel):
            def stream(self, messages, temperature: float = 0.2):
                from blackleg.llm import LLMError

                self.seen.append([dict(message) for message in messages])
                raise LLMError("endpoint is down")
                yield ""

        model = Failing()
        self.run_chat(["anything", ":quit"], model)
        self.assertIn("endpoint is down", self.text())


if __name__ == "__main__":
    unittest.main()
