"""Verify the real Artist Info modal callback path and unchanged native DEX instructions."""
import argparse
from pathlib import Path

from verify_compose_owner import verify_pair

OWNER = "Ltv/applemusic/navigation/compose/ArtistInfoDialogOwner;"
TOOLBAR = "LAa/C;"
THREE = "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)"
DIALOG = ("Lcom/apple/android/music/profiles2/ArtistInfoFragment$b;", "invoke",
          "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;")
SECOND = {DIALOG: {0x68: (3, (f"invoke-static {{v8, v4, v5}}, {OWNER}.tag:{THREE}V",))}}
THIRD = {
    (TOOLBAR, "c", "(LO0/i;LS/I0;Lb1/d;Lpi/a;Lz0/m;I)V"): {
        0xA3: (3, (f"invoke-static {{v5, v12}}, {OWNER}.wrap:(Ljava/lang/Object;Ljava/lang/Object;)V",)),
    },
    (TOOLBAR, "e", "(LO0/i;LS/I0;Lpi/a;LV0/z;LH0/h;Lz0/m;II)V"): {
        0x275: (6, (f"invoke-static {{v4, v9, v13}}, {OWNER}.decorate:{THREE}Ljava/lang/Object;",
                    "move-result-object v4", "check-cast v4, LO0/i;")),
    },
}


def verify_artist_info_dialog_owner(build_tools, input2, output2, input3, output3):
    verify_pair(build_tools, input2, output2, SECOND)
    verify_pair(build_tools, input3, output3, THIRD)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("build_tools", "input2", "output2", "input3", "output3"):
        parser.add_argument(name, type=Path)
    args = parser.parse_args()
    verify_artist_info_dialog_owner(args.build_tools, args.input2, args.output2, args.input3, args.output3)
    print("Artist Info modal Close callback bridge and original DEX verified.")
