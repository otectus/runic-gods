"""Applies or verifies the selective weapon-sprite touch-ups in art/weapons/touchups.json.

The touch-ups run after the mechanical 16x16 conversion of the ImageGen sources
(tools/import_weapon_art.ps1 applies the same file after converting). Each entry
is a pixel's final opaque colour; nothing else in a sprite changes. Applying
updates the sprite's sha256 in asset_provenance.json; run
`python tools/gen_dev_art.py` afterwards to refresh the compatibility manifest.

Usage:
    python tools/weapon_touchups.py           apply, and record the new hashes
    python tools/weapon_touchups.py --check   verify every recorded pixel, non-zero on drift
"""
from __future__ import annotations

import argparse
import hashlib
import json
import sys
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
TOUCHUPS = ROOT / "art" / "weapons" / "touchups.json"
TEX = ROOT / "src" / "main" / "resources" / "assets" / "runic_gods" / "textures"
PROVENANCE = TEX / "asset_provenance.json"
NOTE = "selective pixel touch-ups from art/weapons/touchups.json"


def rgb(value: str) -> tuple[int, int, int]:
    return int(value[1:3], 16), int(value[3:5], 16), int(value[5:7], 16)


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args()
    sprites = json.loads(TOUCHUPS.read_text(encoding="utf-8"))["sprites"]
    provenance = json.loads(PROVENANCE.read_text(encoding="utf-8"))
    bad = []
    for name, spec in sprites.items():
        path = TEX / name
        image = Image.open(path).convert("RGBA")
        px = image.load()
        for x, y, colour in spec["pixels"]:
            assert 0 < x < 15 and 0 < y < 15, f"{name}: ({x}, {y}) would break the safety margin"
            if args.check:
                if px[x, y] != rgb(colour) + (255,):
                    bad.append(f"{name} ({x}, {y}) is {px[x, y]}, expected {colour}")
            else:
                px[x, y] = rgb(colour) + (255,)
        if not args.check:
            image.save(path, format="PNG")
            entry = provenance["assets"][name]
            entry["sha256"] = hashlib.sha256(path.read_bytes()).hexdigest()
            entry["touchups"] = TOUCHUPS.relative_to(ROOT).as_posix()
            if NOTE not in entry.get("provenance", ""):
                entry["provenance"] = entry.get("provenance", "") + "; " + NOTE
    if args.check:
        for line in bad:
            print(line, file=sys.stderr)
        if bad:
            return 1
        print(f"ok: {sum(len(s['pixels']) for s in sprites.values())} touch-up pixels in {len(sprites)} sprites")
        return 0
    PROVENANCE.write_text(json.dumps(provenance, indent=2) + "\n", encoding="utf-8")
    print(f"applied touch-ups to {len(sprites)} sprites")
    return 0


if __name__ == "__main__":
    sys.exit(main())
