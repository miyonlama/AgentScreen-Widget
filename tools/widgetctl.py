#!/usr/bin/env python3
"""Author Agent Widget bundles through its public, release-compatible ADB API."""

from __future__ import annotations

import argparse
import base64
import binascii
import json
import os
import pathlib
import subprocess
import sys
import uuid


AUTHORITY = "dev.miyonlama.agentwidget.agent"
PACKAGE = "dev.miyonlama.agentwidget"
MAX_REQUEST = 33_554_432
ASSET_EXTENSIONS = {"png", "jpg", "jpeg", "webp", "ttf", "otf", "woff", "woff2", "txt", "md"}


class WidgetError(Exception):
    def __init__(self, code, message, request_id=None):
        super().__init__(message)
        self.code = code
        self.request_id = request_id

    def details(self):
        result = {"code": self.code, "message": str(self)}
        if self.request_id:
            result["requestId"] = self.request_id
        return result


def select_device(output, requested=None):
    devices = []
    for line in output.splitlines():
        columns = line.split()
        if len(columns) >= 2 and columns[1] == "device":
            devices.append(columns[0])
    if requested:
        if requested not in devices:
            raise WidgetError("device_unavailable", f"ADB device is not authorized and online: {requested}")
        return requested
    if len(devices) != 1:
        raise WidgetError("device_selection", "Connect one authorized device or specify --serial. Online devices: " + ", ".join(devices))
    return devices[0]


class AdbTransport:
    def __init__(self, serial, adb="adb", runner=subprocess.run):
        self.serial = serial
        self.adb = adb
        self.runner = runner

    def _run(self, *arguments, data=None):
        try:
            result = self.runner([self.adb, "-s", self.serial, *arguments], input=data,
                                 capture_output=True, timeout=60, check=False)
        except (OSError, subprocess.TimeoutExpired) as error:
            raise WidgetError("transport_error", str(error)) from error
        if result.returncode or b"Error while accessing provider" in result.stderr:
            message = (result.stderr + result.stdout).decode("utf-8", errors="replace")[-2500:]
            raise WidgetError("transport_error", message or f"ADB exited {result.returncode}")
        if len(result.stdout) > 2 * MAX_REQUEST:
            raise WidgetError("transport_error", "ADB response exceeds the supported size")
        return result.stdout

    def _envelope(self, request_id):
        validate_id(request_id)
        raw = self._run("shell", "content", "read", "--uri", f"content://{AUTHORITY}/v1/responses/{request_id}")
        try:
            response = json.loads(raw)
            if (not isinstance(response, dict) or type(response.get("version")) is not int or response.get("version") != 1
                    or response.get("requestId") != request_id or type(response.get("ok")) is not bool):
                raise ValueError("Invalid response receipt")
            if response["ok"]:
                if not isinstance(response.get("result"), dict):
                    raise ValueError("Invalid result object")
            else:
                error = response.get("error")
                if (not isinstance(error, dict) or not isinstance(error.get("code"), str)
                        or not isinstance(error.get("message"), str)):
                    raise ValueError("Invalid error object")
            return response
        except (ValueError, UnicodeError) as error:
            detail = raw.decode("utf-8", errors="replace")[-1500:]
            raise WidgetError("transport_error", f"No valid API response. Launch Agent Widget once and check its version. {detail}", request_id) from error

    def request(self, operation, parameters):
        request_id = str(uuid.uuid4())
        payload = json.dumps({"version": 1, "operation": operation, "parameters": parameters},
                             ensure_ascii=False, separators=(",", ":")).encode("utf-8")
        if len(payload) > MAX_REQUEST:
            raise WidgetError("invalid_request", "Encoded request exceeds 32 MiB")
        verified = False
        try:
            self._run("shell", "content", "write", "--uri", f"content://{AUTHORITY}/v1/requests/{request_id}", data=payload)
            response = self._envelope(request_id)
            verified = True
            if not response["ok"]:
                error = response.get("error", {})
                if error.get("code") == "outcome_unknown":
                    verified = False
                raise WidgetError(error.get("code", "invalid_response"), error.get("message", "Operation failed"), request_id)
            return response["result"]
        except WidgetError as error:
            error.request_id = error.request_id or request_id
            raise
        except KeyboardInterrupt as error:
            raise WidgetError("transport_error", "Interrupted; read this request result before repeating a mutation", request_id) from error
        finally:
            if verified:
                try:
                    self._run("shell", "content", "delete", "--uri", f"content://{AUTHORITY}/v1/requests/{request_id}")
                except WidgetError:
                    pass

    def result(self, request_id):
        return self._envelope(request_id)

    def launch_pin(self, request_id):
        validate_id(request_id)
        self._run("shell", "am", "start", "-W", "-n", PACKAGE + "/.GuiActivity",
                  "-a", PACKAGE + ".AGENT_PIN", "--es", "agentPinRequest", request_id)


def connect(adb="adb", serial=None):
    try:
        result = subprocess.run([adb, "devices", "-l"], capture_output=True, timeout=15, check=False)
    except (OSError, subprocess.TimeoutExpired) as error:
        raise WidgetError("adb_unavailable", f"Install Android platform-tools or supply --adb: {error}") from error
    if result.returncode:
        raise WidgetError("adb_unavailable", result.stderr.decode(errors="replace"))
    selected = select_device(result.stdout.decode("utf-8"), serial or os.environ.get("ANDROID_SERIAL"))
    return AdbTransport(selected, adb)


def validate_id(value):
    try:
        if str(uuid.UUID(value)) != value:
            raise ValueError("noncanonical UUID")
    except (ValueError, TypeError, AttributeError) as error:
        raise WidgetError("invalid_request", "Request ID must be a lowercase UUID") from error


def asset_path(name):
    if not isinstance(name, str) or not 1 <= len(name) <= 512:
        raise WidgetError("invalid_request", "Invalid asset name")
    parts = name.split("/")
    reserved = {"CON", "PRN", "AUX", "NUL", *[f"COM{i}" for i in range(1, 10)], *[f"LPT{i}" for i in range(1, 10)]}
    if (any(not part or part in {".", ".."} or part[-1:] in {" ", "."}
            or any(ord(char) < 32 or char in '\\:*?"<>|' for char in part)
            or part.split(".")[0].upper() in reserved for part in parts)
            or name.rsplit(".", 1)[-1].lower() not in ASSET_EXTENSIONS):
        raise WidgetError("invalid_request", f"Unsafe or unsupported asset path: {name}")
    return pathlib.Path(*parts)


def validate_bundle(bundle, content=True):
    if (not isinstance(bundle, dict) or set(bundle) - {"html", "dataJson", "assets", "name"}
            or not isinstance(bundle.get("html"), str) or not isinstance(bundle.get("dataJson"), str)
            or not isinstance(bundle.get("assets", {}), dict)):
        raise WidgetError("invalid_request", "Bundle needs html/dataJson strings and an assets object")
    try:
        html = bundle["html"].encode("utf-8")
        raw_data = bundle["dataJson"].encode("utf-8")
        data = json.loads(raw_data) if content else {}
    except (ValueError, UnicodeError) as error:
        raise WidgetError("invalid_request", "Data must be UTF-8 JSON") from error
    if ((content and not html.strip()) or len(html) > 1_048_576 or len(raw_data) > 1_048_576
            or not isinstance(data, dict) or any(not isinstance(value, str) for value in data.values())):
        raise WidgetError("invalid_request", "HTML/data exceed limits or data is not a flat string map")
    name = bundle.get("name")
    if name is not None and (not isinstance(name, str) or len(name) > 80 or any(ord(c) < 32 for c in name)):
        raise WidgetError("invalid_request", "Name must contain at most 80 printable characters")
    assets = bundle.get("assets", {})
    if len(assets) > 128:
        raise WidgetError("invalid_request", "At most 128 assets are allowed")
    total = len(html) + len(raw_data)
    decoded = {}
    seen = set()
    for name, encoded in assets.items():
        path = asset_path(name)
        if os.name == "nt" and name.casefold() in seen:
            raise WidgetError("invalid_request", "Asset names collide on this Windows filesystem")
        seen.add(name.casefold())
        if not isinstance(encoded, str) or len(encoded) > 11_184_812:
            raise WidgetError("invalid_request", f"Oversized asset: {name}")
        try:
            content = base64.b64decode(encoded, validate=True)
        except (ValueError, binascii.Error) as error:
            raise WidgetError("invalid_request", f"Invalid asset base64: {name}") from error
        total += len(content)
        if len(content) > 8_388_608 or total > 16_777_216:
            raise WidgetError("invalid_request", "Assets exceed the per-file or bundle limit")
        if any(parent.as_posix() in assets for parent in path.parents if parent.as_posix() != "."):
            raise WidgetError("invalid_request", "An asset path is also a file")
        decoded[name] = content
    return decoded


def load_bundle(source):
    root = pathlib.Path(source)
    if root.is_symlink() or not root.is_dir():
        raise WidgetError("invalid_request", "Source must be a real bundle directory")
    for name in ("widget.html", "data.json", "name.txt"):
        file = root / name
        if file.is_symlink() or (file.exists() and file.stat().st_size > 1_048_576):
            raise WidgetError("invalid_request", f"Unsafe or oversized file: {name}")
    try:
        bundle = {"html": (root / "widget.html").read_bytes().decode("utf-8"),
                  "dataJson": (root / "data.json").read_bytes().decode("utf-8"), "assets": {}}
        if (root / "name.txt").exists():
            bundle["name"] = (root / "name.txt").read_bytes().decode("utf-8")
        assets = root / "assets"
        if assets.is_symlink():
            raise WidgetError("invalid_request", "Asset symlinks are not allowed")
        for file in sorted(assets.rglob("*")) if assets.exists() else []:
            if file.is_symlink():
                raise WidgetError("invalid_request", "Asset symlinks are not allowed")
            if file.is_file():
                name = file.relative_to(assets).as_posix()
                asset_path(name)
                if file.stat().st_size > 8_388_608 or len(bundle["assets"]) >= 128:
                    raise WidgetError("invalid_request", "Assets exceed the supported limits")
                bundle["assets"][name] = base64.b64encode(file.read_bytes()).decode("ascii")
    except (OSError, UnicodeError) as error:
        raise WidgetError("file_error", str(error)) from error
    validate_bundle(bundle)
    return bundle


def save_bundle(bundle, destination):
    decoded = validate_bundle(bundle, content=False)
    root = pathlib.Path(destination)
    if root.is_symlink() or (root.exists() and (not root.is_dir() or any(root.iterdir()))):
        raise WidgetError("destination_exists", "Export requires a new or empty directory")
    root.mkdir(parents=True, exist_ok=True)
    (root / "widget.html").write_bytes(bundle["html"].encode("utf-8"))
    (root / "data.json").write_bytes(bundle["dataJson"].encode("utf-8"))
    if bundle.get("name") is not None:
        (root / "name.txt").write_bytes(bundle["name"].encode("utf-8"))
    for name, content in decoded.items():
        file = root / "assets" / asset_path(name)
        file.parent.mkdir(parents=True, exist_ok=True)
        file.write_bytes(content)


def perform(transport, operation, arguments):
    args = dict(arguments)
    if operation == "pin_launch":
        result = transport.request("pin_status", args)
        return launch_pending_pin(transport, result)
    if operation == "export":
        destination = args.pop("destination")
        result = transport.request(operation, args)
        save_bundle(result["bundle"], destination)
        return {**{key: value for key, value in result.items() if key != "bundle"},
                "destination": str(pathlib.Path(destination).resolve())}
    if operation in {"preview", "apply", "pin"}:
        args["bundle"] = load_bundle(args.pop("source"))
    output = args.pop("output", None)
    result = transport.request(operation, args)
    if operation == "preview" and output:
        path = pathlib.Path(output)
        if path.exists() or path.is_symlink():
            raise WidgetError("destination_exists", "Preview output already exists")
        image = base64.b64decode(result["image"]["base64"], validate=True)
        if not image.startswith(b"\x89PNG\r\n\x1a\n"):
            raise WidgetError("invalid_response", "Preview is not a PNG")
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(image)
        result = {**{key: value for key, value in result.items() if key != "image"}, "output": str(path.resolve())}
    if operation == "pin":
        return launch_pending_pin(transport, result)
    return result


def launch_pending_pin(transport, result):
    if result.get("status") != "pending":
        return result
    try:
        transport.launch_pin(result["requestId"])
        result["launchRequested"] = True
    except WidgetError as error:
        result["launchRequested"] = False
        result["launchError"] = {"code": "pin_launch_failed", "message": str(error)}
    return result


def tool_definitions():
    string = {"type": "string", "minLength": 1}
    widget = {"type": "integer", "minimum": 1}
    side = {"type": "integer", "minimum": 64, "maximum": 2048}
    definitions = [
        ("capabilities", "Discover installed app protocol, templates, native capabilities, and limits.", {}, []),
        ("list", "List installed widget IDs, content revisions, and actual frame sizes.", {}, []),
        ("export", "Export a widget or template into a new or empty local directory.",
         {"widgetId": widget, "template": string, "destination": string}, ["destination"]),
        ("preview", "Render a local HTML/data/assets bundle without changing installed widgets.",
         {"source": string, "width": side, "height": side}, ["source", "width", "height"]),
        ("apply", "Replace one existing widget after revision checks and preflight rendering.",
         {"widgetId": widget, "source": string, "expectedRevision": {"type": "string", "pattern": "^[0-9a-f]{64}$"}},
         ["widgetId", "source", "expectedRevision"]),
        ("pin", "Stage a new widget design and open launcher confirmation. Placement requires user approval.",
         {"source": string}, ["source"]),
        ("pin_status", "Read a pending addition request; only installed status includes a widget ID.",
         {"requestId": string}, ["requestId"]),
    ]
    tools = []
    for name, description, properties, required in definitions:
        schema = {"type": "object", "properties": properties, "required": required, "additionalProperties": False}
        if name == "export":
            schema["oneOf"] = [{"required": ["widgetId"]}, {"required": ["template"]}]
        tools.append({"name": "widgets_" + name, "description": description, "inputSchema": schema})
    return tools


class McpServer:
    def __init__(self, transport=None, connector=None):
        self.transport = transport
        self.connector = connector or connect
        self.initialized = False

    def handle(self, message):
        request_id = message.get("id") if isinstance(message, dict) else None

        def error(code, text):
            return {"jsonrpc": "2.0", "id": request_id, "error": {"code": code, "message": text}}

        if (not isinstance(message, dict) or message.get("jsonrpc") != "2.0"
                or not isinstance(message.get("method"), str)):
            return error(-32600, "Invalid JSON-RPC request")
        if "id" not in message:
            return None
        if not isinstance(request_id, (str, int)) or isinstance(request_id, bool):
            request_id = None
            return error(-32600, "Invalid request ID")
        method = message["method"]
        params = message.get("params", {})
        if not isinstance(params, dict):
            return error(-32602, "Parameters must be an object")
        if method == "initialize":
            if not isinstance(params.get("protocolVersion"), str):
                return error(-32602, "protocolVersion is required")
            supported = ("2025-11-25", "2025-06-18")
            version = params["protocolVersion"] if params["protocolVersion"] in supported else supported[0]
            self.initialized = True
            result = {"protocolVersion": version, "capabilities": {"tools": {}},
                      "serverInfo": {"name": "agent-widget", "version": "1.0"}}
        elif method == "ping":
            result = {}
        elif not self.initialized:
            return error(-32000, "Initialize the MCP connection first")
        elif method == "tools/list":
            result = {"tools": tool_definitions()}
        elif method == "tools/call":
            tools = {item["name"]: item for item in tool_definitions()}
            if not isinstance(params.get("name"), str):
                return error(-32602, "Tool name must be a string")
            tool = tools.get(params.get("name"))
            args = params.get("arguments", {})
            if tool is None or not isinstance(args, dict):
                return error(-32602, "Unknown tool or invalid arguments")
            schema = tool["inputSchema"]
            if set(args) - set(schema["properties"]) or any(key not in args for key in schema["required"]):
                return error(-32602, "Missing or unknown tool arguments")
            for key, value in args.items():
                expected = schema["properties"][key]
                if expected["type"] == "string" and (not isinstance(value, str) or not value):
                    return error(-32602, f"{key} must be a nonempty string")
                if expected["type"] == "integer" and (type(value) is not int or value < expected.get("minimum", 0) or value > expected.get("maximum", 2_147_483_647)):
                    return error(-32602, f"{key} is outside the supported integer range")
            operation = tool["name"].removeprefix("widgets_")
            if operation == "export" and (("widgetId" in args) == ("template" in args)):
                return error(-32602, "Specify exactly one widgetId or template")
            try:
                if self.transport is None:
                    self.transport = self.connector()
                value = perform(self.transport, operation, args)
                image = value.get("image")
                text = {key: item for key, item in value.items() if key != "image"}
                content = [{"type": "text", "text": json.dumps(text, ensure_ascii=True)}]
                if image:
                    content.append({"type": "image", "mimeType": image["mimeType"], "data": image["base64"]})
                result = {"content": content}
            except (WidgetError, OSError, ValueError) as failure:
                details = failure.details() if isinstance(failure, WidgetError) else {"code": "file_error", "message": str(failure)}
                result = {"isError": True, "content": [{"type": "text", "text": json.dumps({"error": details})}]}
        else:
            return error(-32601, "Method not found")
        return {"jsonrpc": "2.0", "id": request_id, "result": result}

    def serve(self, source=sys.stdin, output=sys.stdout):
        for line in source:
            try:
                if len(line.encode("utf-8")) > MAX_REQUEST:
                    raise ValueError("MCP message exceeds 32 MiB")
                response = self.handle(json.loads(line))
            except (ValueError, UnicodeError):
                response = {"jsonrpc": "2.0", "id": None, "error": {"code": -32700, "message": "Invalid JSON"}}
            if response is not None:
                output.write(json.dumps(response, ensure_ascii=True, separators=(",", ":")) + "\n")
                output.flush()


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--adb", default="adb", help="Path to Android platform-tools adb")
    parser.add_argument("--serial", help="Authorized device serial; required when multiple transports are online")
    commands = parser.add_subparsers(dest="command", required=True)
    for command in ("capabilities", "list", "mcp"):
        commands.add_parser(command)
    export = commands.add_parser("export")
    target = export.add_mutually_exclusive_group(required=True)
    target.add_argument("--widget", dest="widgetId", type=int)
    target.add_argument("--template")
    export.add_argument("--out", dest="destination", required=True)
    preview = commands.add_parser("preview")
    preview.add_argument("source")
    preview.add_argument("--width", type=int, required=True)
    preview.add_argument("--height", type=int, required=True)
    preview.add_argument("--out", dest="output", required=True)
    apply = commands.add_parser("apply")
    apply.add_argument("source")
    apply.add_argument("--widget", dest="widgetId", type=int, required=True)
    apply.add_argument("--if-revision", dest="expectedRevision", required=True)
    pin = commands.add_parser("pin")
    pin.add_argument("source")
    status = commands.add_parser("pin-status")
    status.add_argument("requestId")
    launch = commands.add_parser("pin-launch")
    launch.add_argument("requestId")
    result = commands.add_parser("result")
    result.add_argument("requestId")
    args = vars(parser.parse_args(argv))
    command, adb, serial = args.pop("command"), args.pop("adb"), args.pop("serial")
    if command == "mcp":
        McpServer(connector=lambda: connect(adb, serial)).serve()
        return 0
    args = {key: value for key, value in args.items() if value is not None}
    try:
        transport = connect(adb, serial)
        value = transport.result(args["requestId"]) if command == "result" else perform(transport, command.replace("-", "_"), args)
        print(json.dumps(value, ensure_ascii=True, indent=2))
        return 0
    except (WidgetError, OSError, ValueError) as failure:
        details = failure.details() if isinstance(failure, WidgetError) else {"code": "file_error", "message": str(failure)}
        print(json.dumps({"error": details}, ensure_ascii=True), file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
