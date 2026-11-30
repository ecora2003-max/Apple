"""Independently verify both automatic lyrics visibility guards and all retained DEX behavior."""
import argparse
from pathlib import Path

from verify_compose_owner import verify_pair

P = "Lcom/apple/android/music/player/fragment/"
OWNER = "Ltv/applemusic/navigation/player/LyricsPanelOwner;"
HOOKS = {
    (P + "d$b;", "run", "()V"): {0x10: (6, (
        f"invoke-static {{v2}}, {OWNER}.holdNativeTimer:(Ljava/lang/Object;)Z",
        "move-result v0", "if-nez v0, 001d // +0009"))},
    (P + "a;", "c", "(Landroidx/recyclerview/widget/RecyclerView;II)V"): {0x9a: (6, (
        f"invoke-static {{v4, v2}}, {OWNER}.holdNativeVisibility:(Ljava/lang/Object;I)Z",
        "move-result v1", "if-nez v1, 00a3 // +0005"))},
}


def verify(build_tools, before, after):
    verify_pair(build_tools, before, after, HOOKS)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for arg in ("build_tools", "before", "after"):
        parser.add_argument(arg, type=Path)
    args = parser.parse_args()
    verify(args.build_tools, args.before, args.after)
    print("Only the two automatic lyrics controls visibility guards changed")
