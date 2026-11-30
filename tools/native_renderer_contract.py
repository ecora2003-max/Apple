"""Read-only native renderer contract comparison against the pinned original base APK."""

from pathlib import Path
import re
import shutil
import subprocess
import tempfile
import zipfile

from build_refresh_fixture import DEX_ADDRESS, TABLE_INDEX
from verify_baseline import check_archive_hash, require

ORIGINAL_BASE = "b0828e99ad00d24cb6e4443900b55a1e1938491a90b964aecf6b07d5f7ef1bfb"
PAYLOAD = re.compile(r"(?:packed-switch-data|sparse-switch-data|array-data) \((\d+) units\)")
POOL_SUFFIX = re.compile(TABLE_INDEX.pattern + r"$")
TRY_RANGE = re.compile(r"0x([0-9a-f]+) - 0x([0-9a-f]+)")
HANDLER = re.compile(r"(?:L[^;]+;|<any>) -> 0x([0-9a-f]+)")
MEMBER_META = ("access ", "value ", "registers ", "ins ", "outs ", "catches ")


def add_instruction(record, body, address, instruction, dex):
    pc, op = instruction.split(": ", 1)
    require(int(pc, 16) == body["next"] and not body["done"], "Incomplete native renderer instructions")
    location, words = address.split(":", 1)
    record.append(POOL_SUFFIX.sub("", instruction))
    if op.split(" ", 1)[0].endswith("-data"):
        match = PAYLOAD.fullmatch(op)
        require(match is not None, "Unknown native renderer payload format")
        units = int(match[1])
        dex.seek(int(location, 16))
        data = dex.read(units * 2)
        require(len(data) == units * 2, "Incomplete renderer contract payload")
        record.append(data)
    else:
        words = words.split()
        require(words and all(re.fullmatch(r"[0-9a-f]{4}", word) for word in words),
                "Incomplete native renderer instruction bytes")
        units = len(words)
    body["next"] += units


def read_contract(lines, dex, owners, whole=()):
    records = {}
    bodies = {}
    member = owner = body = None
    enabled = catches = False
    ranges_left, has_target = 0, False
    for raw in lines:
        if raw.startswith(b"Class #"):
            owner = None
        elif raw.startswith(b"  Class descriptor"):
            descriptor = raw.decode().split("'")[1]
            owner = descriptor if descriptor in owners else None
            if owner:
                require(owner not in records, f"Duplicate renderer contract class {owner}")
                records[owner] = []
                member = body = None
                enabled, catches = owner in whole, False
        if owner is None:
            continue
        line = raw.decode("utf-8", "surrogateescape").strip()
        if line.startswith("name "):
            body = None
            member = line.split("'")[1]
            enabled, catches = owner in whole, False
        elif line.startswith("type "):
            signature = line.split("'")[1]
            enabled = owner in whole or (member, signature) in owners[owner]
            if enabled:
                records[owner].append((member, signature))
                if signature.startswith("("):
                    key = (owner, member, signature)
                    require(key not in bodies, "Duplicate native renderer method")
                    body = bodies[key] = {"size": None, "next": 0, "done": False}
        elif enabled and line.startswith(MEMBER_META):
            records[owner].append(line)
            if body is not None and line.startswith("catches "):
                require(0 < body["next"] == body["size"], "Truncated native renderer method")
                count = line.split(":", 1)[1].strip()
                if count == "(none)":
                    body["done"] = True
                else:
                    require(count.isdecimal() and int(count) > 0, "Unknown native renderer catch table")
                    catches, ranges_left, has_target = True, int(count), True
        elif enabled and line.startswith("insns size "):
            size = re.fullmatch(r"insns size\s+: (\d+) 16-bit code units", line)
            require(body is not None and size is not None and body["size"] is None,
                    "Missing native renderer method size")
            body["size"] = int(size[1])
        elif enabled and catches and line.startswith("positions "):
            require(ranges_left == 0 and has_target, "Incomplete native renderer catch table")
            body["done"], catches = True, False
        elif enabled and catches and line:
            span = TRY_RANGE.fullmatch(line)
            target = HANDLER.fullmatch(line)
            if span:
                require(ranges_left > 0 and has_target
                        and 0 <= int(span[1], 16) < int(span[2], 16) <= body["size"],
                        "Invalid native renderer catch range")
                ranges_left -= 1
                has_target = False
                body["range"] = True
            else:
                require(target is not None and int(target[1], 16) < body["size"]
                        and "range" in body, "Invalid native renderer catch target")
                has_target = True
            records[owner].append(line)
        elif enabled and DEX_ADDRESS.match(line) and "|" in line:
            address, instruction = line.split("|", 1)
            if not instruction.startswith("["):
                require(body is not None and body["size"] is not None, "Unexpected crop instruction")
                add_instruction(records[owner], body, address, instruction, dex)
        elif member is None and (line.startswith(("Access flags ", "Superclass "))
                                 or line.startswith("#") and ": '" in line):
            records[owner].append(line)
    require(records.keys() == owners.keys(), "Missing original renderer contract class")
    for owner, methods in owners.items():
        require(all((owner, name, sig) in bodies for name, sig in methods),
                f"Missing exact original renderer method in {owner}")
    require(all(body["done"] for body in bodies.values()), "Incomplete native renderer method body")
    return records


def snapshot(build_tools, path, owners, whole):
    # Read switch/array bytes in full. dexdump prints their length and truncates the hex column.
    with path.open("rb") as dex, tempfile.TemporaryFile() as errors:
        with subprocess.Popen([build_tools / "dexdump", "-d", path], stdout=subprocess.PIPE,
                              stderr=errors) as proc:
            result = read_contract(proc.stdout, dex, owners, whole)
            require(proc.wait() == 0, "Could not read private renderer DEX")
        errors.seek(0)
        require(not errors.read(), "Unexpected crop DEX diagnostics")
    return result


def xml_contract(apk, resources):
    names = {Path(path).name for path in resources}
    entries = [entry for entry in apk.infolist() if entry.filename.startswith("res/")
               and Path(entry.filename).name in names]
    require(len(entries) == len(resources) and {entry.filename for entry in entries} == resources,
            "Native renderer layout/menu variant set changed")
    return {entry.filename: apk.read(entry) for entry in entries}


def verify_original_renderer(build_tools, original, candidate, contracts, resources, whole=()):
    check_archive_hash(original, ORIGINAL_BASE)
    with zipfile.ZipFile(original) as stock, zipfile.ZipFile(candidate) as tv, tempfile.TemporaryDirectory() as directory:
        require(xml_contract(stock, resources) == xml_contract(tv, resources), "Native renderer resources changed")
        path = Path(directory) / "renderer.dex"
        for name, owners in contracts.items():
            snapshots = []
            for archive in (stock, tv):
                matches = [entry for entry in archive.infolist() if entry.filename == name]
                require(len(matches) == 1, f"Missing or duplicate DEX for the renderer contract: {name}")
                with archive.open(matches[0]) as source, path.open("wb") as output:
                    shutil.copyfileobj(source, output)
                snapshots.append(snapshot(build_tools, path, owners, whole))
            before, after = snapshots
            for owner in owners:
                require(before[owner] == after[owner], f"Native renderer contract changed in {owner}")
