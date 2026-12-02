#!/usr/bin/env python3
"""Black-box release acceptance using only the adjacent public companion and fixture."""

import argparse
import hashlib
import json
import pathlib
import shutil
import struct
import subprocess
import sys
import zlib


def files(root):
    return {p.relative_to(root).as_posix(): p.read_bytes()
            for p in root.rglob("*") if p.is_file()}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--adb", default="adb")
    parser.add_argument("--serial", required=True)
    parser.add_argument("--widget", required=True, type=int, help="A disposable installed widget")
    parser.add_argument("--out", required=True, type=pathlib.Path)
    args = parser.parse_args()
    assert args.widget not in {46, 47, 48, 49}, "Preserved test-device widgets are forbidden"
    root = pathlib.Path(__file__).resolve().parent
    output = args.out.resolve()
    output.mkdir(parents=True, exist_ok=False)
    companion = root.parent / "widgetctl.py"
    base = [sys.executable, "-B", str(companion), "--adb", args.adb, "--serial", args.serial]
    trace = []

    def cli(*arguments, error=None):
        process = subprocess.run([*base, *map(str, arguments)], capture_output=True, timeout=90)
        raw = process.stdout if process.returncode == 0 else process.stderr
        result = json.loads(raw)
        trace.append({"arguments": list(map(str, arguments)), "exitCode": process.returncode, "result": result})
        (output / "trace.json").write_text(json.dumps(trace, indent=2), encoding="utf-8")
        if error:
            assert process.returncode != 0 and result["error"]["code"] == error, result
        else:
            assert process.returncode == 0, result
        return result

    capabilities = cli("capabilities")
    assert capabilities["protocolVersion"] == 1 and capabilities["debuggable"] is False
    before = {w["widgetId"]: w["revision"] for w in cli("list")["widgets"]}
    assert args.widget in before
    initial = cli("export", "--widget", args.widget, "--out", output / "initial")
    fixture = root / "fixture"
    for width, height in [(720, 360), (328, 388)]:
        cli("preview", fixture, "--width", width, "--height", height,
            "--out", output / f"preview-{width}x{height}.png")
    assert before == {w["widgetId"]: w["revision"] for w in cli("list")["widgets"]}
    first = cli("apply", fixture, "--widget", args.widget, "--if-revision", initial["revision"])
    assert first["publicationState"] == "accepted_by_system" and first["widgetId"] == args.widget
    cli("export", "--widget", args.widget, "--out", output / "first-export")
    assert files(fixture) == files(output / "first-export"), "Authored bytes changed during import/export"

    edited = output / "edited"
    shutil.copytree(fixture, edited)
    data = json.loads((edited / "data.json").read_bytes())
    data["title"] = "Updated through public tools."
    data["detail"] = "Data and binary assets changed together."
    (edited / "data.json").write_bytes((json.dumps(data, ensure_ascii=False, indent=2) + "\n").encode())

    def chunk(kind, value):
        return struct.pack(">I", len(value)) + kind + value + struct.pack(">I", zlib.crc32(kind + value) & 0xffffffff)

    image = (bytes([137, 80, 78, 71, 13, 10, 26, 10])
             + chunk(b"IHDR", struct.pack(">IIBBBBB", 8, 8, 8, 2, 0, 0, 0))
             + chunk(b"IDAT", zlib.compress((bytes([0]) + bytes([236, 173, 95]) * 8) * 8))
             + chunk(b"IEND", b""))
    (edited / "assets" / "mark.png").write_bytes(image)
    second = cli("apply", edited, "--widget", args.widget, "--if-revision", first["revision"])
    assert second["revision"] != first["revision"]
    assert second["publicationState"] == "accepted_by_system"
    cli("apply", fixture, "--widget", args.widget, "--if-revision", first["revision"], error="conflict")
    invalid = output / "invalid"
    shutil.copytree(edited, invalid)
    (invalid / "widget.html").write_text('<html><body style="margin:0;background:#000"></body></html>', encoding="utf-8")
    cli("apply", invalid, "--widget", args.widget, "--if-revision", second["revision"], error="render_failed")
    final = cli("export", "--widget", args.widget, "--out", output / "final-export")
    assert final["revision"] == second["revision"]
    assert files(edited) == files(output / "final-export"), "A failed apply changed installed authored content"
    after = {w["widgetId"]: w["revision"] for w in cli("list")["widgets"]}
    assert {k: v for k, v in before.items() if k != args.widget} == {k: v for k, v in after.items() if k != args.widget}

    for version in ["2025-11-25", "2025-06-18"]:
        messages = [
            {"jsonrpc": "2.0", "id": 1, "method": "initialize", "params": {"protocolVersion": version}},
            {"jsonrpc": "2.0", "method": "notifications/initialized"},
            {"jsonrpc": "2.0", "id": 2, "method": "tools/list"},
            {"jsonrpc": "2.0", "id": 3, "method": "tools/call", "params": {"name": "widgets_capabilities", "arguments": {}}},
        ]
        process = subprocess.run([*base, "mcp"], input="".join(json.dumps(m) + "\n" for m in messages).encode(),
                                 capture_output=True, timeout=90)
        assert process.returncode == 0 and not process.stderr, process.stderr
        responses = [json.loads(line) for line in process.stdout.splitlines()]
        assert len(responses) == 3 and all(r.get("jsonrpc") == "2.0" and "error" not in r for r in responses)
        assert responses[0]["result"]["protocolVersion"] == version
        assert len(responses[1]["result"]["tools"]) == 7
        assert not responses[2]["result"].get("isError")
        (output / f"mcp-{version}.json").write_text(json.dumps(responses, indent=2), encoding="utf-8")

    result = {"status": "pass", "widgetId": args.widget, "revision": second["revision"],
              "preservedWidgetIds": sorted(k for k in before if k != args.widget),
              "fixtureSha256": {k: hashlib.sha256(v).hexdigest() for k, v in files(fixture).items()}}
    (output / "result.json").write_text(json.dumps(result, indent=2), encoding="utf-8")
    print(json.dumps(result, indent=2))


if __name__ == "__main__":
    main()
