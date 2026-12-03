import base64
import hashlib
import sqlite3
import subprocess
import sys
import tempfile
import unittest
import zipfile
from pathlib import Path
from xml.etree import ElementTree as ET


class NovaThemeTest(unittest.TestCase):
    def test_preserves_original_content_and_builds_working_layout(self):
        with tempfile.TemporaryDirectory() as directory:
            directory = Path(directory)
            database = directory / "nova.db"
            connection = sqlite3.connect(database)
            connection.execute("CREATE TABLE favorites (_id INTEGER PRIMARY KEY, title TEXT, intent TEXT, container INTEGER, screen INTEGER, cellX REAL, cellY REAL, spanX REAL, spanY REAL, itemType INTEGER, appWidgetId INTEGER DEFAULT -1, icon BLOB, appWidgetProvider TEXT, modified INTEGER DEFAULT 0, profileId INTEGER DEFAULT -1, rank INTEGER DEFAULT 0)")
            connection.execute("INSERT INTO favorites (_id,screen,spanX,spanY,itemType) VALUES (-1,5,4,6,-1)")
            for row, widget_id in enumerate([41, 43, 44], 1):
                connection.execute("INSERT INTO favorites (_id,container,screen,cellX,cellY,spanX,spanY,itemType,appWidgetId,appWidgetProvider) VALUES (?, -100, 0, 0, ?, 2, 2, 4, ?, ?)",
                                   (row, row, widget_id, "dev.miyonlama.agentwidget/dev.miyonlama.agentwidget.AgentWidgetProvider"))
            connection.execute("INSERT INTO favorites (_id,title,intent,container,screen,cellX,cellY,spanX,spanY,itemType,icon) VALUES (10,'Original app','original-intent',-100,0,1,4,1,1,0,?)", (b"original-icon",))
            connection.execute("INSERT INTO favorites (_id,title,intent,container,screen,cellX,cellY,spanX,spanY,itemType) VALUES (11,'Folder','original-folder',-100,0,2,5,1,1,2)")
            connection.commit()
            connection.close()
            original = directory / "original.novabackup"
            with zipfile.ZipFile(original, "w") as archive:
                archive.write(database, "nova.db")
                archive.writestr("nova.xml", '<map><string name="desktop_grid">6x4 subgrid</string><string name="unrelated">keep</string></map>')
                archive.writestr("unrelated.bin", b"unchanged archive data")
            before = hashlib.sha256(original.read_bytes()).digest()
            icons = directory / "icons"
            icons.mkdir()
            pixel = base64.b64decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAusB9Wl6lNwAAAAASUVORK5CYII=")
            for name in ["Settings", "Store", "Photos", "Messages", "Phone", "Calculator", "Camera", "Pinterest", "Browser", "ChatGPT", "Gemini"]:
                (icons / (name + ".png")).write_bytes(pixel)
            output = directory / "gothic.novabackup"
            result = subprocess.run([sys.executable, str(Path(__file__).with_name("build_nova.py")), str(original), str(output), str(icons)], capture_output=True, text=True)
            self.assertEqual(result.returncode, 0, result.stderr)
            self.assertEqual(hashlib.sha256(original.read_bytes()).digest(), before)
            with zipfile.ZipFile(output) as archive:
                self.assertEqual(archive.read("unrelated.bin"), b"unchanged archive data")
                preferences = ET.fromstring(archive.read("nova.xml"))
                self.assertEqual(preferences.find("string[@name='unrelated']").text, "keep")
                self.assertEqual(preferences.find("string[@name='desktop_grid']").text, "7x4 subgrid")
                database.write_bytes(archive.read("nova.db"))
            connection = sqlite3.connect(database)
            self.assertEqual(connection.execute("SELECT title,intent,screen,icon FROM favorites WHERE _id=10").fetchone(), ("Original app", "original-intent", 1, b"original-icon"))
            self.assertEqual(connection.execute("SELECT title,intent,screen FROM favorites WHERE _id=11").fetchone(), ("Folder", "original-folder", 1))
            widgets = connection.execute("SELECT appWidgetId,cellX,cellY,spanX,spanY FROM favorites WHERE itemType=4 ORDER BY appWidgetId").fetchall()
            self.assertEqual(widgets, [(41,0,0,4,2), (43,0,2,2,2), (44,2,4,2,2)])
            dock = connection.execute("SELECT title,intent FROM favorites WHERE container=-101 ORDER BY cellX").fetchall()
            self.assertEqual([row[0] for row in dock], ["Pinterest", "Phone", "Messages", "ChatGPT"])
            self.assertTrue(all("component=" in row[1] for row in dock))
            cells = connection.execute("SELECT cellX,cellY FROM favorites WHERE container=-100 AND screen=0 AND itemType=0").fetchall()
            self.assertEqual(len(cells), 8)
            self.assertEqual(len(set(cells)), 8)
            for x,y in cells:
                self.assertFalse(any(wx <= x < wx+w and wy <= y < wy+h for _,wx,wy,w,h in widgets))
            connection.close()
            rejected = subprocess.run([sys.executable, str(Path(__file__).with_name("build_nova.py")), str(original), str(original), str(icons)], capture_output=True)
            self.assertNotEqual(rejected.returncode, 0)
            self.assertEqual(hashlib.sha256(original.read_bytes()).digest(), before)


if __name__ == "__main__":
    unittest.main()
