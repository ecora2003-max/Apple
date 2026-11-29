"""Verify the exact pinned Compose album header and track hook insertions."""
import argparse
from pathlib import Path

from verify_compose_artist_owner import verify

BRIDGE = "Ltv/applemusic/navigation/compose/AlbumComposeOwner;"
CALLBACKS = "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"
HEADER = "Lcom/apple/android/music/collection2/fragment/AlbumPageFragment;"
OBJECT = "Ljava/lang/Object;"


def decoration(pc, method, modifier, source, composer):
    return pc, 6, [f"invoke-static {{v{modifier}, v{source}, v{composer}}}, {BRIDGE}.{method}:{CALLBACKS}",
                   f"move-result-object v{modifier}", f"check-cast v{modifier}, LO0/i;"]


ALBUM_HOOKS = {
    (HEADER, "w1", "(LB7/e;LA7/a$a;Ljava/util/List;Lt7/e;LU/P;FLnh/w;Lz0/m;I)V"):
        [(0x3fe, 3, [f"invoke-static/range {{v26}}, {BRIDGE}.header:(Ljava/lang/Object;)V"])],
    ("Lv7/s;", "b", "(LO0/i$a;Ls7/b;Lcom/apple/android/music/collection/mediaapi/viewmodel/b;LB7/c;Lnh/w;JLS/d$e;FLz0/m;I)V"):
        [decoration(0x157, "shuffle", 0, 8, 4), decoration(0x17e, "play", 15, 8, 4),
         decoration(0x1ba, "action", 1, 8, 6)],
    ("Lv7/E;", "invoke", CALLBACKS): [decoration(0xd0, "link", 7, 11, 2)],
    ("Lv7/F;", "b", "(LO0/i;Lz1/b;Lv7/G;Lcom/apple/android/music/collection2/fragment/d;Lz0/m;I)V"):
        [decoration(0xc9, "link", 4, 14, 15)],
    (HEADER, "v1", "(LU/P;LS/K0;LH0/h;LH0/h;Lpi/p;Lpi/l;Lz0/m;I)V"):
        [(0x27d, 5, ["move-object/from16 v3, v18",
                      f"invoke-static {{v1, v11, v12, v3}}, {BRIDGE}.attachState:({OBJECT * 4})V"])],
    ("Ly7/p;", "invoke", f"({OBJECT}){OBJECT}"):
        [(0x8f, 3, [f"invoke-static {{v0, v1, v6, v2}}, {BRIDGE}.declareTracks:({OBJECT * 3}I)V"]),
         (0xc9, 3, [f"invoke-static {{v1}}, {BRIDGE}.completeList:({OBJECT})V"])],
    ("Ly7/E;", "f", "(LO0/i;Ly7/F;Ly7/O;LD7/h;LRb/C5;Lpi/l;Lz0/m;I)LO0/i;"):
        [(0xf0, 6, [f"invoke-static {{v7, v1, v3, v0, v4}}, {BRIDGE}.track:({OBJECT * 5}){OBJECT}",
                     "move-result-object v7", "check-cast v7, LO0/i;"])],
    ("Lcom/apple/android/music/collection2/fragment/p;", "invoke", CALLBACKS):
        [(0x54, 6, [f"invoke-static {{v4, v3, v2, v5}}, {BRIDGE}.fullAlbum:({OBJECT * 4}){OBJECT}",
                     "move-result-object v4", "check-cast v4, LO0/i;"])],
}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("build_tools", "before", "after"):
        parser.add_argument(name, type=Path)
    args = parser.parse_args()
    verify(args.build_tools, args.before, args.after, ALBUM_HOOKS)
    print("Compose album original header and Paging track hooks verified")
