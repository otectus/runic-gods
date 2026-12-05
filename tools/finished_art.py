"""Finished procedural art for Runic Gods, painted by tools/gen_dev_art.py.

Replaces the stamped development icons with a coordinated family - the ten
devotional and crafting icons, the role bases a patron's mark sits on, the
patron glyph overlays, the Death Mark effect icon - and gives the glyph
particles and effect-cloud motes neutral masks the client tints. Everything
is plain data plus one painter with a single lighting model: light from the
top left, hue-shifted ramps (shadows lean cool, lights warm), and a one-pixel
outline in the darkest tone of the neighbouring material. Output is
deterministic.

Role vocabulary, told apart by outer form before colour:
  rune  - a chipped stone tablet
  sigil - a smooth medallion hung from a bail
  token - a milled (notched) gold coin
  locators - each god's own device (compass, dial, horn, seal, bell, prism, die, seed)
The rune, sigil and token faces all centre on (7.5, 7.5), so one overlay per
patron marks all three; the client tints it in the patron's colour.
"""

from __future__ import annotations

import colorsys

from PIL import Image

# ------------------------------- the painter --------------------------------


def _clamp(v):
    return max(0, min(255, int(round(v))))


def _mix(a, b, t):
    return tuple(a[i] + (b[i] - a[i]) * t for i in range(3))


def _toward(h, target, amount):
    d = ((target - h + 0.5) % 1.0) - 0.5
    return (h + d * amount) % 1.0


def ramp(rgb):
    """Outline, deep shade, shade, base, light and highlight tones for one material."""
    r, g, b = [c / 255 for c in rgb]
    h, s, v = colorsys.rgb_to_hsv(r, g, b)

    def tone(dv, ds, amount):
        hh = _toward(h, 0.70, amount) if s > 0.08 else h
        return tuple(_clamp(c * 255) for c in colorsys.hsv_to_rgb(hh, max(0, min(1, s + ds)), max(0, min(1, v * dv))))

    return {
        "O": tone(0.30, 0.10, 0.25),
        "D": tone(0.50, 0.08, 0.18),
        "S": tone(0.74, 0.04, 0.10),
        "B": tuple(_clamp(c) for c in rgb),
        "L": tuple(_clamp(c) for c in _mix(rgb, (255, 250, 235), 0.38)),
        "H": tuple(_clamp(c) for c in _mix(rgb, (255, 252, 240), 0.72)),
    }


def paint(mask, materials, details=None, detail_colors=None, outline=None):
    """Regions of `mask` (material letters, '.' empty) are lit on their top/left edges and
    shaded on their bottom/right edges; `details` then draws exact colours (None clears a
    pixel); finally a one-pixel outline in the neighbour's darkest tone, or `outline`."""
    h, w = len(mask), len(mask[0])
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    px = img.load()
    ramps = {k: ramp(v) for k, v in materials.items()}

    def at(x, y):
        return mask[y][x] if 0 <= x < w and 0 <= y < h else "."

    for y in range(h):
        for x in range(w):
            k = at(x, y)
            if k == ".":
                continue
            t = ramps[k]
            if at(x, y - 1) != k or at(x - 1, y) != k:
                c = t["L"]
            elif at(x, y + 1) != k or at(x + 1, y) != k or at(x + 1, y + 1) != k:
                c = t["S"]
            else:
                c = t["B"]
            px[x, y] = c + (255,)
    for y, row in enumerate(details or []):
        for x, ch in enumerate(row):
            if ch in (detail_colors or {}):
                col = detail_colors[ch]
                px[x, y] = (0, 0, 0, 0) if col is None else tuple(col[:3]) + (255,)
    solid = {(x, y) for y in range(h) for x in range(w) if px[x, y][3] > 0}
    for y in range(h):
        for x in range(w):
            if (x, y) in solid:
                continue
            for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                if (x + dx, y + dy) in solid:
                    if outline is not None:
                        px[x, y] = tuple(outline) + (255,)
                    else:
                        k = at(x + dx, y + dy)
                        k = k if k in ramps else next(iter(ramps))
                        px[x, y] = ramps[k]["O"] + (255,)
                    break
    return img


EMPTY = ["." * 16] * 16

# ------------------------------ the role bases -------------------------------

TABLET = [
    "................",
    "................",
    "...RRRRRRRRRR...",
    "..RRRRRRRRRRRR..",
    "..RRRRRRRRRRRR..",
    "..RRRRRRRRRRRR..",
    "..RRRRRRRRRRRR..",
    "..RRRRRRRRRRRR..",
    "..RRRRRRRRRRRR..",
    "..RRRRRRRRRRRR..",
    "..RRRRRRRRRRRR..",
    "..RRRRRRRRRRRR..",
    "..RRRRRRRRRRR...",
    "...RRRRRRRRR....",
    "................",
    "................",
]
TABLET_STONE = {"R": (150, 148, 158)}
RUNE_MARK = [
    "................",
    "................",
    "................",
    "................",
    "......e.........",
    "......ee........",
    "......e.e.......",
    "......e..e......",
    "......e.........",
    "......e.........",
    "......e.........",
    "................",
    "................",
    "................",
    "................",
    "................",
]

MEDALLION = [
    "......MMMM......",
    "......M..M......",
    "....MMMMMMMM....",
    "...MMMMMMMMMM...",
    "..MMMFFFFFFMMM..",
    "..MMFFFFFFFFMM..",
    "..MFFFFFFFFFFM..",
    "..MFFFFFFFFFFM..",
    "..MFFFFFFFFFFM..",
    "..MFFFFFFFFFFM..",
    "..MMFFFFFFFFMM..",
    "..MMMFFFFFFMMM..",
    "...MMMMMMMMMM...",
    "....MMMMMMMM....",
    "................",
    "................",
]
MEDALLION_SILVER = {"M": (198, 200, 212), "F": (122, 124, 144)}
SIGIL_MARK = [
    "................",
    "................",
    "................",
    "................",
    "................",
    ".......ee.......",
    "......e..e......",
    ".....e.ee.e.....",
    ".....e.ee.e.....",
    "......e..e......",
    ".......ee.......",
    "................",
    "................",
    "................",
    "................",
    "................",
]

COIN = [
    "................",
    "................",
    ".....G.GG.G.....",
    "....GGGGGGGG....",
    "...GGGGGGGGGG...",
    "..GGGCCCCCCGGG..",
    "...GCCCCCCCCG...",
    "..GGCCCCCCCCGG..",
    "..GGCCCCCCCCGG..",
    "...GCCCCCCCCG...",
    "..GGGCCCCCCGGG..",
    "...GGGGGGGGGG...",
    "....GGGGGGGG....",
    ".....G.GG.G.....",
    "................",
    "................",
]
COIN_GOLD = {"G": (222, 176, 52), "C": (196, 150, 40)}

# ------------------------------ the icon family ------------------------------

ICONS = {
    # Neutral role items: the unbound rune and sigil carry a plain mark; bound ones a patron overlay.
    "rune": dict(mask=TABLET, materials=TABLET_STONE, details=RUNE_MARK, colors={"e": (70, 68, 82)}),
    "rune_blank": dict(mask=TABLET, materials=TABLET_STONE),
    "deity_sigil": dict(mask=MEDALLION, materials=MEDALLION_SILVER, details=SIGIL_MARK, colors={"e": (232, 232, 240)}),
    "deity_sigil_blank": dict(mask=MEDALLION, materials=MEDALLION_SILVER),
    "challenge_token": dict(mask=COIN, materials=COIN_GOLD),
    # Aurex: a brass compass, dark glass, two-tone needle.
    "forge_compass": dict(mask=[
        "................",
        "......MMMM......",
        ".....MM..MM.....",
        "......MMMM......",
        "....MMMMMMMM....",
        "...MMGGGGGGMM...",
        "..MMGGGGGGGGMM..",
        "..MGGGGGGGGGGM..",
        "..MGGGGGGGGGGM..",
        "..MGGGGGGGGGGM..",
        "..MGGGGGGGGGGM..",
        "..MMGGGGGGGGMM..",
        "...MMGGGGGGMM...",
        "....MMMMMMMM....",
        "................",
        "................"],
        materials={"M": (214, 166, 58), "G": (52, 44, 40)},
        details=[
        "................",
        "................",
        "................",
        "................",
        "................",
        "................",
        ".....*.....N....",
        "....*.....NN....",
        ".........NN.....",
        "........cN......",
        "......rrc.......",
        ".....rr.........",
        ".....r..........",
        "................",
        "................",
        "................"],
        colors={"N": (255, 226, 110), "r": (196, 64, 44), "c": (250, 244, 220), "*": (120, 112, 104)}),
    # Chronyx: a silver dial, pale cyan face, hour ticks and hands.
    "temporal_dial": dict(mask=[
        "................",
        "................",
        ".....RRRRRR.....",
        "...RRRFFFFRRR...",
        "...RFFFFFFFFR...",
        "..RFFFFFFFFFFR..",
        "..RFFFFFFFFFFR..",
        "..RFFFFFFFFFFR..",
        "..RFFFFFFFFFFR..",
        "..RFFFFFFFFFFR..",
        "..RFFFFFFFFFFR..",
        "...RFFFFFFFFR...",
        "...RRRFFFFRRR...",
        ".....RRRRRR.....",
        "................",
        "................"],
        materials={"R": (176, 196, 206), "F": (110, 200, 222)},
        details=[
        "................",
        "................",
        "................",
        ".......t........",
        "................",
        "................",
        ".......h........",
        "....t..h.....t..",
        ".......hmmm.....",
        "................",
        "................",
        "................",
        ".......t........",
        "................",
        "................",
        "................"],
        colors={"t": (36, 70, 92), "h": (24, 44, 66), "m": (24, 44, 66)}),
    # Khelr: the broken bell of an ivory war horn, bound in crimson.
    "war_horn_shard": dict(mask=[
        "................",
        "............II..",
        "..........IIIII.",
        ".........IIIIII.",
        "........CCIIII..",
        ".......CCCIII...",
        "......ICCCII....",
        ".....IIICC......",
        "....IIIII.......",
        "...IIII.........",
        "...III..........",
        "..III...........",
        "..II............",
        "..I.............",
        "................",
        "................"],
        materials={"I": (228, 210, 170), "C": (190, 42, 32)},
        details=[
        "................",
        "............d...",
        "..........d...d.",
        "...............d",
        "................",
        "................",
        "................",
        "................",
        "................",
        "................",
        "................",
        "................",
        "................",
        "..m.............",
        "................",
        "................"],
        colors={"d": None, "m": (96, 80, 62)}),
    # Meridian: a white seal with the balance and blue ribbons.
    "civic_seal": dict(mask=[
        "................",
        "................",
        "....PPPPPPPP....",
        "...PPPPPPPPPP...",
        "..PPPPPPPPPPPP..",
        "..PPPPPPPPPPPP..",
        "..PPPPPPPPPPPP..",
        "..PPPPPPPPPPPP..",
        "..PPPPPPPPPPPP..",
        "..PPPPPPPPPPPP..",
        "..PPPPPPPPPPPP..",
        "...PPPPPPPPPP...",
        "....PPRRRRPP....",
        ".....RR..RR.....",
        "....RR....RR....",
        "................"],
        materials={"P": (222, 230, 246), "R": (64, 98, 178)},
        details=[
        "................",
        "................",
        "................",
        "................",
        ".......E........",
        "....EEEEEEE.....",
        "....E..E..E.....",
        "...EEE.E.EEE....",
        "....E..E..E.....",
        ".......E........",
        "......EEE.......",
        "................",
        "................",
        "................",
        "................",
        "................"],
        colors={"E": (52, 84, 168)}),
    # Mortyss: a patinated bell with a band of soul-light and a pale clapper.
    "death_bell": dict(mask=[
        "................",
        ".......TT.......",
        "......T..T......",
        "......TTTT......",
        ".....TTTTTT.....",
        "....TTTTTTTT....",
        "....TTTTTTTT....",
        "....TTTTTTTT....",
        "....TTTTTTTT....",
        "....TTTTTTTT....",
        "...TTTTTTTTTT...",
        "..TTTTTTTTTTTT..",
        "..TTTTTTTTTTTT..",
        "......CCC.......",
        ".......C........",
        "................"],
        materials={"T": (46, 138, 134), "C": (214, 216, 200)},
        details=[
        "................",
        "................",
        "................",
        "................",
        "................",
        "................",
        "................",
        "................",
        "....gggggggg....",
        "................",
        "................",
        "................",
        "................",
        "................",
        "................",
        "................"],
        colors={"g": (120, 232, 214)}),
    # Nyxara: a violet prism, lit facet over a deep one.
    "arcane_prism": dict(mask=[
        "................",
        ".......VV.......",
        "......VVVV......",
        ".....VVVVVV.....",
        "....VVVVVVVV....",
        "...VVVVVVVVVV...",
        "..VVVVVVVVVVVV..",
        "..WWWWWWWWWWWW..",
        "...WWWWWWWWWW...",
        "....WWWWWWWW....",
        ".....WWWWWW.....",
        "......WWWW......",
        ".......WW.......",
        "................",
        "................",
        "................"],
        materials={"V": (190, 132, 250), "W": (112, 46, 182)},
        details=[
        "................",
        "................",
        ".......*........",
        "......*.........",
        ".....*..........",
        "................",
        "................",
        "................",
        "................",
        "................",
        "................",
        "................",
        "................",
        "................",
        "................",
        "................"],
        colors={"*": (246, 228, 255)}),
    # Umbriel: a magenta die at an angle, lit top face, pips.
    "chaos_die": dict(mask=[
        "................",
        "................",
        "....TTTTTTTT....",
        "...TTTTTTTTT....",
        "..TTTTTTTTTF....",
        "..FFFFFFFFFF....",
        "..FFFFFFFFFF....",
        "..FFFFFFFFFF....",
        "..FFFFFFFFFF....",
        "..FFFFFFFFFF....",
        "..FFFFFFFFFF....",
        "..FFFFFFFFFF....",
        "..FFFFFFFFFF....",
        "................",
        "................",
        "................"],
        materials={"T": (246, 140, 236), "F": (204, 64, 196)},
        details=[
        "................",
        "................",
        "................",
        ".....p...p......",
        "................",
        "................",
        "....pp...pp.....",
        "....pp...pp.....",
        "................",
        "................",
        "....pp...pp.....",
        "....pp...pp.....",
        "................",
        "................",
        "................",
        "................"],
        colors={"p": (255, 244, 252)}),
    # Viren: a warm seed splitting with a green sprout.
    "verdant_seed": dict(mask=[
        "................",
        "................",
        ".........LL.....",
        "........LLLL....",
        "........LL......",
        ".......L........",
        "......SSSS......",
        ".....SSSSSS.....",
        "....SSSSSSSS....",
        "....SSSSSSSS....",
        "....SSSSSSSS....",
        ".....SSSSSS.....",
        "......SSSS......",
        "................",
        "................",
        "................"],
        materials={"S": (164, 112, 56), "L": (86, 200, 92)},
        details=[
        "................",
        "................",
        "................",
        "................",
        "................",
        "................",
        "................",
        ".......g........",
        "......gg........",
        "......g.........",
        "................",
        "................",
        "................",
        "................",
        "................",
        "................"],
        colors={"g": (120, 220, 110)}),
}


def icon(name):
    spec = ICONS[name]
    return paint(spec["mask"], spec["materials"], spec.get("details"), spec.get("colors"))


# ------------------------------ patron overlays ------------------------------

# The shared divine rune: datapack gods' mark, on monuments and bound items alike.
DIVINE_RUNE_ART = [
    "..AAAA..",
    ".A....A.",
    "A.AAAA.A",
    "A.A..A.A",
    "A.A..A.A",
    "A.AAAA.A",
    ".A....A.",
    "..AAAA..",
]


def patron_overlay(glyph, ox=4, oy=4):
    """A patron's 8x8 glyph on the shared role face, white with a dark engraved edge; the
    client multiplies it by the patron's colour, so the edge stays dark on any base."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    on = {(ox + x, oy + y) for y, row in enumerate(glyph) for x, ch in enumerate(row) if ch == "A"}
    for (x, y) in on:
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1), (1, 1)):
            n = (x + dx, y + dy)
            if n not in on and 0 <= n[0] < 16 and 0 <= n[1] < 16:
                px[n] = (58, 58, 64, 255)
    for (x, y) in on:
        lit = (x - 1, y) not in on or (x, y - 1) not in on
        px[x, y] = (255, 255, 255, 255) if lit else (214, 214, 220, 255)
    return img


# --------------------------------- Death Mark --------------------------------

DEATH_MARK = dict(
    mask=[
        "..................",
        "..................",
        "......BBBBBB......",
        "....BBBBBBBBBB....",
        "...BBBBBBBBBBBB...",
        "...BBBBBBBBBBBB...",
        "..BBBBBBBBBBBBBB..",
        "..BBBBBBBBBBBBBB..",
        "..BBBBBBBBBBBBBB..",
        "..BBBBBBBBBBBBBB..",
        "...BBBBBBBBBBBB...",
        "....BBBBBBBBBB....",
        ".....BBBBBBBB.....",
        "......BBBBBB......",
        "....TT......TT....",
        ".....TTT..TTT.....",
        ".......TTTT.......",
        ".................."],
    materials={"B": (226, 232, 222), "T": (40, 168, 160)},
    details=[
        "..................",
        "..................",
        "..................",
        "..................",
        "..................",
        "..................",
        "....eeee..eeee....",
        "....eggd..dgge....",
        "....eggd..dgge....",
        ".....dd....dd.....",
        "........nn........",
        ".......n..n.......",
        "......t.t.t.t.....",
        "......t.t.t.......",
        "..................",
        "..................",
        "..................",
        ".................."],
    colors={"e": (20, 60, 62), "d": (14, 40, 44), "g": (96, 236, 220), "n": (40, 70, 72), "t": (70, 96, 96)},
)


def death_mark():
    """Mortyss's brand: a pale skull with teal soul-light eyes over a teal mark, ringed in deep teal
    so it reads on the inventory panel and the HUD's dark effect frame alike."""
    spec = DEATH_MARK
    return paint(spec["mask"], spec["materials"], spec["details"], spec["colors"], outline=(10, 42, 44))


# ----------------------------- particle masks --------------------------------


def glyph_particle(glyph):
    """A 10x10 neutral glyph: a white core, lit on top, ringed in near-black. The client tints it
    with the god's VFX shade, so the core carries the colour and the ring holds it on snow."""
    img = Image.new("RGBA", (10, 10), (0, 0, 0, 0))
    px = img.load()
    on = {(1 + x, 1 + y) for y, row in enumerate(glyph) for x, ch in enumerate(row) if ch == "A"}
    for (x, y) in on:
        for dx in (-1, 0, 1):
            for dy in (-1, 0, 1):
                n = (x + dx, y + dy)
                if n not in on and 0 <= n[0] < 10 and 0 <= n[1] < 10:
                    px[n] = (34, 34, 40, 230)
    for (x, y) in on:
        px[x, y] = (255, 255, 255, 255) if (x, y - 1) not in on else (226, 226, 232, 255)
    return img


def aura_mote(size):
    """A soft neutral mote; tinted per domain by the client (cloud motes), or with the
    legacy arcane colour by the legacy aura particle."""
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
                px[x, y] = (255, 255, 255, int(round(255 * t * t)))
    return img


# ----------------------------- monument inlays -------------------------------


def inlay(base, glyph, color, scale_px):
    """Sets a patron mark into the basalt like enamel in a carved groove: a dark groove all
    round, the enamel lit along its top-left edges and shaded along its bottom-right ones,
    and the stone's own grain kept faintly in it - the same light as the carved wheel."""
    w, h = base.size
    px = base.load()
    gw = len(glyph[0]) * scale_px
    gh = len(glyph) * scale_px
    k = w // 16
    x0, y0, x1, y1 = 4 * k, 4 * k, 12 * k, 11 * k
    gx = (x0 + x1 - gw) // 2
    gy = (y0 + y1 - gh) // 2
    on = set()
    for y, row in enumerate(glyph):
        for x, ch in enumerate(row):
            if ch == "A":
                for j in range(scale_px):
                    for i in range(scale_px):
                        on.add((gx + x * scale_px + i, gy + y * scale_px + j))
    stone = {p: px[p] for p in on}
    # The groove: one pixel of deep shadow round the mark, a second, softer one below and right.
    for (x, y) in on:
        for dx, dy, f in ((1, 0, .32), (-1, 0, .32), (0, 1, .32), (0, -1, .32), (1, 1, .32), (2, 1, .55), (1, 2, .55)):
            n = (x + dx, y + dy)
            if n not in on and 0 <= n[0] < w and 0 <= n[1] < h:
                r, g, b, a = px[n]
                px[n] = (int(r * f), int(g * f), int(b * f), a)
    ramp_ = ramp(color)
    for (x, y) in on:
        r, g, b, a = stone[(x, y)]
        grain = 0.88 + 0.24 * ((r + g + b) / 3 / 255)
        if (x - 1, y) not in on or (x, y - 1) not in on:
            tone = ramp_["L"]
        elif (x + 1, y) not in on or (x, y + 1) not in on:
            tone = ramp_["S"]
        else:
            tone = ramp_["B"]
        px[x, y] = (_clamp(tone[0] * grain), _clamp(tone[1] * grain), _clamp(tone[2] * grain), 255)
    return base


# ------------------------------ Lifewood use states ---------------------------

def _line(a, b):
    (x0, y0), (x1, y1) = a, b
    points = []
    dx, dy = abs(x1 - x0), -abs(y1 - y0)
    sx, sy = (1 if x0 < x1 else -1), (1 if y0 < y1 else -1)
    err = dx + dy
    while True:
        points.append((x0, y0))
        if (x0, y0) == (x1, y1):
            return points
        e2 = 2 * err
        if e2 >= dy:
            err += dy
            x0 += sx
        if e2 <= dx:
            err += dx
            y0 += sy


_STRING = (207, 198, 166, 255)
_TIP = (116, 116, 116, 255)
_SHAFT = [(94, 68, 57, 255), (126, 70, 20, 255), (112, 61, 25, 255), (131, 82, 46, 255)]
_FLETCH = [(168, 136, 112, 255), (161, 130, 108, 255)]
# The resting bow's string (a touch-up, art/weapons/touchups.json) and the resting crossbow's string.
_BOW_STRING = [(12, 3), (12, 4), (11, 5), (11, 6), (10, 7), (10, 8), (9, 9), (8, 10), (7, 11), (6, 12), (5, 13)]
_CROSSBOW_STRING = [(4, 4), (5, 5), (9, 8), (10, 9), (11, 10)]


def _bow_frame(rest, nock_x, tip_x):
    """The resting bow, its string drawn back to (nock_x, 7), an arrow from tip_x passing behind the limb."""
    img = rest.copy()
    px = img.load()
    for p in _BOW_STRING:
        px[p] = (0, 0, 0, 0)
    limb = {(x, y) for y in range(16) for x in range(16) if px[x, y][3]}
    for p in _line((12, 3), (nock_x, 7)) + _line((nock_x, 8), (5, 13)):
        if p not in limb:
            px[p] = _STRING
    for x in range(tip_x + 1, nock_x - 1):
        if (x, 7) not in limb:
            px[x, 7] = _SHAFT[x % len(_SHAFT)]
    px[tip_x, 7] = _TIP
    px[nock_x - 1, 7] = _FLETCH[0]
    px[nock_x - 1, 8] = _FLETCH[1]
    return img


def _crossbow_frame(rest, vertex):
    """The resting crossbow, its string bent back toward the latch at `vertex`, the body in front of it."""
    img = rest.copy()
    px = img.load()
    for p in _CROSSBOW_STRING:
        px[p] = (0, 0, 0, 0)
    body = {(x, y) for y in range(16) for x in range(16) if px[x, y][3]}
    for p in _line((4, 4), vertex) + _line(vertex, (11, 10)):
        if p not in body:
            px[p] = _STRING
    return img


def _firework(loaded):
    """The loaded crossbow with a firework rocket's red and white head and a spark in place of the bolt's tip."""
    img = loaded.copy()
    px = img.load()
    px[11, 2] = (214, 52, 44, 255)
    px[11, 3] = (236, 232, 220, 255)
    px[12, 1] = (250, 206, 70, 255)
    return img


def lifewood_frames(item_dir):
    """Intermediate draw and charge states derived from the reviewed rest, drawn and loaded sprites:
    the bow nocked and half drawn before its full draw; the crossbow's string at three steps
    before it latches; and the crossbow loaded with a firework."""
    rest_bow = Image.open(item_dir / "lifewood_bow.png").convert("RGBA")
    rest_crossbow = Image.open(item_dir / "lifewood_crossbow.png").convert("RGBA")
    loaded = Image.open(item_dir / "lifewood_crossbow_loaded.png").convert("RGBA")
    return {
        "lifewood_bow_pulling_0": _bow_frame(rest_bow, 10, 2),
        "lifewood_bow_pulling_1": _bow_frame(rest_bow, 12, 3),
        "lifewood_crossbow_pulling_0": _crossbow_frame(rest_crossbow, (7, 7)),
        "lifewood_crossbow_pulling_1": _crossbow_frame(rest_crossbow, (7, 8)),
        "lifewood_crossbow_pulling_2": _crossbow_frame(rest_crossbow, (8, 9)),
        "lifewood_crossbow_firework": _firework(loaded),
    }


# ------------------------- classic-density world set (O03) --------------------
# An optional built-in resource pack, "Runic Gods: Classic Density": the six world
# textures and the monument fronts authored at vanilla's 16x16 density - pixel art,
# not a downscale of the 64x64 originals, which stay the default and untouched.

import random as _random

def basalt(seed, base=(46, 52, 66), spread=10):
    rng = _random.Random(seed)
    img = Image.new("RGBA", (16, 16))
    px = img.load()
    for y in range(16):
        for x in range(16):
            n = rng.randint(-spread, spread)
            px[x, y] = tuple(max(0, min(255, c + n)) for c in base) + (255,)
    return img

STONE = (172, 160, 128)   # the wheel's carved stone
BRASS = (198, 152, 60)

def monument16():
    img = basalt("classic:monument")
    px = img.load()
    # Frame: the cap strip (rows 0-2) and plinth strip (rows 12-15) read as dressed stone courses.
    for x in range(16):
        px[x, 0] = (84, 90, 104, 255)
        px[x, 2] = (30, 34, 44, 255)
        px[x, 12] = (30, 34, 44, 255)
        px[x, 15] = (24, 27, 36, 255)
    for x in (3, 8, 13):
        px[x, 13] = (30, 34, 44, 255); px[x, 14] = (30, 34, 44, 255)
    for x in (1, 6, 11):
        px[x, 1] = (30, 34, 44, 255)
    # The eight-spoke wheel, centred in the pillar's window (x 3-12, y 3-11).
    cx, cy = 7.5, 7.0
    ring = [(4, 4), (5, 3), (6, 3), (7, 3), (8, 3), (9, 3), (10, 3), (11, 4), (12, 5), (12, 6), (12, 7), (12, 8), (12, 9),
            (11, 10), (10, 11), (9, 11), (8, 11), (7, 11), (6, 11), (5, 11), (4, 10), (3, 9), (3, 8), (3, 7), (3, 6), (3, 5)]
    for p in ring:
        px[p] = STONE + (255,)
    spokes = [(7, 4), (8, 4), (7, 10), (8, 10), (4, 7), (11, 7), (5, 5), (10, 5), (5, 9), (10, 9), (6, 6), (9, 6), (6, 8), (9, 8)]
    for p in spokes:
        px[p] = tuple(int(c * 0.86) for c in STONE) + (255,)
    for p in ((7, 7), (8, 7)):
        px[p] = (40, 44, 56, 255)       # hub socket
    for p in ((7, 6), (8, 6), (7, 8), (8, 8), (6, 7), (9, 7)):
        px[p] = tuple(int(c * 0.92) for c in STONE) + (255,)
    for p in ((5, 3), (10, 3), (12, 5), (12, 9), (10, 11), (5, 11), (3, 9), (3, 5)):
        px[p] = BRASS + (255,)          # brass studs at the octagon's corners
    # Light from the top left: lift the ring's upper-left run, darken the lower-right.
    for p in ring:
        x, y = p
        if px[p][:3] == STONE:
            f = 1.12 if (x + y) < 15 else 0.78
            px[p] = tuple(min(255, int(c * f)) for c in STONE) + (255,)
    return img

def front16(glyph, color):
    img = monument16()
    px = img.load()
    # The recessed panel over the window.
    for y in range(3, 12):
        for x in range(3, 13):
            r, g, b, a = px[x, y]
            edge = x in (3, 12) or y in (3, 11)
            f = 0.55 if edge else 0.72
            px[x, y] = (int(r * f), int(g * f), int(b * f), a)
    if glyph is None:
        return img
    ramp_ = ramp(color)
    on = {(4 + x, 3 + y) for y, row in enumerate(glyph) for x, ch in enumerate(row) if ch == "A"}
    for (x, y) in on:
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1), (1, 1)):
            n = (x + dx, y + dy)
            if n not in on and 3 <= n[0] <= 12 and 3 <= n[1] <= 11:
                r, g, b, a = px[n]
                px[n] = (int(r * .4), int(g * .4), int(b * .4), a)
    for (x, y) in on:
        if (x - 1, y) not in on or (x, y - 1) not in on:
            tone = ramp_["L"]
        elif (x + 1, y) not in on or (x, y + 1) not in on:
            tone = ramp_["S"]
        else:
            tone = ramp_["B"]
        px[x, y] = tone + (255,)
    return img

def ruined16():
    img = monument16()
    px = img.load()
    rng = _random.Random("classic:idol")
    # Weathered: duller stone, a missing spoke, cracks, dust and moss.
    for y in range(16):
        for x in range(16):
            r, g, b, a = px[x, y]
            grey = (r + g + b) // 3
            px[x, y] = (int(r * .7 + grey * .3), int(g * .7 + grey * .3), int(b * .7 + grey * .3), a)
    for p in ((10, 5), (11, 4), (12, 6), (9, 6)):
        px[p] = (40, 44, 52, 255)
    for p in ((2, 1), (3, 2), (3, 3), (4, 3), (13, 9), (14, 10), (14, 11), (7, 12), (6, 13), (6, 14)):
        px[p] = (18, 20, 26, 255)
    for p in ((1, 13), (2, 13), (2, 14), (12, 14), (13, 14), (13, 13), (0, 9), (15, 3)):
        px[p] = (76, 92, 52, 255)
    for _ in range(6):
        p = (rng.randrange(16), rng.randrange(16))
        px[p] = (120, 116, 104, 255)
    return img

def anchor16():
    img = Image.new("RGBA", (16, 16))
    px = img.load()
    rng = _random.Random("classic:anchor")
    bronze = (122, 82, 46)
    for y in range(16):
        for x in range(16):
            n = rng.randint(-8, 8)
            px[x, y] = tuple(max(0, min(255, c + n)) for c in (70, 48, 30)) + (255,)
    for i in range(16):
        for p, f in (((i, 0), 1.35), ((0, i), 1.25), ((i, 15), 0.6), ((15, i), 0.65), ((i, 5), 0.95), ((i, 10), 0.95), ((5, i), 0.95), ((10, i), 0.95)):
            px[p] = tuple(min(255, int(c * f)) for c in bronze) + (255,)
    for p in ((5, 5), (10, 5), (5, 10), (10, 10), (0, 0), (15, 0), (0, 15), (15, 15)):
        px[p] = (214, 170, 72, 255)
    gold = ramp((226, 182, 58))
    mark = ["######", "#....#", "#.##.#", "#.##.#", "#....#", "######"]
    for y, row in enumerate(mark):
        for x, ch in enumerate(row):
            if ch == "#":
                px[5 + x, 5 + y] = (gold["L"] if (x == 0 or y == 0) else gold["B"]) + (255,)
    return img

def soul_candle16():
    return paint([
        "................",
        ".......F........",
        "......FFF.......",
        "......FFF.......",
        ".......F........",
        "......WWW.......",
        "......WWW.......",
        "......WWW.......",
        "......WWWW......",
        "......WWW.......",
        "......WWW.......",
        ".....IIIII......",
        "......III.......",
        ".....I.I.I......",
        "....I..I..I.....",
        "................"],
        {"F": (96, 196, 255), "W": (226, 218, 196), "I": (58, 60, 70)},
        details=[
        "................",
        ".......h........",
        "......hcl.......",
        ".......c........",
        "................",
        ".......k........",
        "................",
        "........d.......",
        "................",
        "................",
        "......d.........",
        "........g.......",
        "................",
        "................",
        "................",
        "................"],
        detail_colors={"h": (236, 250, 255), "c": (190, 236, 255), "l": (64, 150, 230), "k": (30, 30, 34),
                "d": (196, 186, 160), "g": (90, 210, 255)})

def roots16():
    rng = _random.Random("classic:roots")
    mask = [
        "................",
        "................",
        "......R.........",
        ".....RR....R....",
        ".....R....RR....",
        "..R..R....R.....",
        "..RR.RR..RR..R..",
        "...R..R..R..RR..",
        "...RR.RR.R..R...",
        "....R..RRR.RR...",
        "....RR..RRRR....",
        ".R...RR.RRR..R..",
        ".RR...RRRR..RR..",
        "..RRR.RRRRRRR...",
        "RRRRRRRRRRRRRRR.",
        "................"]
    img = paint(mask, {"R": (110, 74, 40)})
    px = img.load()
    for p in ((5, 5), (10, 4), (2, 6), (12, 7), (8, 9), (6, 12), (13, 12)):
        if px[p][3]:
            px[p] = (86, 150, 60, 255)    # moss
    for p in ((6, 7), (10, 8), (4, 9), (9, 11)):
        if px[p][3]:
            px[p] = (236, 210, 70, 255)   # glowing sap
    return img

def bloom16():
    return paint([
        "................",
        "......P.P.......",
        ".....PPPPP......",
        "....PPPCPPP.....",
        ".....PPPPP......",
        "......P.P.......",
        ".......S........",
        "...LL..S........",
        "..LLLL.S..LL....",
        "...LLL.S.LLLL...",
        "......SS.LLL....",
        ".......S........",
        "......SS........",
        ".......S........",
        "......SSS.......",
        "................"],
        {"P": (240, 244, 228), "C": (232, 180, 40), "S": (70, 130, 50), "L": (64, 160, 70)},
        details=[
        "................",
        "................",
        "................",
        ".......c........",
        "................",
        "................",
        "................",
        "................",
        "...v............",
        "...........v....",
        "................",
        "................",
        "................",
        "................",
        "................",
        "................"],
        detail_colors={"c": (255, 226, 96), "v": (150, 220, 120)})


def classic_density(patrons):
    """The pack's textures by name; `patrons` maps each monument deity to (glyph, colour), or None for an
    uncarved panel."""
    out = {"monument": monument16(), "ruined_idol": ruined16(), "construct_anchor": anchor16(),
           "soul_candle": soul_candle16(), "lifewood_roots": roots16(), "healing_bloom": bloom16()}
    for deity, mark in patrons.items():
        out[f"monument_front_{deity}"] = front16(*(mark if mark else (None, None)))
    return out
