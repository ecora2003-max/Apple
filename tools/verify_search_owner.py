"""Structural verification of the exact SearchLanding owner insertion and all untouched DEX code."""
import hashlib
import re
import subprocess
import tempfile

from build_refresh_fixture import ABSOLUTE_CODE_ADDRESS, DEX_ADDRESS, SOURCE_INDEX, TABLE_INDEX
from verify_baseline import require

OWNER = "Lcom/apple/android/music/search/fragments/activityfragment/SearchLandingFragment;"
TYPE = "(Landroid/view/View;Landroid/os/Bundle;)V"
BRIDGE = "Ltv/applemusic/navigation/search/SearchLandingOwner;"
SIGNATURE = "(Ljava/lang/Object;Landroid/view/View;Ljava/lang/Object;)V"
INSERTION = 0x49
UNITS = 3


def dump(build_tools, path):
    other = hashlib.sha256()
    methods = {name: ([], []) for name in ("onViewCreated", "onDestroyView")}
    owner = ""
    target = None
    with tempfile.TemporaryFile() as err:
        with subprocess.Popen([build_tools / "dexdump", "-d", path], stdout=subprocess.PIPE,
                              stderr=err, text=True, errors="replace") as process:
            for raw in process.stdout:
                line = raw.strip()
                if line.startswith(("Processing ", "Opened ")):
                    continue
                if line.startswith("Class descriptor"):
                    owner = line.rsplit("'", 2)[1]
                    target = None
                elif line.startswith("name "):
                    name = line.rsplit("'", 2)[1]
                    target = name if owner == OWNER and name in methods else None
                if target:
                    contract, code = methods[target]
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
                other.update((line + "\n").encode())
            require(process.wait() == 0, "Could not read search DEX")
        err.seek(0)
        require(not err.read().strip(), "Malformed search DEX metadata was reported")
    for name, descriptor in (("onViewCreated", TYPE), ("onDestroyView", "()V")):
        contract, code = methods[name]
        require(any(descriptor in line for line in contract) and code, f"Missing target search owner {name}")
    return other.digest(), methods


def canonical(code, patched=False, insertion=INSERTION):
    """Map relocated original PCs and branch destinations back to the original layout."""
    def previous(pc):
        if not patched or pc < insertion:
            return pc
        require(pc >= insertion + UNITS, "Original branch jumps into the injected hook")
        return pc - UNITS
    result = []
    for line in code:
        pc, ins = line.split(": ", 1)
        address = int(pc, 16)
        ins = TABLE_INDEX.sub("", ins)
        if ins.startswith(("if-", "goto")):
            branch = re.search(r"([0-9a-f]{4}) // ([+-][0-9a-f]+)$", ins)
            require(branch is not None, "Unexpected original branch syntax")
            destination = previous(int(branch[1], 16))
            ins = ins[:branch.start(1)] + f"{destination:04x}"
        result.append(f"{previous(address):04x}: {ins}")
    return result


def verify_owner(build_tools, original, patched):
    original_digest, original_methods = dump(build_tools, original)
    patched_digest, patched_methods = dump(build_tools, patched)
    require(original_digest == patched_digest, "DEX code outside SearchLanding owner changed (including Atmos)")
    expected = {
        "onViewCreated": (INSERTION, f"0049: invoke-static {{v5, v6, v7}}, {BRIDGE}.attach:{SIGNATURE}"),
        "onDestroyView": (0, f"0000: invoke-static {{v3}}, {BRIDGE}.detach:(Ljava/lang/Object;)V"),
    }
    for name, (position, hook) in expected.items():
        original_contract, original_code = original_methods[name]
        patched_contract, patched_code = patched_methods[name]
        require(original_contract == patched_contract, f"{name} signature/register/catch contract changed")
        inserted = [x for x in patched_code if int(x.split(": ", 1)[0], 16) == position]
        require(len(inserted) == 1 and TABLE_INDEX.sub("", inserted[0]) == hook,
                f"Unexpected {name} native owner hook")
        require(canonical([x for x in patched_code if x != inserted[0]], True, position)
                == canonical(original_code, False, position),
                f"Original {name} instructions or branch destinations changed")
