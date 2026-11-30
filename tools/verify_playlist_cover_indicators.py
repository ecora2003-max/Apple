"""Verify the W18 Cover pager indicator hook, selection source and stock activation."""
from verify_baseline import require
from verify_compose_owner import dump, normalize
from verify_playlist_description_owner import strip_insertion

PACKAGE = "Lcom/apple/android/music/collection/mediaapi/fragment/"
ROW = (PACKAGE + "PlaylistEditCoverFragment;", "u1", "(LX/c;Lz0/m;I)V")
CALLBACK = (PACKAGE + "g0;", "invoke", "()Ljava/lang/Object;")
MOVE = (PACKAGE + "w0;", "invokeSuspend", "(Ljava/lang/Object;)Ljava/lang/Object;")
TARGETS = {ROW: {}, CALLBACK: {}, MOVE: {}}
OBJECT = "Ljava/lang/Object;"
OWNER = "Ltv/applemusic/navigation/library/PlaylistCoverIndicators;"
INSERTION = {
    0: "move-object/from16 v4, v18",
    2: f"invoke-static {{v0, v4, v9, v10}}, {OWNER}.modifier:({OBJECT * 4}){OBJECT}",
    5: "move-result-object v18",
    6: "check-cast v18, LO0/i;",
}
ANCHORS = {
    ROW: {
        0xc4: "invoke-virtual {v1}, LX/c;.o:()I",
        0xca: "if-ge v8, v3, 020a // +0140",
        0x147: f"invoke-direct {{v9, v8, v5, v1}}, {PACKAGE}g0;.<init>:(ILOj/F;LX/c;)V",
        0x14d: "move-object/from16 v22, v9",
        0x14f: "check-cast v22, Lpi/a;",
        0x15c: "invoke-static/range {v18, v19, v20, v21, v22, v23}, "
               "LK/S;.c:(LO0/i;ZLjava/lang/String;Lw1/l;Lpi/a;I)LO0/i;",
        0x160: "iget-object v9, v1, LX/S;.u:Lz0/J;",
        0x16c: "if-ne v9, v8, 0182 // +0016",
        0x200: "add-int/lit8 v8, v21, #int 1 // #01",
    },
    CALLBACK: {
        0x4: f"iget-object v1, v4, {PACKAGE}g0;.b:LX/c;",
        0x6: f"iget v2, v4, {PACKAGE}g0;.c:I",
        0x9: f"invoke-direct {{v0, v1, v2, v3}}, {PACKAGE}w0;.<init>:(LX/c;ILkotlin/coroutines/Continuation;)V",
    },
    MOVE: {0x1e: "invoke-static {v4, v1, v3}, LX/S;.g:(LX/c;ILhi/i;)Ljava/lang/Object;"},
}


def verify_playlist_cover_indicators(build_tools, original, patched):
    before_digest, before = dump(build_tools, original, TARGETS)
    after_digest, after = dump(build_tools, patched, TARGETS)
    require(before_digest == after_digest, "DEX changed outside the Cover pager contract")
    for method, expected in ANCHORS.items():
        contract, original_code = before[method]
        require(all(dict(original_code).get(pc) == op for pc, op in expected.items()),
                f"Stock Cover indicator contract changed in {method}")
        require(contract == after[method][0] and "catches       : (none)" in contract,
                f"Cover indicator method metadata changed in {method}")
        patched_code = after[method][1]
        if method == ROW:
            require(normalize(original_code, {}) == strip_insertion(patched_code, 0x15c, 8, INSERTION),
                    "The indicator hook changed existing instructions or branch targets")
        else:
            require(original_code == patched_code, f"Stock Cover activation changed in {method}")
