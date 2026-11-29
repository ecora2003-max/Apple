"""Compare the original New LazyColumn binding and all unrelated DEX code."""

from verify_compose_owner import verify_pair

NEW_TAB = "Lcom/apple/android/music/newtab/"
PAGE = "(Lcom/apple/android/music/newtab/f;Lpi/p;Lpi/q;Lpi/q;Lpi/a;Lpi/a;LYb/g;Lz0/m;I)V"
BRIDGE = "Ltv/applemusic/navigation/feed/NewEditorialShelfOwner;"
HOOKS = {
    (NEW_TAB + "e;", "a", PAGE): {
        0x1F3: (3, (f"invoke-static {{v6, v12, v11}}, {BRIDGE}.page:"
                    "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V",)),
    },
}


def verify_new_editorial_page(build_tools, original, patched):
    verify_pair(build_tools, original, patched, HOOKS)
