#!/usr/bin/env python3
"""Run the Android TV compatibility probe and declarative private app scenarios."""

import argparse
from contextlib import contextmanager
from datetime import datetime, timezone
import fcntl
import hashlib
import json
import os
from pathlib import Path
import re
import shlex
import subprocess
import struct
import sys
import time
import xml.etree.ElementTree as ET
from zipfile import BadZipFile, ZipFile

import android_tv_visual as visual

PACKAGE = "com.apple.android.music"
PROBE = "tv.applemusic.checks.armv7"
SYNTHETIC_VISUAL = "tv.applemusic.checks.visual"
SYNTHETIC_SCENARIO = Path(__file__).with_name("android_tv_visual_fixture") / "scenario.json"
SYNTHETIC_VIOLATIONS = {"visual-negative-001": {"no-header-overlap"}}
KEYS = {
    "UP": "KEYCODE_DPAD_UP", "DOWN": "KEYCODE_DPAD_DOWN",
    "LEFT": "KEYCODE_DPAD_LEFT", "RIGHT": "KEYCODE_DPAD_RIGHT",
    "OK": "KEYCODE_DPAD_CENTER", "BACK": "KEYCODE_BACK",
    "MENU": "KEYCODE_MENU",
}
FIELDS = {"package", "resource-id", "class", "text", "content-desc", "selected", "checked", "enabled"}
XML_PATH = "/data/local/tmp/apple-music-tv-window.xml"
PNG_MAGIC = b"\x89PNG\r\n\x1a\n"


class CheckError(Exception):
    pass


def require(condition, message):
    if not condition:
        raise CheckError(message)


def command(argv, timeout=15, check=True):
    try:
        result = subprocess.run(argv, stdout=subprocess.PIPE, stderr=subprocess.PIPE, timeout=timeout)
    except (OSError, subprocess.TimeoutExpired) as exc:
        raise CheckError(f"{Path(argv[0]).name} failed to run ({type(exc).__name__})") from exc
    if check and result.returncode:
        # Command output can contain app or account data. Keep it out of public logs.
        raise CheckError(f"{Path(argv[0]).name} {argv[1]} failed (exit {result.returncode})")
    return result


def error_detail(error, reuse_installed):
    if reuse_installed and not isinstance(error, CheckError):
        return f"{type(error).__name__} while preparing private test evidence"
    return str(error)


def decoded(payload):
    return payload.decode("utf-8", errors="replace").strip()


def abi_set(path):
    with ZipFile(path) as apk:
        return {part.split("/")[1] for part in apk.namelist()
                if part.startswith("lib/") and part.endswith(".so")}


def leanback_component(badging, package):
    match = re.search(r"^leanback-launchable-activity: name='([A-Za-z0-9_.$]+)'", badging, re.M)
    require(match, "Fixture does not declare a Leanback launchable activity")
    return f"{package}/{match[1]}"


def installed_base_path(output):
    lines = output.splitlines()
    require(len(lines) == 1, "Expected one installed monolithic base APK for the private fixture")
    match = re.fullmatch(r"package:(/data/app/(?:[A-Za-z0-9_.=+~@-]+/)+base\.apk)", lines[0])
    require(match and not {".", ".."}.intersection(match[1].split("/")),
            "Package manager did not report a valid installed base APK")
    return match[1]


def file_hash(path):
    with path.open("rb") as file:
        return hashlib.file_digest(file, "sha256").hexdigest()


def poll(timeout, condition):
    deadline = time.monotonic() + timeout
    while True:
        value = condition()
        if value:
            return value
        if time.monotonic() >= deadline:
            return None
        time.sleep(0.5)


def sdk_binary(relative, fallback):
    sdk = os.environ.get("ANDROID_SDK_ROOT") or os.environ.get("ANDROID_HOME")
    return str(Path(sdk) / relative) if sdk else fallback


def slug(value):
    return isinstance(value, str) and re.fullmatch(r"[A-Za-z0-9][A-Za-z0-9_-]{0,47}", value)


def validate_assertion(assertion):
    require(isinstance(assertion, dict), "Assertion must be an object")
    kind = assertion.get("kind")
    forms = {
        "present": {"kind", "node"}, "absent": {"kind", "node"},
        "focus": {"kind", "node"}, "inside": {"kind", "node", "reference"},
        "below": {"kind", "node", "reference"},
        "bounds-same": {"kind", "node"}, "bounds-changed": {"kind", "node"},
    }
    require(isinstance(kind, str) and kind in forms and set(assertion) == forms[kind],
            "Unknown assertion or unexpected fields")
    for field in ("node", "reference"):
        if field in assertion:
            selector = assertion[field]
            require(isinstance(selector, dict) and selector and set(selector) <= FIELDS
                    and all(isinstance(value, str) and value for value in selector.values()),
                    "Use nonempty exact XML attribute selectors")


def load_scenarios(path):
    data = json.loads(path.read_text(encoding="utf-8"))
    require(isinstance(data, dict) and set(data) == {"cases"}, "Scenario must have a cases array")
    cases = data["cases"]
    require(isinstance(cases, list) and cases, "Scenario requires at least one case")
    ids = set()
    for case in cases:
        require(isinstance(case, dict) and set(case) == {"id", "preconditions", "steps"}
                and slug(case["id"]) and case["id"] not in ids, "Invalid or duplicate case")
        ids.add(case["id"])
        require(isinstance(case["preconditions"], list) and case["preconditions"],
                "Each case needs a prerequisite that proves its starting screen")
        for check in case["preconditions"]:
            validate_assertion(check)
            require(check["kind"] in {"present", "focus"}, "Use present/focus for preconditions")
        steps = case["steps"]
        require(isinstance(steps, list) and 1 <= len(steps) <= 100, "Each case needs 1–100 steps")
        for step in steps:
            require(isinstance(step, dict) and set(step) <=
                    {"keys", "long_press", "before", "expect", "timeout_s", "capture", "visual"},
                    "Invalid scenario step")
            keys = step.get("keys", [])
            require(isinstance(keys, list) and len(keys) <= 20 and
                    all(isinstance(key, str) and key in KEYS for key in keys), "Invalid key sequence")
            before = step.get("before", [])
            after = step.get("expect", [])
            require(isinstance(before, list) and isinstance(after, list) and after,
                    "Each step needs an observable expectation")
            for check in before + after:
                validate_assertion(check)
            require(not any(check["kind"].startswith("bounds-") for check in before),
                    "Before assertions have no earlier bounds")
            long_press = step.get("long_press", False)
            require(isinstance(long_press, bool) and (not long_press or len(keys) == 1),
                    "A long press takes exactly one key")
            require(isinstance(step.get("capture", False), bool), "capture must be true or false")
            timeout = step.get("timeout_s", 8)
            require(type(timeout) is int and 1 <= timeout <= 60, "timeout_s must be 1–60")
            if "OK" in keys:
                require(keys == ["OK"] and any(
                    check["kind"] == "focus" and "package" in check["node"]
                    and set(check["node"]) & {"resource-id", "content-desc", "text"} for check in before
                ),
                        "OK must be its own step with a verified focused control")
            if "visual" in step:
                require(any(check["kind"] == "focus" for check in before),
                        "Recorded input requires a verified starting focus")
                visual.validate_visual(step["visual"], len(keys), slug)
    return cases


def nodes(root, selector):
    return [node for node in root.iter("node")
            if all(node.get(key) == value for key, value in selector.items())]


def bounds(node):
    match = re.fullmatch(r"\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]", node.get("bounds", ""))
    if match is None:
        return None
    box = tuple(map(int, match.groups()))
    return box if box[0] < box[2] and box[1] < box[3] else None


def one_box(root, selector):
    found = nodes(root, selector) if root is not None else []
    return bounds(found[0]) if len(found) == 1 else None


def matches(check, root, before=None):
    kind = check["kind"]
    selector = check["node"]
    if kind == "focus":
        focused = list(nodes(root, {"focused": "true"}))
        return len(focused) == 1 and focused[0] in nodes(root, selector)
    if kind in {"present", "absent"}:
        return bool(nodes(root, selector)) == (kind == "present")
    first = one_box(root, selector)
    second = (one_box(before, selector) if kind.startswith("bounds-")
              else one_box(root, check["reference"]))
    if first is None or second is None:
        return False
    if kind == "bounds-same":
        return first == second
    if kind == "bounds-changed":
        return first != second
    if kind == "below":
        return first[1] >= second[3]
    return (first[0] >= second[0] and first[1] >= second[1]
            and first[2] <= second[2] and first[3] <= second[3])


def crash_signals(log, started, package=PACKAGE):
    signals = set()
    for line in log.splitlines():
        # Android logcat -v epoch begins with a decimal timestamp.
        if package not in line:
            continue
        stamp = re.match(r"^\s*(\d+)\.\d+", line)
        if not stamp or int(stamp[1]) < started:
            continue
        if re.search(r"\bam_anr\s*:", line):
            signals.add("ANR")
        if re.search(r"\bam_crash\s*:", line) or f"Process: {package}" in line:
            signals.add("Java/process crash")
        if f">>> {package}" in line:
            signals.add("native crash")
        if "UnsatisfiedLinkError" in line:
            signals.add("native loading error")
    return sorted(signals)


class Tv:
    def __init__(self, args, out, report):
        self.args = args
        self.out = out
        self.reuse_installed = getattr(args, "reuse_installed", False)
        self.report = report
        self.owned = None
        self.installed_probe = False
        self.installed_app = None
        self.app_under_test = None
        self.started = None
        self.launch_time = time.monotonic()

    def record(self, event, **fields):
        with (self.out / "timeline.jsonl").open("a", encoding="utf-8") as file:
            row = {"elapsed_s": round(time.monotonic() - self.launch_time, 3), "event": event, **fields}
            file.write(json.dumps(row) + "\n")

    def adb(self, *argv, timeout=15, check=True):
        return command([self.args.adb, "-s", self.args.serial, *argv], timeout, check)

    def shell(self, *argv, timeout=15, check=True):
        return decoded(self.adb("shell", *argv, timeout=timeout, check=check).stdout)

    def property(self, name):
        return self.shell("getprop", name, timeout=5)

    def start(self):
        entries = decoded(command([self.args.adb, "devices"], timeout=10).stdout).splitlines()
        if self.args.avd:
            require(all(line.split()[0] != self.args.serial for line in entries[1:] if line.split()),
                    "Requested emulator port already has an ADB device")
            port = self.args.serial.split("-")[1]
            with (self.out / "emulator.log").open("wb") as log:
                try:
                    self.owned = subprocess.Popen(
                        [self.args.emulator, "-avd", self.args.avd, "-port", port,
                         "-no-window", "-gpu", "swiftshader", "-no-audio",
                         "-no-snapshot", "-no-boot-anim", "-wipe-data"],
                        stdout=log, stderr=subprocess.STDOUT,
                    )
                except OSError as exc:
                    raise CheckError("Cannot start the Android emulator executable") from exc
        self.record("boot.wait")

        def online():
            if self.owned and self.owned.poll() is not None:
                raise CheckError("Emulator process exited before boot; see emulator.log")
            state = self.adb("get-state", timeout=5, check=False)
            return decoded(state.stdout) == "device"

        if not self.owned:
            require(online(), "Selected emulator is absent or offline in ADB")
        require(poll(self.args.boot_timeout, lambda: online() and
                     self.property("sys.boot_completed") == "1"),
                "Android boot timed out while waiting for ADB / sys.boot_completed")
        require(self.property("ro.kernel.qemu") == "1" or self.property("ro.boot.qemu") == "1",
                "Selected target is not identified as an Android emulator")
        require(self.shell("cmd", "package", "has-feature", "android.software.leanback") == "true",
                "Emulator has no Android TV Leanback feature")
        device = {
            "build": self.property("ro.build.fingerprint"),
            "api": self.property("ro.build.version.sdk"),
            "abi": self.property("ro.product.cpu.abi"),
            "abis": self.property("ro.product.cpu.abilist").split(","),
            "abis32": self.property("ro.product.cpu.abilist32").split(","),
            "native_bridge": self.property("ro.dalvik.vm.native.bridge"),
            "characteristics": self.property("ro.build.characteristics"),
            "size": self.shell("wm", "size"),
            "density": self.shell("wm", "density"),
        }
        self.report["device"] = device
        require(device["api"].isdigit() and int(device["api"]) >= 30, "Android API 30+ required")
        require("armeabi-v7a" in device["abis"] and "armeabi-v7a" in device["abis32"],
                "Emulator does not advertise ARMv7 in its supported and 32-bit ABI lists")
        require(device["abi"] in {"armeabi-v7a", "arm64-v8a"} or device["native_bridge"] not in {"", "0"},
                "No ARMv7 native bridge reported on this non-ARMv7 primary ABI")
        self.record("boot.ready")

    def install(self, apk, package):
        expected_abis = set() if package == SYNTHETIC_VISUAL else {"armeabi-v7a"}
        require(abi_set(apk) == expected_abis, "APK native libraries do not match the expected ABI set")
        require(not self.shell("pm", "path", package, check=False).startswith("package:"),
                f"{package} is already installed; use a clean test AVD")
        self.record("install.start", package=package)
        result = self.adb("install", "--no-streaming", str(apk), timeout=120, check=False)
        if not self.reuse_installed:
            (self.out / f"{package}-install.log").write_bytes(result.stdout + result.stderr)
        detail = "" if self.reuse_installed else "; see the private install log"
        require(not result.returncode and decoded(result.stdout).splitlines()[-1:] == ["Success"],
                f"Installation rejected for {package}{detail}")
        self.record("install.ready", package=package)

    def run_probe(self):
        self.install(self.args.probe_apk, PROBE)
        self.installed_probe = True
        result = self.adb("shell", "am", "instrument", "-w", "-r", f"{PROBE}/.ArmProbe",
                          timeout=90, check=False)
        evidence = decoded(result.stdout + result.stderr)
        if not self.reuse_installed:
            (self.out / "armv7-instrumentation.txt").write_text(evidence + "\n", encoding="utf-8")
        lines = evidence.splitlines()
        ok = not result.returncode and "INSTRUMENTATION_RESULT: armv7=137" in lines \
            and "INSTRUMENTATION_CODE: -1" in lines
        self.report["armv7_jni"] = "passed" if ok else "failed"
        detail = "" if self.reuse_installed else "; see instrumentation evidence"
        require(ok, f"ARMv7 JNI probe did not execute successfully{detail}")
        self.record("armv7.executed")

    def ui(self):
        self.adb("shell", "rm", "-f", XML_PATH, timeout=5)
        result = self.adb("shell", "uiautomator", "dump", XML_PATH, timeout=12, check=False)
        if "UI hierchary dumped" not in decoded(result.stdout) and result.returncode:
            return None
        data = self.adb("exec-out", "cat", XML_PATH, timeout=5, check=False)
        try:
            root = ET.fromstring(data.stdout)
        except ET.ParseError:
            return None
        return (root, data.stdout) if root.tag == "hierarchy" and not data.returncode else None

    def wait_ui(self, checks, timeout, before=None):
        latest = None

        def satisfied():
            nonlocal latest
            snapshot = self.ui()
            if snapshot:
                latest = snapshot
                return all(matches(check, snapshot[0], before) for check in checks)
            return False

        ok = poll(timeout, satisfied)
        return bool(ok), latest

    def capture(self, name, snapshot=None, screenshot=True):
        size = None
        if snapshot:
            (self.out / f"{name}.xml").write_bytes(snapshot[1])
        if screenshot:
            result = self.adb("exec-out", "screencap", "-p", timeout=15, check=False)
            if result.stdout.startswith(PNG_MAGIC) and len(result.stdout) >= 24:
                (self.out / f"{name}.png").write_bytes(result.stdout)
                size = struct.unpack_from(">II", result.stdout, 16)
            else:
                self.record("capture.missing", name=name)
        self.record("capture", name=name, hierarchy=bool(snapshot))
        return size

    def run_case(self, case, expected_violations=None):
        case_id = case["id"]
        self.record("case.start", case=case_id)
        ok, initial = self.wait_ui(case["preconditions"], 8)
        if not ok:
            if not self.reuse_installed:
                self.capture(f"{case_id}-precondition", initial)
            return {"id": case_id, "status": "skipped", "reason": "starting UI was not verified"}
        full_video = getattr(self.args, "full_case_video", False)
        self.capture(f"{case_id}-start", initial, screenshot=full_video)
        if not full_video:
            return self.run_case_steps(case, expected_violations)
        outcome, video, start_ns, end_ns, events = visual.record_full_case(
            self, f"{case_id}-full", lambda inputs, active: self.run_case_steps(case, full_capture=(inputs, active)))
        try:
            recording = visual.inspect_case_video(video, start_ns, end_ns, events, command)
        except (CheckError, OSError, ValueError) as exc:
            recording = {"status": "inconclusive", "scope": "continuous-context", "file": video.name,
                         "case_start_elapsed_ns": start_ns, "case_end_elapsed_ns": end_ns, "inputs": events,
                         "error": error_detail(exc, self.reuse_installed)}
        outcome["full_case_video"] = recording
        outcome["functional_status"] = outcome["status"]
        outcome["visual_assertions"] = "not-run"
        if outcome["status"] == "passed" and recording["status"] != "recorded":
            outcome.update(status="failed", reason="continuous video did not cover the guarded case")
        return outcome

    def run_case_steps(self, case, expected_violations=None, full_capture=None):
        case_id = case["id"]
        visual_results = []
        for index, step in enumerate(case["steps"], 1):
            label = f"{case_id}-{index:03d}"
            timeout = step.get("timeout_s", 8)
            before_checks = step.get("before", [])
            ok, before = self.wait_ui(before_checks, timeout)
            if not ok:
                self.capture(f"{label}-before-failed", before)
                return {"id": case_id, "status": "failed", "step": index, "reason": "step guard failed"}
            spec = step.get("visual")
            isolated = spec is not None and full_capture is None
            before_size = self.capture(f"{label}-before", before, screenshot=isolated)
            if step.get("keys"):
                keys = [KEYS[key] for key in step["keys"]]
                long_press = ["--longpress"] if step.get("long_press") else []
                if full_capture is not None and not full_capture[1]():
                    return {"id": case_id, "status": "failed", "step": index, "reason": "continuous recorder stopped"}
                # Capture correlation includes wall duration of the input call, not hardware latency.
                self.record("input.send", case=case_id, step=index, keys=step["keys"],
                            long_press=bool(long_press))
                if isolated:
                    require(before_size and all(before_size), "Before screenshot missing for recorded step")
                    reset = self.adb("shell", "dumpsys", "gfxinfo", self.app_under_test, "reset", check=False)
                    video, brackets = visual.record_video(self, label, keys, bool(long_press), spec)
                    gfx = self.adb("shell", "dumpsys", "gfxinfo", self.app_under_test, "framestats", check=False)
                    (self.out / f"{label}-gfxinfo.txt").write_bytes(gfx.stdout)
                elif full_capture is not None:
                    pauses = spec.get("inter_key_ms", []) if spec is not None else [0] * (len(keys) - 1)
                    brackets = visual.inject(self, keys, bool(long_press), pauses)
                    full_capture[0].append({"step": index, "keys": step["keys"], "device_brackets_ns": brackets})
                else:
                    self.shell("input", "keyevent", *long_press, *keys, timeout=20)
                self.record("input.return", case=case_id, step=index)
            ok, after = self.wait_ui(step["expect"], timeout, before[0])
            if full_capture is not None and step.get("keys") and ok:
                verified_ns = visual.clock_ns(self.shell("cat", "/proc/uptime")) + 10 * visual.NS_PER_MS
                full_capture[0][-1]["verified_after_elapsed_ns"] = verified_ns
                self.record("case-video.end-guard", case=case_id, step=index, elapsed_realtime_ns=verified_ns)
            after_size = self.capture(f"{label}-after", after,
                                      screenshot=isolated or full_capture is not None or step.get("capture", False) or not ok)
            if isolated:
                try:
                    require(after_size == before_size, "After screenshot missing or display changed during recording")
                    result = visual.analyze_video(video, spec, brackets, before_size, command)
                except (CheckError, ImportError, OSError, ValueError) as exc:
                    result = {"status": "inconclusive", "coverage_errors": [error_detail(exc, self.reuse_installed)], "checks": []}
                if not reset.returncode and not gfx.returncode:
                    result["hwui_diagnostic"] = visual.hardware_frames(decoded(gfx.stdout))
                actual_failures = {check["id"] for check in result["checks"] if check["status"] == "failed"}
                expected = (expected_violations or {}).get(label)
                if expected:
                    result["intentional_regression"] = sorted(expected)
                    result["status"] = ("detected" if result["status"] == "failed" and actual_failures == expected
                                        else "negative-control-failed")
                visual_results.append({"step": index, **result})
            if not ok:
                return {"id": case_id, "status": "failed", "step": index, "reason": "expected UI absent",
                        "visual": visual_results}
            if isolated and result["status"] not in ("passed", "detected"):
                return {"id": case_id, "status": "failed", "step": index, "reason": "visual evidence failed",
                        "visual": visual_results}
        return {"id": case_id, "status": "passed", "steps": len(case["steps"]), "visual": visual_results}

    def require_installed_fixture(self, package, expected_sha256, previous_user=None):
        user = self.shell("am", "get-current-user")
        require(re.fullmatch(r"[0-9]+", user) and (previous_user is None or user == previous_user),
                "Android user changed or could not be verified")
        path = installed_base_path(self.shell("pm", "path", "--user", user, package))
        result = self.shell("toybox", "sha256sum", shlex.quote(path), timeout=45)
        digest = re.fullmatch(r"([a-f0-9]{64}) +" + re.escape(path), result)
        require(digest and digest[1] == expected_sha256,
                "Installed base APK SHA-256 differs from the authorized fixture")
        return user

    def launch_fresh_app(self, apk, package, component):
        self.install(apk, package)
        self.installed_app = package
        self.app_under_test = package
        self.started = int(self.shell("date", "+%s"))
        self.record("app.launch")
        # The TV launcher opens a component explicitly. A launcher filter need not declare DEFAULT.
        launched = self.adb("shell", "am", "start", "-W", "-a", "android.intent.action.MAIN", "-c",
                            "android.intent.category.LEANBACK_LAUNCHER", "-n", shlex.quote(component),
                            timeout=45, check=False)
        launch = decoded(launched.stdout + launched.stderr)
        (self.out / "app-launch.txt").write_text(launch + "\n", encoding="utf-8")
        if launched.returncode or "Status: ok" not in launch or package not in launch:
            if package == SYNTHETIC_VISUAL:
                self.report["synthetic_launch_diagnostic"] = launch[:1024]
            raise CheckError("Fixture Leanback launch failed; see app-launch.txt")
        require(bool(poll(15, lambda: self.shell("pidof", package, check=False))),
                "Fixture process did not stay up after launch")
        self.report["app_launch"] = "passed"

    def run_app(self, cases, apk, package):
        require(self.report.get("armv7_jni") == "passed", "Prove the ARMv7 runtime before app testing")
        apk_sha256 = file_hash(apk)
        self.report["apk_sha256"] = apk_sha256
        badging = decoded(command([self.args.aapt, "dump", "badging", str(apk)]).stdout)
        package_line = re.search(rf"^package: name='{re.escape(package)}' versionCode='([0-9]+)'", badging, re.M)
        require(package_line, "Fixture package or version does not match the chosen runtime test mode")
        component = leanback_component(badging, package)
        self.report["apk_version_code"] = package_line[1]
        installed_user = None
        if self.reuse_installed:
            require(package == PACKAGE and cases, "Reuse requires private Apple Music scenarios")
            require(abi_set(apk) == {"armeabi-v7a"}, "APK native libraries do not match the expected ABI set")
            require(file_hash(apk) == apk_sha256, "Authorized fixture changed during identity validation")
            installed_user = self.require_installed_fixture(package, apk_sha256)
            require(bool(self.shell("pidof", package, check=False)),
                    "Prepare the real app and its starting screen before resuming")
            self.app_under_test = package
            self.started = int(self.shell("date", "+%s"))
            self.report["installed_apk_sha256"] = apk_sha256
            self.record("app.resume.verified")
        else:
            self.launch_fresh_app(apk, package, component)
        synthetic = package == SYNTHETIC_VISUAL
        if synthetic:
            visual.warm_up_synthetic(self)
        for case in cases:
            result = self.run_case(case, SYNTHETIC_VIOLATIONS if synthetic else None)
            self.report["cases"].append(result)
            if self.reuse_installed and result["status"] == "skipped":
                raise CheckError("A resumed scenario precondition remained unverified")
            # The synthetic cases share a TV session. New guards remain mandatory, but a
            # recording defect alone does not invalidate a verified semantic end state.
            if result["status"] == "failed" and not (synthetic and result.get("reason") == "visual evidence failed"):
                break
        if installed_user is not None:
            self.require_installed_fixture(package, apk_sha256, previous_user=installed_user)
            self.report["app_resume"] = "verified"
        self.capture("app-final", self.ui())
        require(bool(self.shell("pidof", package, check=False)), "Fixture process exited")
        require(not any(result["status"] == "failed" for result in self.report["cases"]),
                "A scenario failed")
        require(not any(result["status"] == "skipped" for result in self.report["cases"]),
                "A scenario precondition remained unverified")

    def diagnostics(self):
        if self.started is None:
            return
        full = self.adb("logcat", "-d", "-v", "epoch", "-b", "main", "-b", "system",
                        "-b", "crash", "-b", "events", timeout=20)
        if not self.reuse_installed:
            (self.out / "logcat.txt").write_bytes(full.stdout)
        self.report["crash_signals"] = crash_signals(decoded(full.stdout), self.started, self.app_under_test)
        require(not self.report["crash_signals"], "App crash or ANR detected")
        if self.report["app_launch"] == "passed" or self.report.get("app_resume") == "verified":
            require((self.out / "app-final.png").is_file(), "Final app screenshot missing")

    def close(self):
        if self.owned:
            if self.owned.poll() is None:
                self.owned.terminate()
                try:
                    self.owned.wait(timeout=15)
                except subprocess.TimeoutExpired:
                    self.owned.kill()
                    self.owned.wait(timeout=5)
        else:
            # Remove only this run's installs. In reuse mode the Apple Music fixture is prepared externally.
            if self.installed_app:
                self.adb("uninstall", self.installed_app, timeout=20)
            if self.installed_probe:
                self.adb("uninstall", PROBE, timeout=20)


@contextmanager
def exclusive(serial):
    lock_dir = Path.home() / ".cache/apple-music-tv-tests"
    lock_dir.mkdir(mode=0o700, parents=True, exist_ok=True)
    with (lock_dir / f"{serial}.lock").open("a") as lock:
        try:
            fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
        except BlockingIOError as exc:
            raise CheckError(f"{serial} is already used by another TV harness") from exc
        yield


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--validate-scenario", type=Path, metavar="JSON")
    parser.add_argument("--probe-apk", type=Path, help="Signed synthetic ARMv7 JNI probe APK")
    parser.add_argument("--apk", type=Path, help="Authorized signed private Apple Music fixture")
    parser.add_argument("--synthetic-visual-apk", type=Path, help="Signed repository-owned visual fixture for public CI")
    parser.add_argument("--scenario", type=Path, help="Private declarative scenario JSON")
    parser.add_argument("--reuse-installed", action="store_true",
                        help="Resume a privately prepared app with the identical --apk on an already running emulator")
    parser.add_argument("--full-case-video", action="store_true",
                        help="Record each complete private multi-step case in a separate contextual pass")
    parser.add_argument("--avd", help="Launch and wipe a dedicated, disposable test AVD")
    parser.add_argument("--serial", default="emulator-5554", help="ADB emulator serial")
    parser.add_argument("--out", type=Path, help="New private evidence directory outside the repository")
    parser.add_argument("--boot-timeout", type=int, default=240, metavar="SECONDS")
    parser.add_argument("--adb", default=sdk_binary("platform-tools/adb", "adb"))
    parser.add_argument("--emulator", default=sdk_binary("emulator/emulator", "emulator"))
    parser.add_argument("--aapt", default=sdk_binary("build-tools/35.0.0/aapt", "aapt"))
    args = parser.parse_args()
    os.umask(0o077)

    try:
        if args.validate_scenario:
            cases = load_scenarios(args.validate_scenario)
            print(f"Validated {len(cases)} scenario(s). No runtime checks performed.")
            return 0
        require(args.out and args.probe_apk, "--out and --probe-apk are required")
        require(args.scenario is None or args.apk is not None, "--scenario requires --apk")
        require(not args.reuse_installed or (args.apk is not None and args.scenario is not None and not args.avd
                                             and args.synthetic_visual_apk is None),
                "--reuse-installed requires --apk and --scenario on an already running private emulator")
        require(not (args.apk and args.synthetic_visual_apk), "Select one app fixture per runtime test")
        require(not args.full_case_video or (args.apk is not None and args.scenario is not None),
                "--full-case-video requires --apk and --scenario")
        require(1 <= args.boot_timeout <= 900, "--boot-timeout must be 1–900 seconds")
        require(re.fullmatch(r"emulator-[0-9]{4}", args.serial) and
                int(args.serial[9:]) in range(5554, 5684, 2), "Use an even emulator port from 5554 to 5682")
        out = args.out.resolve()
        repo = Path(__file__).resolve().parents[1]
        require(repo != out and repo not in out.parents, "Evidence directory must be outside the repository")
        scenario = SYNTHETIC_SCENARIO if args.synthetic_visual_apk else args.scenario
        cases = load_scenarios(scenario) if scenario else []
        if args.reuse_installed:
            require(any(check["node"].get("package") == PACKAGE
                        and set(check["node"]) & {"resource-id", "content-desc", "text"}
                        for check in cases[0]["preconditions"]),
                    "First resumed case needs a concrete Apple Music starting-screen guard")
        recording = args.full_case_video or any("visual" in step for case in cases for step in case["steps"])
        out.mkdir(mode=0o700)
    except (CheckError, OSError, ValueError) as exc:
        print(f"TV harness configuration error: {error_detail(exc, args.reuse_installed)}", file=sys.stderr)
        return 2

    report = {
        "started_utc": datetime.now(timezone.utc).isoformat(), "serial": args.serial,
        "status": "failed", "armv7_jni": "not-run", "app_launch": "not-run", "cases": [],
        "app_kind": "synthetic-visual" if args.synthetic_visual_apk else "private-apple-music" if args.apk else "none",
        "app_mode": "reuse-installed" if args.reuse_installed else "fresh" if args.apk or args.synthetic_visual_apk else "none",
        "evidence_mode": "full-case-video" if args.full_case_video else "isolated-steps" if recording else "functional",
        "requested_cases": [case["id"] for case in cases],
    }
    tv = Tv(args, out, report)
    failures = []
    try:
        with exclusive(args.serial):
            try:
                tv.start()
                tv.run_probe()
                if args.synthetic_visual_apk:
                    with visual.animations(tv):
                        tv.run_app(cases, args.synthetic_visual_apk, SYNTHETIC_VISUAL)
                elif recording:
                    with visual.animations(tv):
                        tv.run_app(cases, args.apk, PACKAGE)
                elif args.apk:
                    tv.run_app(cases, args.apk, PACKAGE)
            except (CheckError, ImportError, OSError, ValueError, BadZipFile, subprocess.TimeoutExpired) as exc:
                failures.append(error_detail(exc, args.reuse_installed))
            finally:
                try:
                    tv.diagnostics()
                except (CheckError, OSError) as exc:
                    failures.append(error_detail(exc, args.reuse_installed))
                try:
                    tv.close()
                except (CheckError, OSError, subprocess.TimeoutExpired) as exc:
                    failures.append(f"Emulator cleanup failed: {error_detail(exc, args.reuse_installed)}")
    except (CheckError, OSError) as exc:
        failures.append(error_detail(exc, args.reuse_installed))
    if failures:
        report["errors"] = failures
    else:
        report["status"] = "passed"
    try:
        (out / "result.json").write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    except OSError as exc:
        print(f"TV harness could not record results: {error_detail(exc, args.reuse_installed)}", file=sys.stderr)
        return 1
    evidence = "result.json in the private output directory" if args.reuse_installed else out / "result.json"
    print(f"Android TV harness {report['status']}. Evidence: {evidence}")
    return 1 if failures else 0


if __name__ == "__main__":
    sys.exit(main())
