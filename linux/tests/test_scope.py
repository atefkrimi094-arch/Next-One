import json
import tempfile
import unittest
from pathlib import Path

from blackleg.scope import Scope, ScopeError


def make_scope(**overrides):
    data = {"authorized_by": "Test", "reason": "Unit test", "targets": ["example.com"]}
    data.update(overrides)
    return Scope.from_dict(data)


class ScopeTest(unittest.TestCase):
    def test_exact_host_and_subdomain_are_permitted(self):
        scope = make_scope()
        self.assertTrue(scope.permits("example.com"))
        self.assertTrue(scope.permits("www.example.com"))
        self.assertTrue(scope.permits("Example.COM."))

    def test_unrelated_host_is_rejected(self):
        scope = make_scope()
        self.assertFalse(scope.permits("example.com.evil.test"))
        self.assertFalse(scope.permits("notexample.com"))

    def test_wildcard_entry(self):
        scope = make_scope(targets=["*.example.com"])
        self.assertTrue(scope.permits("api.example.com"))
        self.assertTrue(scope.permits("example.com"))

    def test_ip_and_cidr(self):
        scope = make_scope(targets=["10.0.0.0/24", "2001:db8::/32"])
        self.assertTrue(scope.permits("10.0.0.7"))
        self.assertTrue(scope.permits("2001:db8::5"))
        self.assertFalse(scope.permits("10.0.1.7"))

    def test_ip_target_against_domain_entry_is_rejected(self):
        scope = make_scope()
        self.assertFalse(scope.permits("93.184.216.34"))

    def test_empty_target_is_rejected(self):
        self.assertFalse(make_scope().permits("  "))

    def test_missing_fields(self):
        with self.assertRaises(ScopeError):
            Scope.from_dict({"targets": ["example.com"]})
        with self.assertRaises(ScopeError):
            Scope.from_dict({"authorized_by": "a", "reason": "b", "targets": []})

    def test_invalid_target_entry(self):
        with self.assertRaises(ScopeError):
            make_scope(targets=["not a host!"])

    def test_load_from_file(self):
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / "scope.json"
            path.write_text(json.dumps(make_scope().__dict__ | {"targets": ["example.com"]}))
            scope = Scope.load(path)
            self.assertTrue(scope.permits("example.com"))

    def test_missing_file(self):
        with self.assertRaises(ScopeError):
            Scope.load("/nonexistent/scope.json")

    def test_broken_json(self):
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / "scope.json"
            path.write_text("{not json")
            with self.assertRaises(ScopeError):
                Scope.load(path)


if __name__ == "__main__":
    unittest.main()
