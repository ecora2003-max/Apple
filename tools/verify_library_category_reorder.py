"""Pin the untouched Compose preview-key and native category-reorder contracts."""
from verify_baseline import require
from verify_compose_owner import dump

MOVE = "Lcom/apple/android/music/library3/LibraryComposeContentFragment$i;"
OBJECT = "Ljava/lang/Object;"

PREVIEW = {
    ("Lg1/e;", "b", "(LO0/i;Lpi/l;)LO0/i;"): {
        0x03: "invoke-direct {v0, v1, v3}, Lg1/d;.<init>:(Lpi/l;Lpi/l;)V",
    },
    ("Lg1/g;", "P0", "(Landroid/view/KeyEvent;)Z"): {
        0: "iget-object v1, v1, Lg1/g;.M:Lpi/l;",
        0x06: "invoke-direct {v0, v2}, Lg1/b;.<init>:(Landroid/view/KeyEvent;)V",
        0x09: "invoke-interface {v1, v0}, Lpi/l;.invoke:(Ljava/lang/Object;)Ljava/lang/Object;",
    },
}
CATEGORIES = {
    (MOVE, "invoke", f"({OBJECT * 4}){OBJECT}"): {
        0x02: "check-cast v4, LV/m;",
        0x04: "check-cast v5, LV/m;",
        0x13: f"iput-object v4, v3, {MOVE}.a:LV/m;",
        0x15: f"iput-object v5, v3, {MOVE}.b:LV/m;",
        0x19: f"invoke-virtual {{v3, v2}}, {MOVE}.invokeSuspend:({OBJECT}){OBJECT}",
    },
    (MOVE, "invokeSuspend", f"({OBJECT}){OBJECT}"): {
        0x1B: "invoke-interface {v0}, LV/m;.getIndex:()I",
        0x26: "invoke-interface {v5}, LV/m;.getIndex:()I",
        0x2F: "invoke-static {v1, v5, v0}, Lcom/apple/android/music/utils/ExtensionsKt;.s:(Ljava/util/ArrayList;II)V",
        0x38: "invoke-virtual {v4, v1}, Lcom/apple/android/music/library2/LibraryViewModel;.notifyHeadersChanged:(Ljava/util/List;)V",
    },
}
DRAG = {
    ("LDk/L;", "b", f"(LDk/L;LDk/l;LDk/l;Lhi/c;){OBJECT}"): {
        0x107: "iget-object v7, v0, LDk/L;.c:Lz0/p0;",
        0x109: "invoke-interface {v7}, Lz0/A1;.getValue:()Ljava/lang/Object;",
        0x10F: "iget-object v8, v0, LDk/L;.b:LOj/F;",
        0x111: "invoke-interface {v4}, LDk/l;.getData:()Ljava/lang/Object;",
        0x115: "invoke-interface {v10}, LDk/l;.getData:()Ljava/lang/Object;",
        0x123: "invoke-interface {v7, v8, v11, v12, v2}, Lpi/r;.invoke:"
               f"({OBJECT * 4}){OBJECT}",
    },
}


def verify_library_category_reorder(build_tools, primary, library, drag):
    for path, anchors in ((primary, PREVIEW), (library, CATEGORIES), (drag, DRAG)):
        _, methods = dump(build_tools, path, anchors)
        for method, instructions in anchors.items():
            _, code = methods[method]
            original = dict(code)
            for pc, operation in instructions.items():
                require(original.get(pc) == operation, f"Category reorder native evidence changed at {method} {pc:#x}")
