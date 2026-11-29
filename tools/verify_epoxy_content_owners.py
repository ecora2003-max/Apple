"""Verify each fragment hook against the immediately preceding composed DEX."""
import argparse
import hashlib
from pathlib import Path
import subprocess
import tempfile

from build_refresh_fixture import ABSOLUTE_CODE_ADDRESS, DEX_ADDRESS, SOURCE_INDEX, TABLE_INDEX
from verify_baseline import require
from verify_search_owner import canonical

HOME = "Lcom/apple/android/music/listennow/ListenNowFragment;"
ALBUM = "Lcom/apple/android/music/collection/mediaapi/fragment/AlbumFragment;"
PLAYLIST = "Lcom/apple/android/music/collection/mediaapi/fragment/PlaylistFragment;"
HOME_BRIDGE = "Ltv/applemusic/navigation/content/HomeContentOwner;"
DETAIL_BRIDGE = "Ltv/applemusic/navigation/detail/LegacyDetailOwner;"
ATTACH = "(Ljava/lang/Object;Landroid/view/View;Ljava/lang/Object;)V"
DETACH = "(Ljava/lang/Object;)V"
VIEW = "(Landroid/view/LayoutInflater;Landroid/view/ViewGroup;Landroid/os/Bundle;)Landroid/view/View;"
ACTIVITY = "(Landroid/os/Bundle;)V"


def hook(pc, registers, owner, method, signature):
    return pc, f"{pc:04x}: invoke-static {{{registers}}}, {owner}.{method}:{signature}"


HOME_HOOKS = {
    (HOME, "onCreateView", VIEW): hook(0xa2, "v14, v0, v8", HOME_BRIDGE, "controllerAssigned", ATTACH),
    (HOME, "E1", "()V"): hook(0x18, "v5, v3, v0", HOME_BRIDGE, "controllerAssigned", ATTACH),
    (HOME, "z1", "()V"): hook(0x6b, "v7, v5, v1", HOME_BRIDGE, "controllerAssigned", ATTACH),
    (HOME, "onDestroyView", "()V"): hook(0, "v2", HOME_BRIDGE, "detach", DETACH),
}
DETAIL_HOOKS = {
    (ALBUM, "onActivityCreated", ACTIVITY): hook(0xa5, "v4, v1, v3", DETAIL_BRIDGE, "adapterAssigned", ATTACH),
    (PLAYLIST, "onActivityCreated", ACTIVITY): hook(0xd2, "v12, v0, v4", DETAIL_BRIDGE, "adapterAssigned", ATTACH),
    (ALBUM, "onDestroyView", "()V"): hook(0, "v3", DETAIL_BRIDGE, "detach", DETACH),
    (PLAYLIST, "onDestroyView", "()V"): hook(0, "v3", DETAIL_BRIDGE, "detach", DETACH),
}


def dump(build_tools, path, hooks):
    untouched = hashlib.sha256()
    targets = {}
    names = {(owner, name): signature for owner, name, signature in hooks}
    owner = ""
    target = None
    with tempfile.TemporaryFile() as errors:
        with subprocess.Popen([build_tools / "dexdump", "-d", path], stdout=subprocess.PIPE,
                              stderr=errors, text=True, errors="replace") as process:
            for raw in process.stdout:
                line = raw.strip()
                if line.startswith(("Processing ", "Opened ")):
                    continue
                if line.startswith("Class descriptor"):
                    owner = line.rsplit("'", 2)[1]
                    target = None
                elif line.startswith("name "):
                    name = line.rsplit("'", 2)[1]
                    expected = names.get((owner, name))
                    target = (owner, name, expected) if expected else None
                    if target:
                        require(target not in targets, f"Duplicate target method {target}")
                        targets[target] = ([], [])
                if target:
                    contract, code = targets[target]
                    if line.startswith(("type ", "access ", "registers ", "ins ", "outs ", "catches ")):
                        contract.append(line)
                    if "|" in line and DEX_ADDRESS.match(line):
                        item = line.split("|", 1)[1]
                        if not item.startswith("["):
                            code.append(item)
                    continue
                if "|" in line and DEX_ADDRESS.match(line):
                    line = TABLE_INDEX.sub("", ABSOLUTE_CODE_ADDRESS.sub("", line.split("|", 1)[1]))
                elif line.startswith("source_file_idx"):
                    line = SOURCE_INDEX.sub("source_file_idx:", line)
                untouched.update((line + "\n").encode())
            require(process.wait() == 0, "Could not read owner DEX")
        errors.seek(0)
        require(not errors.read().strip(), "Malformed owner DEX metadata")
    require(set(targets) == set(hooks), "Owner DEX targets missing")
    for (_, _, signature), (contract, code) in targets.items():
        require(any(signature in line for line in contract) and code, "Owner method descriptor changed")
    return untouched.digest(), targets


def verify_owner(build_tools, original, patched, hooks):
    old_digest, old_methods = dump(build_tools, original, hooks)
    new_digest, new_methods = dump(build_tools, patched, hooks)
    require(old_digest == new_digest, "DEX code outside the owner methods changed")
    for target, (position, expected) in hooks.items():
        old_contract, old_code = old_methods[target]
        new_contract, new_code = new_methods[target]
        if target == (HOME, "E1", "()V"):
            require("outs          : 2" in old_contract, "Unexpected original E1 outgoing register contract")
            old_contract = ["outs          : 3" if line == "outs          : 2" else line for line in old_contract]
        require(old_contract == new_contract, f"Owner method contract changed {target}")
        inserted = [line for line in new_code if int(line.split(": ", 1)[0], 16) == position]
        require(len(inserted) == 1 and TABLE_INDEX.sub("", inserted[0]) == expected,
                f"Bad owner hook {target}")
        require(canonical([line for line in new_code if line != inserted[0]], True, position)
                == canonical(old_code, False, position), f"Owner method original instructions changed {target}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("kind", choices=("home", "detail"))
    parser.add_argument("build_tools", type=Path)
    parser.add_argument("original", type=Path)
    parser.add_argument("patched", type=Path)
    args = parser.parse_args()
    verify_owner(args.build_tools, args.original, args.patched,
                 HOME_HOOKS if args.kind == "home" else DETAIL_HOOKS)
    print(f"{args.kind} owner hooks verified")
