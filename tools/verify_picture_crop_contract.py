"""Compare the native crop editor, local menu and shared photo launchers with Apple Music 7.0.0."""

import argparse
from pathlib import Path

import native_renderer_contract as native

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
def read_contract(lines, dex, owners, whole=WHOLE_CLASSES):
    return native.read_contract(lines, dex, owners, whole)


def xml_contract(apk):
    return native.xml_contract(apk, RESOURCES)


def verify(build_tools, original, candidate):
    native.verify_original_renderer(build_tools, original, candidate, OWNERS, RESOURCES, WHOLE_CLASSES)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--build-tools", type=Path, required=True)
    parser.add_argument("original_base_apk", type=Path, help="base.apk from the verified original APKM")
    parser.add_argument("candidate_apk", type=Path)
    args = parser.parse_args()
    verify(args.build_tools, args.original_base_apk, args.candidate_apk)
    print("Verified native crop methods, shared launchers and three XML resources (static only).")
