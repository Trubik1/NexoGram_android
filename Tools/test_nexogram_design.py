"""Offline checks for the design studio, QR picker and Telegram localization inputs.

Run with python -B Tools/test_nexogram_design.py from the repository root.
"""
from collections import Counter
import json
from pathlib import Path
import re
import unittest
import xml.etree.ElementTree as ET


MAIN = Path(__file__).resolve().parents[1] / "TMessagesProj" / "src" / "main"
RES = MAIN / "res"
JAVA = MAIN / "java"
CONFIG = JAVA / "com" / "radolyn" / "ayugram" / "nexogram"
QR = JAVA / "org" / "telegram" / "ui" / "QrShare"
FORMAT = re.compile(r"%(?:\d+\$)?[dsf]")


class DesignResources(unittest.TestCase):
    def strings(self, qualifier):
        values = {}
        for file in sorted((RES / qualifier).glob("nexogram*.xml")):
            for item in ET.parse(file).findall("string"):
                key = item.attrib["name"]
                value = "".join(item.itertext()).strip()
                self.assertNotIn(key, values, str(file))
                self.assertTrue(value, key)
                self.assertNotRegex(value, r"LOC_ERR|LOG_ERR|^null$", key)
                values[key] = value
        self.assertIn("NexogramStudioTitle", values)
        self.assertIn("NexogramQrLogo", values)
        self.assertIn("SharedMediaType", values)
        return values

    def test_translations_have_matching_format_arguments(self):
        english = self.strings("values")
        russian = self.strings("values-ru")
        self.assertSetEqual(set(english), set(russian))
        for key in english:
            with self.subTest(key=key):
                self.assertEqual(Counter(FORMAT.findall(english[key])), Counter(FORMAT.findall(russian[key])))

    def test_settings_and_picker_reference_localized_strings(self):
        prefs = JAVA / "com/exteragram/messenger/preferences/NexogramPreferencesActivity.kt"
        sources = [prefs, *CONFIG.glob("Nexogram*.java"), *QR.glob("*.java")]
        used = set()
        for source in sources:
            used.update(re.findall(r"\bR\.string\.(Nexogram(?:Studio|Qr)\w+)", source.read_text(encoding="utf-8")))
        self.assertIn("NexogramStudioTitle", used)
        self.assertIn("NexogramQrLogo", used)
        self.assertSetEqual(used - self.strings("values").keys(), set())

    def test_qr_logos_have_no_plate_and_use_visible_ink_on_white(self):
        for path in (RES / "raw").glob("nexogram_sapphire_*.json"):
            with self.subTest(path=path.name):
                layers = json.loads(path.read_bytes())["layers"]
                self.assertNotIn("Sapphire", [layer["nm"] for layer in layers])
                shapes = [s for layer in layers for s in layer["shapes"]]
                # Compass ticks, trails and constellation lines are thin rounded rectangles.
                for shape in shapes:
                    if shape["ty"] == "rc":
                        self.assertLessEqual(min(shape["s"]["k"]), 6, "Unexpected solid logo background")
                marks = [s for s in shapes if s["ty"] == "gf"]
                self.assertTrue(marks)
                for mark in marks:
                    stops = mark["g"]["k"]["k"]
                    for i in range(mark["g"]["p"]):
                        rgb = stops[4 * i + 1:4 * i + 4]
                        linear = [c / 12.92 if c <= .04045 else ((c + .055) / 1.055) ** 2.4 for c in rgb]
                        luminance = sum(c * w for c, w in zip(linear, (.2126, .7152, .0722)))
                        self.assertGreaterEqual(1.05 / (luminance + .05), 3)

    def test_sapphire_picker_and_assets_agree(self):
        choices = (CONFIG / "NexogramQrStyle.java").read_text(encoding="utf-8")
        picker = (QR / "QrSapphire.java").read_text(encoding="utf-8")
        keys = re.findall(r'^\s*[A-Z_]+\("(\w+)",\s*"[^"]+",\s*(\d+)\)', choices, re.M)
        self.assertEqual(6, len(keys))
        names = {name for name, _ in keys}
        self.assertEqual(6, len(names))
        self.assertEqual(names, set(re.findall(r"R\.raw\.nexogram_sapphire_(\w+)", picker)))
        raw = {p.stem[len("nexogram_sapphire_"):]: p for p in (RES / "raw").glob("nexogram_sapphire_*.json")}
        self.assertSetEqual(names, set(raw))
        self.assertEqual(6, len({file.read_bytes() for file in raw.values()}))
        for name, frame in keys:
            with self.subTest(style=name):
                clip = json.loads(raw[name].read_bytes())
                self.assertEqual(clip["w"], clip["h"])
                self.assertGreater(clip["w"], 0)
                self.assertGreater(clip["fr"], 0)
                self.assertLessEqual(clip["ip"], int(frame))
                self.assertLess(int(frame), clip["op"])
                self.assertFalse(clip.get("assets"), "Sapphire must work fully offline")
                layers = clip["layers"]
                self.assertTrue(layers)
                self.assertTrue(all(layer["ty"] == 4 for layer in layers))
                self.assertTrue(any(layer["ip"] <= int(frame) < layer["op"] for layer in layers))


if __name__ == "__main__":
    unittest.main()
