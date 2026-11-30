"""Read-only DEX contract for the concert room's separate native row and child actions."""

import sys
from pathlib import Path

from verify_baseline import require
from verify_compose_owner import dump

FRAGMENT = "Lcom/apple/android/music/concerts/ArtistConcertRoomFragment"
INVOKE2 = "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"
ROOM = "(Lcom/apple/android/music/concerts/c;Lpi/q;Lpi/q;Ljava/lang/Object;Lz0/m;I)V"
STACK = "(LU/H;LO0/i;LO0/i;Ljava/lang/String;Ljava/util/List;Ljava/lang/String;LQb/C;IFLpi/a;Lpi/q;Lpi/p;I)V"
CARD = "(LO0/i;Ljava/time/LocalDateTime;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;ZZLpi/a;Lz0/m;I)V"
ROW = "(LO0/i;ILjava/util/List;LW8/d;ZLjava/lang/String;Lpi/q;Lpi/p;ZLz0/m;I)V"


def call(kind, registers, target):
    args = ", ".join(f"v{i}" for i in registers)
    return f"invoke-{kind} {{{args}}}, {target}"


DEX2 = {
    (FRAGMENT + ";", "<init>", "()V"): {
        0x32: "new-instance v0, LYb/f;",
        0x34: call("direct", [0], "LYb/f;.<init>:()V"),
        0x37: "iput-object v0, v5, " + FRAGMENT + ";.b:LYb/f;",
    },
    (FRAGMENT + ";", "getLockupFactory", "()LYb/g;"): {
        0x0: "iget-object v0, v0, " + FRAGMENT + ";.b:LYb/f;",
        0x2: "return-object v0",
    },
    (FRAGMENT + "$a;", "invoke", INVOKE2): {
        0x41: 'const-string v10, "onLockupClicked(ILjava/util/List;Landroid/os/Bundle;)V"',
        0x6c: 'const-string v10, "onLockupLongClicked(ILjava/util/List;Landroid/os/Bundle;)V"',
        0x80: call("static/range", range(6), "Lk8/i;.a:" + ROOM),
    },
    ("Lk8/i;", "a", ROOM): {
        0x10e: call("static", [10, 14, 5], "LU/T;.a:(ILz0/m;I)LU/P;"),
        0x175: call("direct", [5, 1, 2, 3], "Lk8/d;.<init>:(Lcom/apple/android/music/concerts/c;Lpi/q;Lpi/q;)V"),
        0x197: call("static/range", range(5, 17), "LU/d;.a:(LO0/i;LU/P;LS/K0;LS/d$m;LO0/e$a;LO/C;ZLK/V0;Lpi/l;Lz0/m;II)V"),
    },
    ("Lk8/d;", "invoke", "(Ljava/lang/Object;)Ljava/lang/Object;"): {
        0x31: call("virtual", [3], "Lcom/apple/android/music/mediaapi/models/internals/Views;.getOrder:()[Ljava/lang/String;"),
        0x5c: call("virtual", [8], "Lcom/apple/android/music/mediaapi/models/internals/Relationship;.getEntities:()[Lcom/apple/android/music/mediaapi/models/MediaEntity;"),
        0x6d: call("interface", [10], "Ljava/util/Collection;.isEmpty:()Z"),
        0x71: "if-eqz v10, 007c // +000b",
        0x80: call("direct", [11, 10, 6], "Lk8/f;.<init>:(Lpi/q;I)V"),
        0x87: call("direct", [12, 6], "LUb/V;.<init>:(Lpi/q;)V"),
        0x9d: "const/16 v13, #int 971 // #3cb",
        0x9f: call("static/range", range(1, 14), "LRb/S3;.a:" + STACK),
    },
    ("Lk8/d2;", "a", CARD): {
        0x4fc: "const v2, #float 1.96762e+38 // #7f1406fa",
        0x53b: "const/4 v3, #int 6 // #6",
        0x53c: "move-object/from16 v7, v74",
        0x53e: call("direct", [5, 7, 3], "LF7/k;.<init>:(Ljava/lang/Object;I)V"),
        0x544: "move-object/from16 v26, v5",
        0x555: call("static/range", range(21, 28), "LK/S;.b:(LO0/i;LQ/k;LK/F0;ZLw1/l;Lpi/a;I)LO0/i;"),
    },
}

DEX3 = {
    ("LRb/S3;", "a", STACK): {
        0x1e: "const/4 v9, #int 0 // #0",
        0x29: "and-int/lit16 v10, v2, #int 128 // #0080",
        0x2b: "const/4 v11, #int 1 // #1",
        0x2c: "if-eqz v10, 0030 // +0004",
        0x2e: "move v10, v11",
        0x3b: "and-int/lit16 v2, v2, #int 512 // #0200",
        0x3d: "if-eqz v2, 0041 // +0004",
        0x3f: "move-object v2, v9",
        0x5b: call("direct", [13, 3, 1, 2], "LRb/N3;.<init>:(LO0/i;Ljava/lang/String;Lpi/a;)V"),
        0x6d: "if-ne v10, v11, 0093 // +0026",
        0x81: call("direct/range", range(1, 8), "LRb/P3;.<init>:(LQb/C;LO0/i;Ljava/util/List;Ljava/lang/String;Lpi/q;Lpi/p;)V"),
    },
    ("LRb/P3;", "invoke", "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"): {
        0x4a: call("direct/range", range(7), "LRb/O3;.<init>:(LO0/i;ILjava/util/List;Ljava/lang/String;Lpi/q;Lpi/p;)V"),
    },
    ("LRb/O3;", "invoke", INVOKE2): {
        0x3b: call("interface/range", range(12), "LYb/g;.a:" + ROW),
    },
    ("LYb/f;", "a", ROW): {
        0xdb: call("direct", [10, 0, 7, 6, 4], "LYb/a;.<init>:(Ld1/a;Lpi/p;ILjava/util/List;)V"),
        0x14f: call("direct/range", range(6), "LYb/b;.<init>:(Ljava/lang/String;Lpi/q;ILjava/util/List;LYb/f;)V"),
        0x167: call("static/range", range(14, 21), "LK/S;.d:(LO0/i;LQ/k;Lw0/G3;ZLpi/a;Lpi/a;I)LO0/i;"),
        0x395: call("direct", [9, 8, 4, 7], "LYb/d;.<init>:(ILjava/util/List;Lpi/p;)V"),
        0x3ac: "move-object v8, v9",
        0x3af: call("static/range", range(11), "Lk8/d2;.a:" + CARD),
    },
    ("LYb/d;", "invoke", "()Ljava/lang/Object;"): {
        0xa: call("interface", [1, 0, 2], "Lpi/p;.invoke:" + INVOKE2),
    },
}


def verify(methods, targets):
    for method, pins in targets.items():
        instructions = dict(methods[method][1])
        for pc, expected in pins.items():
            require(instructions.get(pc) == expected,
                    f"Unexpected concert room instruction in {method} at {pc:#x}: {instructions.get(pc)}")


if __name__ == "__main__":
    if len(sys.argv) != 4:
        sys.exit("Usage: verify_artist_concert_room.py BUILD_TOOLS CLASSES2_DEX CLASSES3_DEX")
    build_tools, classes2, classes3 = map(Path, sys.argv[1:])
    for path, targets in ((classes2, DEX2), (classes3, DEX3)):
        _, methods = dump(build_tools, path, targets)
        verify(methods, targets)
    print("Concert room receiver, section and native row/child callback anchors verified.")
