"""Verify native video track affordance hooks and all preserved original bytecode."""

import argparse
from pathlib import Path

from verify_compose_owner import verify_pair

OWNER = "Ltv/applemusic/navigation/compose/PinnedVideoComposeOwner;"
OBJECT = "Ljava/lang/Object;"


def decorate(name, with_enabled=False):
    registers = "v7, v10, v13" + (", v11" if with_enabled else "")
    signature = OBJECT * 3 + ("Z" if with_enabled else "")
    return 6, (f"invoke-static {{{registers}}}, {OWNER}.{name}:({signature}){OBJECT}",
               "move-result-object v7", "check-cast v7, LO0/i;")


HOOKS = {
    ("Lcom/apple/android/music/player2/m0;", "a", "(ZJJLz0/m;I)V"): {
        0x153: decorate("trackOptions", True),
        0x1C7: decorate("audioLanguages"),
        0x230: decorate("subtitles"),
    },
}


def verify_video_track_options(build_tools, original, patched):
    verify_pair(build_tools, original, patched, HOOKS)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("original", type=Path)
    parser.add_argument("patched", type=Path)
    parser.add_argument("--build-tools", type=Path, required=True)
    args = parser.parse_args()
    verify_video_track_options(args.build_tools, args.original, args.patched)
    print("Video track options DEX owner checks passed.")
