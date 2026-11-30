"""Verify the three responsive identity hooks and preserve all original DEX instructions."""
import argparse
from pathlib import Path

from verify_compose_artist_owner import HEADER, call, verify

HOOKS = {
    ("Lla/I0;", "d", "(Lla/C0;Lnh/w;LO0/i$a;Lz0/m;I)V"):
        [(0xcc, 3, [call("v0, v4", "alternateHeaderBanner", HEADER)])],
    ("Lla/I0;", "f", "(Lla/C0;Lnh/w;FLz0/m;I)V"):
        [(0xec, 3, [call("v0, v4", "alternateHeaderBanner", HEADER)])],
    ("Lla/X0;", "h", "(Lnh/w;Lla/C0;FLla/o2;Lz0/m;I)V"):
        [(0x121, 3, [call("v2, v8", "alternateHeaderBanner", HEADER)])],
}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("build_tools", "before", "after"):
        parser.add_argument(name, type=Path)
    args = parser.parse_args()
    verify(args.build_tools, args.before, args.after, HOOKS)
    print("Responsive Artist banner producer hooks verified")
