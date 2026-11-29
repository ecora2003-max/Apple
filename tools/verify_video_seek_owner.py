"""Verify the native fullscreen Video Material slider modifier insertion."""

import argparse
from pathlib import Path

from verify_compose_owner import verify_pair

METHOD = ("Lcom/apple/android/music/player2/b0;", "invoke",
          "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;")
BRIDGE = "Ltv/applemusic/navigation/compose/PinnedVideoComposeOwner;"
PROGRESS = "progress:(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Z)Ljava/lang/Object;"
HOOKS = {
    METHOD: {0x11a: (6, (f"invoke-static {{v2, v1, v4, v11, v3}}, {BRIDGE}.{PROGRESS}",
                         "move-result-object v2", "check-cast v2, LO0/i;"))},
}


def verify_video_seek_owner(build_tools, original, patched):
    verify_pair(build_tools, original, patched, HOOKS)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("original", type=Path)
    parser.add_argument("patched", type=Path)
    parser.add_argument("--build-tools", type=Path, required=True)
    args = parser.parse_args()
    verify_video_seek_owner(args.build_tools, args.original, args.patched)
    print("Fullscreen Video seek DEX owner checks passed.")
