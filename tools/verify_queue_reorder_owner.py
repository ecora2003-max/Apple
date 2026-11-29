"""Verify both native queue preview-cancellation entry hooks and preserve all original instructions."""

import argparse
from pathlib import Path

from verify_compose_owner import verify_pair
from verify_queue_panel_owner import hook

HOOKS = {
    ("Lea/a;", "x", "(Ljava/util/List;)V"):
        hook(0, "v5", "beforeQueueSubmission:(Ljava/lang/Object;)V"),
    ("Lcom/apple/android/music/player/x0;", "s", "(Landroidx/recyclerview/widget/RecyclerView$D;I)V"):
        hook(3, "v1", "beforeNativeQueueDrag:(Ljava/lang/Object;)V"),
}


def verify_queue_reorder_owner(build_tools, original, patched):
    verify_pair(build_tools, original, patched, HOOKS)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("original", type=Path)
    parser.add_argument("patched", type=Path)
    parser.add_argument("--build-tools", type=Path, required=True)
    args = parser.parse_args()
    verify_queue_reorder_owner(args.build_tools, args.original, args.patched)
    print("Queue reorder DEX owner checks passed.")
