"""Verify the exact Compose Album related-shelf insertions against composed Wave 9."""
import argparse
from pathlib import Path

from verify_compose_artist_owner import verify

OWNER = "Ltv/applemusic/navigation/compose/AlbumComposeOwner;"
OBJECT = "Ljava/lang/Object;"


def call(registers, method, result, arguments):
    return f"invoke-static {{{registers}}}, {OWNER}.{method}:({OBJECT * arguments}){result}"


MODEL = {
    ("Ly7/p;", "invoke", f"({OBJECT}){OBJECT}"):
        [(0xc6, 3, [call("v0, v1", "declareRelated", "V", 2)])],
    ("Lr7/e;", "a", "(LO0/i;ILjava/util/List;LW8/d;ZLjava/lang/String;Lpi/q;Lpi/p;ZLz0/m;I)V"):
        [(0x16a, 6, [call("v8, v13, v7", "relatedCard", OBJECT, 3),
                     "move-result-object v8", "check-cast v8, LO0/i;"])],
}
CONTROLS = {
    ("LRb/K4;", "a", "(LO0/i;Ljava/lang/String;LRb/V3;Ljava/util/List;LW8/c;IZZZLjava/lang/String;LQb/C;Lpi/a;Lpi/q;Lpi/p;ZLz0/m;III)V"):
        [(0x3e8, 3, [call("v0", "relatedPager", "V", 1)])],
    ("LRb/Z3;", "a", "(LO0/i;Ljava/lang/String;LRb/V3;ZLpi/a;Lz0/m;II)V"):
        [(0x1b3, 8, ["move-object/from16 v12, v29", call("v12, v0, v9, v3", "relatedHeading", OBJECT, 4),
                     "move-result-object v29", "check-cast v29, LO0/i;"])],
}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("build_tools", "before2", "before3", "after2", "after3"):
        parser.add_argument(name, type=Path)
    args = parser.parse_args()
    verify(args.build_tools, args.before2, args.after2, MODEL)
    verify(args.build_tools, args.before3, args.after3, CONTROLS)
    print("Compose Album related-shelf model and control DEX hooks verified")
