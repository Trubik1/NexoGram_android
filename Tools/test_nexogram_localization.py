"""Check the actual Telegram localization tables, not only Android's XML resources."""
import argparse
from pathlib import Path
import struct
import xml.etree.ElementTree as ET
import zipfile


def java_hash(name):
    value = 0
    for char in name:
        value = (31 * value + ord(char)) & 0xFFFFFFFF
    return value


def read_localization(data):
    count, = struct.unpack_from("<I", data)
    pos = 4
    entries = {}
    for _ in range(count):
        key, = struct.unpack_from("<I", data, pos)
        pos += 4
        size = data[pos]
        pos += 1
        if size == 254:
            size = int.from_bytes(data[pos:pos + 3], "little")
            pos += 3
        entries[key] = data[pos:pos + size].decode("utf-8")
        pos = (pos + size + 3) & ~3
    if pos != len(data) or len(entries) != count:
        raise ValueError("Invalid Telegram localization table")
    return entries


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=Path)
    args = parser.parse_args()
    res = Path(__file__).resolve().parents[1] / "TMessagesProj/src/main/res"
    errors = []
    with zipfile.ZipFile(args.apk) as apk:
        ids = apk.read("assets/string_resource_ids.bin")
        bindings = {key for rid, key in struct.iter_unpack("<II", ids[4:]) if rid}
        base = set()
        for language, qualifier in (("en", "values"), ("ru", "values-ru")):
            table = read_localization(apk.read(f"assets/localization_{language}.bin"))
            strings = {item.attrib["name"]: item.text
                       for path in (res / qualifier).glob("nexogram*.xml")
                       for item in ET.parse(path).findall("string")}
            if language == "en":
                base = set(strings)
            if not strings or set(strings) != base:
                errors.append(f"{language}: missing or mismatched Nexogram keys")
            for name, value in strings.items():
                key = java_hash(name)
                if not value or table.get(key) != value or "LOC_ERR" in value:
                    errors.append(f"{language}: missing or incorrect {name}")
                # Plurals are looked up by name, all other strings via R.string.
                if not name.endswith(("_one", "_two", "_few", "_many", "_other", "_zero")) and key not in bindings:
                    errors.append(f"{language}: no resource ID for {name}")
            print(f"{language}: checked {len(strings)} Nexogram strings")
    if errors:
        raise SystemExit("\n".join(errors))
    print("Telegram localization and resource bindings OK")


if __name__ == "__main__":
    main()
