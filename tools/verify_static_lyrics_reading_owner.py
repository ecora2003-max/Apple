"""Verify the static lyrics lifecycle and every unmodified DEX instruction."""

import sys
from pathlib import Path

from verify_baseline import require
from verify_compose_owner import dump, verify_pair

FRAGMENT = "Lcom/apple/android/music/lyrics/StaticLyricsFragment;"
OWNER = "Ltv/applemusic/navigation/special/StaticLyricsReadingOwner;"
NATIVE_ADAPTER = "Lcom/apple/android/music/lyrics/a;"
HOOKS = {
    (FRAGMENT, "onResume", "()V"): {
        0x03: (3, (f"invoke-static {{v3}}, {OWNER}.resume:(Ljava/lang/Object;)V",)),
    },
    (FRAGMENT, "onPause", "()V"): {
        0x00: (3, (f"invoke-static {{v4}}, {OWNER}.pause:(Ljava/lang/Object;)V",)),
    },
}

MODEL_PINS = {
    (FRAGMENT, "getRecyclerView", "()Landroidx/recyclerview/widget/RecyclerView;"): {
        0x02: "iget-object v0, v0, Lq8/B5;.X:Landroidx/recyclerview/widget/RecyclerView;",
    },
    (NATIVE_ADAPTER, "d", "()I"): {
        0x08: "sget-object v1, Lcom/apple/android/music/lyrics/b;.SUCCESS:Lcom/apple/android/music/lyrics/b;",
        0x0c: f"iget-object v3, v3, {NATIVE_ADAPTER}.g:[Ljava/lang/String;",
        0x0e: "array-length v3, v3",
        0x0f: "add-int/2addr v3, v2",
    },
    (NATIVE_ADAPTER, "f", "(I)I"): {
        0x14: "const/4 v0, #int 1 // #1",
        0x15: "sub-int/2addr v2, v0",
        0x19: "const/4 v2, #int 4 // #4",
    },
    ("Lq8/C9;", "a", "(Landroid/view/View;I)V"): {
        0x08: "invoke-virtual {v3, v2, v1, v0}, Lcom/apple/android/music/common/actionsheet/e;.A0:"
              "(Landroid/view/View;Lcom/apple/android/music/model/CollectionItemView;Ljava/lang/Boolean;)V",
    },
    ("Lq8/C9;", "l", "()V"): {
        0x0f: "iget-object v0, v6, Lq8/B9;.X:Lcom/apple/android/music/common/views/CustomTextView;",
        0x13: "invoke-virtual {v0, v6}, Landroid/view/View;.setOnClickListener:(Landroid/view/View$OnClickListener;)V",
    },
}


def verify_static_lyrics_reading_owner(build_tools, original, patched):
    verify_pair(build_tools, original, patched, HOOKS)
    _, methods = dump(build_tools, original, MODEL_PINS)
    for method, pins in MODEL_PINS.items():
        _, code = methods[method]
        instructions = dict(code)
        for pc, expected in pins.items():
            require(instructions.get(pc) == expected,
                    f"Static lyrics native binding changed at {method} + {pc:#x}")


if __name__ == "__main__":
    if len(sys.argv) != 4:
        sys.exit("Usage: verify_static_lyrics_reading_owner.py BUILD_TOOLS ORIGINAL_DEX PATCHED_DEX")
    verify_static_lyrics_reading_owner(*(Path(arg) for arg in sys.argv[1:]))
    print("Static lyrics lifecycle hooks and unchanged original DEX verified.")
