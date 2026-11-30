"""Synthetic regression for the U23 Radio renderer patch verifier, without a private fixture."""
import unittest
from unittest.mock import patch

import verify_radio_station_media as radio


def handlers(shift):
    result = []
    for begin, end, target in radio.HANDLERS:
        result.extend([f"0x{begin + shift:04x} - 0x{end + shift:04x}", f"<any> -> 0x{target + shift:04x}"])
    return result


class RadioPatchTests(unittest.TestCase):
    def setUp(self):
        self.metadata = ["registers : 65", "ins : 12", "outs : 23", "catches : 2"]
        self.old = sorted({**radio.NATIVE, 0x203: "goto/16 0235 // +0032"}.items())
        self.original_digest = radio.method_sha256(radio.normalize(self.old, {}))
        self.new = [(pc if pc < 0x232 else pc + 8, op.replace("0235 // +0032", "023d // +003a"))
                    for pc, op in self.old]
        self.new += [(0x232 + offset, op) for offset, op in radio.INSERT[0x232][1]]
        self.new.sort()

    def verify(self, new, outside=b"baseline", metadata=None, final_handlers=None):
        with patch.object(radio, "U23_METHOD_SHA256", self.original_digest), \
             patch.object(radio, "dump", side_effect=[
                (b"baseline", {radio.METHOD: (self.metadata, self.old)}),
                (outside, {radio.METHOD: (self.metadata if metadata is None else metadata, new)})]), \
             patch.object(radio, "catch_table", side_effect=[
                 handlers(0), handlers(8) if final_handlers is None else final_handlers]):
            radio.verify(None, None, None)

    def test_single_insertion_only(self):
        self.verify(self.new)

    def test_wrong_callback_composer_click_cast_or_scratch_register(self):
        for old, new in (("v4, v0, v11", "v4, v7, v11"), ("v4, v0, v11", "v4, v0, v3"),
                         ("v4, v25", "v5, v25"), ("v25, LO0/i;", "v24, LO0/i;"),
                         ("v29, v30, v31", "v30, v29, v31"), ("move-result-object v19", "move-result-object v20")):
            with self.subTest(before=old, after=new), self.assertRaises(ValueError):
                self.verify([(pc, op.replace(old, new)) for pc, op in self.new])

    def test_missing_duplicate_branch_or_foreign_method(self):
        bad = [self.old, self.new + [(0x350, "invoke-static {v4, v0, v11}, " + radio.BRIDGE)],
               [(pc, op.replace("023d // +003a", "0234 // +0031")) for pc, op in self.new]]
        for code in bad:
            with self.subTest(code=code), self.assertRaises(ValueError):
                self.verify(code)
        with self.assertRaises(ValueError):
            self.verify(self.new, outside=b"foreign method differs")
        with self.assertRaises(ValueError):
            self.verify(self.new, metadata=self.metadata[:-1])

    def test_changed_baseline_even_when_carried_through_both_sides(self):
        self.old.append((0x350, "return-void"))
        self.new.append((0x358, "return-void"))
        with self.assertRaisesRegex(ValueError, "original Radio station method body"):
            self.verify(self.new)

    def test_catch_count_types_ranges_and_destinations(self):
        for table in (handlers(0), handlers(8)[:-1], [row.replace("<any>", "Ljava/lang/Exception;")
                      for row in handlers(8)], [row.replace("0x02f0", "0x02ee") for row in handlers(8)]):
            with self.subTest(table=table), self.assertRaises(ValueError):
                self.verify(self.new, final_handlers=table)


if __name__ == "__main__":
    unittest.main()
