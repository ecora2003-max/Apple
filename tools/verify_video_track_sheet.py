"""Verify the original Material Dialog, LazyColumn and track-row bridges independently."""

import argparse
from pathlib import Path

from verify_compose_owner import verify_pair

OWNER = "Ltv/applemusic/navigation/compose/VideoTrackSheetOwner;"
OBJECT = "Ljava/lang/Object;"


def call(registers, name, args, returned="V"):
    return f"invoke-static {{{registers}}}, {OWNER}.{name}:({OBJECT * args}){returned}"


HOOKS = {
    "dialog": {
        ("Lw0/T2;", "a", "(Lpi/a;JLw0/P2;LI/c;LH0/h;Lz0/m;I)V"): {
            0x109: (3, (call("v0, v14", "dialog", 2),))
        }
    },
    "row": {
        ("Lcom/apple/android/music/player2/y;", "invoke", f"({OBJECT * 4}){OBJECT}"): {
            0xB3: (6, (call("v0, v2, v6, v9", "row", 4, OBJECT), "move-result-object v0",
                       "check-cast v0, LO0/i;"))
        }
    },
    "layout": {
        ("Lcom/apple/android/music/ui/modal/w0;", "invoke", f"({OBJECT * 3}){OBJECT}"): {
            0x79: (3, (call("v1, v9", "layout", 2),))
        }
    },
}


def verify_video_track_sheet(build_tools, stage, original, patched):
    verify_pair(build_tools, original, patched, HOOKS[stage])


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("stage", choices=tuple(HOOKS))
    parser.add_argument("original", type=Path)
    parser.add_argument("patched", type=Path)
    parser.add_argument("--build-tools", type=Path, required=True)
    args = parser.parse_args()
    verify_video_track_sheet(args.build_tools, args.stage, args.original, args.patched)
    print(f"Video track sheet {args.stage} DEX owner checks passed.")
