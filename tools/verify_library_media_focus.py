"""Verify exact Library item boundaries and all other normalized U22 instructions."""
from pathlib import Path
import sys

from verify_baseline import require
from verify_compose_owner import dump
from verify_library_content_owner import BRIDGE, MEDIA, OBJECT, PIN, PREFIX, decorate, normalize

RECENT = PREFIX + "n0;", "k", f"({MEDIA}ILcom/apple/android/music/library2/LibraryViewModel;LS/t;LBa/c;Lz0/m;I)V"
PIN_CARD = PIN, "b", f"(LDk/q;{MEDIA}Lpi/a;Lpi/a;Lpi/a;ZLpi/l;Lz0/m;I)V"
PIN_ITEM = PREFIX + "o;", "invoke", f"({OBJECT * 4}){OBJECT}"
CLICK = "LK/S;.e:(LO0/i;Lpi/a;Lpi/a;)LO0/i;"
POINTER = "Li1/N;.b:(LO0/i;Ljava/lang/Object;Landroidx/compose/ui/input/pointer/PointerInputEventHandler;)LO0/i;"
ITEM_HOOK = {0x81: decorate("pinStack", 3, "v14, v10, v2", 14)}


def bridge(name, count, registers):
    return f"invoke-static {{{registers}}}, {BRIDGE}.{name}:({OBJECT * count}){OBJECT}"


def verify_library_media_focus(bt, before, after):
    methods = dict.fromkeys((RECENT, PIN_CARD, PIN_ITEM))
    outside, old = dump(bt, before, methods)
    other, new = dump(bt, after, methods)
    require(outside == other, "Unrelated DEX method changed in Library media patch")
    for method in methods:
        contract, code = old[method]
        result_contract, result = new[method]
        require(contract == result_contract, f"Library register/catch contract changed: {method}")
        if method == PIN_ITEM:
            require(normalize(code, {}) == normalize(result, ITEM_HOOK), "Native pin wrapper changed")
            continue
        if method == RECENT:
            start, end = 0x223, 0x22D
            previous = [(0x223, bridge("recent", 3, "v0, v6, v15")), (0x226, "move-result-object v0"),
                        (0x227, "check-cast v0, LO0/i;"), (0x229, "invoke-static {v0, v6, v4}, " + CLICK),
                        (0x22C, "move-result-object v2")]
            expected = [(0x223, "invoke-static {v0, v6, v4}, " + CLICK), (0x226, "move-result-object v2"),
                        (0x227, bridge("recentCard", 4, "v2, v6, v4, v15")), (0x22A, "move-result-object v2"),
                        (0x22B, "check-cast v2, LO0/i;")]
        else:
            start, end = 0x1D3, 0x1D9
            previous = [(0x1D3, "move-result-object v13"), (0x1D4, "check-cast v13, LO0/i;"),
                        (0x1D6, "invoke-static {v13, v0, v2}, " + POINTER)]
            expected = [(0x1D3, "move-result-object v1"), (0x1D4, "check-cast v1, LO0/i;"),
                        (0x1D6, "invoke-static {v1, v0, v2}, " + POINTER)]
        require([op for op in code if start <= op[0] < end] == previous, "Unexpected U22 media item")
        require([op for op in result if start <= op[0] < end] == expected, "Unexpected patched item")
        require([op for op in code if not start <= op[0] < end]
                == [op for op in result if not start <= op[0] < end], "Native Library control flow changed")


if __name__ == "__main__":
    verify_library_media_focus(*(Path(arg) for arg in sys.argv[1:]))
    print("Library media modifier registers, stock click and other DEX instructions verified.")
