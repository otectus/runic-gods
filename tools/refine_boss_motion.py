#!/usr/bin/env python3
"""Maintain shared rig hinges and bounded secondary motion; edits JSON, never raster art.

All clips remain animation.god_boss.*, damage continues to use server timing.
Run from any directory: python tools/refine_boss_motion.py
"""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1] / "src/main/resources/assets/runic_gods"
PROFILES = {
    # breath duration, cape range, wing range, posture lean, asymmetry
    "god_boss": (4.0, 3, 3, 0, 0),
    "aurex": (4.4, 2, 2, -2, 0),
    "chronyx": (5.2, 2, 3, 0, 1),
    "khelr": (3.0, 4, 2, 5, 0),
    "meridian": (4.8, 1, 1, -1, 0),
    "mortyss": (5.6, 5, 4, 3, 1),
    "nyxara": (4.6, 4, 5, -2, 1),
    "umbriel": (3.8, 4, 4, 2, 3),
    "viren": (4.2, 5, 6, 1, 1),
}


def frames(length, values):
    return {f"{length * i / (len(values)-1):.4f}": value for i, value in enumerate(values)}


def rotation(length, first, middle, last=None):
    return {"rotation": frames(length, [first, middle, first if last is None else last])}


def refine(rig, profile):
    duration, cape, wing, lean, asymmetric = profile
    geo_path = ROOT / "geo" / f"{rig}.geo.json"
    geo = json.loads(geo_path.read_text(encoding="utf-8"))
    bones = geo["minecraft:geometry"][0]["bones"]
    by_name = {bone["name"]: bone for bone in bones}
    by_name["body"]["pivot"] = [0, 12, 0]
    wings = by_name["wings"]
    # Independent hinges preserve original cube UVs and the public `wings` visibility parent.
    if "wing_left" not in by_name:
        cubes = wings.pop("cubes", [])
        for side, sign in (("left", 1), ("right", -1)):
            selected = [cube for cube in cubes if (cube["origin"][0] + cube["size"][0] / 2) * sign >= 0]
            bones.append({"name": f"wing_{side}", "parent": "wings",
                          "pivot": [sign * 2, 22, 2], "cubes": selected})
    # Match the accessory attachment at the shoulders instead of bending around the waist.
    by_name["cloak"]["pivot"] = [0, 23, 2]
    geo["minecraft:geometry"][0]["description"]["visible_bounds_width"] = 4
    geo["minecraft:geometry"][0]["description"]["visible_bounds_height"] = 4
    geo_path.write_text(json.dumps(geo, indent=2) + "\n", encoding="utf-8")

    path = ROOT / "animations" / f"{rig}.animation.json"
    data = json.loads(path.read_text(encoding="utf-8"))
    clips = data["animations"]
    idle = clips["animation.god_boss.idle"]
    old_length = idle["animation_length"]
    for channels in idle["bones"].values():
        for channel, keys in list(channels.items()):
            if isinstance(keys, dict):
                channels[channel] = {f"{float(time) / old_length * duration:.4f}": value for time, value in keys.items()}
    idle["animation_length"] = duration
    idle["bones"]["body"] = rotation(duration, [lean, 0, 0], [lean + 1.5, 0, 0])
    idle["bones"]["cloak"] = rotation(duration, [cape, 0, 0], [cape + 2, asymmetric, 0])
    idle["bones"]["wing_left"] = rotation(duration, [0, -wing, 0], [1, -wing * 2, 1])
    idle["bones"]["wing_right"] = rotation(duration, [0, wing, 0], [-1, wing * 2 + asymmetric, -1])
    idle["bones"]["tail"] = rotation(duration, [3, -cape, 0], [5, cape, 0])

    for name, clip in clips.items():
        channels = clip.get("bones", {})
        length = clip.get("animation_length", 1)
        # Decorative forward translations caused blade contact and the visible feet to leave
        # the authoritative hitbox. World translation belongs exclusively to server movement.
        if name not in ("animation.god_boss.spawn_emerge", "animation.god_boss.death"):
            position = channels.get("root", {}).get("position", {})
            if isinstance(position, dict):
                for value in position.values():
                    if isinstance(value, list):
                        value[0] = value[2] = 0
                        value[1] = max(-0.4, min(0.4, value[1]))
        if name.endswith(".walk"):
            channels["body"] = rotation(length, [lean + 2, -2, 0], [lean + 2, 2, 0])
            channels["cloak"] = rotation(length, [cape + 7, -1, 0], [cape + 11, 1, 0])
            channels["wing_left"] = rotation(length, [1, -wing * 2, 1], [3, -wing * 2 - 2, 1])
            channels["wing_right"] = rotation(length, [1, wing * 2, -1], [3, wing * 2 + 2, -1])
        elif not clip.get("loop", False) and not name.endswith((".death", ".spawn_emerge")):
            channels["cloak"] = rotation(length, [cape, 0, 0], [cape + 6, asymmetric, 0])

    # Shield and casting states hold their active silhouette until the server clears them.
    shield = clips["animation.god_boss.shield_activate"]
    shield["bones"]["left_arm"] = rotation(shield["animation_length"], [0, 0, 0], [-75, -25, 35], [-80, -25, 35])
    shield["bones"]["right_arm"] = rotation(shield["animation_length"], [0, 0, 0], [-40, 10, -15], [-40, 10, -15])
    shield["bones"]["body"] = rotation(shield["animation_length"], [lean, 0, 0], [lean + 4, -8, 0], [lean + 4, -8, 0])
    cast = clips["animation.god_boss.attack_cast"]
    for channels in cast["bones"].values():
        keys = channels.get("rotation")
        if isinstance(keys, dict) and len(keys) > 1:
            times = sorted(keys, key=float)
            keys[times[-1]] = keys[times[-2]]
    if rig == "viren":
        # Reuse the existing cast contract for bow draw; custom rigs keep their fallback pose.
        cast["bones"]["right_arm"] = rotation(cast["animation_length"], [-20, 0, 0], [-92, -12, -4], [-92, -12, -4])
        cast["bones"]["left_arm"] = rotation(cast["animation_length"], [-15, 0, 0], [-96, 42, 8], [-96, 42, 8])
        cast["bones"]["head"] = rotation(cast["animation_length"], [0, 0, 0], [-4, -8, 0], [-4, -8, 0])
    # Death is visible during vanilla's twenty-tick removal window; no thirty-tick clip is cut off.
    death = clips["animation.god_boss.death"]
    old_death_length = death["animation_length"]
    for channels in death["bones"].values():
        for channel, keys in list(channels.items()):
            if isinstance(keys, dict):
                channels[channel] = {f"{float(time) / old_death_length:.4f}": value for time, value in keys.items()}
    death["animation_length"] = 1.0
    death["bones"]["cloak"] = rotation(1, [cape, 0, 0], [cape + 14, 0, 0], [4, 0, 0])
    path.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")


if __name__ == "__main__":
    for name, specification in PROFILES.items():
        refine(name, specification)
    print(f"Refined {len(PROFILES)} shared-compatible rigs and animation sets")
