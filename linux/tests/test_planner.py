import unittest

from blackleg import planner
from blackleg.executor import Step
from blackleg.llm import LLMError
from blackleg.scope import Scope


class FakeLLM:
    def __init__(self, reply):
        self.reply = reply

    def chat(self, messages, temperature=0.2):
        if isinstance(self.reply, Exception):
            raise self.reply
        return self.reply


def scope():
    return Scope.from_dict(
        {"authorized_by": "Test", "reason": "Unit test", "targets": ["example.com"]}
    )


class ParseTest(unittest.TestCase):
    def test_plain_json(self):
        steps = planner.parse('[{"tool": "dig", "target": "example.com", "why": "dns"}]')
        self.assertEqual(steps, [Step(tool="dig", target="example.com", why="dns")])

    def test_json_wrapped_in_prose(self):
        answer = 'Sure, here is the plan:\n[{"tool": "whois", "target": "example.com"}]\nDone.'
        self.assertEqual(planner.parse(answer)[0].tool, "whois")

    def test_junk_raises(self):
        with self.assertRaises(LLMError):
            planner.parse("I cannot help with that.")

    def test_invalid_json_raises(self):
        with self.assertRaises(LLMError):
            planner.parse("[{tool: dig}]")

    def test_incomplete_items_are_dropped(self):
        answer = '[{"tool": "dig"}, {"target": "example.com"}, {"tool": "whois", "target": "example.com"}]'
        self.assertEqual(len(planner.parse(answer)), 1)

    def test_step_count_is_capped(self):
        items = ",".join('{"tool": "dig", "target": "example.com"}' for _ in range(20))
        self.assertEqual(len(planner.parse(f"[{items}]")), planner.MAX_STEPS)


class PlanTest(unittest.TestCase):
    def test_model_plan_is_used(self):
        llm = FakeLLM('[{"tool": "sslscan", "target": "example.com", "why": "tls"}]')
        steps, source = planner.plan("check tls", "example.com", scope(), False, llm)
        self.assertEqual(source, "model")
        self.assertEqual(steps[0].tool, "sslscan")

    def test_fallback_when_model_fails(self):
        steps, source = planner.plan("check tls", "example.com", scope(), False, FakeLLM(LLMError("down")))
        self.assertEqual(source, "playbook")
        self.assertEqual(steps[0].tool, "sslscan")

    def test_fallback_without_model(self):
        steps, source = planner.plan("look at dns", "example.com", scope())
        self.assertEqual(source, "playbook")
        self.assertIn("dig", [step.tool for step in steps])

    def test_playbook_is_deduplicated(self):
        steps, _ = planner.plan("check web headers", "example.com", scope(), True)
        names = [step.tool for step in steps]
        self.assertEqual(len(names), len(set(names)))

    def test_prompt_lists_only_scope_targets(self):
        text = planner.prompt("scan", scope())
        self.assertIn("example.com", text)
        self.assertNotIn("evil.test", text)


if __name__ == "__main__":
    unittest.main()
