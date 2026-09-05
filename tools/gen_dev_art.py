#!/usr/bin/env python3
"""Deterministic development art generator for Runic Gods.

Every texture written here is placeholder DEV art: flat palettes derived from the
domain colours in util/DomainColors.java, simple silhouettes, and a machine
detectable DEV mark. Real art will replace it later; until then this keeps every
god visually distinct and keeps no two textures byte-identical.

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

# 18x18 status effect icons. 'A' = accent, 'B' = base, 'S' = shade.
EFFECT_ART = {
    "death_mark": [
        "..................",
        "..................",
        ".....BBBBBBBB.....",
        "....BBBBBBBBBB....",
        "...BBBBBBBBBBBB...",
        "...BBSSBBBBSSBB...",
        "...BBSSBBBBSSBB...",
        "...BBBBBBBBBBBB...",
        "...BBBBBSSBBBBB...",
        "...BBBBBSSBBBBB...",
        "....BBBBBBBBBB....",
        ".....BSBSBSBS.....",
        ".....BBBBBBBB.....",
        "......AA..AA......",
        ".....AAAAAAAA.....",
        "......A.AA.A......",
        "..................",
        "..................",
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
GEO = REPO / "src" / "main" / "resources" / "assets" / "runic_gods" / "geo" / "god_boss.geo.json"
MANIFEST = TEX / "dev_art_manifest.json"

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
    for name, art in EFFECT_ART.items():
        assert len(art) == 18, f"{name}: {len(art)} rows"
        for j, row in enumerate(art):
            assert len(row) == 18, f"{name} row {j}: {len(row)} cols"
    for name, art in GLYPHS.items():
        assert len(art) == 8 and all(len(r) == 8 for r in art), f"glyph {name} not 8x8"


# ------------------------------- boss skins ---------------------------------

def load_cubes():
    data = json.loads(GEO.read_text(encoding="utf-8"))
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


def gen_skin(god, size, cubes):
    w, h = size
    base, shade, accent = palette(god)
    img = Image.new("RGBA", size, (0, 0, 0, 0))
    px = img.load()
    mask = [[False] * w for _ in range(h)]
    rng = random.Random(f"skin:{god}")

    for bone, uv, csize in cubes:
        bands = []
        if bone in BONE_BANDED:
            span = max(2, csize[1] - 1)
            bands = sorted(rng.sample(range(1, span), min(2, span - 1)))
        elif bone not in BONE_ACCENT_BLOCK:
            bands = [1 + rng.randrange(2)]
        for fname, fx, fy, fw, fh in cube_faces(uv, csize):
            fill = shade if fname in ("bottom", "south") else base
            for j in range(fh):
                for i in range(fw):
                    put(px, w, h, fx + i, fy + j, fill)
                    if 0 <= fy + j < h and 0 <= fx + i < w:
                        mask[fy + j][fx + i] = True
            if fname in ("top", "bottom"):
                continue
            if bone in BONE_ACCENT_BLOCK:
                # a solid accent block on the upper part of the head-group cubes
                if bone in ("crown", "horns"):
                    rows = range(fh)
                elif fname == "north":
                    rows = range(min(3, fh))
                else:
                    rows = range(min(1, fh))
                for j in rows:
                    for i in range(fw):
                        put(px, w, h, fx + i, fy + j, accent)
            else:
                for j in bands:
                    if j < fh:
                        for i in range(fw):
                            put(px, w, h, fx + i, fy + j, accent)

    # "DEV" in the largest region no cube UV claims. The free space on this rig
    # is a tall 8px-wide column, so the label wraps to as many lines as fit.
    lx, ly, lw, lh = largest_free_rect(mask, w, h)
    per_line = max(1, (lw + 1) // 4)
    lines = [DEV_LABEL[i:i + per_line] for i in range(0, len(DEV_LABEL), per_line)]
    th = len(lines) * 6 - 1
    if th <= lh and lw >= 3:
        oy = ly + (lh - th) // 2
        for line_no, line in enumerate(lines):
            tw = len(line) * 4 - 1
            ox = lx + (lw - tw) // 2
            for k, ch in enumerate(line):
                for j, row in enumerate(FONT_3X5[ch]):
                    for i, bit in enumerate(row):
                        if bit == "1":
                            put(px, w, h, ox + k * 4 + i, oy + line_no * 6 + j, DEV_LABEL_COLOR)
    else:
        print(f"warning: no room for DEV label on boss_{god}.png", file=sys.stderr)
    return img


def face_rect(cubes, bone_name, face_name):
    for bone, uv, csize in cubes:
        if bone == bone_name:
            for fname, fx, fy, fw, fh in cube_faces(uv, csize):
                if fname == face_name:
                    return fx, fy, fw, fh
    raise SystemExit(f"no {bone_name} bone in geo")


def gen_glow(god, size, cubes):
    w, h = size
    _, _, accent = palette(god)
    img = Image.new("RGBA", size, (0, 0, 0, 0))
    px = img.load()

    hx, hy, hw, hh = face_rect(cubes, "head", "north")
    ox = hx + (hw - 8) // 2
    oy = hy + (hh - 8) // 2
    draw_ascii(px, w, h, GLYPHS[god], ox, oy, {"A": accent})

    # thin emissive line down the torso front
    bx, by, bw, bh = face_rect(cubes, "body", "north")
    cx = bx + bw // 2
    for j in range(1, bh - 1):
        put(px, w, h, cx, by + j, accent)
    return img


# ---------------------------- items / blocks / fx ---------------------------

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


def gen_mob_effect(name, god):
    """18x18 HUD icon in the owning god's palette, on a transparent field."""
    base, shade, accent = palette(god)
    img = Image.new("RGBA", (18, 18), (0, 0, 0, 0))
    draw_ascii(img.load(), 18, 18, EFFECT_ART[name], 0, 0,
               {"B": base, "S": shade, "A": accent})
    outline(img, scale(base, 0.30))
    dev_stamp(img, accent, shade)
    return img


def gen_glyph_particle(god):
    _, _, accent = palette(god)
    img = Image.new("RGBA", (8, 8), (0, 0, 0, 0))
    draw_ascii(img.load(), 8, 8, GLYPHS[god], 0, 0, {"A": accent})
    return img


def gen_divine_aura(size):
    """Soft radial blob."""
    tint = to_rgba(DOMAIN_RGB["arcana"])
    w, h = size
    img = Image.new("RGBA", size, (0, 0, 0, 0))
    px = img.load()
    cx, cy = (w - 1) / 2, (h - 1) / 2
    rmax = min(cx, cy) + 0.5
    for y in range(h):
        for x in range(w):
            d = ((x - cx) ** 2 + (y - cy) ** 2) ** 0.5
            t = max(0.0, 1.0 - d / rmax)
            if t > 0:
                px[x, y] = (tint[0], tint[1], tint[2], int(round(255 * t * t)))
    return img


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


# --------------------------------- manifest ---------------------------------

def sha1(path):
    return hashlib.sha1(path.read_bytes()).hexdigest()


def rel(path):
    return path.relative_to(TEX).as_posix()


def write_png(img, path, written):
    path.parent.mkdir(parents=True, exist_ok=True)
    img.save(path, format="PNG", optimize=False)
    written.append(path)


def generate():
    validate_art()
    size, cubes = load_cubes()
    written = []

    for god in GOD_DOMAIN:
        write_png(gen_skin(god, size, cubes), TEX / "entity" / f"boss_{god}.png", written)
    for god in GOD_DOMAIN:
        write_png(gen_glow(god, size, cubes), TEX / "entity" / f"boss_{god}_glowing.png", written)
    for item in ITEM_OWNER:
        write_png(gen_item(item), TEX / "item" / f"{item}.png", written)
    for block in ("construct_anchor", "soul_candle", "lifewood_roots", "healing_bloom"):
        write_png(gen_block(block), TEX / "block" / f"{block}.png", written)
    write_png(gen_mob_effect("death_mark", "mortyss"),
              TEX / "mob_effect" / "death_mark.png", written)
    for god in GOD_DOMAIN:
        if god == "default":
            continue
        write_png(gen_glyph_particle(god), TEX / "particle" / f"glyph_{god}.png", written)

    aura_path = TEX / "particle" / "divine_aura.png"
    rune_path = TEX / "particle" / "divine_rune.png"
    aura_size = Image.open(aura_path).size if aura_path.exists() else (8, 8)
    rune_size = Image.open(rune_path).size if rune_path.exists() else (8, 8)
    write_png(gen_divine_aura(aura_size), aura_path, written)
    write_png(gen_divine_rune(rune_size), rune_path, written)

    manifest = {
        "generator": "gen_dev_art.py",
        "version": 1,
        "files": {rel(p): sha1(p) for p in sorted(written, key=rel)},
    }
    MANIFEST.write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")
    print(f"wrote {len(written)} textures + {rel(MANIFEST)}")
    return 0


def check():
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
    if bad:
        for line in bad:
            print(line, file=sys.stderr)
        return 1
    print(f"ok: {len(manifest['files'])} files match the manifest")
    return 0


def main():
    ap = argparse.ArgumentParser(description="Generate deterministic Runic Gods development art.")
    ap.add_argument("--check", action="store_true", help="verify manifest hashes instead of writing")
    args = ap.parse_args()
    return check() if args.check else generate()


if __name__ == "__main__":
    sys.exit(main())
