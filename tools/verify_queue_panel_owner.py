"""Verify the queue owner's lifecycle and exact native holder hooks."""

import argparse
from pathlib import Path

from verify_compose_owner import verify_pair

QUEUE = "Lcom/apple/android/music/player/fragment/NewPlayerQueueViewFragment;"
BRIDGE = "Ltv/applemusic/navigation/player/QueuePanelOwner;"


def hook(pc, parameters, descriptor):
    return {pc: (3, (f"invoke-static {{{parameters}}}, {BRIDGE}.{descriptor}",))}


HOOKS = {
    (QUEUE, "onViewCreated", "(Landroid/view/View;Landroid/os/Bundle;)V"):
        hook(8, "v2, v3", "attach:(Ljava/lang/Object;Landroid/view/View;)V"),
    (QUEUE, "onDestroyView", "()V"): hook(0, "v1", "detach:(Ljava/lang/Object;)V"),
    (QUEUE, "onHiddenChanged", "(Z)V"): hook(3, "v3, v4", "hidden:(Ljava/lang/Object;Z)V"),
    (QUEUE, "onBottomSheetSlide", "(F)V"): hook(0, "v2", "sheetChanged:(Ljava/lang/Object;)V"),
    ("Lea/a;", "l", "(Landroidx/recyclerview/widget/RecyclerView$D;I)V"):
        hook(0xE, "v0, v1, v2", "rowBound:(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V"),
}


def verify_queue_panel_owner(build_tools, original, patched):
    verify_pair(build_tools, original, patched, HOOKS)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("original", type=Path)
    parser.add_argument("patched", type=Path)
    parser.add_argument("--build-tools", type=Path, required=True)
    args = parser.parse_args()
    verify_queue_panel_owner(args.build_tools, args.original, args.patched)
    print("Queue panel DEX owner checks passed.")
