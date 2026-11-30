"""Compare the native crop editor, local menu and shared photo launchers with Apple Music 7.0.0."""

import argparse
from pathlib import Path
import re
import shutil
import subprocess
import tempfile
import zipfile

from build_refresh_fixture import DEX_ADDRESS, TABLE_INDEX
from verify_baseline import check_archive_hash, require

ORIGINAL_BASE = "b0828e99ad00d24cb6e4443900b55a1e1938491a90b964aecf6b07d5f7ef1bfb"
MUSIC = "Lcom/apple/android/music/"
ACTIVITY = MUSIC + "common/activity/"
CROP = ACTIVITY + "ChoosePictureActivity"
VIEW = MUSIC + "common/views/PanningZoomView"
RESOURCES = {
    "res/layout/fragment_choose_picture.xml",
    "res/layout/toolbar_actionbar.xml",
    "res/menu/activity_userprofile_edit.xml",
}
MENU = "(Landroid/view/Menu;)Z"
MENU_ITEM = "(Landroid/view/MenuItem;)Z"
CLICK = "(Landroid/view/View;)V"
OBJECT = "(Ljava/lang/Object;)V"
# At least these exact executable signatures must exist in each inspected class.
OWNERS = {
    "classes.dex": {"Landroidx/appcompat/view/menu/ActionMenuItemView;": {("onClick", CLICK)}},
    "classes2.dex": {
        CROP + ";": {("onOptionsItemSelected", MENU_ITEM)},
        CROP + "$a;": {("onPostExecute", OBJECT)}, CROP + "$b;": {("onPostExecute", OBJECT)},
        VIEW + ";": {("onTouchEvent", "(Landroid/view/MotionEvent;)Z")},
        VIEW + "$a;": {("onScale", "(Landroid/view/ScaleGestureDetector;)Z")},
        ACTIVITY + "A;": {("run", "()V")},
        ACTIVITY + "BaseActivity;": {("onCreateOptionsMenu", MENU), ("onPrepareOptionsMenu", MENU),
                                     ("onOptionsItemSelected", MENU_ITEM)},
    },
    "classes3.dex": {
        "LRb/m1;": {("d", OBJECT)}, "LRb/n1;": {("d", OBJECT)},
        "LRa/j;": {("invoke", "()Ljava/lang/Object;")}, "Lab/e;": {("onClick", CLICK)},
    },
}
WHOLE_CLASSES = {CROP + ";", CROP + "$a;", CROP + "$b;", VIEW + ";", VIEW + "$a;",
                 "Landroidx/appcompat/view/menu/ActionMenuItemView;"}
PAYLOAD = re.compile(r"(?:packed-switch-data|sparse-switch-data|array-data) \((\d+) units\)")
POOL_SUFFIX = re.compile(TABLE_INDEX.pattern + r"$")
TRY_RANGE = re.compile(r"0x([0-9a-f]+) - 0x([0-9a-f]+)")
HANDLER = re.compile(r"(?:L[^;]+;|<any>) -> 0x([0-9a-f]+)")
MEMBER_META = ("access ", "value ", "registers ", "ins ", "outs ", "catches ")


def add_instruction(record, body, address, instruction, dex):
    pc, op = instruction.split(": ", 1)
    require(int(pc, 16) == body["next"] and not body["done"], "Incomplete native crop instructions")
    location, words = address.split(":", 1)
    record.append(POOL_SUFFIX.sub("", instruction))
    if op.split(" ", 1)[0].endswith("-data"):
        match = PAYLOAD.fullmatch(op)
        require(match is not None, "Unknown native crop payload format")
        units = int(match[1])
        dex.seek(int(location, 16))
        data = dex.read(units * 2)
        require(len(data) == units * 2, "Incomplete crop contract payload")
        record.append(data)
    else:
        words = words.split()
        require(words and all(re.fullmatch(r"[0-9a-f]{4}", word) for word in words),
                "Incomplete native crop instruction bytes")
        units = len(words)
    body["next"] += units


def read_contract(lines, dex, owners, whole=WHOLE_CLASSES):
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
                require(owner not in records, f"Duplicate crop contract class {owner}")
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
                    require(key not in bodies, "Duplicate native crop method")
                    body = bodies[key] = {"size": None, "next": 0, "done": False}
        elif enabled and line.startswith(MEMBER_META):
            records[owner].append(line)
            if body is not None and line.startswith("catches "):
                require(0 < body["next"] == body["size"], "Truncated native crop method")
                count = line.split(":", 1)[1].strip()
                if count == "(none)":
                    body["done"] = True
                else:
                    require(count.isdecimal() and int(count) > 0, "Unknown native crop catch table")
                    catches, ranges_left, has_target = True, int(count), True
        elif enabled and line.startswith("insns size "):
            size = re.fullmatch(r"insns size\s+: (\d+) 16-bit code units", line)
            require(body is not None and size is not None and body["size"] is None,
                    "Missing native crop method size")
            body["size"] = int(size[1])
        elif enabled and catches and line.startswith("positions "):
            require(ranges_left == 0 and has_target, "Incomplete native crop catch table")
            body["done"], catches = True, False
        elif enabled and catches and line:
            span = TRY_RANGE.fullmatch(line)
            target = HANDLER.fullmatch(line)
            if span:
                require(ranges_left > 0 and has_target
                        and 0 <= int(span[1], 16) < int(span[2], 16) <= body["size"],
                        "Invalid native crop catch range")
                ranges_left -= 1
                has_target = False
                body["range"] = True
            else:
                require(target is not None and int(target[1], 16) < body["size"]
                        and "range" in body, "Invalid native crop catch target")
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
    require(records.keys() == owners.keys(), "Missing original crop contract class")
    for owner, methods in owners.items():
        require(all((owner, name, sig) in bodies for name, sig in methods),
                f"Missing exact original crop method in {owner}")
    require(all(body["done"] for body in bodies.values()), "Incomplete native crop method body")
    return records


def snapshot(build_tools, path, owners):
    # Read switch/array bytes in full. dexdump prints their length and truncates the hex column.
    with path.open("rb") as dex, tempfile.TemporaryFile() as errors:
        with subprocess.Popen([build_tools / "dexdump", "-d", path], stdout=subprocess.PIPE,
                              stderr=errors) as proc:
            result = read_contract(proc.stdout, dex, owners)
            require(proc.wait() == 0, "Could not read private crop DEX")
        errors.seek(0)
        require(not errors.read(), "Unexpected crop DEX diagnostics")
    return result


def xml_contract(apk):
    names = {Path(path).name for path in RESOURCES}
    entries = [entry for entry in apk.infolist() if entry.filename.startswith("res/")
               and Path(entry.filename).name in names]
    require(len(entries) == len(RESOURCES) and {entry.filename for entry in entries} == RESOURCES,
            "Native crop layout/menu variant set changed")
    return {entry.filename: apk.read(entry) for entry in entries}


def verify(build_tools, original, candidate):
    check_archive_hash(original, ORIGINAL_BASE)
    with zipfile.ZipFile(original) as stock, zipfile.ZipFile(candidate) as tv, tempfile.TemporaryDirectory() as directory:
        require(xml_contract(stock) == xml_contract(tv), "Native crop layout, local toolbar or menu changed")
        path = Path(directory) / "crop.dex"
        for name, owners in OWNERS.items():
            snapshots = []
            for archive in (stock, tv):
                matches = [entry for entry in archive.infolist() if entry.filename == name]
                require(len(matches) == 1, f"Missing or duplicate DEX for the crop contract: {name}")
                with archive.open(matches[0]) as source, path.open("wb") as output:
                    shutil.copyfileobj(source, output)
                snapshots.append(snapshot(build_tools, path, owners))
            before, after = snapshots
            for owner in owners:
                require(before[owner] == after[owner], f"Native crop contract changed in {owner}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--build-tools", type=Path, required=True)
    parser.add_argument("original_base_apk", type=Path, help="base.apk from the verified original APKM")
    parser.add_argument("candidate_apk", type=Path)
    args = parser.parse_args()
    verify(args.build_tools, args.original_base_apk, args.candidate_apk)
    print("Verified native crop methods, shared launchers and three XML resources (static only).")
