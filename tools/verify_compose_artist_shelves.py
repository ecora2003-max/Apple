"""Verify exact Artist shelf declarations, pager state and original control hooks on Wave 11."""
import argparse
from pathlib import Path

from verify_compose_artist_owner import verify, call

OBJECT = "Ljava/lang/Object;"

MODEL = {
    ("Lla/z;", "invoke", f"({OBJECT}){OBJECT}"): [
        (0xab, 3, [call("v1, v6", "decorativeInterval", f"({OBJECT * 2})V")]),
        (0x372, 3, [call("v1, v3", "decorativeInterval", f"({OBJECT * 2})V")]),
        (0x3da, 3, [call("v1, v4", "decorativeInterval", f"({OBJECT * 2})V")]),
        (0x58d, 3, [call("v1, v2, v3", "declarePagerShelf", f"({OBJECT * 3})V")]),
        (0x6fd, 4, [call("v1, v3", "decorativeInterval", f"({OBJECT * 2})V"), "nop // spacer"]),
    ],
}
CONTROLS = {
    ("LRb/K4;", "a", "(LO0/i;Ljava/lang/String;LRb/V3;Ljava/util/List;LW8/c;IZZZLjava/lang/String;LQb/C;Lpi/a;Lpi/q;Lpi/p;ZLz0/m;III)V"):
        [(0x3eb, 3, [call("v0", "shelfPager", f"({OBJECT})V")])],
    ("LRb/Z3;", "a", "(LO0/i;Ljava/lang/String;LRb/V3;ZLpi/a;Lz0/m;II)V"):
        [(0x1bb, 8, ["move-object/from16 v12, v29",
                     call("v12, v0, v9, v3", "shelfHeading", f"({OBJECT * 4}){OBJECT}"),
                     "move-result-object v29", "check-cast v29, LO0/i;"])],
}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("build_tools", "before2", "before3", "after2", "after3"):
        parser.add_argument(name, type=Path)
    args = parser.parse_args()
    verify(args.build_tools, args.before2, args.after2, MODEL)
    verify(args.build_tools, args.before3, args.after3, CONTROLS)
    print("Compose Artist horizontal pager shelf hooks verified")
