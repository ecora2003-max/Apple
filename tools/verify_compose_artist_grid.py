"""Verify exact native grid registration and noninteractive Artist impression hooks."""
import argparse
from pathlib import Path

from verify_compose_artist_owner import verify, call

OBJECT = "Ljava/lang/Object;"
MODEL = {
    ("Lla/z;", "invoke", f"({OBJECT}){OBJECT}"):
        [(0x63d, 4, [call("v1, v4", "decorativeInterval", f"({OBJECT * 2})V"), "nop // spacer"])],
}
CONTROLS = {
    ("LRb/S3;", "a", "(LU/H;LO0/i;LO0/i;Ljava/lang/String;Ljava/util/List;Ljava/lang/String;LQb/C;IFLpi/a;Lpi/q;Lpi/p;I)V"):
        [(0xb7, 3, [call("v0, v15, v1, v14", "declareGrid", f"({OBJECT * 3}I)V")])],
}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("build_tools", "before2", "before3", "after2", "after3"):
        parser.add_argument(name, type=Path)
    args = parser.parse_args()
    verify(args.build_tools, args.before2, args.after2, MODEL)
    verify(args.build_tools, args.before3, args.after3, CONTROLS)
    print("Compose Artist grouped native grid hooks verified")
