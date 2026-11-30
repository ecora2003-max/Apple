"""Verify the U22 full-album CTA, its native callback and all surrounding methods."""
from pathlib import Path
import sys

from verify_baseline import require
from verify_compose_owner import dump
from verify_library_content_owner import normalize

ROW = "Lu7/f;", "a", "(LO0/i;LRb/C5;Lpi/a;Lz0/m;I)V"
OBJECT = "Ljava/lang/Object;"
CALL = "Ltv/applemusic/navigation/compose/AlbumComposeOwner;.fullAlbumClick:" + f"({OBJECT * 4}){OBJECT}"
HOOKS = {0x109: (1, [(0, "move-object v15, v2")]),
         0x10D: (6, [(0, "invoke-static {v2, v15, v1, v6}, " + CALL), (3, "move-result-object v2"),
                     (4, "check-cast v2, LO0/i;")])}


def verify_album_footer_focus(bt, before, after):
    outside, old = dump(bt, before, {ROW: HOOKS})
    other, new = dump(bt, after, {ROW: HOOKS})
    require(outside == other and old[ROW][0] == new[ROW][0], "Unrelated methods or album footer metadata changed")
    require(normalize(new[ROW][1], HOOKS) == normalize(old[ROW][1], {}), "Album CTA control flow changed")


if __name__ == "__main__":
    verify_album_footer_focus(*(Path(arg) for arg in sys.argv[1:]))
    print("Full-album focus surface and unchanged native method bodies verified.")
