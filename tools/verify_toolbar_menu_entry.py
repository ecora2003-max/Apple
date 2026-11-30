"""Verify the single U22 toolbar dropdown modifier insertion and all retained instructions."""
import argparse
import hashlib
from pathlib import Path

from verify_baseline import require
from verify_compose_owner import verify_pair

INPUT = "de8811fb0ebb596783fd21bc1b3e4db5208b3d8219d3b2934a93180770681bb1"
HOOKS = {
    ("Lw0/l2;", "b", "(LH0/h;Lpi/a;LO0/i$a;LH0/h;ZLw0/d2;LS/K0;Lz0/m;I)V"): {
        0xd3: (6, (
            "invoke-static {v5, v10, v12, v8}, Ltv/applemusic/navigation/compose/ToolbarMenuEntry;"
            ".decorate:(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Z)Ljava/lang/Object;",
            "move-result-object v5", "check-cast v5, LO0/i;")),
    },
}


def verify(build_tools, original, patched):
    require(hashlib.sha256(original.read_bytes()).hexdigest() == INPUT, "Unexpected U22 toolbar input")
    verify_pair(build_tools, original, patched, HOOKS)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("build_tools", "before", "after"):
        parser.add_argument(name, type=Path)
    args = parser.parse_args()
    verify(args.build_tools, args.before, args.after)
    print("Toolbar menu native row verified")
