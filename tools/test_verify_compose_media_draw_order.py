import unittest
from unittest.mock import patch

from verify_compose_media_draw_order import CALL, DRAW, NATIVE, verify


class DrawContractTest(unittest.TestCase):
    def setUp(self):
        self.meta = ["registers : 11", "ins : 3", "outs : 6"]
        self.before = sorted({**NATIVE, 0xE: "const/4 v3, #int 0", 0xF: "if-ge v3, v0, 0021 // +0012",
                              0x21: "return-void"}.items())
        self.after = [(pc if pc < 14 else pc + 4, op.replace("0021 // +0012", "0025 // +0012"))
                      for pc, op in self.before]
        self.after += [(0xE, "invoke-static {v2, v0, v8}, " + CALL), (0x11, "move-result-object v2")]
        self.after.sort()

    def run_verifier(self, code, outside="stock", meta=None):
        with patch("verify_compose_media_draw_order.dump", side_effect=[
                ("stock", {DRAW: (self.meta, self.before)}), (outside, {DRAW: (meta or self.meta, code)})]):
            verify(None, None, None)

    def test_checked_insertion(self):
        self.run_verifier(self.after)

    def test_missing_duplicate_changed_branch_register_or_foreign_method(self):
        bad = [self.before, self.after + [(0x30, "return-void")],
               [(pc, op.replace("v2, v0, v8", "v2, v0, v7")) for pc, op in self.after],
               [(pc, op.replace("0025 // +0012", "0020 // +000d")) for pc, op in self.after]]
        for code in bad:
            with self.subTest(code=code), self.assertRaises((SystemExit, ValueError, RuntimeError)):
                self.run_verifier(code)
        with self.assertRaises((SystemExit, ValueError, RuntimeError)):
            self.run_verifier(self.after, outside="other")
        with self.assertRaises((SystemExit, ValueError, RuntimeError)):
            self.run_verifier(self.after, meta=["registers : 10"])


if __name__ == "__main__":
    unittest.main()
