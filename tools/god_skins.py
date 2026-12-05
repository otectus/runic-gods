#!/usr/bin/env python3
"""Procedural boss skins for the Runic Gods pantheon.

Paints the 64x64 GeckoLib skin (`boss_<god>.png`) and its emissive mask
(`boss_<god>_glowing.png`) for every god from a per-god costume spec, reading the
cube UV layout from that god's rig (`geo/<god>.geo.json`, falling back to the shared
`god_boss.geo.json`).  The style follows classical-deity player skins: a real face
with eyes, brows and mouth, hair or a hood on the hat layer, draped robes with
folds, sashes and patterned trim, and per-domain accessories (crown, horns, wings,
cloak, tail, orbs).  Output is deterministic; gen_dev_art.py calls `paint_skin` /
`paint_glow` and records the hashes in its manifest.

Standalone preview for art review (front and back orthographic views per god):

    python tools/god_skins.py --preview out.png
"""

from __future__ import annotations

import argparse
import json
import math
import random
import sys
from pathlib import Path

from PIL import Image, ImageDraw

REPO = Path(__file__).resolve().parent.parent
GEO_DIR = REPO / "src" / "main" / "resources" / "assets" / "runic_gods" / "geo"
SHARED_GEO = GEO_DIR / "god_boss.geo.json"

# Minecraft applies its own per-face directional shading in-game, so the sheet stays
# flat; only the underside gets a whisper of shadow so upturned faces read as such.
FACE_LIGHT = {"top": 1.0, "north": 1.0, "east": 1.0, "west": 1.0, "south": 1.0, "bottom": 0.9}
# What the game does to each face (vanilla block/entity shading); used by --render3d only.
GAME_LIGHT = {"top": 1.0, "north": 0.8, "south": 0.8, "east": 0.6, "west": 0.6, "bottom": 0.5}

OVERLAY_BONES = {"hat", "jacket", "left_sleeve", "right_sleeve", "left_pants", "right_pants"}
ACCESSORY_BONES = {"crown", "horns", "wings", "cloak", "tail", "orb_left", "orb_right"}

# ------------------------------------------------------------------ colours


def hx(s, a=255):
    s = s.lstrip("#")
    return (int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16), a)


def mul(c, f):
    return (min(255, int(c[0] * f)), min(255, int(c[1] * f)), min(255, int(c[2] * f)), c[3])


def mix(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(4))


CLEAR = (0, 0, 0, 0)

# ------------------------------------------------------------------ specs
#
# Every god is one dict.  Keys are read by the painters below; missing keys fall
# back to the neutral default so a partial spec still paints a complete figure.

SPECS = {
    "default": dict(
        skin="#9a9a9e", skin_dark="#74747a", eye="#cfcfd4", eye_white="#e6e6ea",
        hair="#55555a", hair_dark="#3a3a3f", hair_style="hood", beard=False,
        cloth="#6c6c72", cloth_dark="#4c4c52", cloth_light="#8a8a90",
        trim="#b0b0b6", trim_dark="#84848a", sash="#5a5a60",
        toga=None, arms="sleeved", legs="robe", pants="skirt", jacket="none",
        motif="none", accessories=[], glow=["eyes"],
    ),
    "aurex": dict(  # Creation: bronze smith-god in cream and gold, block gauntlets
        skin="#b87a4b", skin_dark="#8f5a33", eye="#ffcc33", eye_white="#fff2cc",
        hair="#4a2a12", hair_dark="#2e1809", hair_style="short", beard=True,
        cloth="#f1e3c4", cloth_dark="#cbb48c", cloth_light="#fff7e6",
        trim="#e0a63c", trim_dark="#a8721c", sash="#b5541c",
        metal="#c98a3a", metal_light="#ffd27a", metal_dark="#7f5218",
        toga="right", arms="plated", legs="robe", pants="skirt", jacket="toga",
        hat="wreath", wreath="#e0a63c", wreath_dark="#a8721c",
        motif="squares", accessories=["crown"], glow=["eyes", "gauntlets", "hem"],
        crown="#e0a63c", crown_light="#ffe08a", gem="#ff8c1a",
    ),
    "chronyx": dict(  # Time: silver hooded keeper in midnight blue with star field
        skin="#cfd8e6", skin_dark="#a7b3c6", eye="#4fe3ff", eye_white="#e8fbff",
        hair="#f2f6ff", hair_dark="#c4cee0", hair_style="long", beard=False,
        cloth="#2b3b66", cloth_dark="#1c2746", cloth_light="#3f5490",
        trim="#c9d3e0", trim_dark="#8a97ad", sash="#3d5aa0",
        toga=None, arms="sleeved", legs="robe", pants="skirt", jacket="mantle",
        hat="hood", hood="#1c2746", hood_light="#2b3b66",
        motif="stars", accessories=["cloak"], glow=["eyes", "chest", "stars"],
        cloak="#1c2746", cloak_dark="#111a33", cloak_border="#c9d3e0", star="#e8f4ff",
    ),
    "khelr": dict(  # War: scarred warlord in iron cuirass and crimson cape
        skin="#a5794f", skin_dark="#7a5636", eye="#ff5a2a", eye_white="#ffe3d6",
        hair="#1a1416", hair_dark="#0c0a0b", hair_style="short", beard=True,
        cloth="#8a1c14", cloth_dark="#5c0f0a", cloth_light="#a8301f",
        trim="#b58a3a", trim_dark="#7a5a20", sash="#5c0f0a",
        metal="#6e6e74", metal_light="#9a9aa2", metal_dark="#45454b",
        toga=None, arms="plated", legs="greaves", pants="none", jacket="cuirass",
        hat="helmet", crest="#a8301f", warpaint="#8a1c14",
        motif="rivets", accessories=["cloak", "horns"], glow=["eyes", "cracks"],
        cloak="#7a150f", cloak_dark="#4a0c08", cloak_border="#b58a3a",
        horn="#6e6e74", horn_tip="#9a9aa2", horn_base="#45454b",
    ),
    "meridian": dict(  # Order: alabaster judge in white toga with blue meander
        skin="#f0dccb", skin_dark="#d1b8a3", eye="#2f6fe0", eye_white="#ffffff",
        hair="#e8d9a8", hair_dark="#c7b47c", hair_style="short", beard=False,
        cloth="#f8f8fb", cloth_dark="#d8dbe6", cloth_light="#ffffff",
        trim="#2d55b8", trim_dark="#1d3a80", sash="#2d55b8", trim2="#d4b25a",
        toga="left", arms="bare", legs="robe", pants="skirt", jacket="toga",
        hat="circlet", circlet="#d4b25a",
        motif="meander", accessories=["crown"], glow=["eyes", "meander", "gems"],
        crown="#f4ecd2", crown_light="#ffffff", gem="#2f6fe0",
    ),
    "mortyss": dict(  # Death: hollow-eyed reaper in void robes, bone horns, tattered cloak
        skin="#7f9a99", skin_dark="#566c6b", eye="#3fd0c0", eye_white="#0b1414",
        hair="#0e1213", hair_dark="#060809", hair_style="long", beard=False,
        cloth="#232c33", cloth_dark="#161c21", cloth_light="#334049",
        trim="#3aa8a2", trim_dark="#22706b", sash="#22706b",
        toga=None, arms="wrapped", legs="robe", pants="skirt", jacket="mantle",
        hat="hood", hood="#161c21", hood_light="#232c33",
        bandage="#c9c2ae", bandage_dark="#a89f88",
        motif="bones", accessories=["horns", "cloak"], glow=["eyes", "chest", "bones"],
        cloak="#1a2228", cloak_dark="#0f1417", cloak_border="#3aa8a2", tattered=True,
        horn="#e5e0cc", horn_tip="#fbf8ee", horn_base="#a19a83", bone="#d9d5c3",
    ),
    "nyxara": dict(  # Arcana: lilac star-witch, midnight hair, constellation robes, orbs
        skin="#c9a6e6", skin_dark="#9a76b8", eye="#d977ff", eye_white="#f6e9ff",
        hair="#2a1440", hair_dark="#170a26", hair_style="long", beard=False,
        cloth="#4a1d7a", cloth_dark="#32124f", cloth_light="#6a2fa8",
        trim="#d6c9ee", trim_dark="#9f8fc0", sash="#8b3fd6",
        toga="left", arms="bare", legs="robe", pants="skirt", jacket="toga",
        hat="hair", hair_stars=True,
        motif="constellation", accessories=["cloak"], glow=["eyes", "constellation", "orbs", "hairstars"],
        cloak="#3a1a6a", cloak_dark="#261046", cloak_border="#d6c9ee", star="#ffffff",
        orb="#9a4dff", orb_core="#ffffff",
    ),
    "umbriel": dict(  # Chaos: split harlequin, black against magenta, mismatched eyes
        skin="#d8d0dc", skin_dark="#aaa0b0", eye="#ff4fd8", eye2="#ffe14f", eye_white="#f4eef6",
        hair="#1e1824", hair_dark="#100c14", hair2="#e040c0", hair_style="wild", beard=False,
        cloth="#2a2130", cloth_dark="#1a141f", cloth_light="#3d3146", cloth2="#c22e9e", cloth2_dark="#8c1c72",
        trim="#ff7ae8", trim_dark="#b04aa0", sash="#e040c0",
        toga=None, arms="sleeved", legs="robe", pants="skirt", jacket="none",
        hat="hair", half_mask=True,
        motif="harlequin", accessories=["horns", "tail"], glow=["eye_left", "split"],
        horn="#141018", horn_tip="#ff4fd8", horn_base="#0a080c",
        tail="#141018", tail_tip="#ff4fd8",
    ),
    "viren": dict(  # Life: warm-skinned grove goddess, moss hair with blooms, leaf wings, root tail
        skin="#8b5a3c", skin_dark="#63402a", eye="#7fe060", eye_white="#f0ffe8",
        hair="#3f7a3a", hair_dark="#2a5427", hair_style="long", beard=False,
        cloth="#4e8a3e", cloth_dark="#35602a", cloth_light="#6aa855",
        trim="#c9a24a", trim_dark="#8c6e2a", sash="#6b4a2e",
        toga="right", arms="bracers", legs="bare", pants="skirt", jacket="toga",
        hat="hair", flowers=["#f0a0c0", "#ffe27a", "#ffffff"],
        bark="#6b4a2e", bark_dark="#3b2716",
        motif="vines", accessories=["wings", "tail"], glow=["eyes", "flowers", "vines"],
        leaf="#5cb85c", leaf_light="#a8e0a0", leaf_dark="#3d7d3d",
        tail="#5a3d24", tail_dark="#3b2716",
    ),
}


def spec_for(god):
    s = dict(SPECS["default"])
    s.update(SPECS.get(god, {}))
    return s


# ------------------------------------------------------------------ geometry


def load_geo(god):
    path = GEO_DIR / f"{god}.geo.json"
    if not path.exists():
        path = SHARED_GEO
    data = json.loads(path.read_text(encoding="utf-8"))
    geo = data["minecraft:geometry"][0]
    desc = geo["description"]
    size = (int(desc["texture_width"]), int(desc["texture_height"]))
    cubes = []
    for bone in geo["bones"]:
        for cube in bone.get("cubes", []):
            cubes.append(dict(
                bone=bone["name"],
                uv=[int(v) for v in cube["uv"]],
                size=[int(round(v)) for v in cube["size"]],
                origin=[float(v) for v in cube["origin"]],
                inflate=float(cube.get("inflate", 0)),
            ))
    return size, cubes


def cube_faces(uv, size):
    """Box-UV net: face name -> (x, y, w, h)."""
    u, v = uv
    sx, sy, sz = size
    return {
        "top": (u + sz, v, sx, sz),
        "bottom": (u + sz + sx, v, sx, sz),
        "east": (u, v + sz, sz, sy),
        "north": (u + sz, v + sz, sx, sy),
        "west": (u + sz + sx, v + sz, sz, sy),
        "south": (u + 2 * sz + sx, v + sz, sx, sy),
    }


# ------------------------------------------------------------------ sheet


class Sheet:
    def __init__(self, size):
        self.w, self.h = size
        self.img = Image.new("RGBA", size, CLEAR)
        self.px = self.img.load()

    def put(self, x, y, c):
        if 0 <= x < self.w and 0 <= y < self.h:
            self.px[x, y] = c

    def get(self, x, y):
        if 0 <= x < self.w and 0 <= y < self.h:
            return self.px[x, y]
        return CLEAR

    def fill(self, rect, c):
        x, y, w, h = rect
        for j in range(h):
            for i in range(w):
                self.put(x + i, y + j, c)

    def paint(self, rect, fn):
        """fn(i, j, w, h) -> colour or None (leave as is)."""
        x, y, w, h = rect
        for j in range(h):
            for i in range(w):
                c = fn(i, j, w, h)
                if c is not None:
                    self.put(x + i, y + j, c)

    def light(self, rect, factor):
        x, y, w, h = rect
        for j in range(h):
            for i in range(w):
                c = self.get(x + i, y + j)
                if c[3]:
                    self.put(x + i, y + j, mul(c, factor))


# ------------------------------------------------------------------ materials


def cloth(sh, rect, spec, rng, folds=True, key="cloth"):
    base = hx(spec[key])
    dark = hx(spec.get(key + "_dark", spec["cloth_dark"]))
    light = hx(spec.get(key + "_light", spec.get("cloak_border", spec["cloth_light"])))
    x, y, w, h = rect
    fold_cols = set()
    if folds and w >= 3:
        start = rng.randrange(1, 3)
        for i in range(start, w, 3):
            fold_cols.add(i)

    def fn(i, j, ww, hh):
        c = base
        if i in fold_cols:
            # folds drift one column over their length so they read as drapery
            drift = (j // max(3, hh // 3)) % 2
            c = dark if (i + drift) in fold_cols else base
        n = rng.random()
        if n < 0.10:
            c = mix(c, light, 0.35)
        elif n > 0.92:
            c = mix(c, dark, 0.35)
        if j == hh - 1:
            c = mix(c, dark, 0.4)
        return c

    sh.paint(rect, fn)


def skin(sh, rect, spec, rng):
    base, dark = hx(spec["skin"]), hx(spec["skin_dark"])

    def fn(i, j, w, h):
        c = base
        if rng.random() < 0.08:
            c = mix(c, dark, 0.3)
        if i == 0 or i == w - 1:
            c = mix(c, dark, 0.15)
        return c

    sh.paint(rect, fn)


def metal(sh, rect, spec, rng, rivets=False):
    base, light, dark = hx(spec["metal"]), hx(spec["metal_light"]), hx(spec["metal_dark"])

    def fn(i, j, w, h):
        c = base
        if i == 0 or j == 0:
            c = light
        elif i == w - 1 or j == h - 1:
            c = dark
        elif (i + j) % 5 == 0 and rng.random() < 0.5:
            c = mix(c, light, 0.25)
        if rivets and j % 4 == 2 and i % 3 == 1 and 0 < i < w - 1:
            c = light if (i + j) % 2 else dark
        return c

    sh.paint(rect, fn)


def bandage(sh, rect, spec, rng):
    a, b = hx(spec["bandage"]), hx(spec["bandage_dark"])

    def fn(i, j, w, h):
        band = (j + i // 2) % 4
        c = b if band == 3 else a
        if rng.random() < 0.08:
            c = mix(c, b, 0.5)
        return c

    sh.paint(rect, fn)


def trim_row(sh, rect, row, spec, pattern="solid"):
    x, y, w, h = rect
    if not 0 <= row < h:
        return
    t, td = hx(spec["trim"]), hx(spec["trim_dark"])
    t2 = hx(spec["trim2"]) if "trim2" in spec else td
    for i in range(w):
        if pattern == "solid":
            c = t
        elif pattern == "dots":
            c = t if i % 2 == 0 else td
        elif pattern == "meander":
            c = t if (i % 4) != 3 else t2
        elif pattern == "zigzag":
            c = t if (i + row) % 2 == 0 else td
        else:
            c = t
        sh.put(x + i, y + row, c)


def speckle(sh, rect, colour, density, rng, avoid_edge=True):
    x, y, w, h = rect
    for j in range(h):
        for i in range(w):
            if avoid_edge and (i == 0 or j == 0 or i == w - 1 or j == h - 1):
                continue
            if rng.random() < density:
                sh.put(x + i, y + j, colour)


# ------------------------------------------------------------------ head


def paint_head(sh, faces, spec, rng, glow=None):
    hair, hair_dark = hx(spec["hair"]), hx(spec["hair_dark"])
    style = spec["hair_style"]
    side_rows = {"short": 2, "long": 4, "wild": 3, "hood": 3}.get(style, 2)
    back_rows = {"short": 3, "long": 8, "wild": 4, "hood": 4}.get(style, 3)

    for name, rect in faces.items():
        skin(sh, rect, spec, rng)
    # hair caps
    sh.fill(faces["top"], hair)
    speckle(sh, faces["top"], hair_dark, 0.25, rng, avoid_edge=False)
    for name in ("east", "west"):
        x, y, w, h = faces[name]
        rows = side_rows
        for j in range(rows):
            for i in range(w):
                if style == "wild" and rng.random() < 0.3:
                    continue
                sh.put(x + i, y + j, hair_dark if (i + j) % 3 == 0 else hair)
    x, y, w, h = faces["south"]
    for j in range(back_rows):
        for i in range(w):
            if style == "wild" and j > 1 and rng.random() < 0.35:
                continue
            sh.put(x + i, y + j, hair_dark if (i * 2 + j) % 5 == 0 else hair)

    # face
    fx, fy, fw, fh = faces["north"]
    eye, white = hx(spec["eye"]), hx(spec["eye_white"])
    eye2 = hx(spec["eye2"]) if "eye2" in spec else eye
    skin_dark = hx(spec["skin_dark"])
    # fringe
    for i in range(fw):
        if style == "wild":
            depth = rng.choice([1, 1, 2, 3])
        elif style == "long":
            depth = 2 if i in (0, fw - 1) else 1
        elif style == "hood":
            depth = 0
        else:
            depth = 1
        for j in range(depth):
            sh.put(fx + i, fy + j, hair_dark if (i + j) % 3 == 1 else hair)
    if style == "long":  # hair frames the face
        for j in range(fh):
            sh.put(fx, fy + j, hair if j < 6 else hair_dark)
            sh.put(fx + fw - 1, fy + j, hair if j < 6 else hair_dark)
    # brows
    brow = hair_dark if style != "hood" else skin_dark
    for i in (1, 2, fw - 3, fw - 2):
        sh.put(fx + i, fy + 3, brow)
    # eyes: white outer, iris inner
    sh.put(fx + 1, fy + 4, white)
    sh.put(fx + 2, fy + 4, eye)
    sh.put(fx + fw - 3, fy + 4, eye2)
    sh.put(fx + fw - 2, fy + 4, white)
    if glow is not None:
        gl = spec.get("glow", [])
        if "eyes" in gl or "eye_left" in gl:
            glow.put(fx + 2, fy + 4, eye)
        if "eyes" in gl:
            glow.put(fx + fw - 3, fy + 4, eye2)
    # nose + mouth
    sh.put(fx + fw // 2 - 1, fy + 5, skin_dark)
    sh.put(fx + fw // 2, fy + 5, mix(hx(spec["skin"]), skin_dark, 0.5))
    lip = mix(skin_dark, hx("#8a3a4a"), 0.35) if not spec.get("beard") else skin_dark
    sh.put(fx + fw // 2 - 1, fy + 6, lip)
    sh.put(fx + fw // 2, fy + 6, lip)
    if spec.get("beard"):
        for j in (6, 7):
            for i in range(1, fw - 1):
                if j == 6 and i in (fw // 2 - 1, fw // 2):
                    continue
                sh.put(fx + i, fy + j, hair_dark if (i + j) % 2 else hair)
        sh.put(fx + 1, fy + 5, hair)
        sh.put(fx + fw - 2, fy + 5, hair)
    if spec.get("half_mask"):
        mask = hx(spec["cloth"])
        for j in range(fh):
            for i in range(fw // 2):
                if (i, j) in ((1, 4), (2, 4)):
                    continue
                if sh.get(fx + i, fy + j) in (hair, hair_dark):
                    continue
                sh.put(fx + i, fy + j, mask if (i + j) % 5 else mul(mask, 1.4))
    if "warpaint" in spec:
        wp = hx(spec["warpaint"])
        for i in (1, 2, fw - 3, fw - 2):
            sh.put(fx + i, fy + 5, wp)
        sh.put(fx + 0, fy + 2, wp)
        sh.put(fx + fw - 1, fy + 2, wp)
    if spec.get("hair_stars"):
        star = hx(spec.get("star", "#ffffff"))
        for name in ("top", "south", "east", "west"):
            x, y, w, h = faces[name]
            rows = h if name == "top" else (back_rows if name == "south" else side_rows)
            for _ in range(2 if name != "top" else 4):
                i, j = rng.randrange(w), rng.randrange(rows)
                sh.put(x + i, y + j, star)
                if glow is not None and "hairstars" in spec.get("glow", []):
                    glow.put(x + i, y + j, star)
    if spec.get("flowers"):
        cols = [hx(c) for c in spec["flowers"]]
        for name in ("top", "south", "east", "west"):
            x, y, w, h = faces[name]
            rows = h if name == "top" else (back_rows if name == "south" else side_rows)
            for _ in range(2):
                i, j = rng.randrange(w), rng.randrange(rows)
                c = rng.choice(cols)
                sh.put(x + i, y + j, c)
                if glow is not None and "flowers" in spec.get("glow", []):
                    glow.put(x + i, y + j, c)


def paint_hat(sh, faces, spec, rng, glow=None):
    style = spec.get("hat", "hair" if spec["hair_style"] != "hood" else "hood")
    hair, hair_dark = hx(spec["hair"]), hx(spec["hair_dark"])
    if style == "hair":
        sh.fill(faces["top"], hair)
        speckle(sh, faces["top"], hair_dark, 0.3, rng, avoid_edge=False)
        rows_side = {"long": 3, "wild": 4}.get(spec["hair_style"], 1)
        rows_back = {"long": 8, "wild": 5}.get(spec["hair_style"], 2)
        for name, rows in (("east", rows_side), ("west", rows_side), ("south", rows_back)):
            x, y, w, h = faces[name]
            for j in range(min(rows, h)):
                for i in range(w):
                    if spec["hair_style"] == "wild" and rng.random() < 0.35:
                        continue
                    if spec["hair_style"] == "long" and name == "south" and j > 4 and i in (0, w - 1):
                        continue
                    c = hair_dark if (i + 2 * j) % 4 == 0 else hair
                    if "hair2" in spec and i >= w // 2:
                        c = hx(spec["hair2"]) if (i + j) % 3 else mul(hx(spec["hair2"]), 0.8)
                    sh.put(x + i, y + j, c)
        x, y, w, h = faces["north"]
        for i in range(w):
            if spec["hair_style"] == "wild" and rng.random() < 0.4:
                continue
            c = hair if i % 3 else hair_dark
            if "hair2" in spec and i >= w // 2:
                c = hx(spec["hair2"])
            sh.put(x + i, y, c)
        if spec.get("hair_stars"):
            star = hx(spec.get("star", "#ffffff"))
            for name in ("top", "south"):
                x, y, w, h = faces[name]
                for _ in range(3):
                    i, j = rng.randrange(w), rng.randrange(min(h, 6))
                    if sh.get(x + i, y + j)[3]:
                        sh.put(x + i, y + j, star)
                        if glow is not None:
                            glow.put(x + i, y + j, star)
        if spec.get("flowers"):
            cols = [hx(c) for c in spec["flowers"]]
            x, y, w, h = faces["top"]
            for _ in range(3):
                i, j = rng.randrange(w), rng.randrange(h)
                c = rng.choice(cols)
                sh.put(x + i, y + j, c)
                if glow is not None:
                    glow.put(x + i, y + j, c)
    elif style == "hood":
        hood = hx(spec.get("hood", spec["cloth_dark"]))
        hood_light = hx(spec.get("hood_light", spec["cloth"]))
        for name, rect in faces.items():
            if name == "bottom":
                continue
            sh.paint(rect, lambda i, j, w, h: hood_light if (i + j) % 5 == 0 else hood)
        x, y, w, h = faces["north"]
        # opening: keep the brim (row 0-1) and the sides, clear the face
        for j in range(2, h):
            for i in range(1, w - 1):
                sh.put(x + i, y + j, CLEAR)
        for i in range(1, w - 1):
            sh.put(x + i, y + 2, mul(hood, 0.6))  # inner shadow under the brim
        sh.put(x, y + h - 1, CLEAR)
        sh.put(x + w - 1, y + h - 1, CLEAR)
    elif style == "helmet":
        for name, rect in faces.items():
            if name == "bottom":
                continue
            metal(sh, rect, spec, rng)
        x, y, w, h = faces["north"]
        for j in (3, 4):
            for i in (1, 2, w - 3, w - 2):
                sh.put(x + i, y + j, CLEAR)  # eye slits
        for j in range(5, h):
            for i in range(1, w - 1):
                sh.put(x + i, y + j, CLEAR)  # open below the nasal
        for j in range(3, 7):
            sh.put(x + w // 2 - 1, y + j, hx(spec["metal_light"]))
            sh.put(x + w // 2, y + j, hx(spec["metal"]))
        crest = hx(spec["crest"])
        tx, ty, tw, th = faces["top"]
        for j in range(th):
            sh.put(tx + tw // 2 - 1, ty + j, crest)
            sh.put(tx + tw // 2, ty + j, mul(crest, 0.8))
        bx, by, bw, bh = faces["south"]
        for j in range(3):
            sh.put(bx + bw // 2 - 1, by + j, crest)
            sh.put(bx + bw // 2, by + j, mul(crest, 0.8))
    elif style == "wreath":
        leaf, leaf_dark = hx(spec["wreath"]), hx(spec["wreath_dark"])
        for name in ("north", "east", "west", "south"):
            x, y, w, h = faces[name]
            for i in range(w):
                sh.put(x + i, y + 1, leaf if i % 2 else leaf_dark)
                if i % 3 == 1:
                    sh.put(x + i, y + 2, leaf_dark)
        x, y, w, h = faces["top"]
        for i in range(w):
            sh.put(x + i, y, leaf if i % 2 else leaf_dark)
            sh.put(x + i, y + h - 1, leaf if i % 2 else leaf_dark)
        for j in range(h):
            sh.put(x, y + j, leaf if j % 2 else leaf_dark)
            sh.put(x + w - 1, y + j, leaf if j % 2 else leaf_dark)
    elif style == "circlet":
        c = hx(spec["circlet"])
        for name in ("north", "east", "west", "south"):
            x, y, w, h = faces[name]
            for i in range(w):
                sh.put(x + i, y + 1, c if (i % 3) else mul(c, 0.8))
        x, y, w, h = faces["north"]
        sh.put(x + w // 2 - 1, y + 1, hx(spec["gem"]))
        sh.put(x + w // 2, y + 1, hx(spec["gem"]))


# ------------------------------------------------------------------ body


def paint_motif(sh, rect, spec, rng, glow=None, face="north"):
    motif = spec.get("motif", "none")
    x, y, w, h = rect
    t, td = hx(spec["trim"]), hx(spec["trim_dark"])
    gl = spec.get("glow", [])
    if motif == "squares":  # creation: hollow squares along the hem band
        for i in range(1, w - 1, 3):
            for (di, dj) in ((0, 0), (1, 0), (0, 1), (1, 1)):
                if i + di < w - 1 and h - 4 + dj < h:
                    c = t if (di + dj) % 2 == 0 else td
                    sh.put(x + i + di, y + h - 4 + dj, c)
                    if glow is not None and "hem" in gl and c == t:
                        glow.put(x + i + di, y + h - 4 + dj, t)
    elif motif == "stars":
        star = hx(spec["star"])
        for _ in range(max(3, w * h // 9)):
            i, j = rng.randrange(1, w - 1), rng.randrange(1, h - 1)
            c = star if rng.random() < 0.6 else mix(star, hx(spec["cloth"]), 0.5)
            sh.put(x + i, y + j, c)
            if glow is not None and "stars" in gl and c == star:
                glow.put(x + i, y + j, c)
    elif motif == "constellation":
        star = hx(spec["star"])
        pts = [(rng.randrange(1, w - 1), rng.randrange(1, h - 1)) for _ in range(max(3, w * h // 16))]
        line = mix(hx(spec["cloth_light"]), star, 0.35)
        for k in range(len(pts) - 1):
            (a, b), (c_, d) = pts[k], pts[k + 1]
            steps = max(abs(c_ - a), abs(d - b), 1)
            for s in range(steps + 1):
                i = a + (c_ - a) * s // steps
                j = b + (d - b) * s // steps
                sh.put(x + i, y + j, line)
        for (i, j) in pts:
            sh.put(x + i, y + j, star)
            if glow is not None and "constellation" in gl:
                glow.put(x + i, y + j, star)
    elif motif == "vines":
        vine, leaf = hx(spec["cloth_light"]), hx(spec["leaf_light"])
        i = rng.randrange(1, w - 1)
        for j in range(h - 2, h // 3, -1):
            sh.put(x + i, y + j, vine)
            if j % 3 == 0:
                side = i + rng.choice((-1, 1))
                if 0 < side < w - 1:
                    sh.put(x + side, y + j, leaf)
                    if glow is not None and "vines" in gl:
                        glow.put(x + side, y + j, leaf)
            if rng.random() < 0.4:
                i = min(w - 2, max(1, i + rng.choice((-1, 1))))
    elif motif == "bones":
        bone = hx(spec["bone"])
        # a rib pattern on the chest: paired horizontal bars either side of a spine
        cx = w // 2
        for j in range(2, min(h - 3, 8), 2):
            for k in range(1, min(3, cx)):
                sh.put(x + cx - k, y + j, bone)
                sh.put(x + cx - 1 + k, y + j, bone)
                if glow is not None and "bones" in gl:
                    glow.put(x + cx - k, y + j, bone)
                    glow.put(x + cx - 1 + k, y + j, bone)
    elif motif == "harlequin":
        a, b = hx(spec["cloth2"]), hx(spec["cloth2_dark"])
        for j in range(h):
            for i in range(w):
                # jagged split: right half magenta with a zig-zag boundary
                boundary = w // 2 + ((j // 2) % 2)
                if i >= boundary:
                    c = a if ((i // 2 + j // 2) % 2 == 0) else b
                    sh.put(x + i, y + j, c)
                elif i == boundary - 1 and glow is not None and "split" in gl:
                    glow.put(x + i, y + j, hx(spec["trim"]))
                    sh.put(x + i, y + j, hx(spec["trim"]))
    elif motif == "rivets":
        pass  # rivets belong to the cuirass overlay
    elif motif == "meander":
        pass  # meander is drawn as trim rows


def paint_body(sh, faces, spec, rng, glow=None):
    for name, rect in faces.items():
        cloth(sh, rect, spec, rng, folds=name in ("north", "south", "east", "west"))
    fx, fy, fw, fh = faces["north"]
    belt = int(fh * 0.58)
    hem_pattern = {"meander": "meander", "squares": "dots"}.get(spec.get("motif"), "dots")
    for name in ("north", "south", "east", "west"):
        trim_row(sh, faces[name], belt, spec, "solid")
        trim_row(sh, faces[name], faces[name][3] - 1, spec, hem_pattern)
        if spec.get("motif") == "meander":
            trim_row(sh, faces[name], 1, spec, "meander")
            if glow is not None and "meander" in spec.get("glow", []):
                x, y, w, h = faces[name]
                for i in range(w):
                    if i % 4 != 3:
                        glow.put(x + i, y + h - 1, hx(spec["trim"]))
    # buckle
    sh.put(fx + fw // 2 - 1, fy + belt, hx(spec["trim_dark"]))
    sh.put(fx + fw // 2, fy + belt, hx(spec.get("trim2", spec["trim"])))
    # neckline
    sk = hx(spec["skin"])
    sh.put(fx + fw // 2 - 1, fy, sk)
    sh.put(fx + fw // 2, fy, sk)
    toga = spec.get("toga")
    if toga:
        bare = range(fw - 3, fw) if toga == "right" else range(0, 3)
        for j in range(3):
            for i in bare:
                if j == 2 and i in (bare[0], bare[-1]) and i not in (0, fw - 1):
                    continue
                sh.put(fx + i, fy + j, mix(sk, hx(spec["skin_dark"]), 0.15 * j))
    # motif on the lower body and on the back
    if spec.get("motif") == "harlequin":
        for name in ("north", "south", "east", "west"):
            paint_motif(sh, faces[name], spec, rng, glow, name)
        for name in ("north", "south", "east", "west"):
            trim_row(sh, faces[name], belt, spec, "zigzag")
    else:
        paint_motif(sh, (fx, fy + belt + 1, fw, fh - belt - 2), spec, rng, glow, "north")
        bx, by, bw, bh = faces["south"]
        paint_motif(sh, (bx, by + 1, bw, bh - 2), spec, rng, glow, "south")
    if glow is not None and "chest" in spec.get("glow", []):
        # sigil on the chest: a ring of trim colour above the belt
        c = hx(spec["trim"])
        cx, cy = fx + fw // 2, fy + belt // 2 + 1
        for (di, dj) in ((-1, -2), (0, -2), (-2, -1), (1, -1), (-2, 0), (1, 0), (-1, 1), (0, 1)):
            sh.put(cx + di, cy + dj, c)
            glow.put(cx + di, cy + dj, c)


def paint_jacket(sh, faces, spec, rng, glow=None):
    style = spec.get("jacket", "none")
    if style == "toga":
        toga = spec["toga"]
        band = hx(spec["sash"])
        edge = hx(spec["trim"])
        for name in ("north", "south"):
            x, y, w, h = faces[name]
            for j in range(h):
                # drape runs from the covered shoulder to the opposite hip
                t = j / max(1, h - 1)
                if (toga == "right") == (name == "north"):
                    ci = int(t * (w - 3))
                else:
                    ci = int((1 - t) * (w - 3))
                for k in range(3):
                    i = ci + k
                    if 0 <= i < w:
                        c = edge if k in (0, 2) and j % 2 == 0 else band
                        if j > h * 0.6 and k == 1:
                            c = mul(band, 0.85)
                        sh.put(x + i, y + j, c)
        # shoulder cap on the covered side
        for name in ("top",):
            x, y, w, h = faces[name]
            cols = range(0, 3) if toga == "right" else range(w - 3, w)
            for j in range(h):
                for i in cols:
                    sh.put(x + i, y + j, band)
    elif style == "cuirass":
        for name in ("north", "south", "east", "west", "top"):
            x, y, w, h = faces[name]
            rows = min(h, 8) if name != "top" else h
            metal(sh, (x, y, w, rows), spec, rng, rivets=True)
            if name in ("north", "south"):
                for i in range(w):
                    sh.put(x + i, y + rows - 1, hx(spec["trim"]))
        x, y, w, h = faces["north"]
        # pectoral lines
        for j in range(2, 6):
            sh.put(x + w // 2 - 1, y + j, hx(spec["metal_dark"]))
            sh.put(x + w // 2, y + j, hx(spec["metal_dark"]))
        if glow is not None and "cracks" in spec.get("glow", []):
            ember = hx(spec["eye"])
            i = 1
            for j in range(1, 7):
                sh.put(x + i, y + j, ember)
                glow.put(x + i, y + j, ember)
                i = min(w - 2, max(1, i + rng.choice((0, 1, 1))))
    elif style == "mantle":
        for name in ("north", "south", "east", "west", "top"):
            x, y, w, h = faces[name]
            rows = min(h, 4) if name != "top" else h
            cloth(sh, (x, y, w, rows), spec, rng, folds=False, key="cloak") if "cloak" in spec else cloth(sh, (x, y, w, rows), spec, rng, folds=False)
            if name != "top":
                for i in range(w):
                    sh.put(x + i, y + rows - 1, hx(spec["trim"]) if i % 2 == 0 else hx(spec["trim_dark"]))
        x, y, w, h = faces["north"]
        sh.put(x + w // 2 - 1, y + 1, hx(spec["trim"]))
        sh.put(x + w // 2, y + 1, hx(spec["trim"]))


# ------------------------------------------------------------------ limbs


def paint_arm(sh, faces, spec, rng, side, glow=None):
    style = spec.get("arms", "bare")
    toga = spec.get("toga")
    covered = toga is not None and toga == side
    for name, rect in faces.items():
        x, y, w, h = rect
        if style == "plated":
            metal(sh, rect, spec, rng)
            if name in ("north", "south", "east", "west"):
                # gauntlet seam and knuckle plates on the lower half
                for j in range(h // 2, h):
                    for i in range(w):
                        c = hx(spec["metal_dark"]) if j % 3 == 0 else hx(spec["metal"])
                        if i in (0, w - 1):
                            c = hx(spec["metal_light"]) if j % 3 else hx(spec["metal_dark"])
                        sh.put(x + i, y + j, c)
                if glow is not None and "gauntlets" in spec.get("glow", []) and name == "north":
                    c = hx(spec["eye"])
                    for j in range(h // 2 + 1, h - 1, 3):
                        for i in range(1, w - 1):
                            sh.put(x + i, y + j, c)
                            glow.put(x + i, y + j, c)
        elif style == "wrapped":
            bandage(sh, rect, spec, rng)
            if name in ("north", "south", "east", "west"):
                for j in range(h - 2, h):
                    for i in range(w):
                        sh.put(x + i, y + j, hx(spec["skin"]) if (i + j) % 3 else hx(spec["skin_dark"]))
        elif style == "sleeved" or (style == "bare" and covered):
            cloth(sh, rect, spec, rng, folds=name in ("north", "south"))
            if name in ("north", "south", "east", "west"):
                for j in range(h - 2, h):
                    for i in range(w):
                        sh.put(x + i, y + j, hx(spec["skin"]))
                trim_row(sh, rect, h - 3, spec, "solid")
        else:  # bare / bracers
            skin(sh, rect, spec, rng)
            if name in ("north", "south", "east", "west"):
                if style == "bracers":
                    bark, bark_dark = hx(spec["bark"]), hx(spec["bark_dark"])
                    for j in range(h // 2, h - 2):
                        for i in range(w):
                            sh.put(x + i, y + j, bark_dark if (j % 3 == 0 or i == w - 1) else bark)
                else:
                    trim_row(sh, rect, 5, spec, "solid")
                    trim_row(sh, rect, h - 3, spec, "solid")


def paint_sleeve(sh, faces, spec, rng, side, glow=None):
    style = spec.get("arms", "bare")
    toga = spec.get("toga")
    covered = toga is not None and toga == side
    if style == "plated" and spec.get("jacket") == "cuirass":
        for name in ("north", "south", "east", "west", "top"):
            x, y, w, h = faces[name]
            rows = min(h, 4) if name != "top" else h
            metal(sh, (x, y, w, rows), spec, rng)
            if name != "top":
                for i in range(w):
                    sh.put(x + i, y + rows - 1, hx(spec["trim"]))
    elif covered and spec.get("jacket") == "toga":
        band = hx(spec["sash"])
        for name in ("north", "south", "east", "west", "top"):
            x, y, w, h = faces[name]
            rows = min(h, 3) if name != "top" else h
            for j in range(rows):
                for i in range(w):
                    sh.put(x + i, y + j, band if (i + j) % 4 else mul(band, 0.85))
    elif "cloth2" in spec and side == "left":
        a, b = hx(spec["cloth2"]), hx(spec["cloth2_dark"])
        for name in ("north", "south", "east", "west", "top"):
            x, y, w, h = faces[name]
            for j in range(h - 2 if name != "top" else h):
                for i in range(w):
                    sh.put(x + i, y + j, a if ((i // 2 + j // 2) % 2 == 0) else b)
    elif style == "sleeved" and spec.get("jacket") == "mantle":
        for name in ("north", "south", "east", "west", "top"):
            x, y, w, h = faces[name]
            rows = min(h, 3) if name != "top" else h
            key = "cloak" if "cloak" in spec else "cloth"
            cloth(sh, (x, y, w, rows), spec, rng, folds=False, key=key)


def paint_leg(sh, faces, spec, rng, glow=None):
    style = spec.get("legs", "robe")
    for name, rect in faces.items():
        x, y, w, h = rect
        if style == "greaves":
            cloth(sh, rect, spec, rng, folds=False)
            if name in ("north", "south", "east", "west"):
                metal(sh, (x, y + h // 2, w, h - h // 2), spec, rng)
                for i in range(w):
                    sh.put(x + i, y + h // 2, hx(spec["trim"]))
            elif name == "bottom":
                metal(sh, rect, spec, rng)
        elif style == "bare":
            skin(sh, rect, spec, rng)
            if name in ("north", "south", "east", "west"):
                strap = hx(spec["sash"])
                for j in (h - 3, h - 1):
                    for i in range(w):
                        sh.put(x + i, y + j, strap)
                for i in range(0, w, 2):
                    sh.put(x + i, y + h - 2, strap)
        else:  # robe
            cloth(sh, rect, spec, rng, folds=name in ("north", "south"))
            if name in ("north", "south", "east", "west"):
                for i in range(w):
                    sh.put(x + i, y + h - 1, hx(spec["skin"]) if i % 2 else hx(spec["sash"]))
                trim_row(sh, rect, h - 2, spec, "dots")


def paint_pants(sh, faces, spec, rng, glow=None):
    if spec.get("pants") != "skirt":
        return
    for name in ("north", "south", "east", "west"):
        x, y, w, h = faces[name]
        rows = max(2, h // 2)
        cloth(sh, (x, y, w, rows), spec, rng, folds=True)
        for i in range(w):
            if (i + rows) % 2:
                sh.put(x + i, y + rows - 1, CLEAR)  # ragged hem


# ------------------------------------------------------------------ accessories


def paint_crown(sh, faces, spec, rng, glow=None):
    gold, light = hx(spec.get("crown", spec["trim"])), hx(spec.get("crown_light", spec["trim"]))
    gem = hx(spec.get("gem", spec["eye"]))
    for name in ("north", "south", "east", "west"):
        x, y, w, h = faces[name]
        for j in range(h):
            for i in range(w):
                c = light if (i % 2 == 0 and j < h - 1) else gold
                if j == 0 and i % 2 == 1:
                    c = CLEAR  # points
                sh.put(x + i, y + j, c)
        if name == "north" or h > 4:
            for i in range(1, w - 1, 3):
                sh.put(x + i, y + h // 2, gem)
                if glow is not None and "gems" in spec.get("glow", []):
                    glow.put(x + i, y + h // 2, gem)
    x, y, w, h = faces["top"]
    for j in range(h):
        for i in range(w):
            sh.put(x + i, y + j, gold if (i in (0, w - 1) or j in (0, h - 1)) else CLEAR)
    sh.fill(faces["bottom"], CLEAR)


def paint_horns(sh, faces, spec, rng, glow=None):
    base, tip, root = hx(spec.get("horn_base", "#a19a83")), hx(spec.get("horn_tip", "#fbf8ee")), hx(spec.get("horn", "#e5e0cc"))
    for name, rect in faces.items():
        x, y, w, h = rect
        for j in range(h):
            for i in range(w):
                t = j / max(1, h - 1)  # 0 at tip (top), 1 at root
                c = mix(tip, root, min(1, t * 1.6)) if t < 0.6 else mix(root, base, (t - 0.6) / 0.4)
                if j % 3 == 2:
                    c = mul(c, 0.85)  # ridges
                sh.put(x + i, y + j, c)
    sh.fill(faces["top"], tip)


def paint_wings(sh, faces, spec, rng, glow=None):
    if "leaf" in spec:
        leaf, light, dark = hx(spec["leaf"]), hx(spec["leaf_light"]), hx(spec["leaf_dark"])
        for name in ("north", "south"):
            x, y, w, h = faces[name]
            for j in range(h):
                for i in range(w):
                    c = leaf
                    if i == w // 2 or (w % 2 == 0 and i == w // 2 - 1 and False):
                        c = light  # midrib
                    elif (i + j) % 4 == 0:
                        c = dark  # veins
                    elif abs(i - w // 2) + (h - 1 - j) // 2 > w // 2 + 1 and j < h // 2:
                        c = CLEAR  # taper toward the tip
                    sh.put(x + i, y + j, c)
                sh.put(x + w // 2, y + j, light)
        for name in ("east", "west", "top", "bottom"):
            sh.fill(faces[name], dark)
    else:
        for name, rect in faces.items():
            cloth(sh, rect, spec, rng, folds=False, key="cloak" if "cloak" in spec else "cloth")


def paint_cloak(sh, faces, spec, rng, glow=None):
    key = "cloak" if "cloak" in spec else "cloth"
    border = hx(spec.get("cloak_border", spec["trim"]))
    for name, rect in faces.items():
        if key == "cloak":
            base, dark = hx(spec["cloak"]), hx(spec["cloak_dark"])
            x, y, w, h = rect
            cols = set(range(rng.randrange(1, 3), w, 3))

            def fn(i, j, ww, hh, base=base, dark=dark, cols=cols):
                c = dark if i in cols else base
                if rng.random() < 0.06:
                    c = mix(c, dark, 0.5)
                return c

            sh.paint(rect, fn)
        else:
            cloth(sh, rect, spec, rng)
    for name in ("south", "north"):
        x, y, w, h = faces[name]
        for j in range(h):
            sh.put(x, y + j, border if j % 2 == 0 else mul(border, 0.8))
            sh.put(x + w - 1, y + j, border if j % 2 == 0 else mul(border, 0.8))
        for i in range(w):
            sh.put(x + i, y, border)
        if name == "south":
            paint_motif(sh, (x + 1, y + 2, w - 2, h - 4), spec, rng, glow, "south")
        if spec.get("tattered"):
            for i in range(w):
                depth = rng.choice([0, 1, 1, 2, 3])
                for j in range(h - depth, h):
                    sh.put(x + i, y + j, CLEAR)
        else:
            for i in range(w):
                sh.put(x + i, y + h - 1, border if i % 2 else mul(border, 0.8))


def paint_tail(sh, faces, spec, rng, glow=None):
    base, dark = hx(spec.get("tail", spec["cloth"])), hx(spec.get("tail_dark", spec.get("tail_tip", spec["cloth_dark"])))
    tip = hx(spec["tail_tip"]) if "tail_tip" in spec else None
    for name, rect in faces.items():
        x, y, w, h = rect
        for j in range(h):
            for i in range(w):
                c = dark if j % 3 == 1 else base
                if tip is not None and j >= h - 3:
                    c = tip if j >= h - 2 else mix(base, tip, 0.5)
                sh.put(x + i, y + j, c)


def paint_orb(sh, faces, spec, rng, glow=None):
    orb, core = hx(spec.get("orb", spec["trim"])), hx(spec.get("orb_core", "#ffffff"))
    for name, rect in faces.items():
        x, y, w, h = rect
        for j in range(h):
            for i in range(w):
                c = core if (i == w // 2 and j == h // 2) else orb
                sh.put(x + i, y + j, c)
                if glow is not None and "orbs" in spec.get("glow", []):
                    glow.put(x + i, y + j, c)


# ------------------------------------------------------------------ driver

PAINTERS = {
    "head": paint_head, "body": paint_body, "hat": paint_hat, "jacket": paint_jacket,
    "crown": paint_crown, "horns": paint_horns, "wings": paint_wings, "cloak": paint_cloak,
    "tail": paint_tail, "orb_left": paint_orb, "orb_right": paint_orb,
}


def _paint(god, want_glow):
    spec = spec_for(god)
    size, cubes = load_geo(god)
    sh = Sheet(size)
    glow = Sheet(size)
    rng = random.Random(f"god_skins:{god}")
    seen = set()
    order = ["head", "body", "right_arm", "left_arm", "right_leg", "left_leg",
             "hat", "jacket", "right_sleeve", "left_sleeve", "right_pants", "left_pants",
             "crown", "horns", "wings", "cloak", "tail", "orb_right", "orb_left"]
    by_bone = {}
    for c in cubes:
        # Independent runtime hinges still share the original wing UV artwork and paint order.
        paint_bone = "wings" if c["bone"] in ("wing_left", "wing_right") else c["bone"]
        by_bone.setdefault(paint_bone, []).append(c)
    for bone in order + [b for b in by_bone if b not in order]:
        for cube in by_bone.get(bone, []):
            key = (bone, tuple(cube["uv"]), tuple(cube["size"]))
            if key in seen:
                continue
            seen.add(key)
            faces = cube_faces(cube["uv"], cube["size"])
            if bone in PAINTERS:
                PAINTERS[bone](sh, faces, spec, rng, glow)
            elif bone.endswith("_arm"):
                paint_arm(sh, faces, spec, rng, bone.split("_")[0], glow)
            elif bone.endswith("_sleeve"):
                paint_sleeve(sh, faces, spec, rng, bone.split("_")[0], glow)
            elif bone.endswith("_leg"):
                paint_leg(sh, faces, spec, rng, glow)
            elif bone.endswith("_pants"):
                paint_pants(sh, faces, spec, rng, glow)
            else:
                cloth(sh, faces["north"], spec, rng)
            for fname, rect in faces.items():
                sh.light(rect, FACE_LIGHT[fname])
    return glow.img if want_glow else sh.img


def paint_skin(god):
    return _paint(god, want_glow=False)


def paint_glow(god):
    return _paint(god, want_glow=True)


def accessories_for(god):
    return list(spec_for(god).get("accessories", []))


# ------------------------------------------------------------------ preview


def _view(img, cubes, spec, which, scale):
    """Orthographic front ('north') or back ('south') view of the rig, texture-mapped."""
    xs = [c["origin"][0] - c["inflate"] for c in cubes] + [c["origin"][0] + c["size"][0] + c["inflate"] for c in cubes]
    ys = [c["origin"][1] - c["inflate"] for c in cubes] + [c["origin"][1] + c["size"][1] + c["inflate"] for c in cubes]
    minx, maxx, miny, maxy = min(xs), max(xs), min(ys), max(ys)
    W, H = int(maxx - minx) + 2, int(maxy - miny) + 2
    out = Image.new("RGBA", (W, H), CLEAR)
    shown = set(["body", "head", "hat", "jacket", "left_arm", "right_arm", "left_leg", "right_leg",
                 "left_sleeve", "right_sleeve", "left_pants", "right_pants", "orb_left", "orb_right"]) | set(spec.get("accessories", []))
    if "wings" in shown:
        shown.update(("wing_left", "wing_right"))
    order = sorted([c for c in cubes if c["bone"] in shown],
                   key=lambda c: (c["origin"][2] - c["inflate"]) * (1 if which == "north" else -1), reverse=True)
    for c in order:
        faces = cube_faces(c["uv"], c["size"])
        fx, fy, fw, fh = faces[which]
        face = img.crop((fx, fy, fx + fw, fy + fh))
        if which == "south":
            face = face.transpose(Image.FLIP_LEFT_RIGHT)
        px = int(round(c["origin"][0] - minx))
        py = int(round(maxy - (c["origin"][1] + c["size"][1])))
        if which == "south":
            px = W - px - fw
        out.alpha_composite(face, (max(0, px), max(0, py)))
    return out.resize((W * scale, H * scale), Image.NEAREST)


def preview(out_path, gods=None, scale=5):
    gods = gods or [g for g in SPECS if g != "default"] + ["default"]
    tiles = []
    for god in gods:
        spec = spec_for(god)
        size, cubes = load_geo(god)
        img = paint_skin(god)
        glow = paint_glow(god)
        front = _view(img, cubes, spec, "north", scale)
        back = _view(img, cubes, spec, "south", scale)
        gfront = _view(glow, cubes, spec, "north", scale)
        sheet = img.resize((size[0] * 3, size[1] * 3), Image.NEAREST)
        w = front.width + back.width + gfront.width + sheet.width + 40
        h = max(front.height, sheet.height) + 16
        tile = Image.new("RGBA", (w, h), (34, 34, 40, 255))
        ImageDraw.Draw(tile).text((4, 2), god, fill=(255, 255, 255, 255))
        x = 4
        for im in (front, back, gfront, sheet):
            tile.alpha_composite(im, (x, 14))
            x += im.width + 10
        tiles.append(tile)
    cols = 2
    tw = max(t.width for t in tiles)
    th = max(t.height for t in tiles)
    rows = (len(tiles) + cols - 1) // cols
    out = Image.new("RGBA", (tw * cols + 12 * (cols + 1), th * rows + 12 * (rows + 1)), (18, 18, 22, 255))
    for k, t in enumerate(tiles):
        out.alpha_composite(t, (12 + (k % cols) * (tw + 12), 12 + (k // cols) * (th + 12)))
    out.save(out_path)
    print(out_path, out.size)


def _bone_chain(geo_bones, name):
    chain = []
    while name:
        b = geo_bones[name]
        chain.append(b)
        name = b.get("parent")
    return chain[::-1]


def _rot(p, deg, axis):
    a = math.radians(deg)
    x, y, z = p
    c, s_ = math.cos(a), math.sin(a)
    if axis == "x":
        return (x, y * c - z * s_, y * s_ + z * c)
    if axis == "y":
        return (x * c + z * s_, y, -x * s_ + z * c)
    return (x * c - y * s_, x * s_ + y * c, z)


# unit-cube faces: corners in (u right, v down) texture order
_FACES = {
    "north": [(1, 1, 0), (0, 1, 0), (0, 0, 0), (1, 0, 0)],
    "south": [(0, 1, 1), (1, 1, 1), (1, 0, 1), (0, 0, 1)],
    "east": [(1, 1, 1), (1, 1, 0), (1, 0, 0), (1, 0, 1)],
    "west": [(0, 1, 0), (0, 1, 1), (0, 0, 1), (0, 0, 0)],
    "top": [(1, 1, 1), (0, 1, 1), (0, 1, 0), (1, 1, 0)],
    "bottom": [(1, 0, 0), (0, 0, 0), (0, 0, 1), (1, 0, 1)],
}


def render3d(god, yaw=35.0, pitch=18.0, scale=7, glow_on=True):
    """Software render of the rig with vanilla-style face shading (3/4 view)."""
    spec = spec_for(god)
    size, cubes = load_geo(god)
    skin_img, glow_img = paint_skin(god), paint_glow(god)
    spx, gpx = skin_img.load(), glow_img.load()
    geo_path = GEO_DIR / f"{god}.geo.json"
    if not geo_path.exists():
        geo_path = SHARED_GEO
    geo = json.loads(geo_path.read_text(encoding="utf-8"))["minecraft:geometry"][0]
    geo_bones = {b["name"]: b for b in geo["bones"]}
    shown = {"body", "head", "hat", "jacket", "left_arm", "right_arm", "left_leg", "right_leg",
             "left_sleeve", "right_sleeve", "left_pants", "right_pants", "orb_left", "orb_right"}
    shown |= set(spec.get("accessories", []))
    if "wings" in shown:
        shown.update(("wing_left", "wing_right"))

    def to_world(p, bone):
        for b in reversed(_bone_chain(geo_bones, bone)):
            rot = b.get("rotation")
            if rot:
                pv = b.get("pivot", [0, 0, 0])
                q = (p[0] - pv[0], p[1] - pv[1], p[2] - pv[2])
                q = _rot(_rot(_rot(q, -rot[0], "x"), -rot[1], "y"), rot[2], "z")
                p = (q[0] + pv[0], q[1] + pv[1], q[2] + pv[2])
        return p

    def cam(p):
        return _rot(_rot(p, yaw, "y"), pitch, "x")

    quads = []
    for c in cubes:
        if c["bone"] not in shown:
            continue
        o, sz, inf = c["origin"], c["size"], c["inflate"]
        lo = (o[0] - inf, o[1] - inf, o[2] - inf)
        hi = (o[0] + sz[0] + inf, o[1] + sz[1] + inf, o[2] + sz[2] + inf)
        rects = cube_faces(c["uv"], c["size"])
        for fname, corners in _FACES.items():
            fx, fy, fw, fh = rects[fname]
            if fw == 0 or fh == 0:
                continue
            pts = [cam(to_world((lo[0] + (hi[0] - lo[0]) * a, lo[1] + (hi[1] - lo[1]) * b,
                                 lo[2] + (hi[2] - lo[2]) * d), c["bone"])) for a, b, d in corners]
            depth = sum(p[2] for p in pts) / 4
            quads.append((depth, pts, (fx, fy, fw, fh), GAME_LIGHT[fname]))
    # camera sits at -z looking toward +z after the rotations: draw the largest z first
    quads.sort(key=lambda q: -q[0])
    xs = [p[0] for q in quads for p in q[1]]
    ys = [p[1] for q in quads for p in q[1]]
    minx, maxx, miny, maxy = min(xs), max(xs), min(ys), max(ys)
    W, H = int((maxx - minx) * scale) + 4, int((maxy - miny) * scale) + 4
    out = Image.new("RGBA", (W, H), CLEAR)
    dr = ImageDraw.Draw(out)

    def proj(x, y):
        return ((x - minx) * scale + 2, (maxy - y) * scale + 2)

    for depth, (p0, p1, p2, p3), (fx, fy, fw, fh), light in quads:
        for j in range(fh):
            for i in range(fw):
                tex = spx[fx + i, fy + j]
                g = gpx[fx + i, fy + j] if glow_on else CLEAR
                if tex[3] == 0 and g[3] == 0:
                    continue
                col = g[:3] if g[3] else tuple(int(v * light) for v in tex[:3])
                poly = []
                for (u, v) in ((i / fw, j / fh), ((i + 1) / fw, j / fh), ((i + 1) / fw, (j + 1) / fh), (i / fw, (j + 1) / fh)):
                    x = p0[0] + (p1[0] - p0[0]) * u + (p3[0] - p0[0]) * v
                    y = p0[1] + (p1[1] - p0[1]) * u + (p3[1] - p0[1]) * v
                    poly.append(proj(x, y))
                dr.polygon(poly, fill=col + (255,))
    return out


def preview3d(out_path, gods=None, scale=7):
    gods = gods or [g for g in SPECS if g != "default"] + ["default"]
    tiles = []
    for god in gods:
        a = render3d(god, 35, 18, scale)
        b = render3d(god, 215, 18, scale)
        w, h = a.width + b.width + 24, max(a.height, b.height) + 16
        t = Image.new("RGBA", (w, h), (120, 130, 150, 255))
        ImageDraw.Draw(t).text((4, 2), god, fill=(0, 0, 0, 255))
        t.alpha_composite(a, (8, 14))
        t.alpha_composite(b, (a.width + 16, 14))
        tiles.append(t)
    cols = 3
    tw, th = max(t.width for t in tiles), max(t.height for t in tiles)
    rows = (len(tiles) + cols - 1) // cols
    out = Image.new("RGBA", (tw * cols + 8 * (cols + 1), th * rows + 8 * (rows + 1)), (60, 64, 72, 255))
    for k, t in enumerate(tiles):
        out.alpha_composite(t, (8 + (k % cols) * (tw + 8), 8 + (k // cols) * (th + 8)))
    out.save(out_path)
    print(out_path, out.size)


def main():
    ap = argparse.ArgumentParser(description="Runic Gods procedural boss skins")
    ap.add_argument("--render3d", metavar="PNG", help="write a 3/4-view render sheet with game-style face shading")
    ap.add_argument("--preview", metavar="PNG", help="write a review sheet of every god")
    ap.add_argument("--gods", nargs="*", help="limit the preview to these gods")
    ap.add_argument("--scale", type=int, default=5)
    args = ap.parse_args()
    if args.preview:
        preview(args.preview, args.gods, args.scale)
        return 0
    if args.render3d:
        preview3d(args.render3d, args.gods, args.scale)
        return 0
    ap.print_help()
    return 1


if __name__ == "__main__":
    sys.exit(main())
