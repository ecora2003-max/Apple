"""Verify the connected Cast modal hooks and preserved original paths."""

import argparse
from pathlib import Path

from verify_compose_owner import verify_pair

CAST = "Lcom/apple/android/music/player/mediarouter/cast/CastControllerDialogFragment;"
BRIDGE = "Ltv/applemusic/navigation/player/CastDialogOwner;"
ATTACH = "(Ljava/lang/Object;Landroid/widget/SeekBar;Landroid/widget/SeekBar$OnSeekBarChangeListener;)V"

HOOKS = {
    (CAST, "onViewCreated", "(Landroid/view/View;Landroid/os/Bundle;)V"):
        {0x80: (3, (f"invoke-static {{v2, v3, v4}}, {BRIDGE}.attach:{ATTACH}",))},
    (CAST, "onDestroyView", "()V"):
        {0: (3, (f"invoke-static {{v3}}, {BRIDGE}.detach:(Ljava/lang/Object;)V",))},
}


def verify_cast_dialog_owner(build_tools, original, patched):
    verify_pair(build_tools, original, patched, HOOKS)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("original", type=Path)
    parser.add_argument("patched", type=Path)
    parser.add_argument("--build-tools", type=Path, required=True)
    args = parser.parse_args()
    verify_cast_dialog_owner(args.build_tools, args.original, args.patched)
    print("Cast controller DEX owner checks passed.")
