"""Verify the U23 Radio media click insertion, native branches, handlers and all other methods."""

from hashlib import sha256
from pathlib import Path
import subprocess
import sys

from verify_baseline import require
from verify_compose_owner import dump
from verify_library_content_owner import normalize

METHOD = ("Loa/e;", "a", "(LO0/i;ILjava/util/List;LW8/d;ZLjava/lang/String;Lpi/q;Lpi/p;ZLz0/m;I)V")
U23_METHOD_SHA256 = "57970c66b2442c931677ba561539e0c15bde0b053e6cfe1733291999a1e1b22c"
OBJECT = "Ljava/lang/Object;"
BRIDGE = "Ltv/applemusic/navigation/feed/RadioStationMedia;.decorate:" + "(" + OBJECT * 3 + ")" + OBJECT
NATIVE = {
    0x197: "move-object/from16 v29, v7",
    0x199: "check-cast v29, Lpi/a;",
    0x214: "new-instance v0, Loa/d;",
    0x21B: ("invoke-direct/range {v0, v1, v2, v3, v4, v5, v6}, "
            "Loa/d;.<init>:(Ljava/lang/String;Lpi/q;ILjava/util/List;Loa/e;Ljava/lang/Integer;)V"),
    0x225: "move-object/from16 v30, v0",
    0x227: "check-cast v30, Lpi/a;",
    0x229: "invoke-interface {v11}, Lz0/m;.J:()V",
    0x232: ("invoke-static/range {v25, v26, v27, v28, v29, v30, v31}, "
            "LK/S;.d:(LO0/i;LQ/k;Lw0/G3;ZLpi/a;Lpi/a;I)LO0/i;"),
    0x235: "move-result-object v19",
    0x236: "invoke-virtual {v14}, Lcom/apple/android/music/mediaapi/models/MediaEntity;.getTitle:()Ljava/lang/String;",
    0x239: "move-result-object v4",
}
INSERT = {0x232: (8, [(0, "move-object/from16 v4, v25"), (2, "invoke-static {v4, v0, v11}, " + BRIDGE),
                      (5, "move-result-object v25"), (6, "check-cast v25, LO0/i;")])}
HANDLERS = ((0x2E3, 0x2E7, 0x2E8), (0x303, 0x307, 0x30A))


def catch_table(bt, path):
    """Read even the individual catch-all ranges omitted by the common disassembler digest."""
    owner = name = descriptor = None
    reading = False
    rows = []
    with subprocess.Popen([bt / "dexdump", path], stdout=subprocess.PIPE, stderr=subprocess.DEVNULL,
                          text=True, encoding="utf-8", errors="surrogateescape") as process:
        for raw in process.stdout:
            line = raw.strip()
            if reading:
                if line.startswith("positions"):
                    reading = False
                else:
                    rows.append(line)
            elif line.startswith("Class descriptor"):
                owner, name, descriptor = line.rsplit("'", 2)[1], None, None
            elif line.startswith("name "):
                name, descriptor = line.rsplit("'", 2)[1], None
            elif line.startswith("type "):
                descriptor = line.rsplit("'", 2)[1]
            elif (owner, name, descriptor) == METHOD and line.startswith("catches "):
                reading = True
        require(process.wait() == 0 and not reading, "Could not read Radio renderer exception handlers")
    return rows


def verify_handlers(rows, shift):
    expected = []
    for begin, end, handler in HANDLERS:
        expected.extend((f"0x{begin + shift:04x} - 0x{end + shift:04x}", f"<any> -> 0x{handler + shift:04x}"))
    require(rows == expected, "Radio exception coverage or dispatch target changed")


def method_sha256(normalized):
    return sha256("".join(f"{pc:x} {op}\n" for pc, op in normalized).encode("utf-8")).hexdigest()


def verify(bt: Path, before: Path, after: Path):
    outside, old = dump(bt, before, {METHOD: INSERT})
    other, new = dump(bt, after, {METHOD: INSERT})
    require(outside == other and old[METHOD][0] == new[METHOD][0],
            "Unrelated DEX methods or Radio register metadata changed")
    counts = {line.split(":", 1)[0].strip(): line.split(":", 1)[1].strip()
              for line in old[METHOD][0] if line.startswith(("registers ", "ins ", "outs ", "catches "))}
    require(counts == {"registers": "65", "ins": "12", "outs": "23", "catches": "2"},
            "Unexpected Radio renderer register or catch contract")
    ops = dict(old[METHOD][1])
    require(all(ops.get(pc) == instruction for pc, instruction in NATIVE.items())
            and all(BRIDGE not in op for op in ops.values()), "Unrecognized original Radio station click path")
    original = normalize(old[METHOD][1], {})
    require(method_sha256(original) == U23_METHOD_SHA256, "Unexpected original Radio station method body")
    require(normalize(new[METHOD][1], INSERT) == original,
            "Radio native instructions, branch destinations or click path changed")
    verify_handlers(catch_table(bt, before), 0)
    verify_handlers(catch_table(bt, after), INSERT[0x232][0])


if __name__ == "__main__":
    verify(*(Path(arg) for arg in sys.argv[1:]))
    print("Only the Radio station modifier changed. Original clicks, handlers and surrounding DEX verified.")
