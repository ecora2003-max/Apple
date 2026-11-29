"""Verify native Radio interval observation in otherwise unchanged classes3."""

from verify_compose_owner import verify_pair

RADIO = "Lcom/apple/android/music/radio3/"
OWNER = "Ltv/applemusic/navigation/feed/RadioFeedActions;"
OBJ = "Ljava/lang/Object;"


def hook(name, registers):
    operands = ", ".join("v" + str(register) for register in registers)
    return 3, (f"invoke-static {{{operands}}}, {OWNER}.{name}:({OBJ * len(registers)})V",)


HOOKS = {
    (RADIO + "f;", "a", f"({RADIO}g;Lpi/a;Lpi/p;Lpi/q;Lpi/q;Lpi/a;LYb/g;Lz0/m;I)V"): {
        0x2B4: hook("page", (9, 2, 10)),
    },
    ("Loa/o;", "invoke", f"({OBJ}){OBJ}"): {
        0xB: hook("start", (0, 1)),
        0x1B7: hook("column", (1, 12)),
        0x1FC: hook("finish", (1,)),
    },
}


def verify_radio_feed_actions(build_tools, original, patched):
    verify_pair(build_tools, original, patched, HOOKS)
