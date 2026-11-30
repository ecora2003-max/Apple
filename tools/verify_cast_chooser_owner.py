"""Verify the original Cast chooser factory and exact TV attach bridge."""

import argparse
from pathlib import Path

from verify_compose_owner import verify_pair

FACTORY = ("Lcom/apple/android/music/player/mediarouter/cast/"
           "CustomMediaRouteButton$ThemeableMediaRouterChooserDialogFragment;")
HOOKS = {
    (FACTORY, "onCreateChooserDialog", "(Landroid/content/Context;Landroid/os/Bundle;)Landroidx/mediarouter/app/e;"):
        {8: (3, ("invoke-static {v0, v1}, Ltv/applemusic/navigation/player/CastChooserOwner;"
                 ".attach:(Landroid/app/Dialog;Landroid/content/Context;)V",))},
}


def verify_cast_chooser_owner(build_tools, original, patched):
    verify_pair(build_tools, original, patched, HOOKS)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("original", type=Path)
    parser.add_argument("patched", type=Path)
    parser.add_argument("--build-tools", type=Path, required=True)
    args = parser.parse_args()
    verify_cast_chooser_owner(args.build_tools, args.original, args.patched)
    print("Cast chooser DEX owner checks passed.")
