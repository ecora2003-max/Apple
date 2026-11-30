"""Synthetic negative controls for the exact injected register and target contracts."""
import unittest

from verify_compose_owner import normalize
from verify_lyrics_controls_autohide import HOOKS


class LyricsGuards(unittest.TestCase):
    def test_wrong_argument_or_jump_cannot_match_the_approved_block(self):
        for hooks in HOOKS.values():
            pc, (span, block) = next(iter(hooks.items()))
            expected = list(zip((pc, pc + 3, pc + 4), block))
            retained = [(0, "return-void"), (pc + span, "return-void")]
            normalize([retained[0], *expected, retained[1]], hooks)
            for index, replacement in ((0, block[0].replace("{v", "{v1", 1)),
                                       (2, "if-eqz v1, 0000 // -0001")):
                changed = list(expected)
                changed[index] = changed[index][0], replacement
                with self.assertRaises((ValueError, SystemExit, RuntimeError)):
                    normalize([retained[0], *changed, retained[1]], hooks)


if __name__ == "__main__":
    unittest.main()
