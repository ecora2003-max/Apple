"""Check the exact Replay WebView and close action injection and native instructions."""
import argparse
import re
import subprocess
from pathlib import Path

from verify_baseline import require
from verify_compose_owner import dump, normalize

FRAGMENT = "Lcom/apple/android/music/replay/ReplayFragment;"
CREATE = (FRAGMENT, "onCreateView",
          "(Landroid/view/LayoutInflater;Landroid/view/ViewGroup;Landroid/os/Bundle;)Landroid/view/View;")
ATTACH = "Ltv/applemusic/navigation/replay/ReplayDialogOwner;.attach:" \
         "(Ljava/lang/Object;Landroid/view/View;Landroid/webkit/WebView;)V"
OFFSET = 0x88
INSERTED = ((OFFSET, f"iget-object v1, v4, {FRAGMENT}.b:Lcom/apple/android/music/replay/c;"),
            (OFFSET + 2, f"invoke-static {{v4, v6, v1}}, {ATTACH}"))


def catches(build_tools, dex):
    owner = method = ""
    in_method = False
    ranges = []
    with subprocess.Popen([build_tools / "dexdump", "-d", dex], stdout=subprocess.PIPE, text=True,
                          encoding="utf-8", errors="surrogateescape") as process:
        for raw in process.stdout:
            line = raw.strip()
            if line.startswith("Class descriptor"):
                owner = line.rsplit("'", 2)[1]
                in_method = False
            elif line.startswith("name "):
                method = line.rsplit("'", 2)[1]
                in_method = False
            elif line.startswith("type "):
                in_method = (owner, method, line.rsplit("'", 2)[1]) == CREATE
            elif in_method and re.fullmatch(r"(?:0x[0-9a-f]+ - 0x[0-9a-f]+|<any> -> 0x[0-9a-f]+)", line):
                ranges.append(line)
        require(process.wait() == 0, "Could not read Replay native catch metadata")
    return ranges


def verify_replay_dialog_owner(build_tools, original, patched):
    expected = {CREATE: {}}
    original_digest, original_methods = dump(build_tools, original, expected)
    patched_digest, patched_methods = dump(build_tools, patched, expected)
    require(original_digest == patched_digest, "Native DEX outside Replay view creation changed")
    before_contract, before = original_methods[CREATE]
    after_contract, after = patched_methods[CREATE]
    require(before_contract == after_contract and "catches       : 1" in before_contract,
            "Replay access, register or catch contract changed")
    require(tuple((pc, op) for pc, op in after if OFFSET <= pc < OFFSET + 5) == INSERTED,
            "Replay bridge does not receive the original close and WebView instances")
    normalized_after = [(pc, op) for pc, op in after if pc != OFFSET + 2]
    require(before and normalize(before, {}) == normalize(normalized_after, {OFFSET: (5, (INSERTED[0][1],))}),
            "Original Replay view creation instructions or branches changed")
    expected_catches = ["0x0047 - 0x004c", "<any> -> 0x004e"]
    require(catches(build_tools, original) == catches(build_tools, patched) == expected_catches,
            "Original Replay monitor exception handling changed")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("build_tools", type=Path)
    parser.add_argument("original", type=Path)
    parser.add_argument("patched", type=Path)
    args = parser.parse_args()
    verify_replay_dialog_owner(args.build_tools, args.original, args.patched)
    print("Replay dialog bridge and original classes3.dex verified.")
