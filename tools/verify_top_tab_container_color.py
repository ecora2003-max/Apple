"""Verify both isolated top-tab fill substitutions and all original branch targets."""
import argparse
from pathlib import Path

from verify_compose_owner import FRAGMENT, callback, verify_pair

TAB = (FRAGMENT, "g1", "(Lcom/apple/android/music/common/A;JLpi/l;Lz0/m;I)V")
COLOR = (4, (callback("v7, v8, v9", "tabContainerColor", "JO", "J"), "move-result-wide v7"))
HOOKS = {TAB: {0xba: COLOR, 0x120: COLOR}}


def verify_top_tab_container_color(bt, before, after):
    verify_pair(bt, before, after, HOOKS)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("bt", "before", "after"):
        parser.add_argument(name, type=Path)
    args = parser.parse_args()
    verify_top_tab_container_color(args.bt, args.before, args.after)
