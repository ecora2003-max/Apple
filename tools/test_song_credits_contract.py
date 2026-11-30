"""Synthetic controls for short/long callback identity and whole-closure coverage."""

import io
import unittest

from native_renderer_contract import read_contract

OWNER = "Lfixture/CreditRow;"
FUNCTION = "Lfixture/Callback;"
BIND = ("attach", "(" + FUNCTION * 2 + ")V")
HEADING = b"Class #0\n  Class descriptor  : 'Lfixture/CreditRow;'\n"


def method(name, signature, operations):
    size = sum(len(words.split()) for words, _ in operations)
    lines = [f"      name          : '{name}'", f"      type          : '{signature}'",
             f"      insns size    : {size} 16-bit code units"]
    pc = 0
    for words, instruction in operations:
        lines.append(f"{16 + pc * 2:06x}: {words:20} |{pc:04x}: {instruction}")
        pc += len(words.split())
    lines.append("      catches       : (none)")
    return ("\n".join(lines) + "\n").encode()


def code(short_field="short", long_field="long", add_key=False, whole=False):
    register = method(*BIND, [
        ("5b01 0000", f"iput-object v1, v0, {OWNER}.{short_field}:{FUNCTION} // field@0000"),
        ("5b02 0001", f"iput-object v2, v0, {OWNER}.{long_field}:{FUNCTION} // field@0001"),
        ("0e00", "return-void"),
    ])
    key = method("onKeyDown", "()V", [("0e00", "return-void")]) if add_key else b""
    return read_contract(io.BytesIO(HEADING + register + key), io.BytesIO(), {OWNER: {BIND}},
                         {OWNER} if whole else set())


class SongCreditsContractTest(unittest.TestCase):
    def test_swapping_or_aliasing_same_typed_handlers_changes_the_contract(self):
        original = code()
        self.assertNotEqual(original, code("long", "short"))
        self.assertNotEqual(original, code("short", "short"))

    def test_new_key_override_is_visible_for_whole_renderers(self):
        self.assertNotEqual(code(whole=True), code(add_key=True, whole=True))
        self.assertEqual(code(), code(add_key=True))


if __name__ == "__main__":
    unittest.main()
