"""Synthetic regressions for ordered Lyrics Share contract fingerprints. No private input."""
import unittest

from verify_lyrics_share_line_contract import ORIGINAL_OBSERVER, WINDOW_HOOK, fingerprint, original_picker, verify_methods


class LyricsShareLineContractTest(unittest.TestCase):
    def setUp(self):
        self.key = ("Example", "bind", "()V")
        self.code = [(0, "prepare"), (1, "original-binding"), (2, "publish-holder"), (3, "callback")]
        self.contract = {self.key: (1, 4, fingerprint(self.code, 1, 4))}

    def verify(self, code):
        verify_methods({self.key: ([], code)}, self.contract)

    def test_reviewed_range_survives_unrelated_change(self):
        self.verify([(0, "different prelude"), *self.code[1:], (4, "new tail")])

    def test_reversed_publication_and_callback_is_rejected(self):
        with self.assertRaisesRegex(ValueError, "contract changed"):
            self.verify([*self.code[:2], (2, "callback"), (3, "publish-holder")])

    def test_changed_listener_missing_or_shifted_instruction_is_rejected(self):
        for code in ([self.code[0], (1, "different-listener"), *self.code[2:]],
                     self.code[:2] + self.code[3:], [(pc + 1, op) for pc, op in self.code]):
            with self.subTest(code=code), self.assertRaisesRegex(ValueError, "contract changed"):
                self.verify(code)


    def test_only_exact_w18_window_hook_and_relocated_crossing_branch_normalize(self):
        original = [(0x171, "if-eqz v2, 0268 // +00f7"), (0x244, ORIGINAL_OBSERVER), (0x268, "return-void")]
        patched = [(0x171, "if-eqz v2, 026b // +00fa"), (0x244, WINDOW_HOOK),
                   (0x247, ORIGINAL_OBSERVER), (0x26b, "return-void")]
        self.assertEqual(original_picker(original), original_picker(patched))
        with self.assertRaisesRegex(ValueError, "Unexpected Lyrics Share"):
            original_picker([patched[0], (0x244, "another hook"), *patched[2:]])
        with self.assertRaisesRegex(ValueError, "branch targets"):
            original_picker([(0x171, "if-eqz v2, 0245 // +00d4"), *patched[1:]])
        wrong_target = [(0x171, "if-eqz v2, 026c // +00fb"), *patched[1:]]
        self.assertNotEqual(original_picker(original), original_picker(wrong_target))


if __name__ == "__main__":
    unittest.main()
