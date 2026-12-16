#!/usr/bin/env python3
"""Read-only device sampling for T34. No settings changes, input injection or counter resets."""

import argparse
import json
import math
import re
import subprocess
import sys
import time
from datetime import datetime, timezone

PACKAGE = "pl.hibanax.luma"
MISSING = (1 << 63) - 1


def frames(dump):
    """Parse each Android window separately. Some releases add or reorder columns."""
    blocks = dump.split("---PROFILEDATA---")
    for section in range(1, len(blocks), 2):
        lines = blocks[section].strip().splitlines()
        if not lines:
            continue
        columns = [key.strip() for key in lines[0].strip(",").split(",")]
        window = blocks[section - 1].strip().splitlines()
        key = window[-1] if window and window[-1].startswith("Window:") else section
        for line in lines[1:]:
            try:
                fields = dict(zip(columns, line.strip(",").split(",")))
                flags, start, deadline, end = (
                    int(fields[name])
                    for name in ("Flags", "IntendedVsync", "FrameDeadline", "FrameCompleted")
                )
            except (KeyError, ValueError):
                continue
            if flags or not (0 < start < deadline < MISSING and start < end < MISSING):
                continue
            yield (key, start), (deadline, end)


class Series:
    """Discard previously rendered frames and deduplicate overlapping snapshots."""

    def __init__(self, initial):
        self.baseline = max((key[1] for key, _ in frames(initial)), default=0)
        self.samples = {}

    def add(self, dump):
        for key, timing in frames(dump):
            if key[1] > self.baseline:
                self.samples[key] = timing

    def summary(self):
        ordered = sorted(self.samples.items(), key=lambda item: item[0][1])
        values = [round((end - deadline) / 1e6, 6) for _, (deadline, end) in ordered]
        count = len(values)
        return {
            "frames": count,
            "late_frames": sum(x > 0 for x in values) if count else None,
            "p95_completed_minus_deadline_ms": (
                sorted(values)[math.ceil(count * 0.95) - 1] if count else None
            ),
            "completed_minus_deadline_ms": values,
        }


def battery(dump):
    fields = {}
    for line in dump.splitlines():
        key, sep, value = line.partition(":")
        if sep:
            fields[key.strip().lower()] = value.strip().lower()

    def number(key):
        try:
            return int(fields[key])
        except (ValueError, KeyError):
            return None

    temp = number("temperature")
    charge = number("charge counter")
    level, scale = number("level"), number("scale")
    powered = [v for k, v in fields.items() if k.endswith(" powered")]
    return {
        "discharging": bool(powered) and all(v == "false" for v in powered) and number("status") == 3,
        "temperature_c": temp / 10 if temp is not None else None,
        "charge_uah": charge if charge is not None and charge > 0 else None,
        "level_percent": round(100 * level / scale, 2) if level is not None and scale and 0 <= level <= scale else None,
    }


def discharge(before, after):
    """A whole-device estimate only. A charging or missing counter has no valid delta."""
    a, b = before["charge_uah"], after["charge_uah"]
    if not (before["discharging"] and after["discharging"] and a and b and a >= b):
        return None
    return (a - b) / 1000


def collect(shell, mode, phase, seconds):
    version = re.search(r"versionName=([^\s]+)", shell("dumpsys", "package", PACKAGE))
    if not version:
        raise ValueError("Nie znaleziono zainstalowanej Lumy.")
    report = {
        "version": version.group(1),
        "model": shell("getprop", "ro.product.model").strip(),
        "sdk": shell("getprop", "ro.build.version.sdk").strip(),
        "mode": mode,
        "phase": phase,
        "utc": datetime.now(timezone.utc).isoformat(timespec="seconds"),
    }

    def graphics():
        return shell("dumpsys", "gfxinfo", PACKAGE, "framestats")

    data = None if phase == "idle" else Series(graphics())
    before = battery(shell("dumpsys", "battery"))
    start = time.monotonic()
    stop = start + seconds
    print("Trwa pomiar…", file=sys.stderr)
    if data is None:
        # Do not keep waking the device for frame dumps during an idle trial.
        time.sleep(seconds)
    else:
        while time.monotonic() < stop:
            time.sleep(max(0, min(0.5, stop - time.monotonic())))
            data.add(graphics())
        report.update(data.summary())
        if not data.samples:
            raise ValueError("Brak nowych klatek z poprawnymi znacznikami czasu. Sprawdź widoczność Lumy i dane gfxinfo.")
    report["seconds"] = round(time.monotonic() - start, 3)
    after = battery(shell("dumpsys", "battery"))
    report.update(battery_start=before, battery_end=after, device_charge_used_mah=discharge(before, after))
    return report


def main():
    parser = argparse.ArgumentParser(description="T34 • Pomiar na wybranym urządzeniu z Lumą")
    parser.add_argument("--adb", default="adb", help="Ścieżka do programu adb")
    parser.add_argument("--serial", help="Identyfikator urządzenia dla adb")
    parser.add_argument("--mode", choices=["solid", "simple", "glass", "island"], required=True)
    parser.add_argument("--phase", choices=["cold", "warm", "idle"], required=True)
    parser.add_argument("--seconds", type=int, default=30)
    args = parser.parse_args()
    if args.seconds <= 0:
        parser.error("Czas musi być dodatni.")
    command = [args.adb] + (["-s", args.serial] if args.serial else [])

    def shell(*words):
        result = subprocess.run(command + ["shell", *words], text=True, capture_output=True, timeout=15, check=True)
        return result.stdout

    try:
        report = collect(shell, args.mode, args.phase, args.seconds)
    except (OSError, subprocess.SubprocessError):
        parser.exit(2, "Brak odpowiedzi ADB. Sprawdź połączenie z telefonem i wybór urządzenia.\n")
    except ValueError as error:
        parser.exit(2, f"{error}\n")
    print(json.dumps(report, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
