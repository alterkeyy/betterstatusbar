"""Static wiring regression checks. Run with python3 app/src/test/python/test_maintenance_contract.py."""

from pathlib import Path
import re
import unittest
import xml.etree.ElementTree as ET

MAIN = Path(__file__).resolve().parents[2] / "main"
SRC = MAIN / "java/dev/module/betterstatusbar"
ANDROID = "{http://schemas.android.com/apk/res/android}"
PERMISSION = "dev.module.betterstatusbar.permission.SEND_PREFS"


class MaintenanceContractTest(unittest.TestCase):
    def test_live_preferences_require_signature_permission(self):
        root = ET.parse(MAIN / "AndroidManifest.xml").getroot()
        declared = {
            e.attrib[ANDROID + "name"]: e.get(ANDROID + "protectionLevel")
            for e in root.findall("permission")
        }
        self.assertEqual(declared.get(PERMISSION), "signature")
        requested = {e.attrib[ANDROID + "name"] for e in root.findall("uses-permission")}
        self.assertIn(PERMISSION, requested)
        prefs = (SRC / "Prefs.java").read_text()
        self.assertRegex(prefs, r'PERMISSION_SEND_PREFS\s*=\s*"' + re.escape(PERMISSION) + r'"')
        hook = (SRC / "BrightnessGestureHook.java").read_text()
        self.assertRegex(
            hook,
            r"registerReceiver\(\s*receiver,\s*filter,\s*Prefs\.PERMISSION_SEND_PREFS,"
            r"\s*null,\s*Context\.RECEIVER_EXPORTED\)",
        )

    def test_relative_sensitivity_enabled_only_for_relative_mode(self):
        # The launcher and exported shortcut now share one settings fragment.
        shortcut = (SRC / "SettingsActivity.java").read_text()
        self.assertIn("extends MainActivity", shortcut)
        self.assertIn("return R.id.navigation_settings", shortcut)
        ui = (SRC / "SettingsFragment.java").read_text()
        self.assertIn("sensitivity.setEnabled(relative.isChecked())", ui)
        self.assertRegex(ui, r"bindSwitch\(relative, Prefs.KEY_RELATIVE_BRIGHTNESS,\s*"
                             r"Prefs.DEFAULT_RELATIVE_BRIGHTNESS, updateSensitivity\)")
        for folder, label in (
            ("values", "Relative Swipe Sensitivity"),
            ("values-zh-rCN", "相对亮度滑动灵敏度"),
        ):
            with self.subTest(locale=folder):
                self.assertEqual(
                    ET.parse(MAIN / "res" / folder / "strings.xml").findtext(
                        "string[@name='swipe_sensitivity_title']"
                    ),
                    label,
                )

    def test_gesture_start_refreshes_window_geometry(self):
        hook = (SRC / "BrightnessGestureHook.java").read_text()
        self.assertRegex(
            hook,
            r"if \(ev\.getActionMasked\(\) == MotionEvent\.ACTION_DOWN\)\s*\{"
            r"\s*refreshWindowGeometry\(\);",
        )


if __name__ == "__main__":
    unittest.main()
