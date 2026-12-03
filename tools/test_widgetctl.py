import base64
import io
import json
import pathlib
import subprocess
import tempfile
import unittest

import widgetctl


class DeviceTests(unittest.TestCase):
    def test_auto_selection_refuses_ambiguous_or_unauthorized_devices(self):
        with self.assertRaises(widgetctl.WidgetError):
            widgetctl.select_device("List of devices attached\na\tdevice\nb\tdevice\n")
        with self.assertRaises(widgetctl.WidgetError):
            widgetctl.select_device("List of devices attached\na\tunauthorized\n")
        self.assertEqual("a", widgetctl.select_device("List of devices attached\na\tdevice\nb\toffline\n"))
        self.assertEqual("b", widgetctl.select_device("a device\nb device\n", "b"))
        with self.assertRaises(widgetctl.WidgetError):
            widgetctl.select_device("a device\n", "missing")

    def test_transport_uses_binary_stdin_and_checks_the_response_receipt(self):
        calls = []

        def run(args, **options):
            calls.append((args, options))
            if "read" in args:
                request_id = args[-1].rsplit("/", 1)[1]
                output = json.dumps({"version": 1, "requestId": request_id, "ok": True,
                                     "result": {"revision": "accepted"}}).encode()
            else:
                output = b""
            return subprocess.CompletedProcess(args, 0, output, b"")

        transport = widgetctl.AdbTransport("device", adb="adb path", runner=run)
        result = transport.request("preview", {"title": "Snow \u96ea; $(unsafe)\nline"})
        self.assertEqual({"revision": "accepted"}, result)
        args, options = calls[0]
        self.assertEqual(["adb path", "-s", "device", "shell", "content", "write", "--uri"], args[:-1])
        self.assertEqual("Snow \u96ea; $(unsafe)\nline", json.loads(options["input"])["parameters"]["title"])
        self.assertNotIn("shell", options)
        self.assertIn("delete", calls[-1][0])

    def test_failed_response_keeps_a_recoverable_request_id(self):
        def run(args, **options):
            if "read" in args:
                raise subprocess.TimeoutExpired(args, 1)
            return subprocess.CompletedProcess(args, 0, b"", b"")

        with self.assertRaises(widgetctl.WidgetError) as caught:
            widgetctl.AdbTransport("device", runner=run).request("apply", {})
        self.assertEqual("transport_error", caught.exception.code)
        self.assertIsNotNone(caught.exception.request_id)

    def test_app_error_is_not_reported_as_success(self):
        def run(args, **options):
            output = b""
            if "read" in args:
                output = json.dumps({"version": 1, "requestId": args[-1].rsplit("/", 1)[1],
                                     "ok": False, "error": {"code": "conflict", "message": "Export again"}}).encode()
            return subprocess.CompletedProcess(args, 0, output, b"")

        with self.assertRaises(widgetctl.WidgetError) as caught:
            widgetctl.AdbTransport("device", runner=run).request("apply", {})
        self.assertEqual("conflict", caught.exception.code)

    def test_malformed_response_retains_the_receipt_instead_of_crashing(self):
        calls = []

        def run(args, **options):
            calls.append(args)
            output = b""
            if "read" in args:
                output = json.dumps({"version": 1, "requestId": args[-1].rsplit("/", 1)[1],
                                     "ok": False, "error": []}).encode()
            return subprocess.CompletedProcess(args, 0, output, b"")

        with self.assertRaises(widgetctl.WidgetError) as caught:
            widgetctl.AdbTransport("device", runner=run).request("apply", {})
        self.assertEqual("transport_error", caught.exception.code)
        self.assertIsNotNone(caught.exception.request_id)
        self.assertFalse(any("delete" in args for args in calls))


class PinRecoveryTests(unittest.TestCase):
    def test_lost_launch_response_keeps_the_pending_id_and_retries_without_restaging(self):
        pin_id = "00000000-0000-4000-8000-000000000001"

        def run(args, **options):
            if "start" in args:
                raise subprocess.TimeoutExpired(args, 1)
            output = b""
            if "read" in args:
                output = json.dumps({"version": 1, "requestId": args[-1].rsplit("/", 1)[1], "ok": True,
                                     "result": {"requestId": pin_id, "status": "pending",
                                                "launchAction": "dev.miyonlama.agentwidget.AGENT_PIN"}}).encode()
            return subprocess.CompletedProcess(args, 0, output, b"")

        with tempfile.TemporaryDirectory() as directory:
            source = pathlib.Path(directory)
            (source / "widget.html").write_text("<h1>Pending</h1>")
            (source / "data.json").write_text("{}")
            transport = widgetctl.AdbTransport("device", runner=run)
            result = widgetctl.perform(transport, "pin", {"source": directory})
            self.assertEqual(pin_id, result["requestId"])
            self.assertEqual("pending", result["status"])
            self.assertFalse(result["launchRequested"])
            self.assertEqual("pin_launch_failed", result["launchError"]["code"])

            operations = []

            def retry(args, **options):
                if "write" in args:
                    operations.append(json.loads(options["input"])["operation"])
                if "start" in args:
                    self.assertEqual(pin_id, args[-1])
                    return subprocess.CompletedProcess(args, 0, b"", b"")
                return run(args, **options)

            transport.runner = retry
            retried = widgetctl.perform(transport, "pin_launch", {"requestId": pin_id})
            self.assertEqual(pin_id, retried["requestId"])
            self.assertTrue(retried["launchRequested"])
            self.assertEqual(["pin_status"], operations)


class BundleTests(unittest.TestCase):
    def test_export_preserves_invalid_saved_data_for_repair(self):
        with tempfile.TemporaryDirectory() as directory:
            destination = pathlib.Path(directory) / "repair"
            widgetctl.save_bundle({"html": "<h1>Repair</h1>", "dataJson": "broken JSON", "assets": {}}, destination)
            self.assertEqual(b"broken JSON", (destination / "data.json").read_bytes())
            with self.assertRaises(widgetctl.WidgetError):
                widgetctl.load_bundle(destination)

    def test_local_round_trip_preserves_crlf_unicode_and_asset_bytes(self):
        with tempfile.TemporaryDirectory() as directory:
            source = pathlib.Path(directory) / "source"
            source.mkdir()
            (source / "assets").mkdir()
            (source / "widget.html").write_bytes("<h1>\u96ea</h1>\r\n".encode())
            (source / "data.json").write_bytes(b'{ "title": "Snow" }\r\n')
            (source / "assets" / "cover.png").write_bytes(bytes([0, 255, 13, 10]))
            bundle = widgetctl.load_bundle(source)
            target = pathlib.Path(directory) / "export"
            widgetctl.save_bundle(bundle, target)
            self.assertEqual((source / "widget.html").read_bytes(), (target / "widget.html").read_bytes())
            self.assertEqual((source / "data.json").read_bytes(), (target / "data.json").read_bytes())
            self.assertEqual(bytes([0, 255, 13, 10]), (target / "assets" / "cover.png").read_bytes())

    def test_export_refuses_nonempty_destination_and_traversal(self):
        bundle = {"html": "<h1>New</h1>", "dataJson": "{}", "assets": {}}
        with tempfile.TemporaryDirectory() as directory:
            root = pathlib.Path(directory)
            (root / "important.txt").write_text("keep")
            with self.assertRaises(widgetctl.WidgetError):
                widgetctl.save_bundle(bundle, root)
            self.assertEqual("keep", (root / "important.txt").read_text())
            bundle["assets"] = {"../outside.png": "AA=="}
            with self.assertRaises(widgetctl.WidgetError):
                widgetctl.save_bundle(bundle, root / "other")
            self.assertFalse((root / "outside.png").exists())

    def test_non_string_data_and_oversized_html_fail_before_transfer(self):
        with tempfile.TemporaryDirectory() as directory:
            root = pathlib.Path(directory)
            (root / "widget.html").write_text("<h1>Hi</h1>")
            (root / "data.json").write_text('{"enabled":true}')
            with self.assertRaises(widgetctl.WidgetError):
                widgetctl.load_bundle(root)
            (root / "data.json").write_text("{}")
            (root / "widget.html").write_bytes(b"x" * 1_048_577)
            with self.assertRaises(widgetctl.WidgetError):
                widgetctl.load_bundle(root)


class McpTests(unittest.TestCase):
    def initialized(self, transport=None):
        server = widgetctl.McpServer(transport)
        result = server.handle({"jsonrpc": "2.0", "id": 1, "method": "initialize",
                                "params": {"protocolVersion": "2025-11-25", "capabilities": {},
                                           "clientInfo": {"name": "test", "version": "1"}}})
        self.assertEqual("2025-11-25", result["result"]["protocolVersion"])
        self.assertIsNone(server.handle({"jsonrpc": "2.0", "method": "notifications/initialized"}))
        return server

    def test_initialize_list_and_ping_have_valid_jsonrpc_results(self):
        server = self.initialized()
        response = server.handle({"jsonrpc": "2.0", "id": 2, "method": "tools/list"})
        names = {tool["name"] for tool in response["result"]["tools"]}
        self.assertTrue({"widgets_list", "widgets_export", "widgets_preview", "widgets_apply", "widgets_pin"} <= names)
        result = server.handle({"jsonrpc": "2.0", "id": "ping", "method": "ping"})
        self.assertEqual({"jsonrpc": "2.0", "id": "ping", "result": {}}, result)

    def test_invalid_method_and_call_parameters_return_protocol_errors(self):
        server = self.initialized()
        result = server.handle({"jsonrpc": "2.0", "id": 3, "method": "invented"})
        self.assertEqual(-32601, result["error"]["code"])
        result = server.handle({"jsonrpc": "2.0", "id": 4, "method": "tools/call",
                                "params": {"name": "widgets_apply", "arguments": {}}})
        self.assertEqual(-32602, result["error"]["code"])

    def test_non_string_tool_names_return_errors_without_stopping_the_server(self):
        server = self.initialized()
        for name in [[], {}, 1, None]:
            result = server.handle({"jsonrpc": "2.0", "id": 9, "method": "tools/call",
                                    "params": {"name": name, "arguments": {}}})
            self.assertEqual(-32602, result["error"]["code"])

    def test_preview_returns_image_content_without_base64_in_text(self):
        png = base64.b64encode(bytes([137, 80, 78, 71, 13, 10, 26, 10])).decode()

        class Transport:
            def request(self, operation, parameters):
                if operation != "preview":
                    raise AssertionError(operation)
                return {"width": 720, "height": 360, "image": {"mimeType": "image/png", "base64": png}}

        with tempfile.TemporaryDirectory() as directory:
            root = pathlib.Path(directory)
            (root / "widget.html").write_text("<h1>Preview</h1>")
            (root / "data.json").write_text("{}")
            response = self.initialized(Transport()).handle({"jsonrpc": "2.0", "id": 5, "method": "tools/call",
                "params": {"name": "widgets_preview", "arguments": {"source": str(root), "width": 720, "height": 360}}})
            content = response["result"]["content"]
            self.assertEqual("image", content[1]["type"])
            self.assertEqual(png, content[1]["data"])
            self.assertNotIn(png, content[0]["text"])

    def test_stdio_outputs_only_jsonrpc_and_silences_notifications(self):
        source = io.StringIO(json.dumps({"jsonrpc": "2.0", "id": 7, "method": "ping"}) + "\n" +
                             json.dumps({"jsonrpc": "2.0", "method": "notifications/cancelled"}) + "\n")
        output = io.StringIO()
        widgetctl.McpServer(None).serve(source, output)
        lines = output.getvalue().splitlines()
        self.assertEqual(1, len(lines))
        self.assertEqual(7, json.loads(lines[0])["id"])


if __name__ == "__main__":
    unittest.main()
