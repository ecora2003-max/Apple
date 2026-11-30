"""Verify the original subtitle settings row renderer and its exact TV modifier bridge."""

import argparse
from pathlib import Path

from verify_compose_owner import verify_pair
from verify_video_track_sheet import OBJECT, call

HOOKS = {
    ("Lcom/apple/android/music/player2/s;", "invoke", f"({OBJECT * 4}){OBJECT}"): {
        0x96: (2, ("move-object/from16 v4, v38",)),
        0x9A: (6, (call("v0, v2, v5, v9, v4", "setting", 5, OBJECT), "move-result-object v0",
                   "check-cast v0, LO0/i;")),
    }
}


def verify_video_subtitle_settings(build_tools, original, patched):
    verify_pair(build_tools, original, patched, HOOKS)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("original", type=Path)
    parser.add_argument("patched", type=Path)
    parser.add_argument("--build-tools", type=Path, required=True)
    args = parser.parse_args()
    verify_video_subtitle_settings(args.build_tools, args.original, args.patched)
    print("Video subtitle settings DEX owner checks passed.")
