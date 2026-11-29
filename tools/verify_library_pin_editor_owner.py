"""Verify the native Library pin remove hooks and unchanged surrounding instructions."""
from pathlib import Path
import sys

from verify_baseline import require
from verify_compose_owner import dump
from verify_library_content_owner import normalize

PREFIX = "Lcom/apple/android/music/library3/"
FRAGMENT = PREFIX + "LibraryComposeContentFragment;"
MEDIA = "Lcom/apple/android/music/mediaapi/models/MediaEntity;"
BRIDGE = "Ltv/applemusic/navigation/library/LibraryPinEditorOwner;"
O = "Ljava/lang/Object;"


def call(name, parameters, registers, result="V"):
    return f"invoke-static {{{registers}}}, {BRIDGE}.{name}:({parameters}){result}"


def hook(pc, name, parameters, registers):
    return {pc: (3, [(0, call(name, parameters, registers))])}


HOOKS = {
    (FRAGMENT, "w1", "(Lz0/m;I)V"): hook(0x544, "grid", O * 3, "v11, v4, v12"),
    (PREFIX + "f;", "invoke", f"({O}){O}"): hook(0x2D4, "model", O * 2, "v1, v6"),
    (FRAGMENT, "onHiddenChanged", "(Z)V"): hook(9, "hidden", O + "Z", "v0, v1"),
    (FRAGMENT, "onDestroyView", "()V"): hook(6, "detach", O, "v4"),
    (PREFIX + "librarypin/LibraryPinKt;", "b", f"(LDk/q;{MEDIA}Lpi/a;Lpi/a;Lpi/a;ZLpi/l;Lz0/m;I)V"): {
        0x49A: (12, [(0, "move-object/from16 v3, v16"),
                     (2, "move-object/from16 v8, v20"),
                     (4, "move-object/from16 v1, v50"),
                     (6, call("removeBadge", O * 5, "v3, v8, v1, v2, v15", O)),
                     (9, "move-result-object v16"),
                     (10, "check-cast v16, LO0/i;")]),
    },
}


def verify_library_pin_editor_owner(build_tools, original, patched):
    before, methods_before = dump(build_tools, original, HOOKS)
    after, methods_after = dump(build_tools, patched, HOOKS)
    require(before == after, "Changes outside the pinned Library pin editing methods")
    for method, hooks in HOOKS.items():
        old_contract, old_code = methods_before[method]
        new_contract, new_code = methods_after[method]
        require(old_contract == new_contract
                and sum(line.startswith("catches ") and line.endswith(": (none)") for line in old_contract) == 1,
                f"Native pin editor method contract changed: {method}")
        require(normalize(old_code, {}) == normalize(new_code, hooks),
                f"Original pin editor instructions or branches changed: {method}")


if __name__ == "__main__":
    if len(sys.argv) != 4:
        sys.exit("Usage: verify_library_pin_editor_owner.py BUILD_TOOLS ORIGINAL_DEX PATCHED_DEX")
    verify_library_pin_editor_owner(*(Path(arg) for arg in sys.argv[1:]))
    print("Library pin editor hooks and unchanged original DEX verified.")
