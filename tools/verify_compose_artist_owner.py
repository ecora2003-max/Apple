"""Verify the pinned Artist header, lazy model and native action modifier hooks."""
import argparse
import hashlib
from pathlib import Path
import re
import struct
import subprocess
import tempfile

from build_refresh_fixture import ABSOLUTE_CODE_ADDRESS, DEX_ADDRESS, SOURCE_INDEX, TABLE_INDEX
from verify_baseline import require

BRIDGE = "Ltv/applemusic/navigation/compose/ArtistContentOwner;"
INVOKE = "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"
HEADER = "(Ljava/lang/Object;Ljava/lang/Object;)V"
RENDER_ACTIONS = "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V"
CONTROLS = "(LO0/i;LO0/i;FZLpi/a;JJFILa1/j;LH0/h;Lz0/m;II)V"
DECORATE = "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Z)Ljava/lang/Object;"

def call(registers, method, signature):
    return f"invoke-static {{{registers}}}, {BRIDGE}.{method}:{signature}"


MODEL_HOOKS = {
    ("Lla/T;", "invoke", INVOKE): [(0xda, 3, [call("v0, v6", "header", HEADER)])],
    ("Lla/U;", "invoke", INVOKE): [(0xdf, 3, [call("v0, v7", "header", HEADER)])],
    ("Lla/I0;", "d", "(Lla/C0;Lnh/w;LO0/i$a;Lz0/m;I)V"):
        [(0x227, 3, [call("v0, v6, v7, v8", "renderActions", RENDER_ACTIONS)])],
    ("Lla/I0;", "f", "(Lla/C0;Lnh/w;FLz0/m;I)V"):
        [(0x24b, 3, [call("v0, v6, v7, v8", "renderActions", RENDER_ACTIONS)])],
    ("Lla/M;", "c", "(Lcom/apple/android/music/profiles2/ArtistViewModel;Lcom/apple/android/music/collection/mediaapi/controller/b;Lcom/apple/android/music/mediaapi/models/MediaEntity;Lla/s2;ZLjava/lang/String;Ljava/lang/String;Ljava/lang/String;Lnh/w;Lla/d;Lz0/m;I)V"):
        [(0x55c, 3, [call("v7, v14", "attachState", HEADER)])],
    ("Lla/z;", "invoke", "(Ljava/lang/Object;)Ljava/lang/Object;"):
        [(0x6, 3, [call("v0, v1", "beginContent", HEADER)]),
         (0x709, 5, ["move-object/from16 v1, v43", call("v1", "completeContent", "(Ljava/lang/Object;)V")])],
    ("Lla/x1;", "a", "(LO0/i;ILjava/util/List;LW8/d;ZLjava/lang/String;Lpi/q;Lpi/p;ZLz0/m;I)V"):
        [(0x1b4, 9, ["move-object/from16 v5, v16", call("v11, v5, v6", "decorateTrack", "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"),
                    "move-result-object v11", "check-cast v11, LO0/i;", "const/4 v5, #int 0 // #0"])],
}
CONTROL_HOOKS = {
    ("LRb/c0;", "a", CONTROLS): [(0x21f, 6,
        [call("v4, v8, v1, v5", "decorate", DECORATE), "move-result-object v4", "check-cast v4, LO0/i;"])],
    ("LRb/S3;", "a", "(LU/H;LO0/i;LO0/i;Ljava/lang/String;Ljava/util/List;Ljava/lang/String;LQb/C;IFLpi/a;Lpi/q;Lpi/p;I)V"):
        [(0x5e, 3, [call("v0, v13", "title", HEADER)]),
         (0x8c, 3, [call("v0, v9, v1", "tracks", "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V")])],
    ("LRb/N3;", "invoke", INVOKE): [(0x32, 6, [call("v0, v4, v5", "decorateTitle", "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"),
         "move-result-object v0", "check-cast v0, LO0/i;"])],
}


def dump(build_tools, path, hooks):
    """Match class, method and signature. Obfuscated fields can have the same name."""
    unchanged = hashlib.sha256()
    targets = {}
    methods = {(owner, name) for owner, name, _ in hooks}
    owner, waiting, target = "", None, None
    binary = path.read_bytes()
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
                    target = None
                    if (owner, name) in methods:
                        waiting = (name, line)
                        continue
                if waiting is not None:
                    require(line.startswith("type "), "Missing method/field signature")
                    name, name_line = waiting
                    waiting = None
                    signature = line.rsplit("'", 2)[1]
                    key = (owner, name, signature)
                    if key in hooks:
                        require(key not in targets, f"Duplicate artist method {key}")
                        target = key
                        targets[key] = ([], [], {})
                    else:
                        unchanged.update((name_line + "\n").encode())
                if target:
                    contract, code, switches = targets[target]
                    if line.startswith(("type ", "access ", "registers ", "ins ", "outs ", "catches ")):
                        contract.append(line)
                    if "|" in line and DEX_ADDRESS.match(line):
                        item = line.split("|", 1)[1]
                        if not item.startswith("["):
                            code.append(item)
                            pc, instruction = item.split(": ", 1)
                            if instruction.startswith("sparse-switch-data"):
                                address = int(line.split(":", 1)[0], 16)
                                header, count = struct.unpack_from("<HH", binary, address)
                                require(header == 0x0200, "Wrong sparse-switch payload identifier")
                                keys = struct.unpack_from(f"<{count}i", binary, address + 4)
                                destinations = struct.unpack_from(f"<{count}i", binary, address + 4 + 4 * count)
                                switches[int(pc, 16)] = list(zip(keys, destinations))
                    continue
                if "|" in line and DEX_ADDRESS.match(line):
                    line = TABLE_INDEX.sub("", ABSOLUTE_CODE_ADDRESS.sub("", line.split("|", 1)[1]))
                elif line.startswith("source_file_idx"):
                    line = SOURCE_INDEX.sub("source_file_idx:", line)
                unchanged.update((line + "\n").encode())
            require(process.wait() == 0, "Could not read Artist DEX")
        errors.seek(0)
        require(not errors.read().strip(), "Malformed Artist DEX")
    require(set(targets) == set(hooks), "Missing Artist DEX targets")
    return unchanged.digest(), targets


def normalize(code, edits, switches):
    def original(address):
        shift = 0
        for position, units, _ in edits:
            require(address < position or address >= position + units, "Original branch enters artist hook")
            if address >= position + units:
                shift += units
        return address - shift

    result = []
    for line in code:
        address, instruction = line.split(": ", 1)
        instruction = TABLE_INDEX.sub("", instruction)
        if instruction.startswith("sparse-switch "):
            branch = re.search(r"([0-9a-f]{8}) // ([+-][0-9a-f]+)$", instruction)
            require(branch is not None, "Unexpected sparse-switch syntax")
            payload = int(branch[1], 16)
            require(payload in switches, "Missing sparse-switch cases")
            cases = [(key, original(int(address, 16) + target)) for key, target in switches[payload]]
            instruction = instruction[:branch.start(1)] + f"{original(payload):04x} cases={cases}"
        if instruction.startswith(("if-", "goto")):
            branch = re.search(r"([0-9a-f]{4}) // ([+-][0-9a-f]+)$", instruction)
            require(branch is not None, "Unexpected artist branch syntax")
            instruction = instruction[:branch.start(1)] + f"{original(int(branch[1], 16)):04x}"
        result.append(f"{original(int(address, 16)):04x}: {instruction}")
    return result


def verify(build_tools, original, patched, hooks):
    before_digest, before = dump(build_tools, original, hooks)
    after_digest, after = dump(build_tools, patched, hooks)
    require(before_digest == after_digest, "DEX code outside standalone artist target methods changed")
    for target, edits in hooks.items():
        old_contract, original_code, old_switches = before[target]
        new_contract, patched_code, new_switches = after[target]
        require(old_contract == new_contract, f"Artist method contract changed: {target}")
        retained = list(patched_code)
        for position, units, instructions in edits:
            parsed = [tuple(line.split(": ", 1)) for line in retained]
            inserted = [TABLE_INDEX.sub("", ins) for pc, ins in parsed if position <= int(pc, 16) < position + units]
            retained = [f"{pc}: {ins}" for pc, ins in parsed if not position <= int(pc, 16) < position + units]
            require(inserted == instructions, f"Artist hook instructions changed: {target}")
        require(normalize(retained, edits, new_switches) == normalize(original_code, [], old_switches),
                f"Original artist method instructions changed: {target}")



if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for item in ("build_tools", "before2", "before3", "after2", "after3"):
        parser.add_argument(item, type=Path)
    args = parser.parse_args()
    verify(args.build_tools, args.before2, args.after2, MODEL_HOOKS)
    verify(args.build_tools, args.before3, args.after3, CONTROL_HOOKS)
    print("Artist native content DEX hooks verified")
