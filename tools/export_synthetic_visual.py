#!/usr/bin/env python3
"""Export a review clip from a passing repository-owned emulator fixture only."""

import argparse
import json
from pathlib import Path
import re
import sys
import tempfile

import numpy as np

from android_tv_visual import crop_region, detect, need, read_video, write_png
from test_android_tv import CheckError, SYNTHETIC_SCENARIO, SYNTHETIC_VISUAL, abi_set, command, decoded, file_hash, load_scenarios

PALETTE = {"header": (152, 96, 184), "tile": (64, 224, 160),
           "left-focus": (230, 192, 64), "right-focus": (230, 192, 64)}
SIZES = {"header": ((0.97, 1), (0.15, 0.21)), "tile": ((0.05, 0.11), (0.05, 0.11)),
         "left-focus": ((0.16, 0.22), (0.09, 0.13)), "right-focus": ((0.16, 0.22), (0.09, 0.13))}
EXPECTED = {"visual-positive": "passed", "visual-negative": "detected", "visual-rapid": "passed"}


def mask_frame(frame, tracks, observed):
    result = np.zeros_like(frame)
    for name, rgb in PALETTE.items():
        track = tracks[name]
        need(tuple(track["rgb"]) == rgb, "Review palette changed")
        detected = detect(frame, track)
        need(detected == (tuple(observed[name]) if observed[name] is not None else None),
             "The source frame does not match its analyzed synthetic tracks")
        if detected is None:
            need(name in ("left-focus", "right-focus"), "Required fixture landmark missing")
            continue
        width, height = detected[2] - detected[0], detected[3] - detected[1]
        xr, yr = SIZES[name]
        need(xr[0] <= width <= xr[1] and yr[0] <= height <= yr[1], "Unrecognized synthetic landmark dimensions")
        original, _, _ = crop_region(frame, track["region"])
        output, _, _ = crop_region(result, track["region"])
        mask = np.all(np.abs(original.astype(np.int16) - np.asarray(rgb, dtype=np.int16)) <= track["tolerance"], axis=-1)
        need(int(mask.sum()) >= 0.80 * width * height * frame.shape[0] * frame.shape[1],
             "Unrecognized synthetic landmark shape")
        # Export mask geometry at known, fixed colors. Original pixels are never copied.
        output[mask] = rgb
    return result


def review_clip(in_dir, out_dir, label, tracks, result):
    brackets = result["input_device_brackets_ns"]
    gap = result["max_frame_gap_ms"]
    need(isinstance(brackets, list) and 1 <= len(brackets) <= 2 and all(
        isinstance(pair, list) and len(pair) == 2 and all(type(point) is int for point in pair)
        and 0 < pair[0] <= pair[1] for pair in brackets
    ) and type(gap) in (int, float) and 0 < gap <= 250, "Unexpected synthetic input bracket or frame gap")
    source = in_dir / f"{label}.mp4"
    data = in_dir / f"{label}.frames.jsonl"
    need(all(path.is_file() and not path.is_symlink() for path in (source, data)), "Missing fixture recording or frame data")
    samples = [json.loads(row) for row in data.read_text(encoding="utf-8").splitlines()]
    need(len(samples) == result["analyzed_frames"] and 2 <= len(samples) <= 600, "Unexpected synthetic sample count")
    left, right = samples[0]["frame"], samples[-1]["frame"]
    times, pts, resolution, _drift = read_video(source, "ffprobe", command)
    need(resolution in ((640, 360), (1280, 720)) and (0 <= left < right < len(pts)),
         "Unexpected original fixture recording bounds")
    entries = []
    for row, index in zip(samples, range(left, right + 1), strict=True):
        need(row["frame"] == index and row["video_pts_ns"] == pts[index] and row["elapsed_realtime_ns"] == times[index],
             "Synthetic review frame timestamps differ from the source")
        entries.append({"source_frame": index, "source_video_pts_ns": pts[index], "elapsed_realtime_ns": times[index],
                        "tracks": {name: row["boxes"][name] for name in PALETTE}})

    with tempfile.TemporaryDirectory() as directory:
        temp = Path(directory)
        raw = temp / "source.rgb"
        command(["ffmpeg", "-v", "error", "-noautorotate", "-threads", "2", "-filter_threads", "2", "-i", str(source),
                 "-map", "0:v:0", "-an", "-sn", "-fps_mode", "passthrough",
                 "-vf", f"select=between(n\\,{left}\\,{right}),scale=640:360", "-pix_fmt", "rgb24", "-f", "rawvideo", str(raw)],
                timeout=60)
        need(raw.stat().st_size == len(entries) * 640 * 360 * 3, "Unexpected synthetic decode size")
        frames = np.memmap(raw, mode="r", dtype=np.uint8, shape=(len(entries), 360, 640, 3))
        playlist = ["ffconcat version 1.0"]
        for offset, frame in enumerate(frames):
            name = f"frame-{offset:04d}.png"
            write_png(temp / name, mask_frame(frame, tracks, entries[offset]["tracks"]))
            playlist.extend((f"file '{name}'", "option framerate 1000"))
            if offset + 1 < len(entries):
                playlist.append(f"duration {(pts[left + offset + 1] - pts[left + offset]) / 1e9:.9f}")
        timeline = temp / "masked.ffconcat"
        timeline.write_text("\n".join(playlist) + "\n", encoding="ascii")
        target = out_dir / f"{label}-masked.mp4"
        command(["ffmpeg", "-v", "error", "-f", "concat", "-safe", "0", "-i", str(timeline),
                 "-map", "0:v:0", "-map_metadata", "-1", "-an", "-sn", "-fps_mode", "passthrough",
                 "-enc_time_base", "1:1000", "-c:v", "libx264", "-threads", "2", "-bf", "0", "-pix_fmt", "yuv420p",
                 "-movflags", "+faststart", str(target)], timeout=60)
        observed = command(["ffprobe", "-v", "error", "-select_streams", "v:0", "-show_frames", "-show_entries",
                            "frame=best_effort_timestamp_time", "-of", "json", str(target)], timeout=30)
        masked_pts = [round(float(row["best_effort_timestamp_time"]) * 1e9) for row in json.loads(observed.stdout)["frames"]]
        need(len(masked_pts) == len(entries) and all(abs(masked - (original - pts[left])) <= 2_000_000
             for masked, original in zip(masked_pts, pts[left:right + 1])), "Masked review clip changed the capture cadence")

    output = {"source_sha256": file_hash(source), "input_device_brackets_ns": brackets,
              "max_frame_gap_ms": gap, "masked_clip_sha256": file_hash(target),
              "source_frames": entries}
    (out_dir / f"{label}-timing.json").write_text(json.dumps(output, indent=2) + "\n", encoding="utf-8")


def export(in_dir, out_dir, apk, aapt, commit):
    need(re.fullmatch(r"[a-f0-9]{40}", commit), "Expected the full source commit")
    repo = Path(__file__).resolve().parents[1]
    need(not out_dir.resolve().is_relative_to(repo), "Synthetic evidence output belongs outside the repository")
    report = json.loads((in_dir / "result.json").read_text(encoding="utf-8"))
    need(report["app_kind"] == "synthetic-visual" and report["status"] == report["app_launch"] == report["armv7_jni"] == "passed"
         and report["requested_cases"] == list(EXPECTED), "Only a complete synthetic fixture run is exportable")
    badge = decoded(command([aapt, "dump", "badging", str(apk)]).stdout)
    need(badge.startswith(f"package: name='{SYNTHETIC_VISUAL}' ") and not abi_set(apk)
         and file_hash(apk) == report["apk_sha256"], "Recorded APK is not the repository-owned synthetic fixture")
    cases = report["cases"]
    need([case["id"] for case in cases] == list(EXPECTED), "Unexpected synthetic case set")
    config = load_scenarios(SYNTHETIC_SCENARIO)
    out_dir.mkdir(mode=0o700)
    outcomes = {}
    for case, spec in zip(cases, config, strict=True):
        case_id = case["id"]
        need(case["status"] == "passed" and len(case["visual"]) == 1 and case["visual"][0]["status"] == EXPECTED[case_id],
             "Incomplete or unexpected synthetic case outcome")
        review_clip(in_dir, out_dir, f"{case_id}-001", spec["steps"][0]["visual"]["tracks"], case["visual"][0])
        outcomes[case_id] = EXPECTED[case_id]
    provenance = {"kind": "palette-masked synthetic recording", "actual_apple_music": False,
                  "source_commit": commit, "fixture_package": SYNTHETIC_VISUAL, "fixture_apk_sha256": report["apk_sha256"],
                  "outcomes": outcomes}
    (out_dir / "provenance.json").write_text(json.dumps(provenance, indent=2) + "\n", encoding="utf-8")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--evidence", required=True, type=Path)
    parser.add_argument("--out", required=True, type=Path)
    parser.add_argument("--fixture-apk", required=True, type=Path)
    parser.add_argument("--aapt", required=True)
    parser.add_argument("--commit", required=True)
    args = parser.parse_args()
    try:
        export(args.evidence, args.out, args.fixture_apk, args.aapt, args.commit)
    except (CheckError, OSError, ValueError, KeyError, TypeError):
        print("Synthetic review export rejected its input; no raw recording is eligible for upload.", file=sys.stderr)
        return 1
    print("Prepared masked synthetic review clips and frame timing.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
