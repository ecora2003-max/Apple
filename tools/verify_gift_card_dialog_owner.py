"""Check exact original GiftCard lifecycle and the TV-only automatic-IME branch."""
from verify_baseline import require
from verify_compose_owner import BRANCH_TARGET, dump, normalize

FRAGMENT = "Lcom/apple/android/music/settings/fragment/GiftCardRedeemDialog;"
OWNER = "Ltv/applemusic/navigation/settings/GiftCardDialogOwner;"
ATTACH = f"{OWNER}.attach:(Ljava/lang/Object;Landroid/view/View;)Z"
CREATE = (FRAGMENT, "onCreateView",
          "(Landroid/view/LayoutInflater;Landroid/view/ViewGroup;Landroid/os/Bundle;)Landroid/view/View;")
HOOKS = {
    CREATE: {},
    (FRAGMENT, "onViewCreated", "(Landroid/view/View;Landroid/os/Bundle;)V"): {
        0x08: (3, (f"invoke-static {{v2, v3}}, {ATTACH}",)),
    },
    (FRAGMENT, "onDismiss", "(Landroid/content/DialogInterface;)V"): {
        0x16: (3, (f"invoke-static {{v2}}, {OWNER}.detach:(Ljava/lang/Object;)V",)),
    },
}


def strip_keyboard_guard(code):
    start, end = 0xB4, 0xBC
    expected = [
        (0xB4, "iget-object v1, v3, Landroidx/databinding/ViewDataBinding;.d:Landroid/view/View;"),
        (0xB6, f"invoke-static {{v2, v1}}, {ATTACH}"),
        (0xB9, "move-result v1"),
        (0xBA, "if-nez v1, 00d1 // +0017"),
    ]
    require([(pc, op) for pc, op in code if start <= pc < end] == expected,
            "Unexpected GiftCard native keyboard guard")

    def original_pc(pc):
        require(pc < start or pc >= end, "An original GiftCard branch enters the new guard")
        return pc if pc < start else pc - (end - start)

    remaining = []
    for pc, instruction in code:
        if start <= pc < end:
            continue
        if instruction.startswith(("if-", "goto")):
            target = BRANCH_TARGET.search(instruction)
            require(target is not None, "Invalid GiftCard branch")
            instruction = instruction[:target.start(1)] + f"{original_pc(int(target[1], 16)):04x}"
        require(not instruction.startswith(("packed-switch", "sparse-switch", "fill-array-data")),
                "Unexpected GiftCard branch payload")
        remaining.append((original_pc(pc), instruction))
    return remaining


def verify_gift_card_dialog_owner(build_tools, original, patched):
    original_digest, original_methods = dump(build_tools, original, HOOKS)
    patched_digest, patched_methods = dump(build_tools, patched, HOOKS)
    require(original_digest == patched_digest, "Native DEX outside the three GiftCard lifecycle methods changed")
    for method, hooks in HOOKS.items():
        original_contract, original_code = original_methods[method]
        patched_contract, patched_code = patched_methods[method]
        require(original_contract == patched_contract and "catches       : (none)" in original_contract,
                f"Unexpected GiftCard access/register/catch contract in {method}")
        stripped = strip_keyboard_guard(patched_code) if method == CREATE else normalize(patched_code, hooks)
        require(original_code and normalize(original_code, {}) == stripped,
                f"Original GiftCard operations or branch targets changed in {method}")
