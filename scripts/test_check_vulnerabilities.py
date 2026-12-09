import importlib.util
from pathlib import Path
import unittest

spec = importlib.util.spec_from_file_location("scan", Path(__file__).with_name("check-vulnerabilities.py"))
scanner = importlib.util.module_from_spec(spec)
spec.loader.exec_module(scanner)


class SecurityScanTest(unittest.TestCase):
    def test_empty_or_invalid_bom_is_not_a_clean_scan(self):
        for bom in ({}, {"bomFormat": "CycloneDX", "components": []},
                    {"bomFormat": "CycloneDX", "components": [{"type": "library"}]}):
            with self.assertRaises(ValueError):
                scanner.packages(bom)

    def test_partial_response_is_not_a_clean_scan(self):
        with self.assertRaises(ValueError):
            scanner.scan([("org.clojure:clojure", "1.6.0")], lambda _: {"results": []})

    def test_findings_on_later_pages_keep_the_correct_package(self):
        calls = []

        def query(items):
            calls.append(items)
            if len(calls) == 1:
                return {"results": [{}, {"next_page_token": "more"}]}
            return {"results": [{"vulns": [{"id": "GHSA-test"}]}]}

        self.assertEqual([{"package": "group:unsafe", "version": "1", "id": "GHSA-test"}],
                         scanner.scan([("group:safe", "2"), ("group:unsafe", "1")], query))
        self.assertEqual("group:unsafe", calls[1][0]["package"]["name"])

    def test_duplicate_components_are_queried_once(self):
        component = {"type": "library", "group": "g", "name": "a", "version": "1"}
        self.assertEqual([("g:a", "1")], scanner.packages(
            {"bomFormat": "CycloneDX", "components": [component, component]}))


if __name__ == "__main__":
    unittest.main()
