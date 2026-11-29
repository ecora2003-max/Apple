"""Verify original player effects and exact bridge calls against the preceding classes2 DEX."""

import hashlib
import re
import subprocess
import tempfile

from build_refresh_fixture import ABSOLUTE_CODE_ADDRESS, DEX_ADDRESS, SOURCE_INDEX, TABLE_INDEX
from verify_baseline import require

FRAGMENT = "Lcom/apple/android/music/player/fragment/PlayerMainFragment;"
CALLBACK = FRAGMENT.replace(";", "$i;")
BRIDGE = "Ltv/applemusic/navigation/player/MiniPlayerOwner;"
NATIVE_ROOT = "Landroidx/databinding/ViewDataBinding;.d:Landroid/view/View;"
CREATE = (FRAGMENT, "onCreateView",
          "(Landroid/view/LayoutInflater;Landroid/view/ViewGroup;Landroid/os/Bundle;)Landroid/view/View;")
DESTROY = (FRAGMENT, "onDestroyView", "()V")
STATE = (CALLBACK, "c", "(Landroid/view/View;I)V")
RENDER = ("Lq8/a5;", "l", "()V")

HOOKS = {
    CREATE: (0x1A4, 9, {
        0: f"iget-object v0, v6, {FRAGMENT}.c:Lcom/google/android/material/bottomsheet/BottomSheetBehavior;",
        2: f"iget-object v1, v6, {FRAGMENT}.d:Lq8/Z4;",
        4: f"iget-object v1, v1, {NATIVE_ROOT}",
        6: f"invoke-static {{v6, v1, v0}}, {BRIDGE}.attach:(Ljava/lang/Object;Landroid/view/View;Ljava/lang/Object;)V",
    }),
    DESTROY: (0, 3, {0: f"invoke-static {{v3}}, {BRIDGE}.detach:(Ljava/lang/Object;)V"}),
    STATE: (2, 3, {0: f"invoke-static {{v0}}, {BRIDGE}.stateChanged:(Ljava/lang/Object;)V"}),
    RENDER: (0x167, 5, {
        0: f"iget-object v0, v1, {NATIVE_ROOT}",
        2: f"invoke-static {{v0}}, {BRIDGE}.rendered:(Landroid/view/View;)V",
    }),
}
BRANCH = re.compile(r"([0-9a-f]{4,}) // [+-][0-9a-f]+$")
CATCH = re.compile(r"0x([0-9a-f]+)")


def dump(build_tools, path):
    unchanged = hashlib.sha256()
    methods = {}
    owner = name = ""
    current = None
    catch_data = False
    with tempfile.TemporaryFile() as stderr:
        with subprocess.Popen([build_tools / "dexdump", "-d", path], stdout=subprocess.PIPE,
                              stderr=stderr, text=True, encoding="utf-8", errors="surrogateescape") as process:
            for raw in process.stdout:
                line = raw.strip()
                if line.startswith(("Processing ", "Opened ")):
                    continue
                if line.startswith("Class descriptor"):
                    owner = line.rsplit("'", 2)[1]
                    current = None
                elif line.startswith("name "):
                    name = line.rsplit("'", 2)[1]
                    current = None
                elif line.startswith("type "):
                    target = (owner, name, line.rsplit("'", 2)[1])
                    if target in HOOKS:
                        require(target not in methods, f"Duplicate player target {target}")
                        current = methods[target] = ([], {}, [])
                        catch_data = False
                if current is not None:
                    contract, instructions, catches = current
                    if line.startswith(("type ", "access ", "registers ", "ins ", "outs ", "catches ")):
                        contract.append(line)
                    if "|" in line and DEX_ADDRESS.match(line):
                        operation = line.split("|", 1)[1]
                        if not operation.startswith("["):
                            pc, op = operation.split(": ", 1)
                            instructions[int(pc, 16)] = TABLE_INDEX.sub("", op)
                    elif line.startswith("catches "):
                        catch_data = True
                    elif line.startswith("positions "):
                        catch_data = False
                    elif catch_data:
                        catches.append(line)
                    continue
                if "|" in line and DEX_ADDRESS.match(line):
                    line = TABLE_INDEX.sub("", ABSOLUTE_CODE_ADDRESS.sub("", line.split("|", 1)[1]))
                elif line.startswith("source_file_idx"):
                    line = SOURCE_INDEX.sub("source_file_idx:", line)
                unchanged.update((line + "\n").encode("utf-8", "surrogateescape"))
            require(process.wait() == 0, f"Could not disassemble player DEX {path.name}")
        stderr.seek(0)
        require(not stderr.read().strip(), f"Malformed metadata in player DEX {path.name}")
    require(methods.keys() == HOOKS.keys(), f"Missing exact player hook method in {path.name}")
    return unchanged.digest(), methods


def normalize(instructions, catches, method, patched):
    at, units, expected = HOOKS[method]

    def relocate(pc, *, branch_at=None):
        if not patched or pc < at:
            return pc
        if method == CREATE and branch_at == 0x190:
            require(pc == at, "Original inflate alternate path skips mini-player attach")
            return at
        require(pc >= at + units, "An unexpected native branch targets the inserted player hook")
        return pc - units

    if patched:
        inserted = {pc - at: op for pc, op in instructions.items() if at <= pc < at + units}
        require(inserted == expected, f"Unexpected player hook at {method}, PC {at:#x}")

    code = {}
    for pc, instruction in instructions.items():
        if patched and at <= pc < at + units:
            continue
        if instruction.startswith(("if-", "goto")):
            target = BRANCH.search(instruction)
            require(target is not None, "Unexpected player branch syntax")
            destination = relocate(int(target[1], 16), branch_at=pc)
            instruction = instruction[:target.start(1)] + f"{destination:04x}"
        require(not instruction.startswith(("packed-switch", "sparse-switch", "fill-array-data")),
                "Unexpected native player dispatch table")
        code[relocate(pc)] = instruction
    tables = [CATCH.sub(lambda match: f"0x{relocate(int(match[1], 16)):04x}", line) for line in catches]
    return code, tables


def verify_mini_player_owner(build_tools, original, patched):
    original_digest, original_methods = dump(build_tools, original)
    patched_digest, patched_methods = dump(build_tools, patched)
    require(original_digest == patched_digest, "Changed classes2 DEX outside the four original player methods")
    for method, (contract, code, catches) in original_methods.items():
        next_contract, next_code, next_catches = patched_methods[method]
        require(contract == next_contract, f"Changed original player access/register/exception contract: {method}")
        require(code and normalize(code, catches, method, False) == normalize(next_code, next_catches, method, True),
                f"Changed original player instructions, branches or exception handlers: {method}")


if __name__ == "__main__":
    import argparse
    from pathlib import Path

    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("original", type=Path)
    parser.add_argument("patched", type=Path)
    parser.add_argument("--build-tools", type=Path, required=True)
    args = parser.parse_args()
    verify_mini_player_owner(args.build_tools, args.original, args.patched)
    print("Mini-player DEX owner checks passed.")
