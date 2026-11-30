"""Verify the measured native surface hook without changing other buttons or branch targets."""
import argparse
from pathlib import Path

from verify_compose_owner import INVOKE2, modifier, verify_pair

HOOKS = {("Lw0/l5;", "invoke", INVOKE2): {0x5d: modifier("v13, v3, v1", "tabSurface", "OOO", 13)}}


def verify_top_tab_surface_bounds(bt, before, after):
    verify_pair(bt, before, after, HOOKS)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("bt", "before", "after"):
        parser.add_argument(name, type=Path)
    args = parser.parse_args()
    verify_top_tab_surface_bounds(args.bt, args.before, args.after)
