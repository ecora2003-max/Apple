"""Verify the exact native shared-toolbar wrapper handoff and preserve original instructions."""
import argparse
from pathlib import Path

from verify_compose_owner import verify_pair

OWNER = "Ltv/applemusic/navigation/compose/PinnedTopComposeOwner;"
METHOD = ("LAa/C;", "c", "(LO0/i;LS/I0;Lb1/d;Lpi/a;Lz0/m;I)V")
HOOKS = {METHOD: {0x93: (3, (f"invoke-static {{v5, v12}}, {OWNER}.wrapLeading:"
                                 "(Ljava/lang/Object;Ljava/lang/Object;)V",))}}


def verify_top_leading_action(build_tools, original, patched):
    verify_pair(build_tools, original, patched, HOOKS)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("build_tools", "original", "patched"):
        parser.add_argument(name, type=Path)
    args = parser.parse_args()
    verify_top_leading_action(args.build_tools, args.original, args.patched)
    print("Native shared-toolbar leading tag transfer and original DEX verified.")
