#!/usr/bin/env python3
"""Deterministic art generator for Runic Gods.

The devotional and crafting icons, the rune/sigil/token role bases and patron
marks, the Death Mark icon, the glyph and mote particle masks and the monument
fronts are finished procedural art painted from data in tools/finished_art.py.
What remains placeholder DEV art (flat palettes from util/DomainColors.java,
simple silhouettes, a machine detectable DEV mark) is classified as such in
asset_provenance.json. Boss skins and their emissive masks are the authored
procedural art in tools/god_skins.py; this script only calls it and records
the hashes so `--check` covers every texture.

Usage:
    python tools/gen_dev_art.py            write every texture + manifest
    python tools/gen_dev_art.py --check    verify manifest hashes, non-zero on drift

Tuning: the palette table, item ownership table, glyph table and the ASCII art
blocks below are plain data. Edit them and re-run; output is fully deterministic.
"""

from __future__ import annotations

import argparse
import colorsys
import hashlib
import json
import random
import sys
from pathlib import Path

from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parent))
import god_skins  # noqa: E402  (boss skin painter, same directory)
import finished_art  # noqa: E402  (finished icon family, overlays and masks, same directory)

# --------------------------------- data tables ------------------------------

# Domain colours, mirrored from
# src/main/java/com/otectus/runic_gods/util/DomainColors.java (0.0-1.0 RGB).
DOMAIN_RGB = {
    "creation": (1.00, 0.80, 0.20),   # Aurex:    gold/amber
    "arcana":   (0.60, 0.20, 0.90),   # Nyxara:   purple/violet
    "war":      (0.80, 0.15, 0.10),   # Khelr:    crimson/iron
    "life":     (0.20, 0.80, 0.30),   # Viren:    emerald/forest
    "death":    (0.10, 0.50, 0.50),   # Mortyss:  teal/void
    "time":     (0.30, 0.80, 0.90),   # Chronyx:  cyan/silver
    "order":    (0.85, 0.90, 1.00),   # Meridian: white/blue
    "chaos":    (0.90, 0.30, 0.90),   # Umbriel:  shifting magenta
    "neutral":  (0.55, 0.55, 0.58),   # default skin / rune item: plain grey
}

GOD_DOMAIN = {
    "aurex":    "creation",
    "chronyx":  "time",
    "khelr":    "war",
    "meridian": "order",
    "mortyss":  "death",
    "nyxara":   "arcana",
    "umbriel":  "chaos",
    "viren":    "life",
    "default":  "neutral",
}

# item name -> (owning god, silhouette key)
ITEM_OWNER = {
    # divine weapons
    "worldshaper_hammer": ("aurex",    "hammer"),
    "chrono_rapier":      ("chronyx",  "rapier"),
    "warblade_of_khelr":  ("khelr",    "broadblade"),
    "gavel_of_order":     ("meridian", "gavel"),
    "soul_scythe":        ("mortyss",  "scythe"),
    "staff_of_the_veil":  ("nyxara",   "staff"),
    "entropy_blade":      ("umbriel",  "jagged"),
    "lifewood_bow":       ("viren",    "bow"),
    "lifewood_crossbow":  ("viren",    "crossbow"),
    # temple locators
    "forge_compass":      ("aurex",    "compass"),
    "temporal_dial":      ("chronyx",  "dial"),
    "war_horn_shard":     ("khelr",    "horn"),
    "civic_seal":         ("meridian", "seal"),
    "death_bell":         ("mortyss",  "bell"),
    "arcane_prism":       ("nyxara",   "prism"),
    "chaos_die":          ("umbriel",  "die"),
    "verdant_seed":       ("viren",    "seed"),
    # neutral
    "rune":               ("default",  "tablet"),
    "deity_sigil":        ("default",  "medallion"),
}

# 8x8 emissive glyphs. Reused for both the glow map head decal and the
# particle/glyph_<god>.png sprites, so the two always agree.
# '.' = transparent, 'A' = accent colour.
GLYPHS = {
    # aurex: hollow square rune
    "aurex": [
        "........",
        ".AAAAAA.",
        ".A....A.",
        ".A.AA.A.",
        ".A.AA.A.",
        ".A....A.",
        ".AAAAAA.",
        "........",
    ],
    # chronyx: ring
    "chronyx": [
        "........",
        "..AAAA..",
        ".A....A.",
        ".A....A.",
        ".A....A.",
        ".A....A.",
        "..AAAA..",
        "........",
    ],
    # khelr: chevron
    "khelr": [
        "........",
        ".A....A.",
        "..A..A..",
        "...AA...",
        ".A....A.",
        "..A..A..",
        "...AA...",
        "........",
    ],
    # meridian: scales bar with two pans
    "meridian": [
        "........",
        "...A....",
        ".AAAAAA.",
        ".A....A.",
        "AAA..AAA",
        ".A....A.",
        "........",
        "........",
    ],
    # mortyss: cluster of skull dots
    "mortyss": [
        "........",
        "..AAAA..",
        ".A.AA.A.",
        ".AAAAAA.",
        ".A.AA.A.",
        "..A..A..",
        "...AA...",
        "........",
    ],
    # nyxara: triangle
    "nyxara": [
        "........",
        "...AA...",
        "...AA...",
        "..AAAA..",
        "..AAAA..",
        ".AAAAAA.",
        "AAAAAAAA",
        "........",
    ],
    # umbriel: scattered dots
    "umbriel": [
        "..A...A.",
        ".....A..",
        ".A...A..",
        "....A...",
        ".A....A.",
        "..A.....",
        ".....A.A",
        ".A...A..",
    ],
    # viren: leaf
    "viren": [
        "....AAA.",
        "...AAAA.",
        "..AAAAA.",
        ".AAAAA..",
        ".AAA.A..",
        "..A..A..",
        ".A...A..",
        ".....A..",
    ],
    # default: plain dot
    "default": [
        "........",
        "........",
        "........",
        "...AA...",
        "...AA...",
        "........",
        "........",
        "........",
    ],
}

# 16x16 item silhouettes. '.' transparent, 'B' base, 'S' shade, 'A' accent.
# A 1px outline of the darkened base is added automatically around the shape.
ITEM_ART = {
    "medallion": [
        "................",
        "......SBBS......",
        ".....BBBBBB.....",
        "....BBBBBBBB....",
        "...BBBAAAABBB...",
        "..BBBA....ABBB..",
        "..BBA..AA..ABB..",
        "..BBA.AAAA.ABB..",
        "..BBA.AAAA.ABB..",
        "..BBA..AA..ABB..",
        "..BBBA....ABBB..",
        "...BBBAAAABBB...",
        "....BBBBBBBB....",
        ".....BBBBBB.....",
        "......SBBS......",
        "................",
    ],
    "hammer": [
        "................",
        ".......BBBBBB...",
        "......BBAAAABB..",
        "......BBAAAABB..",
        "......SBBBBBBS..",
        ".....BBBSSB.....",
        "....BBB.SB......",
        "...BBB..........",
        "..BBB...........",
        "..BB............",
        ".BB.............",
        ".BB.............",
        "BB..............",
        "B...............",
        "................",
        "................",
    ],
    "rapier": [
        "..............A.",
        ".............BB.",
        "............BB..",
        "...........BB...",
        "..........BB....",
        ".........BB.....",
        "........BB......",
        ".......BB.......",
        "......BB........",
        ".....BB.........",
        "...SBBS.........",
        "..S.BB..........",
        "...SBS..........",
        "..AS............",
        "..A.............",
        "................",
    ],
    "broadblade": [
        ".............BB.",
        "............BBB.",
        "...........BBBB.",
        "..........BBBAB.",
        ".........BBBAB..",
        "........BBBAB...",
        ".......BBBAB....",
        "......BBBAB.....",
        ".....BBBAB......",
        "....BBBBB.......",
        "...SSSSS........",
        "..S.SS..........",
        "...SSS..........",
        "...ASS..........",
        "...A............",
        "................",
    ],
    "gavel": [
        "................",
        "....BBBBBBBB....",
        "...BAAAAAAAAB...",
        "...BBBBBBBBBB...",
        "....BBSSSSBB....",
        "......SBBS......",
        ".......BB.......",
        ".......BB.......",
        ".......BB.......",
        ".......BB.......",
        "......BBBB......",
        "......SSSS......",
        "................",
        "................",
        "................",
        "................",
    ],
    "scythe": [
        "..AAAAAA........",
        ".AASSSSAA.......",
        "AAS......A......",
        ".A.......BB.....",
        ".........BB.....",
        "........BB......",
        "........BB......",
        ".......BB.......",
        ".......BB.......",
        "......BB........",
        "......BB........",
        ".....BB.........",
        ".....BB.........",
        "....SS..........",
        "....S...........",
        "................",
    ],
    "staff": [
        "................",
        ".....AAAA.......",
        "....AABBAA......",
        "....ABBBBA......",
        "....AABBAA......",
        ".....AAAA.......",
        "......BB........",
        "......BB........",
        ".....BB.........",
        ".....BB.........",
        "....BB..........",
        "....BB..........",
        "...SS...........",
        "...SS...........",
        "..SS............",
        "................",
    ],
    "jagged": [
        ".............BB.",
        "............BAB.",
        "...........BBB..",
        "..........BAB...",
        ".........BBBB...",
        "........BAB.....",
        ".......BBBB.....",
        "......BAB.......",
        ".....BBBB.......",
        "....BBB.........",
        "...SSSS.........",
        "..S..SS.........",
        "...SSS..........",
        "...ASS..........",
        "...A............",
        "................",
    ],
    "crossbow": [
        "................",
        "................",
        "..B..........B..",
        "..BB........BB..",
        "...BB......BB...",
        "....BBBBBBBB....",
        "....BB.AA.BB....",
        "......AAAA......",
        ".......AA.......",
        "......SBBS......",
        ".......BB.......",
        ".......BB.......",
        "......SBBS......",
        ".......SS.......",
        "................",
        "................",
    ],
    "bow": [
        ".......BBB......",
        "......BB.BB.....",
        ".....BB..A......",
        ".....B...A......",
        "....BB...A......",
        "....B....A......",
        "....B....A......",
        "....B....A......",
        "....B....A......",
        "....BB...A......",
        ".....B...A......",
        ".....BB..A......",
        "......BB.BB.....",
        ".......BBB......",
        "................",
        "................",
    ],
    "compass": [
        "................",
        "................",
        "................",
        "................",
        "....SSSSSS......",
        "...SBBBBBBS.....",
        "..SBBBBAABBS....",
        "..SBBBAABBBS....",
        "..SBBAABBBBS....",
        "..SBAABBBBBS....",
        "...SBBBBBBS.....",
        "....SSSSSS......",
        "................",
        "................",
        "................",
        "................",
    ],
    "dial": [
        "................",
        "................",
        "....SSSSSS......",
        "..SSBBBBBBSS....",
        "..SBBBABBBBS....",
        ".SBBBBABBBBS....",
        ".SBBBBABBBBS....",
        ".SBBBBAAABBS....",
        ".SBBBBBBBBBS....",
        "..SBBBBBBBBS....",
        "..SSBBBBBBSS....",
        "....SSSSSS......",
        "................",
        "................",
        "................",
        "................",
    ],
    "horn": [
        "................",
        "................",
        ".........BBBB...",
        "........BBBBB...",
        ".......BBBSS....",
        "......BBBS......",
        ".....BBBS.......",
        "....BBBS........",
        "...BBAS.........",
        "..BBAS..........",
        "..BBS...........",
        "...SS...........",
        "................",
        "................",
        "................",
        "................",
    ],
    "seal": [
        "................",
        "................",
        "...SSSSSSSS.....",
        "..SBBBBBBBBS....",
        ".SBBBBAABBBBS...",
        ".SBBBBAABBBBS...",
        ".SBBAAAAAABBS...",
        ".SBBAAAAAABBS...",
        ".SBBBBAABBBBS...",
        ".SBBBBAABBBBS...",
        "..SBBBBBBBBS....",
        "...SSSSSSSS.....",
        "................",
        "................",
        "................",
        "................",
    ],
    "bell": [
        "................",
        "................",
        "......BB........",
        ".....BBBB.......",
        "....BBBBBB......",
        "....BBBBBB......",
        "...BBBBBBBB.....",
        "...BBBBBBBB.....",
        "..BBBBBBBBBB....",
        "..SSSSSSSSSS....",
        "......AA........",
        "......AA........",
        "................",
        "................",
        "................",
        "................",
    ],
    "prism": [
        "................",
        "................",
        ".......BB.......",
        "......BAAB......",
        ".....BAAAAB.....",
        "....BAAAAAAB....",
        "...BAAAAAAAAB...",
        "...BSSSSSSSSB...",
        "....BSSSSSSB....",
        ".....BSSSSB.....",
        "......BSSB......",
        ".......BB.......",
        "................",
        "................",
        "................",
        "................",
    ],
    "die": [
        "................",
        "................",
        "................",
        "...BBBBBBBBBB...",
        "...BBBBBBBBBB...",
        "...BBAABBAABB...",
        "...BBAABBAABB...",
        "...BBBBBBBBBB...",
        "...BBAABBAABB...",
        "...BBAABBAABB...",
        "...SSSSSSSSSS...",
        "...SSSSSSSSSS...",
        "................",
        "................",
        "................",
        "................",
    ],
    "seed": [
        "................",
        "................",
        "................",
        ".......AA.......",
        "......AA........",
        ".....BBBB.......",
        "....BBBBBB......",
        "....BBBBBB......",
        "....BSSBBB......",
        ".....SSSS.......",
        "......SS........",
        "................",
        "................",
        "................",
        "................",
        "................",
    ],
    "tablet": [
        "................",
        "................",
        "..BBBBBBBBBB....",
        "..BBBBBBBBBB....",
        "..BBAAABAABB....",
        "..BBABABABBB....",
        "..BBAAABBABB....",
        "..BBABBBBABB....",
        "..BBABBBAABB....",
        "..BBBBBBBBBB....",
        "..SSSSSSSSSS....",
        "..SSSSSSSSSS....",
        "................",
        "................",
        "................",
        "................",
    ],
}

# 16x16 block overlays, drawn over (or instead of) a procedural base.
BLOCK_ART = {
    "construct_anchor": [
        "................",
        "................",
        "................",
        "................",
        "....AAAAAAAA....",
        "....A......A....",
        "....A.AAAA.A....",
        "....A.A..A.A....",
        "....A.A..A.A....",
        "....A.AAAA.A....",
        "....A......A....",
        "....AAAAAAAA....",
        "................",
        "................",
        "................",
        "................",
    ],
    "soul_candle": [
        "................",
        ".......A........",
        "......AAA.......",
        ".......A........",
        "......BBB.......",
        "......BBB.......",
        "......BBB.......",
        "......BBB.......",
        "......BBB.......",
        "......BBB.......",
        ".....SSSSS......",
        ".....SSSSS......",
        "....SSSSSSS.....",
        "....SSSSSSS.....",
        "................",
        "................",
    ],
    "healing_bloom": [
        "................",
        ".....A.A.A......",
        "....AAAAAAA.....",
        "...AAABBBAAA....",
        "...AAABBBAAA....",
        "...AAABBBAAA....",
        "....AAAAAAA.....",
        ".....A.A.A......",
        ".......S........",
        ".......S........",
        "......SS........",
        ".......SS.......",
        ".......S........",
        "......SSS.......",
        "................",
        "................",
    ],
}

# 3x5 pixel font, only the letters needed for the DEV sheet label.
FONT_3X5 = {
    "D": ["110", "101", "101", "101", "110"],
    "E": ["111", "100", "110", "100", "111"],
    "V": ["101", "101", "101", "101", "010"],
}

DEV_LABEL = "DEV"
DEV_LABEL_COLOR = (255, 0, 255, 255)  # magenta: obvious on the sheet, never on the model

# ------------------------------ paths / helpers -----------------------------

REPO = Path(__file__).resolve().parent.parent
TEX = REPO / "src" / "main" / "resources" / "assets" / "runic_gods" / "textures"
GEO_DIR = REPO / "src" / "main" / "resources" / "assets" / "runic_gods" / "geo"
GEO = GEO_DIR / "god_boss.geo.json"
MANIFEST = TEX / "dev_art_manifest.json"
# The optional built-in resource pack with the 16x16 world set (tools/finished_art.py).
PACK = REPO / "src" / "main" / "resources" / "resourcepacks" / "runic_gods_classic"
PACK_TEX = PACK / "assets" / "runic_gods" / "textures" / "block"
PACK_MANIFEST = PACK / "art_manifest.json"

BONE_ACCENT_BLOCK = {"head", "hat", "crown", "horns"}
BONE_BANDED = {"body", "jacket", "cloak", "wings"}


def to_rgba(rgb, alpha=255):
    return (int(round(rgb[0] * 255)), int(round(rgb[1] * 255)), int(round(rgb[2] * 255)), alpha)


def scale(rgba, factor):
    return (min(255, int(rgba[0] * factor)), min(255, int(rgba[1] * factor)),
            min(255, int(rgba[2] * factor)), rgba[3])


def palette(god):
    """base / shade / accent triplet derived from the god's domain colour."""
    base = to_rgba(DOMAIN_RGB[GOD_DOMAIN[god]])
    shade = scale(base, 0.55)
    h, l, s = colorsys.rgb_to_hls(base[0] / 255, base[1] / 255, base[2] / 255)
    # Rotate the hue and force the lightness away from the base so the accent
    # stays readable even for near-white palettes such as Meridian.
    ah = (h + 0.09) % 1.0
    al = 0.28 if l > 0.6 else 0.85
    asat = 0.35 if s < 0.15 else min(1.0, s + 0.2)
    accent = to_rgba(colorsys.hls_to_rgb(ah, al, asat))
    return base, shade, accent


def put(px, w, h, x, y, color):
    if 0 <= x < w and 0 <= y < h:
        px[x, y] = color


def draw_ascii(px, w, h, art, ox, oy, colors):
    for j, row in enumerate(art):
        for i, ch in enumerate(row):
            if ch in colors:
                put(px, w, h, ox + i, oy + j, colors[ch])


def validate_art():
    for name, art in list(ITEM_ART.items()) + list(BLOCK_ART.items()):
        assert len(art) == 16, f"{name}: {len(art)} rows"
        for j, row in enumerate(art):
            assert len(row) == 16, f"{name} row {j}: {len(row)} cols"
    for name, art in GLYPHS.items():
        assert len(art) == 8 and all(len(r) == 8 for r in art), f"glyph {name} not 8x8"


# ------------------------------- boss skins ---------------------------------

def geo_for(god):
    """Per-god rig if the god has one, else the shared god_boss rig."""
    path = GEO_DIR / f"{god}.geo.json"
    return path if path.exists() else GEO


def load_cubes(geo_path=GEO):
    data = json.loads(geo_path.read_text(encoding="utf-8"))
    geo = data["minecraft:geometry"][0]
    desc = geo["description"]
    size = (int(desc["texture_width"]), int(desc["texture_height"]))
    cubes = []
    for bone in geo["bones"]:
        for cube in bone.get("cubes", []):
            uv = cube["uv"]
            if not isinstance(uv, list):
                # Per-face UVs are not used by this rig; bail loudly rather than
                # silently producing a wrong sheet.
                raise SystemExit(f"per-face UV on bone {bone['name']} is not supported")
            cubes.append((bone["name"], [int(v) for v in uv], [int(round(s)) for s in cube["size"]]))
    return size, cubes


def cube_faces(uv, size):
    """Standard box-UV net: (name, x, y, w, h) for the six faces."""
    u, v = uv
    sx, sy, sz = size
    return [
        ("top",    u + sz,          v,      sx, sz),
        ("bottom", u + sz + sx,     v,      sx, sz),
        ("east",   u,               v + sz, sz, sy),
        ("north",  u + sz,          v + sz, sx, sy),
        ("west",   u + sz + sx,     v + sz, sz, sy),
        ("south",  u + 2 * sz + sx, v + sz, sx, sy),
    ]


def largest_free_rect(mask, w, h):
    """Largest all-free axis-aligned rectangle, via the histogram method."""
    heights = [0] * w
    best = (0, 0, 0, 0, 0)  # area, x, y, w, h
    for y in range(h):
        for x in range(w):
            heights[x] = 0 if mask[y][x] else heights[x] + 1
        stack = []
        for x in range(w + 1):
            cur = heights[x] if x < w else 0
            while stack and heights[stack[-1]] >= cur:
                bh = heights[stack.pop()]
                left = stack[-1] + 1 if stack else 0
                area = bh * (x - left)
                if bh and area > best[0]:
                    best = (area, left, y - bh + 1, x - left, bh)
            stack.append(x)
    return best[1:]


def validate_geo_uvs():
    """Every cube of every rig must keep its whole box UV net inside the atlas."""
    for path in sorted(GEO_DIR.glob("*.geo.json")):
        size, cubes = load_cubes(path)
        w, h = size
        for bone, uv, csize in cubes:
            sx, sy, sz = csize
            assert uv[0] + 2 * (sx + sz) <= w and uv[1] + sy + sz <= h, (
                f"{path.name}: bone {bone} uv {uv} size {csize} leaves the {w}x{h} atlas")


def gen_skin(god):
    """Boss skin: authored procedural art from god_skins.py (no DEV stamp)."""
    return god_skins.paint_skin(god)


def face_rect(cubes, bone_name, face_name):
    """Face rectangle for a bone's first cube, or None when the rig omits that bone."""
    for bone, uv, csize in cubes:
        if bone == bone_name:
            for fname, fx, fy, fw, fh in cube_faces(uv, csize):
                if fname == face_name:
                    return fx, fy, fw, fh
    return None


def gen_glow(god):
    """Emissive mask rendered by GeckoLib's AutoGlowingGeoLayer (eyes, runes, trim)."""
    return god_skins.paint_glow(god)


def outline(img, color):
    """Add a 1px outline of `color` around every opaque pixel."""
    w, h = img.size
    px = img.load()
    solid = {(x, y) for y in range(h) for x in range(w) if px[x, y][3] > 0}
    for (x, y) in solid:
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            nx, ny = x + dx, y + dy
            if 0 <= nx < w and 0 <= ny < h and (nx, ny) not in solid:
                px[nx, ny] = color


def dev_stamp(img, accent, shade):
    """3x3 checker in the bottom-right corner: the machine detectable DEV mark."""
    px = img.load()
    w, h = img.size
    for j in range(3):
        for i in range(3):
            px[w - 3 + i, h - 3 + j] = accent if (i + j) % 2 == 0 else shade


def gen_item(item):
    """Finished art where tools/finished_art.py has it; stamped development art otherwise
    (the weapons, whose reviewed originals write_png never overwrites)."""
    if item in finished_art.ICONS:
        return finished_art.icon(item)
    god, shape = ITEM_OWNER[item]
    base, shade, accent = palette(god)
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    draw_ascii(img.load(), 16, 16, ITEM_ART[shape], 0, 0,
               {"B": base, "S": shade, "A": accent})
    outline(img, scale(base, 0.30))
    dev_stamp(img, accent, shade)
    return img


def gen_block(name):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    god = {"construct_anchor": "aurex", "soul_candle": "mortyss",
           "lifewood_roots": "viren", "healing_bloom": "viren"}[name]
    base, shade, accent = palette(god)
    px = img.load()
    rng = random.Random(f"block:{name}")

    if name == "construct_anchor":
        for y in range(16):          # stone-like: dark, jittered aurex base
            for x in range(16):
                px[x, y] = scale(base, rng.uniform(0.40, 0.62))
        draw_ascii(px, 16, 16, BLOCK_ART[name], 0, 0, {"A": accent})
    elif name == "soul_candle":
        for y in range(16):          # candle standing on a dark base
            for x in range(16):
                px[x, y] = scale(shade, rng.uniform(0.25, 0.42))
        draw_ascii(px, 16, 16, BLOCK_ART[name], 0, 0,
                   {"B": base, "S": shade, "A": accent})
    elif name == "lifewood_roots":
        for strand in range(5):      # tangled roots, transparent between strands
            x = rng.randrange(16)
            col = base if strand % 2 == 0 else shade
            for y in range(16):
                put(px, 16, 16, x, y, col)
                put(px, 16, 16, x + 1, y, scale(col, 0.75))
                x = max(0, min(15, x + rng.choice((-1, 0, 0, 1))))
        for _ in range(10):
            put(px, 16, 16, rng.randrange(16), rng.randrange(16), accent)
    else:                            # healing_bloom: accent petals, viren stem
        draw_ascii(px, 16, 16, BLOCK_ART[name], 0, 0,
                   {"B": scale(accent, 1.25), "S": shade, "A": accent})
    dev_stamp(img, accent, shade)
    return img


def gen_glyph_particle(god):
    """A neutral mask of the god's glyph; the client tints it with the god's VFX shade."""
    return finished_art.glyph_particle(GLYPHS[god])


def gen_divine_aura(size):
    """Soft neutral mote, tinted by the client (cloud motes per domain, the legacy aura arcane)."""
    return finished_art.aura_mote(size)


def gen_divine_rune(size):
    """Small hard-edged rune, deliberately unlike the aura blob."""
    _, _, accent = palette("default")
    art = [
        "..AAAA..",
        ".A....A.",
        "A.AAAA.A",
        "A.A..A.A",
        "A.A..A.A",
        "A.AAAA.A",
        ".A....A.",
        "..AAAA..",
    ]
    img = Image.new("RGBA", size, (0, 0, 0, 0))
    draw_ascii(img.load(), size[0], size[1], art, 0, 0, {"A": accent})
    return img


# ------------------------- monument deity carvings --------------------------

MONUMENT_DEITIES = ["none", "aurex", "chronyx", "khelr", "meridian", "mortyss",
                    "nyxara", "umbriel", "viren", "other"]


def gen_monument_front(deity):
    """Pillar face of the monument: the reviewed stone with a recessed panel and, for a
    known god, its glyph set in like enamel in a carved groove, lit as the wheel is.
    'other' (datapack gods) carries the shared divine rune; 'none' is an uncarved panel."""
    base = Image.open(TEX / "block" / "monument.png").convert("RGBA").copy()
    w, h = base.size
    k = w // 16
    px = base.load()
    # Recessed panel over the pillar's visible front (uv 3..13 x 3..12).
    x0, y0, x1, y1 = 4 * k, 4 * k, 12 * k, 11 * k
    for y in range(y0, y1):
        for x in range(x0, x1):
            r, g, b, a = px[x, y]
            edge = x in (x0, x1 - 1) or y in (y0, y1 - 1)
            f = 0.55 if edge else 0.72
            px[x, y] = (int(r * f), int(g * f), int(b * f), a)
    mark = monument_mark(deity)
    if mark is None:
        return base
    glyph, color = mark
    return finished_art.inlay(base, glyph, color, max(1, (6 * k) // len(glyph)))


def monument_mark(deity):
    """The glyph and colour a monument front carries: a god's own, the shared divine rune
    for 'other' (datapack gods), or None for the uncarved 'none' panel."""
    if deity == "none":
        return None
    if deity == "other":
        neutral = to_rgba(DOMAIN_RGB["neutral"])
        return finished_art.DIVINE_RUNE_ART, (min(255, neutral[0] + 70), min(255, neutral[1] + 70),
                                              min(255, neutral[2] + 80))
    return GLYPHS[deity], to_rgba(DOMAIN_RGB[GOD_DOMAIN[deity]])[:3]


# --------------------------------- manifest ---------------------------------

def gen_challenge_token():
    """Layer 0: a gold medallion. Layer 1: a white glyph the client tints in the god's colour."""
    medallion = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    glyph = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    mp = medallion.load()
    gp = glyph.load()
    gold, deep, light = (212, 167, 44, 255), (124, 92, 18, 255), (246, 224, 140, 255)
    for y in range(16):
        for x in range(16):
            d = ((x - 7.5) ** 2 + (y - 7.5) ** 2) ** 0.5
            if d <= 6.6:
                mp[x, y] = deep if d > 5.5 else (light if (x + y) < 11 and d > 3.5 else gold)
    for x, y in ((7, 3), (8, 3), (6, 4), (9, 4), (5, 5), (10, 5), (4, 6), (11, 6), (4, 7), (11, 7), (4, 8),
                 (11, 8), (5, 9), (10, 9), (6, 10), (9, 10), (7, 11), (8, 11), (7, 6), (8, 6), (7, 7), (8, 7),
                 (7, 8), (8, 8)):
        gp[x, y] = (240, 240, 240, 255)
    for x, y in ((7, 9), (8, 9), (6, 7), (9, 7)):
        gp[x, y] = (176, 176, 176, 255)
    return medallion, glyph


def gen_divine_codex():
    """The Divine Codex: an oxblood book with a gold spine, clasp and rune, readable at 16x16."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    leather, dark, edge = (122, 30, 36, 255), (76, 16, 22, 255), (236, 226, 196, 255)
    gold, deep_gold = (226, 182, 58, 255), (150, 110, 26, 255)
    for y in range(2, 15):
        for x in range(3, 14):
            px[x, y] = leather
    for y in range(2, 15):
        px[3, y] = gold
        px[4, y] = deep_gold
        px[13, y] = dark
    for x in range(5, 13):
        px[x, 14] = edge
        px[x, 2] = dark
    for y in range(7, 10):
        px[12, y] = gold
        px[13, y] = deep_gold
    for x, y in ((8, 5), (8, 6), (7, 7), (9, 7), (8, 8), (8, 9), (7, 10), (9, 10), (8, 11)):
        px[x, y] = gold
    return img


def gen_codex_gui():
    """The Divine Codex book, a 256x256 atlas the screen nine-slices to any size.

    (0,0) 32x32 oxblood leather cover with a gold rule, sliced at 8; (32,0) 32x32
    parchment page with an aged edge, sliced at 6; (0..79,32) five 16x16 footer
    icons - previous, next, back, home, search - with their lit forms a row
    below; (96..127,32) four 8x8 illustration controls - previous, next, pause,
    play - lit at (96..127,40); (0,64) an 18x18 slot, (18,64) a 26x26 result
    slot and (44,64) the 22x15 crafting arrow, all inked to sit on parchment.
    """
    img = Image.new("RGBA", (256, 256), (0, 0, 0, 0))
    px = img.load()
    rng = random.Random("codex-gui")

    leather, dark, gold = (122, 30, 36), (70, 14, 20), (214, 172, 56)
    for y in range(32):
        for x in range(32):
            edge = min(x, y, 31 - x, 31 - y)
            grain = rng.randint(-7, 7)
            if edge <= 1:
                base = dark
            elif edge == 2:
                base = tuple(int(c * 0.82) for c in leather)
            else:
                base = leather
            color = tuple(max(0, min(255, c + grain)) for c in base)
            if edge == 4:
                color = tuple(max(0, min(255, c + rng.randint(-10, 6))) for c in gold)
            px[x, y] = color + (255,)
    for cx, cy in ((5, 5), (26, 5), (5, 26), (26, 26)):
        px[cx, cy] = (246, 214, 110, 255)

    paper, aged, rim = (241, 230, 199), (214, 196, 156), (168, 142, 100)
    for y in range(32):
        for x in range(32):
            edge = min(x, y, 31 - x, 31 - y)
            if edge == 0:
                base = rim
            else:
                t = max(0.0, 1.0 - (edge - 1) / 5.0)
                base = tuple(int(p + (a - p) * t * 0.85) for p, a in zip(paper, aged))
            n = rng.randint(-4, 4)
            px[32 + x, y] = tuple(max(0, min(255, c + n)) for c in base) + (255,)

    ink, lit, glow = (96, 70, 42, 255), (150, 36, 28, 255), (226, 196, 140, 150)
    icons = {
        0: ["......#.........", ".....##.........", "....###.........", "...##########...",
            "..###########...", "...##########...", "....###.........", ".....##.........",
            "......#........."],
        1: [".........#......", ".........##.....", ".........###....", "...##########...",
            "...###########..", "...##########...", ".........###....", ".........##.....",
            ".........#......"],
        2: ["....#...........", "...##...........", "..##########....", ".###########....",
            "..##########....", "...##.....##....", "....#.....##....", "..........##....",
            "...#########....", "...########....."],
        3: [".......##.......", "......####......", ".....######.....", "....########....",
            "...##########...", "....##....##....", "....##....##....", "....##.##.##....",
            "....##.##.##....", "....########...."],
        4: ["....#####.......", "...##...##......", "..##.....##.....", "..#.......#.....",
            "..#.......#.....", "..##.....##.....", "...##...###.....", "....#####.##....",
            "...........##...", "............##.."],
    }
    for index, rows in icons.items():
        top = 3 if len(rows) <= 9 else 3
        for variant, color in ((0, ink), (1, lit)):
            ox, oy = index * 16, 32 + variant * 16
            if variant == 1:
                for y in range(16):
                    for x in range(16):
                        if (x - 7.5) ** 2 + (y - 7.5) ** 2 <= 56:
                            px[ox + x, oy + y] = glow
            for y, row in enumerate(rows):
                for x, ch in enumerate(row):
                    if ch == "#":
                        px[ox + x, oy + top + y] = color

    # (96..127, 32) four 8x8 illustration controls - previous, next, pause, play -
    # each a distinct shape (bar left, bar right, two bars, plain triangle), lit a row below.
    controls = [
        [".#...#..", ".#..##..", ".#.###..", ".#####..", ".#.###..", ".#..##..", ".#...#..", "........"],
        ["..#...#.", "..##..#.", "..###.#.", "..#####.", "..###.#.", "..##..#.", "..#...#.", "........"],
        ["........", ".##..##.", ".##..##.", ".##..##.", ".##..##.", ".##..##.", ".##..##.", "........"],
        ["..#.....", "..##....", "..###...", "..####..", "..###...", "..##....", "..#.....", "........"],
    ]
    for index, rows in enumerate(controls):
        for variant, color in ((0, ink), (1, lit)):
            ox, oy = 96 + index * 8, 32 + variant * 8
            for y, row in enumerate(rows):
                for x, ch in enumerate(row):
                    if ch == "#":
                        px[ox + x, oy + y] = color

    def inset(ox, oy, size, border):
        for y in range(size):
            for x in range(size):
                if x < border or y < border:
                    color = (122, 98, 64, 255)
                elif x >= size - border or y >= size - border:
                    color = (250, 243, 222, 255)
                else:
                    color = (224, 208, 172, 255)
                px[ox + x, oy + y] = color

    inset(0, 64, 18, 1)
    inset(18, 64, 26, 2)
    arrow = ["..........#..........", "..........##.........", "..........###........",
             "..........####.......", "###################..", "####################.",
             "###################..", "..........####.......", "..........###........",
             "..........##.........", "..........#.........."]
    for y, row in enumerate(arrow):
        for x, ch in enumerate(row):
            if ch == "#":
                px[44 + x, 64 + 2 + y] = (110, 84, 52, 255)
    return img


def sha1(path):
    return hashlib.sha1(path.read_bytes()).hexdigest()


def rel(path):
    return path.relative_to(TEX).as_posix()


def write_png(img, path, written):
    # Production replacements are maintained by ImageGen and their import manifest.
    # Never silently stamp development art over reviewed original sprites.
    provenance = TEX / "asset_provenance.json"
    if provenance.exists():
        authored = json.loads(provenance.read_text(encoding="utf-8"))["assets"]
        if rel(path) in authored:
            if not path.exists():
                raise FileNotFoundError(f"Missing original artwork: {path}; run tools/import_weapon_art.ps1")
            written.append(path)
            return
    path.parent.mkdir(parents=True, exist_ok=True)
    img.save(path, format="PNG", optimize=False)
    written.append(path)


# Procedural art added in 0.3.0. Classified honestly in asset_provenance.json as
# generated, never as reviewed original artwork.
PROCEDURAL_030_STATUS = "procedural-0.3.0"
# Finished art painted from data in tools/finished_art.py (no development stamp): still
# generated, not reviewed ImageGen originals, and classified as exactly that.
FINISHED_STATUS = "finished-procedural"
# Pixel-derived from reviewed ImageGen originals by tools/finished_art.py: not originals themselves.
DERIVED_STATUS = "derived-procedural"
PATRON_MARKS = ["aurex", "chronyx", "khelr", "meridian", "mortyss", "nyxara", "umbriel", "viren", "other"]


def classify_procedural(paths):
    """Record generated 0.3.0 textures under remaining_assets so the provenance
    inventory keeps covering every packaged texture."""
    provenance = TEX / "asset_provenance.json"
    if not provenance.exists():
        return
    data = json.loads(provenance.read_text(encoding="utf-8"))
    remaining = data.setdefault("remaining_assets", {})
    changed = False
    for path in paths:
        key = rel(path)
        if key in data.get("assets", {}) or key in remaining:
            continue
        remaining[key] = {"status": PROCEDURAL_030_STATUS, "refined_in_this_pass": False}
        changed = True
    if changed:
        data["remaining_assets"] = dict(sorted(remaining.items()))
        provenance.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")


def classify_finished(paths, status=FINISHED_STATUS):
    """Records finished procedural art under remaining_assets with its own status, replacing
    the placeholder or 0.3.0 status it had; reviewed originals are never touched."""
    provenance = TEX / "asset_provenance.json"
    if not provenance.exists():
        return
    data = json.loads(provenance.read_text(encoding="utf-8"))
    remaining = data.setdefault("remaining_assets", {})
    changed = False
    for path in paths:
        key = rel(path)
        if key in data.get("assets", {}):
            continue
        entry = {"status": status, "refined_in_this_pass": False}
        if remaining.get(key) != entry:
            remaining[key] = entry
            changed = True
    if changed:
        data["remaining_assets"] = dict(sorted(remaining.items()))
        provenance.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")


def generate():
    validate_art()
    validate_geo_uvs()
    written = []

    for god in GOD_DOMAIN:
        write_png(gen_skin(god), TEX / "entity" / f"boss_{god}.png", written)
    for god in GOD_DOMAIN:
        write_png(gen_glow(god), TEX / "entity" / f"boss_{god}_glowing.png", written)
    finished = []
    for item in ITEM_OWNER:
        target = finished if item in finished_art.ICONS else written
        write_png(gen_item(item), TEX / "item" / f"{item}.png", target)
    for blank in ("rune_blank", "deity_sigil_blank"):
        write_png(finished_art.icon(blank), TEX / "item" / f"{blank}.png", finished)
    for mark in PATRON_MARKS:
        glyph = finished_art.DIVINE_RUNE_ART if mark == "other" else GLYPHS[mark]
        write_png(finished_art.patron_overlay(glyph), TEX / "item" / "patron" / f"{mark}.png", finished)
    for block in ("construct_anchor", "soul_candle", "lifewood_roots", "healing_bloom"):
        write_png(gen_block(block), TEX / "block" / f"{block}.png", written)
    for deity in MONUMENT_DEITIES:
        write_png(gen_monument_front(deity), TEX / "block" / f"monument_front_{deity}.png", finished)
    _, glyph = gen_challenge_token()
    tokens = []
    write_png(finished_art.icon("challenge_token"), TEX / "item" / "challenge_token.png", finished)
    write_png(glyph, TEX / "item" / "challenge_token_glyph.png", tokens)
    written.extend(tokens)
    classify_procedural(tokens)
    codex = []
    write_png(gen_divine_codex(), TEX / "item" / "divine_codex.png", codex)
    write_png(gen_codex_gui(), TEX / "gui" / "codex.png", codex)
    written.extend(codex)
    classify_procedural(codex)
    write_png(finished_art.death_mark(), TEX / "mob_effect" / "death_mark.png", finished)
    for god in GOD_DOMAIN:
        if god == "default":
            continue
        write_png(gen_glyph_particle(god), TEX / "particle" / f"glyph_{god}.png", finished)

    aura_path = TEX / "particle" / "divine_aura.png"
    rune_path = TEX / "particle" / "divine_rune.png"
    aura_size = Image.open(aura_path).size if aura_path.exists() else (8, 8)
    rune_size = Image.open(rune_path).size if rune_path.exists() else (8, 8)
    write_png(gen_divine_aura(aura_size), aura_path, finished)
    write_png(gen_divine_rune(rune_size), rune_path, written)
    written.extend(finished)
    classify_finished(finished)
    # Use states derived by pixel from the reviewed Lifewood sprites (after their touch-ups).
    derived = []
    for name, img in finished_art.lifewood_frames(TEX / "item").items():
        write_png(img, TEX / "item" / f"{name}.png", derived)
    written.extend(derived)
    classify_finished(derived, DERIVED_STATUS)

    provenance = TEX / "asset_provenance.json"
    if provenance.exists():
        for asset in json.loads(provenance.read_text(encoding="utf-8"))["assets"]:
            path = TEX / asset
            if not path.exists():
                raise FileNotFoundError(f"Missing original artwork: {path}")
            if path not in written:
                written.append(path)
    pack_files = {}
    PACK_TEX.mkdir(parents=True, exist_ok=True)
    for name, img in finished_art.classic_density({d: monument_mark(d) for d in MONUMENT_DEITIES}).items():
        path = PACK_TEX / f"{name}.png"
        img.save(path, format="PNG", optimize=False)
        pack_files[path.relative_to(PACK).as_posix()] = sha1(path)
    PACK_MANIFEST.write_text(json.dumps({
        "generator": "tools/gen_dev_art.py (art in tools/finished_art.py)",
        "provenance": "Finished procedural pixel art authored at 16x16 for this optional pack; not a downscale. "
                      "The 64x64 originals in the mod's own textures are unchanged and remain the default.",
        "files": dict(sorted(pack_files.items())),
    }, indent=2) + "\n", encoding="utf-8")

    manifest = {
        "generator": "gen_dev_art.py + import_weapon_art.ps1 (see asset_provenance.json)",
        "version": 2,
        "files": {rel(p): sha1(p) for p in sorted(written, key=rel)},
    }
    MANIFEST.write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")
    print(f"wrote {len(written)} textures + {rel(MANIFEST)}")
    return 0


def check():
    validate_geo_uvs()
    if not MANIFEST.exists():
        print(f"missing manifest: {MANIFEST}", file=sys.stderr)
        return 1
    manifest = json.loads(MANIFEST.read_text(encoding="utf-8"))
    bad = []
    for relpath, want in manifest["files"].items():
        path = TEX / relpath
        if not path.exists():
            bad.append(f"missing: {relpath}")
        elif sha1(path) != want:
            bad.append(f"hash differs: {relpath}")
    pack = json.loads(PACK_MANIFEST.read_text(encoding="utf-8"))["files"] if PACK_MANIFEST.exists() else {}
    if not pack:
        bad.append(f"missing pack manifest: {PACK_MANIFEST}")
    for relpath, want in pack.items():
        path = PACK / relpath
        if not path.exists():
            bad.append(f"missing: {relpath} (classic pack)")
        elif sha1(path) != want:
            bad.append(f"hash differs: {relpath} (classic pack)")
    if bad:
        for line in bad:
            print(line, file=sys.stderr)
        return 1
    print(f"ok: {len(manifest['files'])} files match the manifest, {len(pack)} in the classic-density pack")
    return 0


def main():
    ap = argparse.ArgumentParser(description="Generate deterministic Runic Gods development art.")
    ap.add_argument("--check", action="store_true", help="verify manifest hashes instead of writing")
    args = ap.parse_args()
    return check() if args.check else generate()


if __name__ == "__main__":
    sys.exit(main())
