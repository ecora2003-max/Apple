"""Pinned native Home producer/action and layout contracts (no APK content exported)."""
import subprocess
from pathlib import Path
from verify_baseline import require

LAYOUTS = (
    ("swiping_grid_a_catalog_only", "0x7f0a0a83"),
    ("power_swoosh_container_a", "0x7f0a01c3"),
    ("power_swoosh_container_b", "0x7f0a01c3"),
    ("super_hero_container_a", "0x7f0a01c3"),
    ("listen_now_page_header_c2_profile", "0x7f0a0b39"),
    ("listen_now_page_header_c2_profile", "0x7f0a0b3b"),
    ("unsubscribed_upsell", "0x7f0a0b2e"),
)


def verify_home_feed_contract(java, editor, build_tools, apk, dex):
    root = Path(__file__).resolve().parent
    subprocess.run([java, "-Xmx1g", "-cp", editor, root / "VerifyHomeFeedModels.java", dex], check=True)
    for layout, action in LAYOUTS:
        result = subprocess.check_output([build_tools / "aapt", "dump", "xmltree", apk,
                                          f"res/layout/{layout}.xml"], text=True)
        needle = "android:id(0x010100d0)=@" + action
        require(result.count(needle) == 1, "Missing or ambiguous Home action in " + layout)
    print(f"Verified {len(LAYOUTS)} native Home action layout resources.", flush=True)
