"""Verify the original Cover photo-source renderer, stock chooser and strictly additive dialog entry."""
from verify_baseline import require
from verify_compose_owner import dump, normalize

SHOW = ("LRb/q1;", "b", "(Ljava/lang/String;Ljava/lang/Integer;)V")
ON_CLICK = ("LRb/l1;", "onClick", "(Landroid/content/DialogInterface;I)V")
DEFAULTS = ("LRb/j1;", "a", "(LRb/j1;Ljava/lang/String;I)V")
COVER_CALLBACK = ("LRa/j;", "invoke", "()Ljava/lang/Object;")
BRIDGE = ("invoke-static {v5, v8, v1}, Ltv/applemusic/navigation/library/PlaylistPhotoSource;."
          "shown:(Ljava/lang/Object;Landroid/app/AlertDialog;[Ljava/lang/String;)V")
HOOK = {0x67: (3, (BRIDGE,))}
SHOW_ANCHORS = {
    0x0: "iget-object v5, v8, LRb/q1;.a:Landroidx/fragment/app/n;",
    0x16: 'const-string v1, "android.hardware.camera.any"',
    0x18: "invoke-virtual {v10, v1}, Landroid/content/pm/PackageManager;.hasSystemFeature:(Ljava/lang/String;)Z",
    0x44: "invoke-virtual {v9, v10}, Landroid/content/res/Resources;.getStringArray:(I)[Ljava/lang/String;",
    0x47: "move-result-object v1",
    0x4d: "move-object v9, v1",
    0x5d: "invoke-virtual {v7, v9, v0}, Landroid/app/AlertDialog$Builder;.setItems:"
          "([Ljava/lang/CharSequence;Landroid/content/DialogInterface$OnClickListener;)Landroid/app/AlertDialog$Builder;",
    0x63: "move-result-object v8",
    0x64: "invoke-virtual {v8}, Landroid/app/Dialog;.show:()V",
    0x67: "return-void",
}
PACKAGE = "Lcom/apple/android/music/collection/mediaapi/fragment/"
INVOKE3 = "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"
RENDER = (PACKAGE + "l0;", "invoke", INVOKE3)
BUTTON = ("Lw7/c0;", "a", "(LO0/i;Ln7/a$a;ZLpi/a;Lz0/m;I)V")
PERMISSIONS = {
    RENDER: {
        0x95: "iget-object v12, v1, Ln7/a$a;.i:Ljava/util/List;",
        0x97: "if-eqz v12, 00d0 // +0039",
        0xa3: "invoke-virtual {v11}, Lcom/apple/android/music/collection/mediaapi/viewmodel/PlaylistEditViewModel;."
              "isPlaylistCollaborator:()Z",
        0xbb: "const/4 v11, #int 4 // #4",
        0xbc: "invoke-direct {v12, v13, v11}, LRa/j;.<init>:(Ljava/lang/Object;I)V",
        0xc9: "invoke-static/range {v0, v1, v2, v3, v4, v5}, Lw7/c0;.a:(LO0/i;Ln7/a$a;ZLpi/a;Lz0/m;I)V",
    },
    BUTTON: {
        0x101: "if-nez v3, 0166 // +0065",
        0x103: "iget-boolean v5, v2, Ln7/a$a;.j:Z",
        0x105: "if-eqz v5, 0166 // +0061",
        0x14b: "invoke-direct {v0, v5, v4}, Lk8/K0;.<init>:(ILpi/a;)V",
    },
}


def check_anchors(code, anchors, method):
    instructions = dict(code)
    require(all(instructions.get(pc) == op for pc, op in anchors.items()), f"Unexpected native photo route in {method}")


def verify_playlist_photo_permissions(build_tools, classes2):
    _, methods = dump(build_tools, classes2, PERMISSIONS)
    for method, anchors in PERMISSIONS.items():
        check_anchors(methods[method][1], anchors, method)


SOURCE_CONTRACT = {
    SHOW: SHOW_ANCHORS,
    COVER_CALLBACK: {
        0x66: f"check-cast v2, {PACKAGE}PlaylistEditCoverFragment;",
        0x68: f"iget-object v9, v2, {PACKAGE}PlaylistEditCoverFragment;.d:LRb/q1;",
        0x6a: "if-eqz v9, 0070 // +0006",
        0x6d: "invoke-static {v9, v0, v1}, LRb/j1;.a:(LRb/j1;Ljava/lang/String;I)V",
    },
    DEFAULTS: {0x6: "invoke-interface {v1, v2, v0}, LRb/j1;.b:(Ljava/lang/String;Ljava/lang/Integer;)V"},
    ON_CLICK: {
        0x62: "invoke-virtual {v7, v8, v3}, Lh/c;.a:(Ljava/lang/Object;Lk2/c$a;)V",
        0x6a: "invoke-static {v8, v7}, LRb/o1;.b:(Landroidx/fragment/app/n;Lkotlin/jvm/internal/F;)V",
    },
}


def verify_playlist_photo_input(build_tools, classes3):
    digest, methods = dump(build_tools, classes3, SOURCE_CONTRACT)
    for method, anchors in SOURCE_CONTRACT.items():
        check_anchors(methods[method][1], anchors, method)
    return digest, methods


def verify_playlist_photo_source(build_tools, original3, patched3):
    before, original = verify_playlist_photo_input(build_tools, original3)
    after, patched = dump(build_tools, patched3, SOURCE_CONTRACT)
    require(before == after and all(original[method] == patched[method] for method in SOURCE_CONTRACT if method != SHOW),
            "DEX changed outside the single photo-source insertion")
    original_contract, original_code = original[SHOW]
    patched_contract, patched_code = patched[SHOW]
    require(original_contract == patched_contract and "catches       : (none)" in original_contract,
            "Photo-source builder metadata changed")
    require(normalize(original_code, {}) == normalize(patched_code, HOOK),
            "Original photo-source builder or branches changed")
