"""Pin the original callback and native stable-key source used by TV pin movement."""
from verify_baseline import require
from verify_compose_owner import dump

MOVE = "Lcom/apple/android/music/library3/LibraryComposeContentFragment$j;"
FACTORY = "Lcom/apple/android/music/library3/m;"
OBJECT = "Ljava/lang/Object;"

PIN_REORDER = {
    (MOVE, "invoke", f"({OBJECT * 4}){OBJECT}"): {
        0x02: "check-cast v4, LV/m;",
        0x04: "check-cast v5, LV/m;",
        0x0A: f"iget-object v0, v2, {MOVE}.c:Lz0/p0;",
        0x0C: f"iget-object v1, v2, {MOVE}.d:Lz0/n0;",
        0x0E: f"iget-object v2, v2, {MOVE}.e:Lcom/apple/android/music/library3/LibraryComposeContentFragment;",
        0x13: f"iput-object v4, v3, {MOVE}.a:LV/m;",
        0x15: f"iput-object v5, v3, {MOVE}.b:LV/m;",
        0x19: f"invoke-virtual {{v3, v2}}, {MOVE}.invokeSuspend:({OBJECT}){OBJECT}",
    },
    (MOVE, "invokeSuspend", f"({OBJECT}){OBJECT}"): {
        0x19: "invoke-interface {v5}, LV/m;.getIndex:()I",
        0x1F: "invoke-interface {v2}, Lz0/n0;.n:()I",
        0x24: "invoke-interface {v0}, LV/m;.getIndex:()I",
        0x28: "invoke-interface {v2}, Lz0/n0;.n:()I",
        0x2D: "invoke-static {v1, v5, v0}, Lcom/apple/android/music/utils/ExtensionsKt;.s:(Ljava/util/ArrayList;II)V",
        0x36: "invoke-virtual {v4, v1}, Lcom/apple/android/music/library2/LibraryViewModel;.notifyPinItemsChanged:(Ljava/util/List;)V",
    },
    (FACTORY, "invoke", f"({OBJECT}){OBJECT}"): {},
}


def verify_library_pin_reorder(build_tools, library):
    _, methods = dump(build_tools, library, PIN_REORDER)
    for method, expected in PIN_REORDER.items():
        _, code = methods[method]
        if method[0] == FACTORY:
            calls = [op for _, op in code if op.startswith("invoke-")]
            require(any("Ljava/util/List;.get:(I)Ljava/lang/Object;" in op for op in calls),
                    "Pin identity factory no longer indexes its native model")
            require(any("Lb3/k;.invoke:(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;" in op for op in calls),
                    "Pin identity factory no longer calls the original key action")
        else:
            original = dict(code)
            for pc, operation in expected.items():
                require(original.get(pc) == operation, f"Pin reorder native evidence changed at {method} {pc:#x}")
