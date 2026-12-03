"""Non-publishing UI smoke checks. Never saves, pins, removes widgets, or clears app data."""
import argparse
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import time
import unittest

PACKAGE = "dev.miyonlama.agentwidget"


class LibraryUiTests(unittest.TestCase):
    def adb(self, *args):
        result = subprocess.run([OPTIONS.adb, "-s", OPTIONS.serial, *args], capture_output=True, timeout=30)
        self.assertEqual(0, result.returncode, result.stderr.decode(errors="replace"))
        return result.stdout

    def layout(self):
        for attempt in range(2):
            try:
                result = subprocess.run([OPTIONS.android, "layout", "--no-idle", "--device=" + OPTIONS.serial],
                                        capture_output=True, text=True, timeout=30)
                break
            except subprocess.TimeoutExpired:
                if attempt == 1:
                    raise
                print("Android CLI accessibility read timed out; retrying once.", flush=True)
        self.assertEqual(0, result.returncode, result.stderr)
        windows = json.loads(result.stdout)
        active = [w for w in windows if w.get("type") == "APPLICATION" and w.get("active")]
        self.assertTrue(active, "No active application window")
        def flatten(nodes):
            for node in nodes:
                yield node
                yield from flatten(node.get("children", []))
        return list(flatten(active[0].get("content", [])))

    def tap(self, text):
        nodes = self.layout()
        node = next((n for n in nodes if n.get("text") == text or n.get("content-desc") == text), None)
        self.assertIsNotNone(node, "Missing control: " + text)
        coordinates = re.findall(r"-?\d+", node["center"])
        self.adb("shell", "input", "tap", *coordinates)

    def wait_for(self, predicate, message):
        deadline = time.monotonic() + 20
        while True:
            nodes = self.layout()
            if predicate(nodes):
                return nodes
            if time.monotonic() >= deadline:
                self.fail(message)

    def setUp(self):
        self.adb("shell", "am", "start", "-W", "-n", PACKAGE + "/.GuiActivity")
        for _ in range(3):
            if any(n.get("text") == "My widgets" for n in self.layout()):
                break
            self.adb("shell", "input", "keyevent", "KEYCODE_BACK")

    def test_01_collection_shows_real_ids_and_previews(self):
        self.tap("My widgets")
        nodes = self.wait_for(lambda ns: any(n.get("content-desc", "").endswith(" preview") for n in ns),
                              "Installed widget previews never render")
        labels = [n.get("text", "") for n in nodes]
        self.assertFalse(any("${" in label for label in labels), "Literal Kotlin interpolation displayed")
        self.assertTrue(any(re.fullmatch(r"ID \d+", label) for label in labels), "Real widget IDs missing")

    def test_02_installed_card_opens_details(self):
        self.tap("My widgets")
        nodes = self.layout()
        card = next(n for n in nodes if "CLICKABLE" in n.get("interactions", []) and n.get("children"))
        self.adb("shell", "input", "tap", *re.findall(r"-?\d+", card["center"]))
        self.wait_for(lambda ns: any(n.get("text") == "Advanced tools" for n in ns), "Card tap never opens details")
        self.tap("Back")

    def test_03_browse_renders_templates_and_opens_real_clock(self):
        self.tap("Browse")
        self.wait_for(lambda ns: any(n.get("content-desc") == "Clock preview" for n in ns), "Template previews never render")
        self.tap("Clock")
        self.wait_for(lambda ns: any(n.get("text") == "Advanced tools" for n in ns), "Template tap never opens details")
        self.assertTrue(any("Stored time does not currently advance" in n.get("text", "") for n in self.layout()))
        self.tap("Back")

    def test_04_help_opens_from_settings(self):
        self.tap("Settings")
        self.tap("Help")
        self.wait_for(lambda ns: any(n.get("text") == "Add your first widget" for n in ns), "Help tap does nothing")
        self.tap("Not now")

    def test_05_existing_layout_replacement_requires_confirmation(self):
        self.tap("My widgets")
        nodes = self.layout()
        card = next(n for n in nodes if "CLICKABLE" in n.get("interactions", []) and n.get("children"))
        self.adb("shell", "input", "tap", *re.findall(r"-?\d+", card["center"]))
        self.wait_for(lambda ns: any(n.get("text") == "Advanced tools" for n in ns), "Details did not open")
        self.tap("Change layout")
        self.tap("Calendar")
        self.wait_for(lambda ns: any(n.get("text") == "Replace layout?" for n in ns), "Layout replacement was not confirmed")
        self.tap("Keep current")
        self.adb("shell", "input", "keyevent", "KEYCODE_BACK")
        self.wait_for(lambda ns: any(n.get("text") == "Advanced tools" for n in ns), "Picker did not return to the draft")
        self.tap("Back")

    def test_06_confirmed_replacement_stays_unsaved_until_explicit_save(self):
        self.tap("My widgets")
        nodes = self.layout()
        card = next(n for n in nodes if "CLICKABLE" in n.get("interactions", []) and n.get("children"))
        self.adb("shell", "input", "tap", *re.findall(r"-?\d+", card["center"]))
        self.wait_for(lambda ns: any(n.get("text") == "Advanced tools" for n in ns), "Details did not open")
        self.tap("Change layout")
        self.wait_for(lambda ns: any(n.get("content-desc") == "Calendar preview" for n in ns), "Replacement previews did not render")
        self.tap("Calendar")
        self.tap("Replace layout")
        self.wait_for(lambda ns: any(n.get("content-desc") == "Calendar preview" for n in ns)
                      and any(n.get("text") == "Advanced tools" for n in ns), "Replacement draft did not open")
        self.adb("shell", "input", "keyevent", "KEYCODE_BACK")
        self.wait_for(lambda ns: any(n.get("text") == "Discard" for n in ns), "Replacement draft was not marked unsaved")
        self.tap("Discard")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", required=True)
    parser.add_argument("--expected-hardware-serial", required=True)
    parser.add_argument("--adb", default=shutil.which("adb") or str(Path(os.environ.get("ANDROID_HOME", "")) / "platform-tools/adb.exe"))
    parser.add_argument("--android", default=shutil.which("android") or "android")
    OPTIONS = parser.parse_args()
    actual = subprocess.check_output([OPTIONS.adb, "-s", OPTIONS.serial, "shell", "getprop", "ro.serialno"], text=True).strip()
    if actual != OPTIONS.expected_hardware_serial:
        parser.error("Device hardware serial does not match the confirmed device")
    unittest.main(argv=[__file__], verbosity=2)
