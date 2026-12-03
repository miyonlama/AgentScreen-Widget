"""Keep transient accessibility-tool timeouts separate from application failures."""
import json
import subprocess
import types
import unittest
from unittest.mock import patch

import verify_ui_device as verifier


class AccessibilityReadTests(unittest.TestCase):
    def setUp(self):
        self.options = patch.object(verifier, "OPTIONS", types.SimpleNamespace(android="android", serial="confirmed-device"), create=True)
        self.options.start()
        self.addCleanup(self.options.stop)

    def test_transient_tool_timeout_recovers_the_real_layout_result(self):
        result = types.SimpleNamespace(returncode=0, stderr="", stdout=json.dumps([
            {"type": "APPLICATION", "active": True, "content": [
                {"text": "Calendar", "center": "[50,100]", "children": [{"text": "Editable sample"}]}]}
        ]))
        with patch.object(verifier.subprocess, "run", side_effect=[subprocess.TimeoutExpired(["android"], 30), result]):
            nodes = verifier.LibraryUiTests().layout()
        self.assertEqual(["Calendar", "Editable sample"], [node["text"] for node in nodes])
        self.assertEqual("[50,100]", nodes[0]["center"])

    def test_persistent_tool_timeout_remains_a_failure(self):
        error = subprocess.TimeoutExpired(["android"], 30)
        with patch.object(verifier.subprocess, "run", side_effect=[error, error]):
            with self.assertRaises(subprocess.TimeoutExpired):
                verifier.LibraryUiTests().layout()


if __name__ == "__main__":
    unittest.main()
