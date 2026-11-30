"""Check the single render-only U24 insertion and every surrounding DEX method."""
from pathlib import Path
import sys

from verify_baseline import require
from verify_compose_owner import dump
from verify_library_content_owner import normalize

DRAW = ("Lo1/v;", "Q1", "(LV0/x;LY0/e;)V")
CALL = ("Ltv/applemusic/navigation/compose/ComposeMediaStack;.drawOrder:"
        "([Ljava/lang/Object;ILjava/lang/Object;)[Ljava/lang/Object;")
INSERT = {0xE: (4, [(0, "invoke-static {v2, v0, v8}, " + CALL), (3, "move-result-object v2")])}
NATIVE = {0x6: "invoke-virtual {v0}, Lo1/C;.J:()LB0/c;", 0x9: "move-result-object v0",
          0xA: "iget-object v2, v0, LB0/c;.a:[Ljava/lang/Object;", 0xC: "iget v0, v0, LB0/c;.c:I",
          0x11: "aget-object v4, v2, v3", 0x15: "invoke-virtual {v4}, Lo1/C;.h:()Z",
          0x1B: "invoke-virtual {v4, v9, v10}, Lo1/C;.s:(LV0/x;LY0/e;)V"}


def verify(bt, before, after):
    outside, old = dump(bt, before, {DRAW: INSERT})
    other, new = dump(bt, after, {DRAW: INSERT})
    require(outside == other and old[DRAW][0] == new[DRAW][0], "Unrelated native DEX or register metadata changed")
    counts = {line.split(":", 1)[0].strip(): line.split(":", 1)[1].strip()
              for line in old[DRAW][0] if line.startswith(("registers ", "ins ", "outs "))}
    require(counts == {"registers": "11", "ins": "3", "outs": "6"}, "Native draw register contract changed")
    ops = dict(old[DRAW][1])
    require(all(ops.get(pc) == op for pc, op in NATIVE.items()), "Unrecognized native child draw loop")
    require(normalize(new[DRAW][1], INSERT) == normalize(old[DRAW][1], {}), "Original draw operations/branches changed")


if __name__ == "__main__":
    verify(*(Path(arg) for arg in sys.argv[1:]))
