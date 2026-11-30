"""Record guarded TV inputs and analyze video in Android's elapsed-realtime clock."""

from bisect import bisect_right
from contextlib import contextmanager
import csv
import json
import math
from pathlib import Path
import re
import struct
import subprocess
import tempfile
import time
import uuid
import zlib


class VisualError(ValueError):
    pass


SCALES = ("window_animation_scale", "transition_animation_scale", "animator_duration_scale")
LEGACY_MAGIC = b"#VV1NSC0PET1ME!#"
WINSCOPE_MAGIC = b"#VV1NSC0PET1ME2#"
PHASES = {"before", "after", "final", "all"}
NS_PER_MS = 1_000_000
BASELINE_NS = 100 * NS_PER_MS


def need(condition, message):
    if not condition:
        raise VisualError(message)


def number(value, low, high):
    return type(value) in (int, float) and low <= value <= high


def interval(value, low=0, high=1):
    return (isinstance(value, list) and len(value) == 2
            and all(number(part, low, high) for part in value) and value[0] < value[1])


def rect(value):
    return (isinstance(value, list) and len(value) == 4
            and interval(value[::2]) and interval(value[1::2]))


def validate_visual(spec, key_count, slug):
    required = {"watch_ms", "max_frame_gap_ms", "tracks", "checks"}
    optional = {"inter_key_ms", "max_input_gap_ms", "max_input_bracket_ms", "final_ms", "order"}
    need(isinstance(spec, dict) and required <= spec.keys() <= required | optional,
         "Invalid visual step fields")
    need(1 <= key_count <= 6, "A visual step needs 1–6 D-pad inputs")
    need(number(spec["watch_ms"], 100, 5000) and number(spec["max_frame_gap_ms"], 10, 250)
         and number(spec.get("final_ms", 120), 30, spec["watch_ms"]), "Invalid visual timing window")
    delays = spec.get("inter_key_ms", [])
    need(isinstance(delays, list) and len(delays) == key_count - 1
         and all(number(delay, 0, 1000) for delay in delays), "Visual inputs need an explicit interval per key pair")
    need((key_count == 1 and "max_input_gap_ms" not in spec) or
         (key_count > 1 and number(spec.get("max_input_gap_ms"), 40, 1600)),
         "Multi-input steps must bound the actual input gap")
    need(number(spec.get("max_input_bracket_ms", 350), 20, 900), "Invalid input clock bracket")
    tracks = spec["tracks"]
    need(isinstance(tracks, dict) and 1 <= len(tracks) <= 8, "A visual step needs 1–8 tracks")
    luma_tracks = set()
    for name, track in tracks.items():
        need(slug(name) and isinstance(track, dict) and rect(track.get("region")), "Invalid visual track or region")
        if set(track) == {"region", "percentile"}:
            need(number(track["percentile"], 1, 99), "Invalid luma percentile")
            luma_tracks.add(name)
        else:
            need(set(track) == {"region", "rgb", "tolerance", "min_pixels"}
                 and isinstance(track["rgb"], list) and len(track["rgb"]) == 3
                 and all(type(channel) is int and 0 <= channel <= 255 for channel in track["rgb"])
                 and type(track["tolerance"]) is int and 0 <= track["tolerance"] <= 64
                 and type(track["min_pixels"]) is int and 1 <= track["min_pixels"] <= 200_000,
                 "Invalid visual track color, geometry or pixel count")
    checks = spec["checks"]
    need(isinstance(checks, list) and 1 <= len(checks) <= 16, "A visual step needs 1–16 assertions")
    ids = set()
    for check in checks:
        need(isinstance(check, dict) and slug(check.get("id")) and check["id"] not in ids
             and isinstance(check.get("track"), str) and check["track"] in tracks, "Invalid visual assertion identity")
        ids.add(check["id"])
        base = {"id", "kind", "track"}
        kind = check.get("kind")
        need((check["track"] in luma_tracks) == (kind == "brightness"), "Assertion uses the wrong type of visual track")
        if kind in ("visible", "absent", "inside", "no-overlap", "gap"):
            fields = base | {"phase"}
            if kind == "inside":
                fields.add("region")
                need(rect(check.get("region")), "Inside assertion requires a rectangle")
            if kind in ("no-overlap", "gap"):
                fields.add("other")
                need(isinstance(check.get("other"), str) and check["other"] in (tracks.keys() - luma_tracks)
                     and check["other"] != check["track"], "Overlap assertion requires distinct tracks")
            if kind == "gap":
                fields.update(("axis", "range"))
                need(check.get("axis") in ("x", "y") and interval(check.get("range"), -1, 1),
                     "Gap assertion requires an axis and a signed range")
            need(set(check) == fields and isinstance(check["phase"], str) and check["phase"] in PHASES,
                 "Invalid spatial assertion fields or phase")
        elif kind == "arrival":
            need(set(check) == base | {"deadline_ms"} and number(check["deadline_ms"], 10, spec["watch_ms"]),
                 "Arrival assertion requires a deadline within the recording window")
        elif kind == "static":
            need(set(check) == base | {"max_drift"} and number(check["max_drift"], 0, 0.10),
                 "Static assertion requires a maximum drift")
        elif kind == "axis-static":
            need(set(check) == base | {"axis", "max_drift"}
                 and check.get("axis") in ("x", "y") and number(check["max_drift"], 0, 0.10),
                 "Axis-static assertion requires an axis and a maximum center drift")
        elif kind == "scale":
            need(set(check) == base | {"width_ratio", "height_ratio", "phase"}
                 and check["phase"] in ("after", "final") and interval(check["width_ratio"], 0.1, 4)
                 and interval(check["height_ratio"], 0.1, 4), "Scale assertion needs valid width and height ratios")
        elif kind == "brightness":
            need(set(check) == base | {"ratio", "min_baseline", "phase"} and check["phase"] in ("after", "final")
                 and interval(check["ratio"], 0.1, 4) and number(check["min_baseline"], 1, 255),
                 "Brightness assertion needs a valid baseline minimum and luma ratio")
        elif kind == "motion":
            fields = {"axis", "start", "end", "min_intermediate", "max_jump", "max_reversal",
                      "max_stall_ms", "onset_ms", "deadline_ms"}
            need(base | fields <= check.keys() <= base | fields | {"via"} and check["axis"] in ("x", "y")
                 and interval(check["start"]) and interval(check["end"])
                 and type(check["min_intermediate"]) is int and 1 <= check["min_intermediate"] <= 60
                 and number(check["max_jump"], 0.001, 1) and number(check["max_reversal"], 0, 0.5)
                 and number(check["max_stall_ms"], 10, spec["watch_ms"])
                 and number(check["deadline_ms"], 10, spec["watch_ms"])
                 and number(check["onset_ms"], 10, check["deadline_ms"]), "Invalid motion assertion")
            start, end, via = check["start"], check["end"], check.get("via")
            if via is not None:
                need(key_count > 1 and interval(via) and
                     (max(start[1], end[1]) < via[0] or via[1] < min(start[0], end[0])),
                     "Return motion needs an excursion interval and at least two inputs")
            else:
                need("via" not in check and (start[1] < end[0] or end[1] < start[0]),
                     "Motion needs distinct start and end intervals")
        else:
            raise VisualError("Unknown visual assertion")
    need(any(check["kind"] in ("motion", "arrival", "absent", "no-overlap") for check in checks),
         "A visual step requires a temporal or per-frame assertion")
    order = spec.get("order", [])
    need(isinstance(order, list) and len(order) <= 8, "Invalid visual event order")
    events = {check["id"] for check in checks if check["kind"] in ("arrival", "motion")}
    for rule in order:
        need(isinstance(rule, dict) and set(rule) == {"first", "then", "max_lag_ms"}
             and isinstance(rule["first"], str) and isinstance(rule["then"], str)
             and {rule["first"], rule["then"]} <= events and rule["first"] != rule["then"]
             and number(rule["max_lag_ms"], 0, spec["watch_ms"]), "Invalid visual event order rule")


@contextmanager
def animations(tv):
    saved = {}
    try:
        for key in SCALES:
            value = tv.shell("settings", "get", "global", key)
            try:
                valid = value == "null" or math.isfinite(float(value))
            except ValueError:
                valid = False
            need(valid, "Cannot read original Android animation scales")
            saved[key] = value
            tv.shell("settings", "put", "global", key, "1.0")
        actual = {key: tv.shell("settings", "get", "global", key) for key in SCALES}
        need(all(value in ("1", "1.0") for value in actual.values()), "Android animations could not be enabled")
        tv.report["visual_animation_scales"] = actual
        yield
    finally:
        errors = []
        for key, value in saved.items():
            try:
                command = ("delete", "global", key) if value == "null" else ("put", "global", key, value)
                tv.shell("settings", *command)
            except Exception as exc:
                errors.append(exc)
        if errors:
            raise VisualError("Could not restore Android animation scales") from errors[0]


def clock_ns(line):
    match = re.match(r"^([0-9]+)\.([0-9]{2})(?:\s|$)", line)
    need(match, "Unexpected Android /proc/uptime precision")
    return int(match[1]) * 1_000_000_000 + int(match[2]) * 10_000_000


def inject(tv, keys, long_press, delays):
    brackets = []
    for index, key in enumerate(keys):
        if index:
            time.sleep(delays[index - 1] / 1000)
        options = "--longpress " if long_press else ""
        # The key comes exclusively from the harness allowlist. Clock reads surround the device command.
        sample = tv.shell(f"cat /proc/uptime; input keyevent {options}{key} && cat /proc/uptime", timeout=20)
        lines = sample.splitlines()
        need(len(lines) == 2, "Input produced no device clock bracket")
        start, end = map(clock_ns, lines)
        need(start <= end, "Android input clock moved backwards")
        bracket = [start, end + 10_000_000]
        brackets.append(bracket)
        tv.record("input.device_bracket", key=key, elapsed_realtime_ns=bracket)
    return brackets


@contextmanager
def screenrecord(tv, name, time_limit=40):
    remote = f"/data/local/tmp/tv-visual-{uuid.uuid4().hex}"
    video = tv.out / f"{name}.mp4"
    synthetic = tv.report.get("app_kind") == "synthetic-visual"
    size = "640x360" if synthetic else "1280x720"
    bitrate = 4_000_000 if synthetic else 20_000_000
    start = (f"echo $$ > {remote}.pid; exec screenrecord --verbose --size {size} "
             f"--bit-rate {bitrate} --time-limit {time_limit} {remote}.mp4")
    # A unique file name also identifies the recorder when signaling it on a shared ADB server.
    stop = (f"pid=$(cat {remote}.pid 2>/dev/null) && "
            f"grep -aqF {remote}.mp4 /proc/$pid/cmdline && kill -INT $pid")
    with (tv.out / f"{name}-screenrecord.log").open("wb") as log:
        proc = subprocess.Popen([tv.args.adb, "-s", tv.args.serial, "shell", "-T", start],
                                stdout=log, stderr=subprocess.STDOUT)
        try:
            deadline = time.monotonic() + 12
            while not tv.shell(f"test -s {remote}.mp4 && echo ready", timeout=5, check=False):
                need(proc.poll() is None and time.monotonic() < deadline,
                     "Android screenrecord failed to start; see private recorder log")
                time.sleep(0.1)
            # The MP4 header can appear before the encoder delivers its first samples.
            tv.shell("sleep", "1", timeout=5)
            yield video, lambda: proc.poll() is None
        finally:
            try:
                if proc.poll() is None:
                    tv.shell(stop, timeout=5, check=False)
                    proc.wait(timeout=10)
                if proc.returncode == 0:
                    tv.adb("pull", f"{remote}.mp4", str(video), timeout=25)
            finally:
                if proc.poll() is None:
                    proc.kill()
                    proc.wait(timeout=5)
                tv.shell("rm", "-f", f"{remote}.pid", f"{remote}.mp4", timeout=5, check=False)
    need(video.is_file() and video.stat().st_size > 0, "Android screenrecord failed to finalize its MP4")


def elapsed_timestamps(data, count):
    # The MP4 is produced by our recorder. Check framing/count and later cross-check against video PTS.
    for magic, header, scale in ((WINSCOPE_MAGIC, "<IqI", 1), (LEGACY_MAGIC, "<I", 1000)):
        offset = data.find(magic)
        if offset < 0:
            continue
        offset += len(magic)
        size = struct.calcsize(header)
        need(len(data) >= offset + size, "Truncated Winscope frame time header")
        values = struct.unpack_from(header, data, offset)
        need(magic != WINSCOPE_MAGIC or values[0] == 2, "Unknown Winscope metadata version")
        need(count == values[-1] > 1 and len(data) >= offset + size + count * 8,
             "Recorded video and Winscope frame counts disagree")
        frames = [value * scale for value in struct.unpack_from(f"<{count}Q", data, offset + size)]
        need(all(second > first for first, second in zip(frames, frames[1:])),
             "Winscope frame times are not strictly increasing")
        return frames
    raise VisualError("Screenrecord did not embed Winscope timestamps; cannot synchronize this recording")


def read_video(video, ffprobe, command, timeout=30):
    result = command([ffprobe, "-v", "error", "-select_streams", "v:0", "-show_frames", "-show_streams",
                      "-show_entries", "frame=best_effort_timestamp_time:stream=width,height", "-of", "json", str(video)],
                     timeout=timeout)
    metadata = json.loads(result.stdout)
    need(len(metadata.get("streams", [])) == 1, "Video stream missing")
    stream = metadata["streams"][0]
    width, height = stream.get("width", 0), stream.get("height", 0)
    need(width > 0 and height > 0, "Video resolution missing")
    frames = metadata.get("frames", [])
    try:
        pts = [round(float(frame["best_effort_timestamp_time"]) * 1_000_000_000) for frame in frames]
    except (KeyError, ValueError) as exc:
        raise VisualError("Video PTS are missing") from exc
    times = elapsed_timestamps(video.read_bytes(), len(pts))
    maximum_drift = max(abs((pts_ns - pts[0]) - (elapsed_ns - times[0])) for pts_ns, elapsed_ns in zip(pts, times))
    need(maximum_drift <= 2_000_000, "Decoded video PTS disagree with Winscope elapsed-realtime timestamps")
    return times, pts, (width, height), maximum_drift


def crop_region(frame, region):
    height, width, _channels = frame.shape
    x0, y0, x1, y1 = region
    left, top = int(x0 * width), int(y0 * height)
    return frame[top:math.ceil(y1 * height), left:math.ceil(x1 * width)], left, top


def detect(frame, track):
    import numpy as np

    height, width, _channels = frame.shape
    crop, left, top = crop_region(frame, track["region"])
    rgb = np.asarray(track["rgb"], dtype=np.int16)
    matches = np.all(np.abs(crop.astype(np.int16) - rgb) <= track["tolerance"], axis=-1)
    y, x = np.nonzero(matches)
    if x.size < track["min_pixels"]:
        return None
    return (float((x.min() + left) / width), float((y.min() + top) / height),
            float((x.max() + left + 1) / width), float((y.max() + top + 1) / height))


def sample_luma(frame, track):
    import numpy as np

    crop, _, _ = crop_region(frame, track["region"])
    # Rec.709 encoded luma, relative to the same ROI in the baseline frame. No RGB mask.
    return float(np.percentile(crop @ np.array([0.2126, 0.7152, 0.0722]), track["percentile"]))


def write_png(path, frame):
    height, width, _channels = frame.shape

    def chunk(kind, data):
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data))

    header = struct.pack(">IIBBBBB", width, height, 8, 2, 0, 0, 0)
    scanlines = b"".join(b"\x00" + row.tobytes() for row in frame)
    path.write_bytes(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", header)
                     + chunk(b"IDAT", zlib.compress(scanlines, 1)) + chunk(b"IEND", b""))


def within(value, limits):
    return limits[0] <= value <= limits[1]


def latency(first_ns, prior_ns, bracket):
    return [round(max(0, prior_ns - bracket[1]) / NS_PER_MS, 2),
            round(max(0, first_ns - bracket[0]) / NS_PER_MS, 2)]


def evaluate(check, samples, brackets, finish_ns, final_ms):
    initial = [sample for sample in samples if sample["elapsed_realtime_ns"] < brackets[0][0]]
    after = [sample for sample in samples if sample["elapsed_realtime_ns"] >= brackets[0][0]]
    final = [sample for sample in after if sample["elapsed_realtime_ns"] >= finish_ns - final_ms * NS_PER_MS]
    phases = {"before": initial, "after": after, "final": final, "all": samples}
    kind, name = check["kind"], check["track"]
    before_box = initial[-1]["boxes"].get(name)
    violations = []
    metrics = {}
    if kind in ("visible", "absent", "inside", "no-overlap", "gap", "scale", "brightness"):
        measures = []
        for sample in phases[check["phase"]]:
            box = sample["boxes"].get(name)
            if kind == "visible":
                valid = box is not None
            elif kind == "absent":
                valid = box is None
            elif kind == "inside":
                region = check["region"]
                valid = box is not None and all(box[i] >= region[i] for i in (0, 1)) \
                    and all(box[i] <= region[i] for i in (2, 3))
            elif kind == "no-overlap":
                other = sample["boxes"][check["other"]]
                valid = box is not None and other is not None and (
                    min(box[2], other[2]) <= max(box[0], other[0])
                    or min(box[3], other[3]) <= max(box[1], other[1]))
            elif kind == "gap":
                other = sample["boxes"][check["other"]]
                axis = 0 if check["axis"] == "x" else 1
                val = other[axis] - box[axis + 2] if box is not None and other is not None else None
                if val is not None:
                    measures.append(val)
                valid = val is not None and within(val, check["range"])
            elif kind == "scale":
                valid = before_box is not None and box is not None
                if valid:
                    x, y = ((box[axis + 2] - box[axis]) / (before_box[axis + 2] - before_box[axis]) for axis in (0, 1))
                    measures.append((x, y))
                    valid = within(x, check["width_ratio"]) and within(y, check["height_ratio"])
            else:
                baseline = initial[-1]["luma"][name]
                valid = baseline >= check["min_baseline"]
                if valid:
                    ratio = sample["luma"][name] / baseline
                    measures.append(ratio)
                    valid = within(ratio, check["ratio"])
            if not valid:
                violations.append(sample["frame"])
        metrics["failed_frames"] = violations
        if measures:
            if kind == "scale":
                metrics["width_ratio_range"], metrics["height_ratio_range"] = [
                    [round(min(axis), 4), round(max(axis), 4)] for axis in zip(*measures)]
            else:
                metrics["measured_range"] = [round(min(measures), 4), round(max(measures), 4)]
    elif kind == "static":
        if before_box is None or any(sample["boxes"][name] is None for sample in samples):
            violations.append("track missing")
        else:
            drift = max(abs(observed - original) for sample in samples
                        for observed, original in zip(sample["boxes"][name], before_box))
            metrics["max_edge_drift"] = round(drift, 6)
            if drift > check["max_drift"]:
                violations.append("stationary geometry moved")
    elif kind == "axis-static":
        # Observe protected-axis translation independently of symmetric scaling.
        if before_box is None or any(sample["boxes"][name] is None for sample in samples):
            violations.append("track missing")
        else:
            axis = 0 if check["axis"] == "x" else 1
            center = lambda box: (box[axis] + box[axis + 2]) / 2
            drift = max(abs(center(sample["boxes"][name]) - center(before_box)) for sample in samples)
            metrics["axis"] = check["axis"]
            metrics["max_center_drift"] = round(drift, 6)
            if drift > check["max_drift"]:
                violations.append("protected axis moved")
    elif kind == "arrival":
        # A late disappearance fails even if a marker briefly entered the correct end region.
        first_stable = next((index + 1 for index in range(len(after) - 1, -1, -1)
                             if after[index]["boxes"][name] is None), 0)
        if any(sample["boxes"][name] is not None for sample in initial) or first_stable == len(after):
            violations.append("marker did not appear from the verified absent state")
        else:
            sample = after[first_stable]
            previous = after[first_stable - 1] if first_stable else initial[-1]
            measured = latency(sample["elapsed_realtime_ns"], previous["elapsed_realtime_ns"], brackets[0])
            metrics.update({"latency_ms": measured, "arrival_frame": sample["frame"]})
            if measured[1] > check["deadline_ms"] or not all(row["boxes"][name] for row in final):
                violations.append("marker missed the arrival deadline or final position")
    elif any(sample["boxes"][name] is None for sample in samples):
        violations.append("motion track missing")
    else:
        axis = 0 if check["axis"] == "x" else 1
        frames = [initial[-1], *after]
        def position(sample):
            box = sample["boxes"][name]
            return (box[axis] + box[axis + 2]) / 2

        positions = list(map(position, frames))
        start, end = check["start"], check["end"]
        first = next((index for index, value in enumerate(positions) if not within(value, start)), None)
        last_outside = next((index for index in range(len(positions) - 1, -1, -1)
                             if not within(positions[index], end)), None)
        if (not all(within(position(sample), start) for sample in initial) or first is None
                or last_outside is None or last_outside == len(positions) - 1):
            violations.append("motion did not connect the expected start and final positions")
        else:
            settled = last_outside + 1
            via = check.get("via")
            direction = 1 if start[1] < (via or end)[0] else -1
            progress = [direction * value for value in positions]
            turn = max(range(len(progress)), key=lambda index: (progress[index], index)) if via else len(progress) - 1
            legs = [progress[:turn + 1]]
            if via:
                legs.append([-value for value in progress[turn:]])
                metrics["turn_frame"] = frames[turn]["frame"]
                metrics["turn_position"] = round(positions[turn], 6)
                if not within(positions[turn], via) or first >= turn or turn >= settled:
                    violations.append("motion did not turn inside the expected excursion interval")
                elif frames[turn + 1]["elapsed_realtime_ns"] < brackets[-1][0]:
                    violations.append("return movement preceded the last input")
            reversal = max(max(leg[:index + 1]) - value for leg in legs for index, value in enumerate(leg))
            max_jump = max(abs(second - first) for first, second in zip(positions, positions[1:]))
            spans = [positions[first:turn]] + ([positions[turn + 1:settled]] if via else [])
            intermediate = min(len({round(value, 2) for value in span
                                    if not within(value, start) and not within(value, end)}) for span in spans)
            # Treat movement below two analysis pixels as stalled. Include the interval up to next progress.
            stall_ns = 0
            last_progress = first - 1
            epsilon = 0.004 if axis == 0 else 0.006
            for index in range(first, settled + 1):
                gap = frames[index]["elapsed_realtime_ns"] - frames[last_progress]["elapsed_realtime_ns"]
                stall_ns = max(stall_ns, gap)
                if abs(positions[index] - positions[last_progress]) >= epsilon:
                    last_progress = index
            onset = latency(frames[first]["elapsed_realtime_ns"], frames[first - 1]["elapsed_realtime_ns"], brackets[0])
            settle = latency(frames[settled]["elapsed_realtime_ns"], frames[settled - 1]["elapsed_realtime_ns"], brackets[-1])
            metrics.update({"onset_ms": onset, "settle_ms": settle, "onset_frame": frames[first]["frame"],
                            "settled_frame": frames[settled]["frame"], "start": round(positions[0], 6),
                            "end": round(positions[-1], 6), "intermediate_positions": intermediate,
                            "max_jump": round(max_jump, 6), "max_reversal": round(reversal, 6),
                            "max_motion_gap_ms": round(stall_ns / NS_PER_MS, 2)})
            for condition, reason in (
                (intermediate >= check["min_intermediate"], "too few intermediate positions"),
                (max_jump <= check["max_jump"], "abrupt position jump"),
                (reversal <= check["max_reversal"], "unexpected reversal"),
                (stall_ns <= check["max_stall_ms"] * NS_PER_MS, "motion stalled"),
                (onset[1] <= check["onset_ms"], "late movement onset"),
                (settle[1] <= check["deadline_ms"], "late settling"),
                (frames[settled]["elapsed_realtime_ns"] < finish_ns - final_ms * NS_PER_MS,
                 "final position was not stable throughout the required hold"),
            ):
                if not condition:
                    violations.append(reason)
    return {"id": check["id"], "kind": kind, "status": "failed" if violations else "passed",
            "violations": violations, **metrics}


def evaluate_order(rule, checks, times):
    events = [checks[rule[part]] for part in ("first", "then")]
    frames = [event.get("onset_frame", event.get("arrival_frame")) for event in events]
    lag = ((times[frames[1]] - times[frames[0]]) / NS_PER_MS if None not in frames else None)
    passed = lag is not None and 0 <= lag <= rule["max_lag_ms"]
    return {"id": f"{rule['first']}-before-{rule['then']}", "kind": "order",
            "status": "passed" if passed else "failed", "lag_ms": round(lag, 2) if lag is not None else None,
            "violations": [] if passed else ["visual event order or lag does not meet the configured bound"]}


def hardware_frames(payload):
    """Parse per-window HWUI deadlines measured since a separate gfxinfo reset."""
    frames = set()
    for section in payload.split("---PROFILEDATA---")[1::2]:
        rows = csv.DictReader(section.strip().splitlines())
        for row in rows:
            try:
                intended, deadline, completed = (int(row[key]) for key in
                                                  ("IntendedVsync", "FrameDeadline", "FrameCompleted"))
                if row["Flags"] == "0" and 0 < intended < deadline < 2**63 - 1 and intended <= completed < 2**63 - 1:
                    frames.add((intended, deadline, completed))
            except (KeyError, TypeError, ValueError):
                continue
    return {"valid_rows": len(frames), "missed_deadlines": sum(completed > deadline for _, deadline, completed in frames)}


def analyze_video(video, spec, brackets, screen_size, command, ffmpeg="ffmpeg", ffprobe="ffprobe"):
    import numpy as np

    times, pts, resolution, drift = read_video(video, ffprobe, command)
    width, height = resolution
    need(abs(width / height - screen_size[0] / screen_size[1]) < 0.01,
         "Recording and screenshot aspect ratios disagree; uncalibrated regions")
    analysis_width = min(640, width)
    analysis_height = round(height * analysis_width / width)
    finish = brackets[-1][1] + round(spec["watch_ms"] * NS_PER_MS)
    baseline = brackets[0][0] - BASELINE_NS
    start_index = next((index for index in range(len(times) - 1, -1, -1) if times[index] <= baseline), None)
    end_index = next((index for index, stamp in enumerate(times) if stamp >= finish), None)
    need(start_index is not None and end_index is not None and end_index > start_index,
         f"Recording does not frame the complete input and observation window ({len(times)} frames across "
         f"{(times[-1] - times[0]) / NS_PER_MS:.1f} ms; lead {(baseline - times[0]) / NS_PER_MS:.1f} ms; "
         f"tail {(times[-1] - finish) / NS_PER_MS:.1f} ms; input span {(brackets[-1][1] - brackets[0][0]) / NS_PER_MS:.1f} ms)")
    need(times[start_index + 1] < brackets[0][0], "Recording has fewer than two pre-input frames")
    maximum_gap = max(times[index] - times[index - 1] for index in range(start_index + 1, end_index + 1)) / NS_PER_MS
    input_bracket = max(end - start for start, end in brackets) / NS_PER_MS
    input_gap = max((next_end - start for (start, _end), (_next_start, next_end)
                     in zip(brackets, brackets[1:])), default=0) / NS_PER_MS
    coverage = []
    if maximum_gap > spec["max_frame_gap_ms"]:
        coverage.append("recording frame gap exceeds configured evidence limit")
    if input_bracket > spec.get("max_input_bracket_ms", 350):
        coverage.append("device input timing bracket exceeds configured evidence limit")
    if input_gap > spec.get("max_input_gap_ms", 0):
        coverage.append("conservative input separation exceeds configured rapid-input limit")
    samples = []
    exported = set()
    with tempfile.TemporaryDirectory(dir=video.parent) as temp:
        raw = Path(temp) / "frames.rgb"
        command([ffmpeg, "-v", "error", "-noautorotate", "-threads", "2", "-filter_threads", "2",
                 "-i", str(video), "-map", "0:v:0", "-an", "-sn", "-fps_mode", "passthrough",
                 "-vf", f"select=between(n\\,{start_index}\\,{end_index}),scale={analysis_width}:{analysis_height}",
                 "-pix_fmt", "rgb24", "-f", "rawvideo", str(raw)], timeout=60)
        count = end_index - start_index + 1
        need(raw.stat().st_size == count * analysis_width * analysis_height * 3,
             "Decoded video frame count does not match frame timestamps")
        decoded = np.memmap(raw, dtype=np.uint8, mode="r", shape=(count, analysis_height, analysis_width, 3))
        color_tracks = {name: track for name, track in spec["tracks"].items() if "rgb" in track}
        luma_tracks = {name: track for name, track in spec["tracks"].items() if "percentile" in track}
        for offset, frame in enumerate(decoded):
            index = start_index + offset
            samples.append({"frame": index, "elapsed_realtime_ns": times[index], "video_pts_ns": pts[index],
                            "boxes": {name: detect(frame, track) for name, track in color_tracks.items()},
                            "luma": {name: sample_luma(frame, track) for name, track in luma_tracks.items()}})
        checks = [evaluate(check, samples, brackets, finish, spec.get("final_ms", 120)) for check in spec["checks"]]
        observed_checks = {check["id"]: check for check in checks}
        checks += [evaluate_order(rule, observed_checks, times) for rule in spec.get("order", [])]
        exported.update((start_index, min(start_index + 1, end_index), end_index))
        for check in checks:
            exported.update(check[field] for field in ("arrival_frame", "onset_frame", "settled_frame", "turn_frame")
                            if field in check)
            failed = check.get("failed_frames", [])
            if failed:
                exported.update((failed[0], failed[-1]))
        for index in exported:
            write_png(video.with_name(f"{video.stem}-frame-{index:04d}.png"), decoded[index - start_index])
    video.with_suffix(".frames.jsonl").write_text("".join(json.dumps(sample) + "\n" for sample in samples), encoding="utf-8")
    return {"status": ("inconclusive" if coverage else "failed" if any(check["status"] == "failed" for check in checks)
                       else "passed"), "coverage_errors": coverage, "resolution": resolution,
            "analysis_resolution": [analysis_width, analysis_height], "frame_count": len(times),
            "analyzed_frames": len(samples), "max_frame_gap_ms": round(maximum_gap, 2),
            "max_pts_alignment_error_ms": round(drift / NS_PER_MS, 3),
            "max_input_clock_bracket_ms": round(input_bracket, 2), "max_input_separation_ms": round(input_gap, 2),
            "input_device_brackets_ns": brackets, "baseline_window_ms": round(BASELINE_NS / NS_PER_MS, 2),
            "exported_frames": sorted(exported), "checks": checks}


def record_video(tv, label, keys, long_press, spec):
    with screenrecord(tv, label) as (video, _active):
        tv.record("video.started", name=label)
        brackets = inject(tv, keys, long_press, spec.get("inter_key_ms", []))
        # Let the emulator clock, rather than a potentially differently scheduled host, advance
        # beyond the analyzed window. Keep reserve for encoder buffering on a busy runner.
        reserve = 4000 if tv.report.get("app_kind") == "synthetic-visual" else 1000
        tail_s = (spec["watch_ms"] + reserve) / 1000
        tv.shell("sleep", f"{tail_s:.3f}", timeout=tail_s + 5)
    tv.record("video.saved", name=label)
    return video, brackets


def warm_up_synthetic(tv):
    need(tv.report.get("app_kind") == "synthetic-visual", "Recorder warmup is restricted to the synthetic fixture")
    with screenrecord(tv, "synthetic-warmup", time_limit=10) as (_video, active):
        need(active(), "Synthetic recorder stopped before its warmup")
        # Prime the same shell/input path without moving the synthetic fixture's initial focus.
        tv.shell("input", "keyevent", "KEYCODE_UNKNOWN", timeout=5)
        tv.shell("sleep", "2", timeout=6)
    tv.report["synthetic_recorder_warmup"] = "completed"


def inspect_case_video(video, start_ns, end_ns, inputs, command):
    times, pts, size, drift = read_video(video, "ffprobe", command, timeout=120)
    video.with_suffix(".frames.jsonl").write_text("".join(
        json.dumps({"frame": index, "elapsed_realtime_ns": stamp, "video_pts_ns": pts[index]}) + "\n"
        for index, stamp in enumerate(times)
    ), encoding="utf-8")
    complete = times[0] <= start_ns < end_ns <= times[-1]
    step_windows = []
    next_unused_frame = 0
    for event in inputs:
        brackets = event["device_brackets_ns"]
        guard_end = event.get("verified_after_elapsed_ns")
        first = max(next_unused_frame, bisect_right(times, brackets[0][0]))
        stop = bisect_right(times, guard_end) if guard_end is not None else first
        count = max(0, stop - first)
        valid = count > 0 and all(start_ns <= lo <= hi <= guard_end <= end_ns for lo, hi in brackets)
        complete = complete and valid
        step_windows.append({"step": event["step"], "frame_count": count, "first_frame": first if count else None,
                             "last_frame": stop - 1 if count else None})
        if count:
            next_unused_frame = stop
    return {"status": "recorded" if complete else "inconclusive", "scope": "continuous-context",
            "file": video.name, "case_start_elapsed_ns": start_ns, "case_end_elapsed_ns": end_ns,
            "inputs": inputs, "step_windows": step_windows, "resolution": size, "frame_count": len(times),
            "frame_endpoints_ns": [times[0], times[-1]], "max_pts_alignment_error_ms": round(drift / NS_PER_MS, 3),
            "max_frame_gap_ms": round(max(second - first for first, second in zip(times, times[1:])) / NS_PER_MS, 2)}


def record_full_case(tv, label, run_steps):
    inputs = []
    with screenrecord(tv, label, time_limit=180) as (video, active):
        start_ns = clock_ns(tv.shell("cat", "/proc/uptime"))
        tv.record("case-video.start", name=label, elapsed_realtime_ns=start_ns)
        result = run_steps(inputs, active)
        end_ns = clock_ns(tv.shell("cat", "/proc/uptime")) + 10 * NS_PER_MS
        tv.record("case-video.end", name=label, elapsed_realtime_ns=end_ns)
        tv.shell("sleep", "1.250", timeout=6)
    return result, video, start_ns, end_ns, inputs
