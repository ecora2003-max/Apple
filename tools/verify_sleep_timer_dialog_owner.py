"""Verify the sleep-timer options against the exact original body and branch targets."""

import argparse
from pathlib import Path

from verify_compose_owner import verify_pair

PACKAGE = "Lcom/apple/android/music/common/actionsheet/"
BRIDGE = "Ltv/applemusic/navigation/player/SleepTimerDialogOwner;"

HOOKS = {
    (PACKAGE + "b0;", "onCreateView", "(Landroid/view/LayoutInflater;Landroid/view/ViewGroup;Landroid/os/Bundle;)Landroid/view/View;"):
        {0x65: (3, (f"invoke-static {{v4, v6, v1}}, {BRIDGE}.attach:(Ljava/lang/Object;Landroid/view/View;Ljava/lang/Object;)V",))},
    (PACKAGE + "SleepTimerEpoxyController;", "buildModels", "()V"):
        {0x104: (3, (f"invoke-static {{v11, v8, v9}}, {BRIDGE}.tagOption:(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V",))},
}


def verify_sleep_timer_dialog_owner(build_tools, original, patched):
    verify_pair(build_tools, original, patched, HOOKS)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("original", type=Path)
    parser.add_argument("patched", type=Path)
    parser.add_argument("--build-tools", type=Path, required=True)
    args = parser.parse_args()
    verify_sleep_timer_dialog_owner(args.build_tools, args.original, args.patched)
    print("Sleep timer dialog DEX owner checks passed.")
