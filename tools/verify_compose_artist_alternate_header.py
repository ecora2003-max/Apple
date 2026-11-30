"""Verify the alternate Artist header's three native wrappers and one button hook."""
import argparse
from pathlib import Path

from verify_compose_artist_owner import call, verify

OBJ = "Ljava/lang/Object;"
TAG = f"({OBJ * 2}I)V"
DECORATE = f"({OBJ * 3}Z){OBJ}"
TAG_PARAMETER = ["move-object/from16 v8, v28", call("v8, v0, v1", "alternateHeaderButton", TAG),
                 "const/4 v8, #int 0 // #0"]
HOOKS = {
    ("Lla/X0;", "a", "(JLla/C0;Lz0/m;I)V"): [
        (0xfe, 6, TAG_PARAMETER),
        (0x159, 6, TAG_PARAMETER),
        (0x1c9, 3, [call("v13, v0, v1", "alternateHeaderButton", TAG)]),
    ],
    ("Lla/A0;", "a", "(Lpi/a;ILjava/lang/String;JJFLO0/i;ZLz0/m;II)V"):
        [(0x14c, 6, [call("v1, v0, v10, v2", "decorate", DECORATE),
                     "move-result-object v1", "check-cast v1, LO0/i;"])],
}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("build_tools", "before", "after"):
        parser.add_argument(name, type=Path)
    args = parser.parse_args()
    verify(args.build_tools, args.before, args.after, HOOKS)
    print("Compose Artist alternate identity header hooks verified")
