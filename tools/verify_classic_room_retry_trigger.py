"""Read-only verification of the retry state producer, settled binding and fragment identity gates."""

import sys
from pathlib import Path

from verify_artist_paginated_room import ERROR, ROOM, fingerprint
from verify_baseline import require
from verify_compose_owner import dump

FRAGMENT = "Landroidx/fragment/app/n;"
TARGETS = (
    ([("Landroidx/fragment/app/F;", "F", "(Landroid/view/View;)" + FRAGMENT),
      ("Landroidx/fragment/app/F;", "P", "(" + FRAGMENT + ")Z")],
     "4cdc23f521e9387a256a26c39e73fce886c560776f2acf7c8d06e36e6b7f0bd9"),
    ([("Lq8/V3;", "v", "()Z"), (ERROR, "removeErrorPage", "()V")],
     "6687c7ebdc8bee4af2c28fa13216e9c583772d91965c97f5033de5aff0277ac6"),
    ([("Lwa/c;", "handleException", "(Lfi/f;Ljava/lang/Throwable;)V"),
      (ROOM + "BaseMediaApiRoomFragment$a;", "<clinit>", "()V")],
     "0c6058b0c547e79fcf91d1c9748dfad81f6610028d4ce97121d2af9a21454ba0"),
)

if __name__ == "__main__":
    if len(sys.argv) != 5:
        sys.exit("Usage: verify_classic_room_retry_trigger.py BUILD_TOOLS CLASSES_DEX CLASSES2_DEX CLASSES3_DEX")
    build_tools, *dex_files = map(Path, sys.argv[1:])
    for dex_file, (targets, expected) in zip(dex_files, TARGETS):
        _, methods = dump(build_tools, dex_file, dict.fromkeys(targets))
        require(fingerprint(methods, targets) == expected, f"Classic room retry trigger changed in {dex_file.name}")
    print("Native timeout producer, response enum, pending binding and fragment-owner methods verified.")
