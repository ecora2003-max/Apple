"""Verify the pinned modal lifecycle/holder insertion and native window dispatch contract."""

import subprocess

from verify_baseline import require
from verify_compose_owner import dump, normalize

SHEET = "Lcom/apple/android/music/common/actionsheet/ActionSheetDialogFragment;"
DIALOG = "Lcom/apple/android/music/common/actionsheet/v;"
MATERIAL = "Lcom/google/android/material/bottomsheet/b;"
APPCOMPAT = "Lk/q;"
BRIDGE = "Ltv/applemusic/navigation/modal/PinnedActionSheetOwner;"
HOOKS = {
    ("Lcom/apple/android/music/common/t;", "r0", "(Landroidx/fragment/app/s;"
     "Lcom/apple/android/music/model/CollectionItemView;Lcom/apple/android/music/model/CollectionItemView;"
     "IZZZLcom/apple/android/music/common/actionsheet/J;)V"):
        {0x108: (3, (f"invoke-static {{v4, v3}}, {BRIDGE}.prepare:"
                    "(Ljava/lang/Object;Landroid/app/Activity;)V",))},
    (SHEET, "onViewCreated", "(Landroid/view/View;Landroid/os/Bundle;)V"):
        {0x3: (3, (f"invoke-static {{v0, v1}}, {BRIDGE}.attach:(Ljava/lang/Object;Landroid/view/View;)V",))},
    (SHEET, "onDestroyView", "()V"):
        {0: (3, (f"invoke-static {{v1}}, {BRIDGE}.detach:(Ljava/lang/Object;)V",))},
    ("LZ6/d;", "y", "(LZ6/d$b;I)V"):
        {0xEC: (3, (f"invoke-static {{v5, v6, v7, v1}}, {BRIDGE}.modelBound:"
                   "(Ljava/lang/Object;Ljava/lang/Object;ILjava/lang/Object;)V",))},
}
NATIVE_CLASSES = {
    SHEET, DIALOG, MATERIAL, APPCOMPAT, "Landroidx/fragment/app/DialogFragment;",
    "Lcom/google/android/material/bottomsheet/c;", "Le/l;", "Lk/p;",
}
ROW_BINDING = "Lq8/Ld;"


def verify_modal_owner(build_tools, original, patched):
    original_digest, original_methods = dump(build_tools, original, HOOKS)
    patched_digest, patched_methods = dump(build_tools, patched, HOOKS)
    require(original_digest == patched_digest,
            "DEX disassembly changed outside pinned modal lifecycle and holder methods")
    for method, hooks in HOOKS.items():
        original_contract, original_code = original_methods[method]
        patched_contract, patched_code = patched_methods[method]
        require(original_contract == patched_contract and "catches       : (none)" in original_contract,
                f"Native modal register/access/catch contract changed: {method}")
        require(original_code and normalize(original_code, {}) == normalize(patched_code, hooks),
                f"Original modal instructions or branch destinations changed: {method}")


def verify_modal_window_contract(build_tools, activity_dex, modal_dex, material_dex):
    """The exact dialog uses the final native AppCompat dispatch and leaves its key listener free."""
    classes = {}
    for path in (activity_dex, modal_dex, material_dex):
        current = None
        with subprocess.Popen([build_tools / "dexdump", "-d", path], stdout=subprocess.PIPE,
                              text=True, encoding="utf-8", errors="surrogateescape") as process:
            for raw in process.stdout:
                line = raw.strip()
                if line.startswith("Class descriptor"):
                    owner = line.rsplit("'", 2)[1]
                    require(owner not in classes, f"Duplicate native modal class {owner}")
                    current = classes.setdefault(owner, []) if owner in NATIVE_CLASSES | {ROW_BINDING} else None
                elif current is not None:
                    current.append(line)
            require(process.wait() == 0, "Could not inspect the original dialog window chain")
    require(classes.keys() == NATIVE_CLASSES | {ROW_BINDING}, "Incomplete original dialog window/row chain")
    for owner, parent in ((DIALOG, MATERIAL), (MATERIAL, APPCOMPAT), (APPCOMPAT, "Le/l;"),
                          ("Le/l;", "Landroid/app/Dialog;")):
        require(f"Superclass        : '{parent}'" in classes[owner],
                f"Original dialog superclass changed for {owner}")
    for owner, body in classes.items():
        require(not any("setOnKeyListener" in line for line in body),
                f"Original key-listener ownership changed for {owner}")
    appcompat = classes[APPCOMPAT]
    method = appcompat.index("name          : 'dispatchKeyEvent'")
    require(appcompat[method + 1] == "type          : '(Landroid/view/KeyEvent;)Z'"
            and appcompat[method + 2] == "access        : 0x0011 (PUBLIC FINAL)"
            and any("|000f: invoke-super {v1, v2}, Landroid/app/Dialog;.dispatchKeyEvent:"
                    "(Landroid/view/KeyEvent;)Z" in line for line in appcompat[method:method + 18]),
            "Native dialog does not reach its platform key listener")
    row = classes[ROW_BINDING]
    require(any("Lq8/Kd;.a0:Landroid/widget/LinearLayout;" in line for line in row)
            and any("|0212: invoke-virtual {v0, v4}, Landroid/view/View;.setOnClickListener:"
                    "(Landroid/view/View$OnClickListener;)V" in line for line in row)
            and any("|0008: invoke-interface {v3, v0, v2, v1}, Lcom/apple/android/music/common/U0;.z:"
                    "(ILandroid/view/View;Lcom/apple/android/music/model/CollectionItemView;)V" in line
                    for line in row),
            "Native action sheet row no longer forwards its click to its original controller")
