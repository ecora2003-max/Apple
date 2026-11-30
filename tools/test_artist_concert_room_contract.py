#!/usr/bin/env python3
"""Synthetic negative controls for exact concert contract matching."""
import unittest

from verify_artist_concert_room import verify


class ConcertContractTest(unittest.TestCase):
    def setUp(self):
        self.method = ("Ltest/Renderer;", "row", "()V")
        self.pins = {self.method: {2: "invoke-interface {v1, v2}, Ltest/Callback;.invoke:()V",
                                   5: "invoke-static {v3}, Ltest/Modifier;.child:()V"}}

    def verify(self, ops):
        verify({self.method: (None, ops)}, self.pins)

    def test_exact_independent_actions(self):
        self.verify(list(self.pins[self.method].items()))

    def test_wrong_callback_register(self):
        ops = list(self.pins[self.method].items())
        ops[0] = (2, ops[0][1].replace("v2", "v4"))
        with self.assertRaisesRegex(ValueError, "Unexpected concert room instruction"):
            self.verify(ops)

    def test_replaced_child_action(self):
        ops = list(self.pins[self.method].items())
        ops[1] = (5, ops[1][1].replace(".child", ".row"))
        with self.assertRaisesRegex(ValueError, "Unexpected concert room instruction"):
            self.verify(ops)


if __name__ == "__main__":
    unittest.main()
