"""Synthetic T34 parser tests. These fixtures are not phone measurements."""

import unittest
from unittest.mock import patch

from metrics import MISSING, Series, battery, collect, discharge


def window(rows, name="Home"):
    return f"""
Window: {name}
---PROFILEDATA---
Flags,FrameCompleted,Other,IntendedVsync,FrameDeadline,
{rows}
---PROFILEDATA---
"""


def cell(charge, usb=False):
    return f"""
  AC powered: false
  USB powered: {str(usb).lower()}
  status: 3
  temperature: 325
  Charge counter: {charge}
  level: 76
  scale: 100
"""


class MetricsTest(unittest.TestCase):
    def test_multiple_windows_and_rolling_samples(self):
        old = window("0,15000000,0,5000000,16000000,")
        main = window("0,26000000,0,20000000,28000000,")
        overlay = window("0,29000000,0,20000000,28000000,", "Capsule")
        series = Series(old)
        series.add(old + main + overlay)
        series.add(main + overlay)
        report = series.summary()
        self.assertEqual(2, report["frames"])
        self.assertEqual(1, report["late_frames"])
        self.assertEqual([-2.0, 1.0], report["completed_minus_deadline_ms"])
        self.assertEqual(1.0, report["p95_completed_minus_deadline_ms"])
        self.assertNotIn("Capsule", str(report))

    def test_missing_skipped_incomplete_and_invalid_frames(self):
        series = Series("")
        series.add(window(f"1,300,0,100,200,\n0,{MISSING},0,100,200,\n0,210,0,100,0,\n0,0,0,0,0,\n0,broken,"))
        series.add("No graphics data.")
        self.assertIsNone(series.summary()["p95_completed_minus_deadline_ms"])
        self.assertIsNone(series.summary()["late_frames"])

    def test_percentile_uses_nearest_rank_on_signed_offsets(self):
        series = Series("")
        series.add(window("\n".join(f"0,{100000000 + i * 1000000},0,{100 + i},120000000," for i in range(20))))
        self.assertEqual(-2.0, series.summary()["p95_completed_minus_deadline_ms"])

    def test_charging_reset_and_missing_counter_are_unknown(self):
        first = battery(cell(3200000))
        self.assertEqual(first["temperature_c"], 32.5)
        self.assertEqual(first["level_percent"], 76)
        self.assertEqual(4.5, discharge(first, battery(cell(3195500))))
        for bad in (cell(9999999), cell(3195500, True), cell(-1), ""):
            self.assertIsNone(discharge(first, battery(bad)))

    @patch("metrics.time.monotonic", side_effect=[0, 0, 0, 0.5, 0.5, 1, 1])
    @patch("metrics.time.sleep")
    def test_active_series_collects_new_frames_after_baseline(self, sleep, clock):
        dumps = iter([
            window("0,15000000,0,5000000,16000000,"),
            window("0,23000000,0,20000000,28000000,"),
            window("0,23000000,0,20000000,28000000,\n0,39000000,0,30000000,38000000,"),
        ])

        def shell(*words):
            if "gfxinfo" in words:
                return next(dumps)
            if "battery" in words:
                return cell(3200000, usb=True)
            return "versionName=0.4.1"

        result = collect(shell, "glass", "warm", 1)
        self.assertEqual(2, sleep.call_count)
        self.assertEqual(2, result["frames"])
        self.assertEqual([-5, 1], result["completed_minus_deadline_ms"])
        self.assertIsNone(result["device_charge_used_mah"])

    @patch("metrics.time.sleep")
    def test_idle_avoids_polling_and_does_not_store_raw_dumps(self, sleep):
        count = []

        def shell(*words):
            self.assertNotIn("gfxinfo", words)
            if "battery" in words:
                count.append(1)
                return cell(3200000 - len(count) * 1000)
            if "package" in words:
                return "versionName=0.4.1\nprivate-field"
            return "example"

        result = collect(shell, "glass", "idle", 300)
        sleep.assert_called_once_with(300)
        self.assertEqual(1.0, result["device_charge_used_mah"])
        self.assertEqual(2, len(count))
        self.assertNotIn("private-field", str(result))
        self.assertNotIn("frames", result)


if __name__ == "__main__":
    unittest.main()
