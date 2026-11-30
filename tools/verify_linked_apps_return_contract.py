#!/usr/bin/env python3
"""Compare pinned Linked Apps receiver, actions and results with the authentic original APK."""
import argparse
from pathlib import Path
import re
import shutil
import tempfile
import zipfile

from verify_baseline import check_archive_hash, require
from verify_library_content_owner import normalize
from native_renderer_contract import ORIGINAL_BASE, snapshot, xml_contract

OBJECT = "Ljava/lang/Object;"
MUSIC = "Lcom/apple/android/music/settings2/"
PAGE = MUSIC + "fragment/SDKLinkedAppsSettingsFragment"
MODEL = MUSIC + "model/SDKLinkedAppsSettingsViewModel"
REVOKE = MUSIC + "fragment/D;"
KOTLIN = "Lkotlin/jvm/internal/"
CALL = ("invoke", "()" + OBJECT)
TOOLBAR = "Ltv/applemusic/navigation/settings/SettingsListOwner;"
HOOKS = {
    0xaa: (3, [(0, "invoke-static {v2, v8}, " + TOOLBAR + ".model:(" + OBJECT * 2 + ")V")]),
    0x1c3: (5, [(0, "move-object/from16 v12, v21"),
                (2, "invoke-static {v12, v0, v6}, " + TOOLBAR + ".linkedAppsToolbar:(" + OBJECT * 3 + ")V")]),
}
CONTRACTS = {
    "classes2.dex": {"LF7/o;": {CALL}, "LF7/p;": {CALL}},
    "classes3.dex": {
        PAGE + ";": {("PageContent", "(Lz0/m;I)V")},
        REVOKE: {CALL},
        PAGE + "$a;": {("invoke", "(" + OBJECT * 2 + ")" + OBJECT)},
        MODEL + ";": {("setEditMode", "(Z)V"), ("setSelection", "(Ljava/lang/String;Z)V"),
                      ("revokeSelectedApps", "(Lpi/l;)V")},
        MODEL + "$f;": {("invokeSuspend", "(" + OBJECT + ")" + OBJECT)},
        "LUa/j;": {("invoke", "(" + OBJECT + ")" + OBJECT)},
        MUSIC + "fragment/SettingsFragment;": {("s1", "()V")},
    },
    "classes4.dex": {KOTLIN + "c;": {("getBoundReceiver", "()" + OBJECT)},
                     KOTLIN + "j;": set(), KOTLIN + "k;": set()},
}
# These classes implement or inherit getBoundReceiver. Compare their complete method sets as well.
WHOLE = {REVOKE, KOTLIN + "j;", KOTLIN + "k;"}


def page(record, hooks):
    code, metadata = [], []
    for value in record:
        if isinstance(value, str) and re.match(r"^[0-9a-f]{4,}: ", value):
            pc, op = value.split(": ", 1)
            code.append((int(pc, 16), op))
        else:
            metadata.append(value)
    require(code and "catches       : (none)" in metadata, "Unexpected producer metadata")
    return metadata, normalize(code, hooks)


def from_apk(tools, archive, entry, owners, path):
    matches = [item for item in archive.infolist() if item.filename == entry]
    require(len(matches) == 1, "Missing or ambiguous Linked Apps DEX")
    with archive.open(matches[0]) as source, path.open("wb") as out:
        shutil.copyfileobj(source, out)
    return snapshot(tools, path, owners, WHOLE)


def verify(tools, original, candidate):
    check_archive_hash(original, ORIGINAL_BASE)
    with zipfile.ZipFile(original) as stock, zipfile.ZipFile(candidate) as tv, tempfile.TemporaryDirectory() as folder:
        resources = {"res/navigation/nav_graph.xml"}
        require(xml_contract(stock, resources) == xml_contract(tv, resources), "Changed native settings destination graph")
        path = Path(folder) / "contract.dex"
        for entry, owners in CONTRACTS.items():
            before = from_apk(tools, stock, entry, owners, path)
            after = from_apk(tools, tv, entry, owners, path)
            for owner in owners:
                old, new = before[owner], after[owner]
                if owner == PAGE + ";":
                    old, new = page(old, {}), page(new, HOOKS)
                require(old == new, f"Original Linked Apps, receiver or external settings contract changed in {owner}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--build-tools", required=True, type=Path)
    parser.add_argument("original_base_apk", type=Path)
    parser.add_argument("candidate_apk", type=Path)
    args = parser.parse_args()
    verify(args.build_tools, args.original_base_apk, args.candidate_apk)
    print("Verified Linked Apps producer, native receiver, edit/cancel, result and external settings dispatch.")
