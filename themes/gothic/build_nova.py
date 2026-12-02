"""Build a reversible Gothic layout from an existing Nova export."""

import hashlib
import sqlite3
import sys
import tempfile
import zipfile
from pathlib import Path
from xml.etree import ElementTree as ET


def main(original, output, icons):
    original, output, icons = Path(original), Path(output), Path(icons)
    if original.resolve() == output.resolve() or output.exists():
        raise ValueError("Output must be a new file; the original backup is never overwritten")
    source_hash = hashlib.sha256(original.read_bytes()).digest()
    output.parent.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(original) as archive, tempfile.TemporaryDirectory(dir=output.parent) as temporary:
        preferences = ET.fromstring(archive.read("nova.xml"))
        database = Path(temporary) / "nova.db"
        database.write_bytes(archive.read("nova.db"))
        connection = sqlite3.connect(database)
        connection.row_factory = sqlite3.Row
        before = [dict(row) for row in connection.execute("SELECT * FROM favorites")]
        widgets = sorted((row for row in before if row["itemType"] == 4 and row["appWidgetProvider"] == "dev.miyonlama.agentwidget/dev.miyonlama.agentwidget.AgentWidgetProvider"), key=lambda row: row["appWidgetId"])
        if len(widgets) != 3:
            raise ValueError("This layout expects exactly three existing Agent Widget instances")

        # Keep every original desktop shortcut and folder on the second page.
        connection.execute("UPDATE favorites SET screen=screen+1 WHERE container=-100 AND itemType!=4")
        connection.execute("UPDATE favorites SET screen=4,spanX=4,spanY=7 WHERE _id=-1 AND itemType=-1")
        for widget, (x, y, width, height) in zip(widgets, [(0,0,4,2), (0,2,2,2), (2,4,2,2)]):
            connection.execute("UPDATE favorites SET screen=0,cellX=?,cellY=?,spanX=?,spanY=? WHERE _id=?", (x, y, width, height, widget["_id"]))

        apps = {
            "Settings": "com.android.settings/com.android.settings.Settings",
            "Store": "com.android.vending/com.android.vending.AssetBrowserActivity",
            "Photos": "com.gallery20/com.gallery20.HomeActivity",
            "Messages": "com.google.android.apps.messaging/com.google.android.apps.messaging.ui.ConversationListActivity",
            "Phone": "com.sh.smart.caller/com.android.dialer.main.impl.MainActivity",
            "Calculator": "com.transsion.calculator/com.transsion.calculator.Calculator",
            "Camera": "com.transsion.camera/com.android.camera.CameraLauncher",
            "Pinterest": "com.pinterest/com.pinterest.activity.PinterestActivity",
            "Browser": "org.mozilla.firefox/org.mozilla.firefox.App",
            "ChatGPT": "com.openai.chatgpt/com.openai.chatgpt.MainActivity",
            "Gemini": "com.google.android.apps.bard/com.google.android.apps.bard.shellapp.BardEntryPointActivity",
        }
        placements = [("Browser",2,2), ("Camera",3,2), ("Photos",2,3), ("Calculator",3,3), ("Store",0,4), ("Settings",1,4), ("Gemini",0,5), ("Pinterest",1,5)]
        placements += [(name, x, -1) for x, name in enumerate(["Pinterest", "Phone", "Messages", "ChatGPT"])]
        next_id = max(row["_id"] for row in before) + 1
        for title, x, y in placements:
            icon = (icons / (title + ".png")).read_bytes()
            if not icon.startswith(b"\x89PNG\r\n\x1a\n"):
                raise ValueError("Expected a PNG icon for " + title)
            intent = "#Intent;action=android.intent.action.MAIN;category=android.intent.category.LAUNCHER;launchFlags=0x10200000;component=" + apps[title] + ";end"
            connection.execute("INSERT INTO favorites (_id,title,intent,container,screen,cellX,cellY,spanX,spanY,itemType,appWidgetId,icon,profileId,rank) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                               (next_id, title, intent, -101 if y == -1 else -100, 0, x, 0 if y == -1 else y, 1, 1, 0, -1, icon, -1, x))
            next_id += 1

        for row in before:
            if row["itemType"] in (-1, 4):
                continue
            expected = dict(row)
            if row["container"] == -100:
                expected["screen"] += 1
            actual = dict(connection.execute("SELECT * FROM favorites WHERE _id=?", (row["_id"],)).fetchone())
            if actual != expected:
                raise ValueError("Original record changed unexpectedly: " + str(row["_id"]))
        connection.commit()
        if connection.execute("PRAGMA integrity_check").fetchone()[0] != "ok":
            raise ValueError("Invalid Nova database")
        connection.close()

        for tag, name, value in [
            ("string", "desktop_grid", "7x4 subgrid"),
            ("string", "desktop_cellspecs", "1.0:true:11.0:262914:true:sans-serif-condensed:true:false"),
            ("string", "dock_cellspecs", "1.05:false:11.0:262914:true:sans-serif-condensed:true:true"),
            ("int", "workspace_screen_count", "2"),
            ("int", "dock_grid_cols", "4"),
            ("boolean", "dock_enable", "true"),
            ("boolean", "show_notification_bar", "true"),
        ]:
            element = preferences.find("*[@name='" + name + "']")
            if element is None:
                element = ET.SubElement(preferences, tag, name=name)
            if tag == "string":
                element.text = value
            else:
                element.set("value", value)
        replacements = {"nova.db": database.read_bytes(), "nova.xml": ET.tostring(preferences, encoding="utf-8", xml_declaration=True)}
        with zipfile.ZipFile(output, "x", compression=zipfile.ZIP_DEFLATED) as target:
            for info in archive.infolist():
                target.writestr(info, replacements.get(info.filename, archive.read(info.filename)))
    if hashlib.sha256(original.read_bytes()).digest() != source_hash:
        raise RuntimeError("Original backup changed")
    print("Created", output, "with preserved originals on page two and three independent widgets")


if __name__ == "__main__":
    if len(sys.argv) != 4:
        raise SystemExit("Usage: build_nova.py ORIGINAL OUTPUT ICON_DIRECTORY")
    main(*sys.argv[1:])
