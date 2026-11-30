#!/usr/bin/env python3
"""Build a private unsigned integration fixture from the pinned Atmos APKM."""
import argparse
import hashlib
import os
from pathlib import Path
import re
import subprocess
import sys
import tempfile
import zipfile
import zlib
import struct

from build_refresh_fixture import (build_fixture, ABSOLUTE_CODE_ADDRESS, DEX_ADDRESS,
                                   SOURCE_INDEX, TABLE_INDEX)
from build_tv_basis import APKEDITOR_SHA256, check_archive_hash, native_library, payload_hashes, replace_payload
from verify_search_owner import verify_owner
from verify_compose_owner import verify_compose_owner, dump as dump_exact_dex_method
from verify_baseline import DEX_ENTRY, MIN_API, dex_type, dex_string, u32, require, run_build_tool, sha256
from verify_search_editor import verify_search_editor, verify_search_editor_back
from verify_library_content_owner import verify_library_content_owner
from verify_epoxy_content_owners import verify_owner as verify_epoxy_owner, HOME_HOOKS, DETAIL_HOOKS
from verify_mini_player_owner import verify_mini_player_owner
from verify_modal_owner import verify_modal_owner, verify_modal_window_contract
from verify_player_panel_owner import verify_player_panel_owner
from verify_feed_retry_owner import verify_feed_retry_owner
from verify_search_suggestions import verify_search_suggestions
from verify_library_list_owner import verify_library_list_owner
from verify_queue_panel_owner import verify_queue_panel_owner
from verify_search_result_categories import verify_search_result_categories
from verify_radio_schedule_owner import verify_radio_schedule_owner
from verify_radio_featured_owner import verify_radio_featured_owner
from verify_new_editorial_owner import verify_new_editorial_owner
from verify_library_edit_done_owner import verify_library_edit_done_owner
from verify_library_category_editor_owner import verify_library_category_editor_owner
from verify_lyrics_panel_owner import verify_lyrics_panel_owner
from verify_search_result_body import verify_search_result_body
from verify_preference_option_owner import verify_preference_option_owner
from verify_cast_dialog_owner import verify_cast_dialog_owner
from verify_search_library_hints import verify_search_library_hints
from verify_library_pin_editor_owner import verify_library_pin_editor_owner
from verify_new_editorial_page import verify_new_editorial_page
from verify_compose_artist_owner import verify as verify_artist, MODEL_HOOKS as ARTIST_MODEL_HOOKS, CONTROL_HOOKS as ARTIST_CONTROL_HOOKS
from verify_sleep_timer_dialog_owner import verify_sleep_timer_dialog_owner
from verify_new_editorial_heading import verify_new_editorial_heading
from verify_select_playlist_owner import verify_select_playlist_owner
from verify_settings_list_owner import verify_settings_list_owner
from verify_atmos_preference_owner import verify_atmos_preference_owner
from verify_radio_feed_actions import verify_radio_feed_actions
from verify_radio_schedule_grid import verify_radio_schedule_grid
from verify_crossfade_duration_owner import verify_crossfade_duration_owner
from verify_video_panel_owner import verify_video_panel_owner
from verify_downloading_owner import verify_downloading_owner
from verify_compose_album_owner import verify as verify_album, ALBUM_HOOKS
from verify_account_settings_list_owner import verify_account_settings_list_owner
from verify_downloaded_music_owner import verify_downloaded_music_owner
from verify_video_seek_owner import verify_video_seek_owner
from verify_static_lyrics_reading_owner import verify_static_lyrics_reading_owner
from verify_compose_album_shelves import verify as verify_album_shelves, MODEL as ALBUM_SHELF_MODEL, CONTROLS as ALBUM_SHELF_CONTROLS
from verify_gift_card_dialog_owner import verify_gift_card_dialog_owner
from verify_new_feed_return import verify_new_feed_return
from verify_home_feed_contract import verify_home_feed_contract
from verify_compose_album_options import verify as verify_album_options, HOOKS as ALBUM_OPTION_HOOKS
from verify_playback_settings_owners import verify_playback_settings_owners
from verify_queue_reorder_owner import verify_queue_reorder_owner
from verify_playlist_title_owner import verify_playlist_title_owner, verify_playlist_title_editor
from verify_download_location_preference_owner import verify_download_location_preference_owner
from verify_replay_dialog_owner import verify_replay_dialog_owner
from verify_artist_info_dialog_owner import verify_artist_info_dialog_owner
from verify_compose_artist_shelves import verify as verify_artist_shelves, MODEL as ARTIST_SHELF_MODEL, CONTROLS as ARTIST_SHELF_CONTROLS
from verify_compose_artist_grid import verify as verify_artist_grid, MODEL as ARTIST_GRID_MODEL, CONTROLS as ARTIST_GRID_CONTROLS
from verify_video_track_options import verify_video_track_options
from verify_library_category_reorder import verify_library_category_reorder
from verify_library_reorder_arity import verify_library_reorder_arity
from verify_library_pin_reorder import verify_library_pin_reorder
from verify_linked_apps_settings_owner import verify_linked_apps_settings_owner
from verify_linked_apps_toolbar_owner import verify_linked_apps_toolbar_owner
from verify_diagnostics_reading_owner import verify_diagnostics_reading_owner
from verify_top_leading_action import verify_top_leading_action
from verify_video_track_sheet import verify_video_track_sheet
from verify_video_subtitle_settings import verify_video_subtitle_settings
from verify_audio_quality_flow_order import verify_audio_quality_flow_order
from verify_compose_artist_alternate_header import verify as verify_artist_alt, HOOKS as ARTIST_ALT_HOOKS
from verify_compose_artist_alternate_banner import verify as verify_artist_banner, HOOKS as ARTIST_BANNER_HOOKS
from verify_cast_chooser_owner import verify_cast_chooser_owner
from verify_playlist_description_owner import verify_playlist_description_owner
from verify_compose_artist_responsive_banner import HOOKS as RESPONSIVE_BANNER_HOOKS, verify as verify_responsive_banner
from verify_playlist_cover_indicators import verify_playlist_cover_indicators
from verify_lyrics_share_dialog_boundary import verify_lyrics_share_dialog_boundary
from verify_playlist_photo_source import verify_playlist_photo_permissions, verify_playlist_photo_source
from verify_lyrics_share_line_contract import verify_lyrics_share_line_contract
from verify_artist_concert_room import DEX2 as CONCERT_DEX2, DEX3 as CONCERT_DEX3, verify as verify_concert
from verify_compose_owner import dump as dump_concert_contract
from verify_audio_quality_confirmation_owner import verify_audio_quality_confirmation_window, verify_audio_quality_confirmation_button

ROOT = Path(__file__).resolve().parent.parent
BRIDGE = "Ltv/applemusic/navigation/host/AndroidWindowNavigation;"
DISPATCH_CLASS = "Lk/d;"
DISPATCH_TYPE = "(Landroid/view/KeyEvent;)Z"
SIGNATURE = "(Landroid/app/Activity;Landroid/view/KeyEvent;)Z"


def code_dump(build_tools, path):
    executable = build_tools / "dexdump"
    owner, method = "", ""
    target = False
    code = []
    access = []
    other = hashlib.sha256()
    with tempfile.TemporaryFile() as errors:
        with subprocess.Popen([executable, "-d", path], stdout=subprocess.PIPE,
                              stderr=errors, text=True, errors="replace") as process:
            for raw in process.stdout:
                line = raw.strip()
                if line.startswith(("Processing ", "Opened ")):
                    continue
                if line.startswith("Class descriptor"):
                    owner = line.rsplit("'", 2)[1]
                    method = ""
                    target = False
                elif line.startswith("name "):
                    method = line.rsplit("'", 2)[1]
                    target = owner == DISPATCH_CLASS and method == "dispatchKeyEvent"
                if target:
                    if line.startswith(("type ", "access ", "registers ", "ins ", "outs ")):
                        access.append(line)
                    if "|" in line and DEX_ADDRESS.match(line):
                        instruction = line.split("|", 1)[1]
                        if not instruction.startswith("["):
                            code.append(instruction)
                    continue
                if "|" in line and DEX_ADDRESS.match(line):
                    line = line.split("|", 1)[1]
                    line = TABLE_INDEX.sub("", ABSOLUTE_CODE_ADDRESS.sub("", line))
                elif line.startswith("source_file_idx"):
                    line = SOURCE_INDEX.sub("source_file_idx:", line)
                other.update((line + "\n").encode())
            require(process.wait() == 0, "Android dexdump failed")
        errors.seek(0)
        require(not errors.read().strip(), "Android dexdump reported malformed DEX metadata")
    require(any(DISPATCH_TYPE in line for line in access) and len(code) > 0,
            "Missing original dispatch method")
    return other.digest(), code, access


def normalized(code, shift=0):
    output = []
    for line in code:
        pc, ins = line.split(": ", 1)
        # Reference table indices change and branch destination PCs shift when the prefix is added.
        ins = TABLE_INDEX.sub("", ins)
        if ins.startswith("if-"):
            address = re.search(r", ([0-9a-f]{4}) // ([+-][0-9a-f]+)$", ins)
            require(address is not None, "Unexpected conditional branch structure")
            ins = ins[:address.start(1)] + f"{int(address[1], 16) - shift:04x}" + ins[address.end(1):]
        output.append(f"{int(pc, 16) - shift:04x}: {ins}")
    return output


def verify_dispatch(build_tools, original, patched):
    orig_other, orig_code, orig_access = code_dump(build_tools, original)
    new_other, new_code, new_access = code_dump(build_tools, patched)
    require(orig_other == new_other, "Changes outside the pinned native dispatch method")
    require(orig_access == new_access, "Native method access/register contract changed")
    require(normalized(new_code[:4]) == [
        f"0000: invoke-static {{v3, v4}}, {BRIDGE}.dispatch:{SIGNATURE}",
        "0003: move-result v0",
        "0004: if-eqz v0, 0007 // +0003",
        "0006: return v0",
    ], "Unexpected Android key bridge prefix")
    require(normalized(new_code[4:], 7) == normalized(orig_code),
            "Original dispatch instructions/branch targets changed beyond the 7-unit prefix")


def verify_component_contracts(build_tools, original):
    """Check the pinned public methods and their native behavior, not only names."""
    recycler = "Landroidx/recyclerview/widget/RecyclerView;"
    compose = "LT0/A;"
    expected = {
        (recycler, "q0", "(I)V"): ["RecyclerView;.y0:()V", "RecyclerView$n;.H0:(I)V"],
        (recycler, "y0", "()V"): ["OverScroller;.abortAnimation:()V"],
        (compose, "a", "(LT0/A;)Z"): ["LT0/J;.w:(I)Z"],
    }
    seen = {}
    public = set()
    owner = name = descriptor = ""
    with subprocess.Popen([build_tools / "dexdump", "-d", original], stdout=subprocess.PIPE,
                          text=True, errors="replace") as process:
        for raw in process.stdout:
            line = raw.strip()
            if line.startswith("Class descriptor"):
                owner = line.rsplit("'", 2)[1]
                name = descriptor = ""
            elif line.startswith("name "):
                name = line.rsplit("'", 2)[1]
                descriptor = ""
            elif line.startswith("type "):
                descriptor = line.rsplit("'", 2)[1]
            key = (owner, name, descriptor)
            if key not in expected:
                continue
            if line.startswith("access ") and "PUBLIC" in line:
                if owner != compose or "STATIC" in line:
                    public.add(key)
            if "|0" in line:
                seen.setdefault(key, set()).update(value for value in expected[key] if value in line)
        require(process.wait() == 0, "Could not read pinned native component contracts")
    require(public == set(expected) and all(set(calls) == seen.get(key) for key, calls in expected.items()),
            "Pinned RecyclerView/Compose native contract changed")


def verify_atmos_preserved(build_tools, original, final):
    """Independent final check of the already-authorized Atmos compatibility method."""
    target = ("Lcom/apple/android/music/util/AudioDeviceCapabilities;", "isDolbyAtmosAvailable",
              "(Lcom/google/android/exoplayer2/audio/AudioCapabilities;)Z")
    _, before = dump_exact_dex_method(build_tools, original, {target: {}})
    _, after = dump_exact_dex_method(build_tools, final, {target: {}})
    require(before[target] == after[target] and any('"audio/eac3"' in op for _, op in after[target][1]),
            "Final DEX lost or altered the pinned Atmos capability method")


def bridge_references(data):
    """Collect exact project bridge method references in native DEX method_id tables."""
    count, start = struct.unpack_from("<II", data, 88)
    types = {}
    def raw_type(index):
        if index not in types:
            types[index] = dex_type(data, index)
        return types[index]
    for offset in range(start, start + count * 8, 8):
        owner, proto, name = struct.unpack_from("<HHI", data, offset)
        if not raw_type(owner).startswith(b"Ltv/applemusic/navigation/"):
            continue
        _, result, params = struct.unpack_from("<III", data, u32(data, 76) + proto * 12)
        arguments = b"".join(raw_type(struct.unpack_from("<H", data, params + 4 + i * 2)[0])
                             for i in range(u32(data, params))) if params else b""
        yield (raw_type(owner).decode("ascii"), dex_string(data, name).decode("ascii"),
               (b"(" + arguments + b")" + raw_type(result)).decode("ascii"))


def compile_navigation(java, build_tools, android_jar, work, references=()):
    classes = work / "classes"
    output = work / "dex"
    classes.mkdir()
    output.mkdir()
    sources = sorted((ROOT / "navigation/src/main/java").rglob("*.java"))
    sources += sorted((ROOT / "navigation/src/android/java").rglob("*.java"))
    subprocess.run([java, "-m", "jdk.compiler/com.sun.tools.javac.Main", "-source", "8", "-target", "8",
                    "-Xlint:all,-options", "-Werror", "-classpath", android_jar, "-d", classes, *sources],
                   check=True)
    run_build_tool(build_tools, "d8", "--min-api", MIN_API, "--lib", android_jar, "--output", output,
                   *sorted(classes.rglob("*.class")))
    require(sorted(path.name for path in output.glob("*.dex")) == ["classes.dex"],
            "Navigation companion must fit one DEX")
    path = output / "classes.dex"
    instructions = run_build_tool(build_tools, "dexdump", path)
    names = set(re.findall(r"^\s*Class descriptor\s+: '([^']+)'", instructions, re.M))
    require(BRIDGE in names and all(name.startswith("Ltv/applemusic/navigation/") for name in names),
            "Unexpected companion class contracts")
    compose = "Ltv/applemusic/navigation/compose/PinnedTopComposeOwner;"
    expected_methods = {
        (compose, "model", "(Ljava/lang/Object;Ljava/lang/Object;)V"),
        (compose, "tagMenu", "(Ljava/lang/Object;Ljava/lang/Object;)V"),
        (compose, "tagTab", "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V"),
        (compose, "decorate", "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Z)Ljava/lang/Object;"),
        (BRIDGE, "dispatch", SIGNATURE),
        ("Ltv/applemusic/navigation/library/LibraryRefreshAction;", "append",
         "(Ljava/lang/Object;Ljava/util/List;)Ljava/util/List;"),
        ("Ltv/applemusic/navigation/search/SearchLandingOwner;", "attach",
         "(Ljava/lang/Object;Landroid/view/View;Ljava/lang/Object;)V"),
        ("Ltv/applemusic/navigation/search/SearchLandingOwner;", "detach", "(Ljava/lang/Object;)V"),
    }
    require("Ltv/applemusic/navigation/library/LibraryRefreshAction;" in names,
            "Existing native refresh helper must remain available")
    found = set()
    owner = name = descriptor = ""
    for raw in instructions.splitlines():
        line = raw.strip()
        if line.startswith("Class descriptor"):
            owner = line.rsplit("'", 2)[1]
            name = descriptor = ""
        elif line.startswith("name "):
            name = line.rsplit("'", 2)[1]
            descriptor = ""
        elif line.startswith("type "):
            descriptor = line.rsplit("'", 2)[1]
        elif line.startswith("access ") and "(PUBLIC STATIC)" in line:
            found.add((owner, name, descriptor))
    expected_methods.update(references)
    require(expected_methods <= found, "Companion missing exact public static bridge signature: "
            + str(sorted(expected_methods - found)))
    return path.read_bytes()


def build_navigation(apkm, output, apkeditor, build_tools, android_jar, java):
    require(output.suffix == ".apk" and not output.exists(), "Choose a new private APK output")
    check_archive_hash(apkeditor, APKEDITOR_SHA256)
    with tempfile.TemporaryDirectory(prefix="apple-tv-navigation-", dir=output.parent) as directory:
        work = Path(directory).resolve()
        fixture = work / "refresh.apk"
        build_fixture(apkm, fixture, apkeditor, build_tools, android_jar, java)
        return patch_fixture(fixture, output, apkeditor, build_tools, android_jar, java, work)


def patch_fixture(fixture, output, apkeditor, build_tools, android_jar, java, work):
    # Only called with a fixture already verified by the pinned refresh builder.
    original = work / "original.dex"
    patched = work / "dispatch.dex"
    original_refresh = work / "original-refresh.dex"
    top_one, top_two = work / "top-one.dex", work / "top-two.dex"
    original_search = work / "original-search.dex"
    patched_search = work / "search-owner.dex"
    editor_three, top_three = work / "search-editor.dex", work / "top-three.dex"
    final_one = work / "search-back.dex"
    material_four = work / "material-four.dex"
    with zipfile.ZipFile(fixture) as apk:
        original.write_bytes(apk.read("classes.dex"))
        original_refresh.write_bytes(apk.read("classes2.dex"))
        original_search.write_bytes(apk.read("classes3.dex"))
        material_four.write_bytes(apk.read("classes4.dex"))
        base_hashes = payload_hashes(apk, lambda name: True)
        dex_hashes = payload_hashes(apk, DEX_ENTRY.fullmatch)
        libraries = payload_hashes(apk, native_library)
    subprocess.run([java, "-Xmx2g", "-cp", apkeditor, ROOT / "tools/PatchNavigationDispatch.java",
                    fixture, patched], check=True)
    verify_dispatch(build_tools, original, patched)
    verify_component_contracts(build_tools, original)
    verify_home_feed_contract(java, apkeditor, build_tools, fixture, original_refresh)
    subprocess.run([java, "-Xmx2g", "-cp", apkeditor, ROOT / "tools/PatchSearchLandingOwner.java",
                    fixture, patched_search], check=True)
    verify_owner(build_tools, original_search, patched_search)
    def execute_patcher(name, *args):
        subprocess.run([java, "-Xmx2g", "-cp", apkeditor, ROOT / "tools" / (name + ".java"),
                        *args], check=True)
    execute_patcher("PatchSearchEditorOwner", patched_search, editor_three)
    verify_search_editor(build_tools, patched_search, editor_three)
    execute_patcher("PatchComposeTopOwner", patched, original_refresh, top_one, top_two,
                    editor_three, top_three)
    verify_compose_owner(build_tools, patched, top_one, original_refresh, top_two,
                         editor_three, top_three)
    execute_patcher("PatchSearchEditorOwner", "--back", top_one, final_one)
    verify_search_editor_back(build_tools, top_one, final_one)
    previous_two = top_two
    for name, output_name, verify in (
        ("PatchLibraryContentOwner", "library-content", verify_library_content_owner),
        ("PatchHomeContentOwner", "home-content", lambda bt, old, new: verify_epoxy_owner(bt, old, new, HOME_HOOKS)),
        ("PatchLegacyDetailOwner", "legacy-detail", lambda bt, old, new: verify_epoxy_owner(bt, old, new, DETAIL_HOOKS)),
        ("PatchMiniPlayerOwner", "mini-player", verify_mini_player_owner),
        ("PatchModalOwner", "action-sheet", verify_modal_owner),
        ("PatchPlayerPanelOwner", "song-panel", verify_player_panel_owner),
    ):
        next_two = work / (output_name + ".dex")
        execute_patcher(name, previous_two, next_two)
        verify(build_tools, previous_two, next_two)
        previous_two = next_two
        print(f"Verified native patch stage {output_name}", flush=True)
    retry_two, retry_three = work / "feed-retry-2.dex", work / "feed-retry-3.dex"
    execute_patcher("PatchFeedRetryOwner", previous_two, retry_two, top_three, retry_three)
    verify_feed_retry_owner(build_tools, previous_two, retry_two, top_three, retry_three)
    final_three = work / "search-suggestions.dex"
    execute_patcher("PatchSearchSuggestionOwner", retry_three, final_three)
    verify_search_suggestions(build_tools, retry_three, final_three)
    list_two, queue_two = work / "library-list.dex", work / "queue-panel.dex"
    execute_patcher("PatchLibraryListOwner", retry_two, list_two)
    verify_library_list_owner(build_tools, retry_two, list_two)
    execute_patcher("PatchQueuePanelOwner", list_two, queue_two)
    verify_queue_panel_owner(build_tools, list_two, queue_two)
    categories_three = work / "search-result-categories.dex"
    execute_patcher("PatchSearchResultCategoryOwner", final_three, categories_three)
    verify_search_result_categories(build_tools, final_three, categories_three)
    schedule_one, schedule_three = work / "radio-schedule-1.dex", work / "radio-schedule-3.dex"
    execute_patcher("PatchRadioScheduleOwner", final_one, schedule_one, categories_three, schedule_three)
    verify_radio_schedule_owner(build_tools, final_one, schedule_one, categories_three, schedule_three)
    featured_three = work / "radio-featured.dex"
    execute_patcher("PatchRadioFeaturedOwner", schedule_three, featured_three)
    verify_radio_featured_owner(build_tools, schedule_three, featured_three)
    new_two, new_three = work / "new-editorial-2.dex", work / "new-editorial-3.dex"
    execute_patcher("PatchNewEditorialOwner", queue_two, new_two, featured_three, new_three)
    verify_new_editorial_owner(build_tools, queue_two, new_two, featured_three, new_three)
    previous_two = new_two
    for name, output_name, verify in (
        ("PatchLibraryEditDoneOwner", "library-edit-done", verify_library_edit_done_owner),
        ("PatchLibraryCategoryEditorOwner", "library-category-editor", verify_library_category_editor_owner),
        ("PatchLyricsPanelOwner", "lyrics-panel", verify_lyrics_panel_owner),
        ("PatchCastDialogOwner", "cast-dialog", verify_cast_dialog_owner),
    ):
        next_two = work / (output_name + ".dex")
        execute_patcher(name, previous_two, next_two)
        verify(build_tools, previous_two, next_two)
        previous_two = next_two
        print(f"Verified native patch stage {output_name}", flush=True)
    result_three, pref_three = work / "search-result-body.dex", work / "preference-options.dex"
    execute_patcher("PatchSearchResultBodyOwner", new_three, result_three)
    verify_search_result_body(build_tools, new_three, result_three)
    execute_patcher("PatchPreferenceOptionOwner", result_three, pref_three)
    verify_preference_option_owner(build_tools, result_three, pref_three)
    hints_three = work / "library-hints.dex"
    execute_patcher("PatchSearchLibraryHintOwner", pref_three, hints_three)
    verify_search_library_hints(build_tools, pref_three, hints_three)
    pin_two, editorial_two = work / "library-pin-editor.dex", work / "new-editorial-page.dex"
    execute_patcher("PatchLibraryPinEditorOwner", previous_two, pin_two)
    verify_library_pin_editor_owner(build_tools, previous_two, pin_two)
    execute_patcher("PatchNewEditorialPage", pin_two, editorial_two)
    verify_new_editorial_page(build_tools, pin_two, editorial_two)
    artist_two, artist_three = work / "artist-two.dex", work / "artist-three.dex"
    execute_patcher("PatchComposeArtistOwner", editorial_two, hints_three, artist_two, artist_three)
    verify_artist(build_tools, editorial_two, artist_two, ARTIST_MODEL_HOOKS)
    verify_artist(build_tools, hints_three, artist_three, ARTIST_CONTROL_HOOKS)
    timer_two = work / "sleep-timer.dex"
    execute_patcher("PatchSleepTimerDialogOwner", artist_two, timer_two)
    verify_sleep_timer_dialog_owner(build_tools, artist_two, timer_two)
    picker_two, heading_three = work / "playlist-picker.dex", work / "new-editorial-heading.dex"
    execute_patcher("PatchSelectPlaylistOwner", timer_two, picker_two)
    verify_select_playlist_owner(build_tools, timer_two, picker_two)
    execute_patcher("PatchNewEditorialHeading", artist_three, heading_three)
    verify_new_editorial_heading(build_tools, artist_three, heading_three)
    settings_three, atmos_three = work / "settings-list.dex", work / "settings-atmos.dex"
    execute_patcher("PatchSettingsListOwner", heading_three, settings_three)
    verify_settings_list_owner(build_tools, heading_three, settings_three)
    execute_patcher("PatchAtmosPreferenceOwner", settings_three, atmos_three)
    verify_atmos_preference_owner(build_tools, settings_three, atmos_three)
    video_two, download_two = work / "video-panel.dex", work / "downloading.dex"
    execute_patcher("PatchVideoPanelOwner", picker_two, video_two)
    verify_video_panel_owner(build_tools, picker_two, video_two)
    execute_patcher("PatchDownloadingOwner", video_two, download_two)
    verify_downloading_owner(build_tools, video_two, download_two)
    radio_three, grid_three, crossfade_three = (work / "radio-actions.dex", work / "radio-grid.dex", work / "crossfade-duration.dex")
    execute_patcher("PatchRadioFeedActions", atmos_three, radio_three)
    verify_radio_feed_actions(build_tools, atmos_three, radio_three)
    execute_patcher("PatchRadioScheduleGrid", radio_three, grid_three)
    verify_radio_schedule_grid(build_tools, radio_three, grid_three)
    execute_patcher("PatchCrossfadeDurationOwner", grid_three, crossfade_three)
    verify_crossfade_duration_owner(build_tools, grid_three, crossfade_three)
    album_two, account_three = work / "compose-album.dex", work / "account-settings.dex"
    execute_patcher("PatchComposeAlbumOwner", download_two, album_two)
    verify_album(build_tools, download_two, album_two, ALBUM_HOOKS)
    execute_patcher("PatchAccountSettingsListOwner", crossfade_three, account_three)
    verify_account_settings_list_owner(build_tools, crossfade_three, account_three)
    seek_two, lyrics_two, storage_three = work / "video-seek.dex", work / "static-lyrics.dex", work / "downloaded-music.dex"
    execute_patcher("PatchVideoSeekOwner", album_two, seek_two)
    verify_video_seek_owner(build_tools, album_two, seek_two)
    execute_patcher("PatchStaticLyricsReadingOwner", seek_two, lyrics_two)
    verify_static_lyrics_reading_owner(build_tools, seek_two, lyrics_two)
    execute_patcher("PatchDownloadedMusicOwner", account_three, storage_three)
    verify_downloaded_music_owner(build_tools, account_three, storage_three)
    shelves_two, shelves_three = work / "album-shelves-two.dex", work / "album-shelves-three.dex"
    execute_patcher("PatchComposeAlbumShelves", lyrics_two, storage_three, shelves_two, shelves_three)
    verify_album_shelves(build_tools, lyrics_two, shelves_two, ALBUM_SHELF_MODEL)
    verify_album_shelves(build_tools, storage_three, shelves_three, ALBUM_SHELF_CONTROLS)
    feed_two, gift_three = work / "feed-return.dex", work / "gift-card.dex"
    execute_patcher("PatchNewFeedReturn", shelves_two, feed_two)
    verify_new_feed_return(build_tools, shelves_two, feed_two)
    execute_patcher("PatchGiftCardDialogOwner", shelves_three, gift_three)
    verify_gift_card_dialog_owner(build_tools, shelves_three, gift_three)
    options_three, playback_three = work / "album-options.dex", work / "playback-settings.dex"
    execute_patcher("PatchComposeAlbumOptions", gift_three, options_three)
    verify_album_options(build_tools, gift_three, options_three, ALBUM_OPTION_HOOKS)
    execute_patcher("PatchPlaybackSettingsOwners", options_three, playback_three)
    verify_playback_settings_owners(build_tools, options_three, playback_three)
    queue_two, title_two = work / "queue-reorder.dex", work / "playlist-title.dex"
    execute_patcher("PatchQueueReorderOwner", feed_two, queue_two)
    verify_queue_reorder_owner(build_tools, feed_two, queue_two)
    execute_patcher("PatchPlaylistTitleOwner", "title", queue_two, title_two)
    verify_playlist_title_owner(build_tools, queue_two, title_two)
    location_three, replay_three, title_three = (work / "download-location.dex",
                                                   work / "replay-dialog.dex", work / "playlist-editor.dex")
    execute_patcher("PatchDownloadLocationPreferenceOwner", playback_three, location_three)
    verify_download_location_preference_owner(build_tools, playback_three, location_three)
    execute_patcher("PatchReplayDialogOwner", location_three, replay_three)
    verify_replay_dialog_owner(build_tools, location_three, replay_three)
    execute_patcher("PatchPlaylistTitleOwner", "editor", replay_three, title_three)
    verify_playlist_title_editor(build_tools, replay_three, title_three)
    quality_one, quality_three = work / "quality-window.dex", work / "quality-buttons.dex"
    execute_patcher("PatchAudioQualityConfirmationOwner", "window", schedule_one, quality_one)
    verify_audio_quality_confirmation_window(build_tools, schedule_one, quality_one)
    execute_patcher("PatchAudioQualityConfirmationOwner", "button", title_three, quality_three)
    verify_audio_quality_confirmation_button(build_tools, title_three, quality_three)
    artist_two, artist_three = work / "artist-info-two.dex", work / "artist-info-three.dex"
    execute_patcher("PatchArtistInfoDialogOwner", title_two, artist_two, quality_three, artist_three)
    verify_artist_info_dialog_owner(build_tools, title_two, artist_two, quality_three, artist_three)
    leading_three, video_two = work / "top-leading.dex", work / "video-tracks.dex"
    execute_patcher("PatchTopLeadingAction", artist_three, leading_three)
    verify_top_leading_action(build_tools, artist_three, leading_three)
    execute_patcher("PatchVideoTrackOptions", artist_two, video_two)
    verify_video_track_options(build_tools, artist_two, video_two)
    shelf_two, shelf_three = work / "artist-pager-two.dex", work / "artist-pager-three.dex"
    execute_patcher("PatchComposeArtistShelves", video_two, leading_three, shelf_two, shelf_three)
    verify_artist_shelves(build_tools, video_two, shelf_two, ARTIST_SHELF_MODEL)
    verify_artist_shelves(build_tools, leading_three, shelf_three, ARTIST_SHELF_CONTROLS)
    grid_two, grid_three = work / "artist-grid-two.dex", work / "artist-grid-three.dex"
    execute_patcher("PatchComposeArtistGrid", shelf_two, shelf_three, grid_two, grid_three)
    verify_artist_grid(build_tools, shelf_two, grid_two, ARTIST_GRID_MODEL)
    verify_artist_grid(build_tools, shelf_three, grid_three, ARTIST_GRID_CONTROLS)
    linked_three, diag_three = work / "linked-apps.dex", work / "diagnostics.dex"
    execute_patcher("PatchLinkedAppsSettingsOwner", grid_three, linked_three)
    verify_linked_apps_settings_owner(build_tools, grid_three, linked_three)
    toolbar_three = work / "linked-apps-toolbar.dex"
    execute_patcher("PatchLinkedAppsToolbarOwner", linked_three, toolbar_three)
    verify_linked_apps_toolbar_owner(build_tools, linked_three, toolbar_three)
    execute_patcher("PatchDiagnosticsReadingOwner", toolbar_three, diag_three)
    verify_diagnostics_reading_owner(build_tools, toolbar_three, diag_three)
    flow_one, sheet_one, sheet_two, sheet_three = (work / "quality-flow.dex", work / "video-dialog.dex",
                                                        work / "video-sheet-row.dex", work / "video-sheet-layout.dex")
    execute_patcher("PatchAudioQualityFlowOrder", quality_one, flow_one)
    verify_audio_quality_flow_order(build_tools, quality_one, flow_one)
    execute_patcher("PatchVideoTrackSheet", "dialog", flow_one, sheet_one)
    verify_video_track_sheet(build_tools, "dialog", flow_one, sheet_one)
    execute_patcher("PatchVideoTrackSheet", "row", grid_two, sheet_two)
    verify_video_track_sheet(build_tools, "row", grid_two, sheet_two)
    execute_patcher("PatchVideoTrackSheet", "layout", diag_three, sheet_three)
    verify_video_track_sheet(build_tools, "layout", diag_three, sheet_three)
    subtitle_two = work / "video-subtitle-settings.dex"
    execute_patcher("PatchVideoSubtitleSettings", sheet_two, subtitle_two)
    verify_video_subtitle_settings(build_tools, sheet_two, subtitle_two)
    alt_two, chooser_two, description_two = work / "artist-alt.dex", work / "cast-chooser.dex", work / "playlist-description.dex"
    execute_patcher("PatchComposeArtistAlternateHeader", subtitle_two, alt_two)
    verify_artist_alt(build_tools, subtitle_two, alt_two, ARTIST_ALT_HOOKS)
    banner_two = work / "artist-banner.dex"
    execute_patcher("PatchComposeArtistAlternateBanner", alt_two, banner_two)
    verify_artist_banner(build_tools, alt_two, banner_two, ARTIST_BANNER_HOOKS)
    execute_patcher("PatchCastChooserOwner", banner_two, chooser_two)
    verify_cast_chooser_owner(build_tools, banner_two, chooser_two)
    execute_patcher("PatchPlaylistDescriptionOwner", chooser_two, description_two)
    verify_playlist_description_owner(build_tools, chooser_two, description_two)
    responsive_two = work / "artist-responsive-banner.dex"
    cover_two = work / "playlist-cover-indicators.dex"
    lyrics_two = work / "lyrics-share-boundary.dex"
    execute_patcher("PatchComposeArtistResponsiveBanner", description_two, responsive_two)
    verify_responsive_banner(build_tools, description_two, responsive_two, RESPONSIVE_BANNER_HOOKS)
    execute_patcher("PatchPlaylistCoverIndicators", responsive_two, cover_two)
    verify_playlist_cover_indicators(build_tools, responsive_two, cover_two)
    execute_patcher("PatchLyricsShareDialogBoundary", cover_two, lyrics_two)
    verify_lyrics_share_dialog_boundary(build_tools, cover_two, lyrics_two)
    verify_library_category_reorder(build_tools, sheet_one, lyrics_two, material_four)
    verify_library_pin_reorder(build_tools, lyrics_two)
    photo_three = work / "playlist-photo-source.dex"
    verify_playlist_photo_permissions(build_tools, lyrics_two)
    execute_patcher("PatchPlaylistPhotoSource", sheet_three, photo_three)
    verify_playlist_photo_source(build_tools, sheet_three, photo_three)
    verify_atmos_preserved(build_tools, original_search, photo_three)
    verify_lyrics_share_line_contract(build_tools, sheet_one, lyrics_two)
    for path, targets in ((lyrics_two, CONCERT_DEX2), (photo_three, CONCERT_DEX3)):
        _, methods = dump_concert_contract(build_tools, path, targets)
        verify_concert(methods, targets)
    verify_modal_window_contract(build_tools, sheet_one, lyrics_two, material_four)
    replacements = {"classes.dex": sheet_one.read_bytes(), "classes2.dex": lyrics_two.read_bytes(),
                    "classes3.dex": photo_three.read_bytes()}
    references = set()
    for payload in replacements.values():
        references.update(bridge_references(payload))
    companion = compile_navigation(java, build_tools, android_jar, work, references)
    verify_library_reorder_arity(build_tools, work / "dex" / "classes.dex", shared=True)
    replacements["classes5.dex"] = companion
    print(f"Verified {len(references)} exact native-to-companion method descriptors.", flush=True)
    for name, payload in replacements.items():
        require(payload[:4] == b"dex\n" and payload[7] == 0 and
                struct.unpack_from("<I", payload, 32)[0] == len(payload) and
                payload[12:32] == hashlib.sha1(payload[32:]).digest() and
                struct.unpack_from("<I", payload, 8)[0] == zlib.adler32(payload[12:]),
                f"Invalid DEX header/signature/checksum: {name}")
    unaligned, aligned = work / "unaligned.apk", work / "aligned.apk"
    replace_payload(fixture, unaligned, replacements, dex_hashes, libraries)
    run_build_tool(build_tools, "zipalign", "-P", "16", "4", unaligned, aligned)
    run_build_tool(build_tools, "zipalign", "-c", "-P", "16", "4", aligned)
    for name, payload in replacements.items():
        base_hashes[name] = hashlib.sha256(payload).hexdigest()
    with zipfile.ZipFile(aligned) as apk:
        require(apk.testzip() is None and payload_hashes(apk, lambda name: True) == base_hashes,
                "Navigation fixture altered other payload bytes")
    aligned.chmod(0o600)
    os.link(aligned, output)
    with output.open("rb") as package:
        print("Unsigned opt-in navigation integration fixture SHA-256 " + sha256(package))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("working_apkm", type=Path)
    parser.add_argument("output", type=Path)
    parser.add_argument("--apkeditor", type=Path, required=True)
    parser.add_argument("--build-tools", type=Path, required=True)
    parser.add_argument("--android-jar", type=Path, required=True)
    parser.add_argument("--java", default="java")
    args = parser.parse_args()
    try:
        build_navigation(args.working_apkm, args.output, args.apkeditor, args.build_tools,
                         args.android_jar, args.java)
    except (OSError, ValueError, KeyError, subprocess.CalledProcessError, zipfile.BadZipFile) as error:
        print(f"Navigation fixture build failed: {error}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
