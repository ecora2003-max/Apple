"""Verify the Artist alternate identity banner's original callback and modifier scope."""
import argparse
from pathlib import Path

from verify_compose_artist_owner import call, verify

OBJ = "Ljava/lang/Object;"
HOOKS = {
    ("Lla/X0;", "d", "(Lla/C0;LO0/i$a;Lz0/m;I)V"):
        [(0x19f, 3, [call("v0, v6", "alternateHeaderBanner", f"({OBJ * 2})V")])],
    ("Lla/A0;", "c", "(LO0/i$a;Ljava/lang/String;Lnh/w;Lpi/a;Lz0/m;I)V"):
        [(0xb4, 8, ["move-object/from16 v16, v4",
                    call("v4, v8, v1", "decorateAlternateBanner", f"({OBJ * 3}){OBJ}"),
                    "move-result-object v4", "check-cast v4, LO0/i;"]),
         (0xc0, 2, ["move-object/from16 v4, v16"])],
}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("build_tools", "before", "after"):
        parser.add_argument(name, type=Path)
    args = parser.parse_args()
    verify(args.build_tools, args.before, args.after, HOOKS)
    print("Compose Artist alternate banner hooks verified")
