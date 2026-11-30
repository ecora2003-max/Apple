"""Verify the native Song Credits renderer, action routing and passive trait rows."""

import argparse
from pathlib import Path

from native_renderer_contract import verify_original_renderer

PACKAGE = "Lcom/apple/android/music/"
CREDITS = PACKAGE + "songcredits2/"
FRAGMENT = CREDITS + "SongCreditsFragment"
MODEL = CREDITS + "viewmodel/"
ENTITY = PACKAGE + "mediaapi/models/MediaEntity;"
OBJECT = "Ljava/lang/Object;"
STRING = "Ljava/lang/String;"
LIST = "Ljava/util/ArrayList;"
COMPOSE = "Lz0/m;"
CLICK = "Lpi/a;"
PAIR = "Lpi/p;"
INVOKE = ("invoke", "()" + OBJECT)
INVOKE1 = ("invoke", "(" + OBJECT + ")" + OBJECT)
INVOKE2 = ("invoke", "(" + OBJECT * 2 + ")" + OBJECT)
INVOKE3 = ("invoke", "(" + OBJECT * 3 + ")" + OBJECT)
CONTRACTS = {
    "classes.dex": {
        "LK/b;": {("<init>", "(LQ/k;LK/F0;ZZLjava/lang/String;Lw1/l;Lpi/a;)V"),
                  ("I0", "(Lw1/L;)V"), ("P0", "(Landroid/view/KeyEvent;)Z")},
        "LK/S;": {("d", "(LO0/i;LQ/k;Lw0/G3;ZLpi/a;Lpi/a;I)LO0/i;")},
        "LK/W;": {("<init>", "(LQ/k;LK/F0;ZZLpi/a;Lpi/a;)V"),
                  ("a", "()LO0/i$c;"), ("c", "(LO0/i$c;)V")},
        "LK/X;": {("<init>", "(Lpi/a;Lpi/a;ZLQ/k;LK/F0;ZZ)V"),
                  ("D2", "(Landroid/view/KeyEvent;)Z"), ("E2", "(Landroid/view/KeyEvent;)V"),
                  ("u2", "(Lw1/L;)V")},
    },
    "classes2.dex": {
        PACKAGE + "common/w0;": {("D0", "(" + ENTITY + "Ljava/util/HashMap;ILandroid/os/Bundle;)V")},
    },
    "classes3.dex": {
        FRAGMENT + ";": {("PageContent", "(" + COMPOSE + "I)V"), ("getOptionsMenuLayout", "()I"),
                         ("onOptionsItemSelected", "(Landroid/view/MenuItem;)Z")},
        FRAGMENT + "$a;": {INVOKE2}, CREDITS + "a;": {INVOKE},
        CREDITS + "b;": {INVOKE2}, CREDITS + "c;": {INVOKE2}, CREDITS + "d;": {INVOKE},
        MODEL + "SongCreditsViewModel$d;": {("invokeSuspend", "(" + OBJECT + ")" + OBJECT)},
        "Lgb/p;": {("a", "(" + MODEL + "a;" + CLICK + PAIR * 2 + CLICK * 2 + COMPOSE + "I)V")},
        "Lgb/n;": {INVOKE1}, "Lgb/p$b;": {INVOKE3}, "Lgb/p$c;": {INVOKE3},
        "Lgb/p$d;": {INVOKE3}, "Lgb/p$e;": {INVOKE2},
        "Lgb/k;": {("a", "(Lhb/d;" + CLICK + COMPOSE + "I)V")},
        "Lgb/m;": {("a", "(" + CLICK + COMPOSE + "I)V")},
        "Lgb/g;": {("<init>", "(" + LIST + PAIR * 2 + ")V"), INVOKE2},
        "Lgb/h;": {
            ("b", "(" + STRING * 2 + LIST + PAIR * 2 + COMPOSE + "I)V"),
            ("c", "(" + LIST + PAIR * 2 + COMPOSE + "I)V"),
            ("a", "(" + STRING + "ILV0/z;" + STRING * 2 + "Z" + CLICK * 2 + COMPOSE + "II)V"),
        },
        "LYb/j;": {("<init>", "(Lpi/p;Lhb/b$c;I)V"), INVOKE},
        "LYb/k;": {("<init>", "(Lpi/p;Lhb/b$c;I)V"), INVOKE},
        "LRb/M2;": {("<init>", "(ILpi/a;)V"), INVOKE},
        "Lhb/b$a;": {("<init>", "(" + STRING * 3 + ")V"), ("toString", "()" + STRING)},
        "Lhb/b$b;": {("<init>", "(III)V"), ("toString", "()" + STRING)},
        "Lhb/b$c;": {("<init>", "(" + STRING + ENTITY + STRING * 2 + "LV0/z;" + STRING * 2 + ")V"),
                     ("toString", "()" + STRING)},
    },
    "classes4.dex": {"LDk/G;": {("<init>", "(" + OBJECT + "I)V"), INVOKE}},
}
# These renderer closures retain same-typed callbacks in separate fields. Check both construction and invocation.
WHOLE_CLASSES = {FRAGMENT + ";", FRAGMENT + "$a;", "Lgb/n;", "Lgb/g;",
                 "Lgb/p$b;", "Lgb/p$c;", "Lgb/p$d;", "Lgb/p$e;"}
RESOURCES = {"res/navigation/nav_graph.xml", "res/menu/activity_collection_page.xml",
             "res/menu/activity_song_credits.xml"}


def verify(build_tools, original, candidate):
    verify_original_renderer(build_tools, original, candidate, CONTRACTS, RESOURCES, WHOLE_CLASSES)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--build-tools", type=Path, required=True)
    parser.add_argument("original_base_apk", type=Path)
    parser.add_argument("candidate_apk", type=Path)
    args = parser.parse_args()
    verify(args.build_tools, args.original_base_apk, args.candidate_apk)
    print("Verified the native Song Credits contract (static only).")
