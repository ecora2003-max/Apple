#!/usr/bin/env python3
"""Host-only tests for declaration reporting; no runtime/evidence upgrade."""
import unittest
from check_scenario_declarations import declarations
from test_android_tv import CheckError


class DeclarationTests(unittest.TestCase):
    def test_declared_missing_unmapped_and_duplicate(self):
        report = declarations([{"id": "N07-top"}, {"id": "N07-return"},
                               {"id": "N16"}, {"id": "synthetic-case"}], ["N07", "N08", "N16"])
        self.assertEqual(report["declared"], ["N07", "N16"])
        self.assertEqual(report["missing"], ["N08"])
        self.assertEqual(report["unmapped_cases"], ["synthetic-case"])
        self.assertFalse(report["runtime_checks_performed"])

    def test_unknown_id_rejected(self):
        with self.assertRaises(CheckError):
            declarations([{"id": "N99-fake"}], ["N07", "N08"])


if __name__ == "__main__":
    unittest.main()
