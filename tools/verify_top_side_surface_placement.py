"""Prove that only the original side-action placement moves to its common native Box."""
import argparse
from pathlib import Path

from verify_baseline import require
from verify_compose_owner import dump, modifier, normalize

METHOD = ("LAa/C;", "e", "(LO0/i;LS/I0;Lpi/a;LV0/z;LH0/h;Lz0/m;II)V")
MATERIALIZE = "}, LO0/h;.c:(LO0/i;Lz0/m;)LO0/i;"


def verify_top_side_surface_placement(bt, before, after):
    outside_before, old_methods = dump(bt, before, {METHOD: None})
    outside_after, new_methods = dump(bt, after, {METHOD: None})
    require(outside_before == outside_after, "Original DEX changed outside the side action renderer")
    old_contract, initial = old_methods[METHOD]
    new_contract, updated = new_methods[METHOD]
    require(old_contract == new_contract and "registers     : 40" in old_contract
            and any(line.endswith(": (none)") for line in old_contract if line.startswith("catches ")),
            "Original side action renderer signature, registers or catch structure changed")
    original = normalize(initial, {0x207: modifier("v4, v9, v13", "placeSide", "OOO", 4)})
    changed = normalize(updated, {0x9e: modifier("v5, v9, v13", "placeSide", "OOO", 11)})
    expected = [(pc, "invoke-static {v11, v13" + MATERIALIZE if pc == 0x9e else op) for pc, op in original]
    require(dict(original).get(0x9e) == "invoke-static {v5, v13" + MATERIALIZE and expected == changed,
            "Original Box, siblings, blur, shape, hit target or branch changed")
    # Pin the native blur alternatives and final decorated click in the same enclosing layout.
    ops = dict(original)
    for pc, target in ((0x149, "LR1/c;.b:"), (0x1e1, "Lnh/h;.a:"), (0x1e6, "LS/k;.a:"),
                       (0x269, "PinnedTopComposeOwner;.decorateSide:"), (0x275, "LK/S;.b:")):
        require(target in ops.get(pc, ""), f"Unrecognized native side-action sub-tree at {pc:#x}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for key in ("build-tools", "before", "after"):
        parser.add_argument("--" + key, type=Path, required=True)
    args = parser.parse_args()
    verify_top_side_surface_placement(args.build_tools, args.before, args.after)
