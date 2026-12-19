#!/usr/bin/env python3
"""Copy the reference data into the app assets.

linux/blackleg/data/knowledge.json is the source of truth. The Android build
reads a byte-identical copy, and the test suite fails when the two drift.
"""

import pathlib
import sys

ROOT = pathlib.Path(__file__).resolve().parents[1]
SOURCE = ROOT / "linux/blackleg/data/knowledge.json"
TARGET = ROOT / "android/app/src/main/assets/knowledge.json"


def main() -> int:
    data = SOURCE.read_bytes()
    TARGET.parent.mkdir(parents=True, exist_ok=True)
    if TARGET.exists() and TARGET.read_bytes() == data:
        print(f"{TARGET.relative_to(ROOT)} is current")
        return 0
    TARGET.write_bytes(data)
    print(f"wrote {TARGET.relative_to(ROOT)} ({len(data)} bytes)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
