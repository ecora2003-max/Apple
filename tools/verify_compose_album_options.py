"""Verify the exact Compose Album native track overflow modifier insertion."""
import argparse
from pathlib import Path

from verify_compose_artist_owner import verify

OWNER = "Ltv/applemusic/navigation/compose/AlbumComposeOwner;"
OBJECT = "Ljava/lang/Object;"
HOOKS = {
    ("LRb/h6;", "a", "(LO0/i;JLjava/lang/String;Lpi/a;Lz0/m;I)V"):
        [(0xb4, 6, [f"invoke-static {{v12, v5, v6, v11}}, {OWNER}.trackOptions:({OBJECT * 4}){OBJECT}",
                    "move-result-object v12", "check-cast v12, LO0/i;"])],
}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("build_tools", "before", "after"):
        parser.add_argument(name, type=Path)
    args = parser.parse_args()
    verify(args.build_tools, args.before, args.after, HOOKS)
    print("Compose Album native track overflow DEX hook verified")
