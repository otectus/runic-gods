#!/usr/bin/env python3
"""Generate the GameTest arena structure template for Runic Gods.

Writes a gzipped NBT structure template (24x12x24) with a solid stone floor at
y=0 and air everywhere above it, so every game test starts from a clean, flat
arena. Stdlib only - no third-party NBT library.

Usage: python tools/gen_gametest_arena.py
"""

import gzip
import os
import struct

# NBT tag ids
TAG_END = 0
TAG_INT = 3
TAG_STRING = 8
TAG_LIST = 9
TAG_COMPOUND = 10

DATA_VERSION = 3465  # Minecraft 1.20.1
SIZE_X, SIZE_Y, SIZE_Z = 24, 12, 24

OUT_PATH = os.path.join(
    "src", "main", "resources", "data", "runic_gods", "structures", "gametest_arena.nbt"
)


def string_payload(value):
    raw = value.encode("utf-8")
    return struct.pack(">H", len(raw)) + raw


def named(tag_id, name, payload):
    return struct.pack(">B", tag_id) + string_payload(name) + payload


def int_payload(value):
    return struct.pack(">i", value)


def list_payload(element_type, payloads):
    return struct.pack(">Bi", element_type, len(payloads)) + b"".join(payloads)


def int_list_payload(values):
    return list_payload(TAG_INT, [int_payload(v) for v in values])


def compound_payload(named_tags):
    return b"".join(named_tags) + struct.pack(">B", TAG_END)


def build_palette():
    entries = []
    for block_name in ("minecraft:stone", "minecraft:air"):
        entries.append(compound_payload([named(TAG_STRING, "Name", string_payload(block_name))]))
    return list_payload(TAG_COMPOUND, entries)


def build_blocks():
    entries = []
    for x in range(SIZE_X):
        for y in range(SIZE_Y):
            for z in range(SIZE_Z):
                state = 0 if y == 0 else 1  # 0 = stone floor, 1 = air
                entries.append(compound_payload([
                    named(TAG_LIST, "pos", int_list_payload([x, y, z])),
                    named(TAG_INT, "state", int_payload(state)),
                ]))
    return list_payload(TAG_COMPOUND, entries)


def build_root():
    body = compound_payload([
        named(TAG_INT, "DataVersion", int_payload(DATA_VERSION)),
        named(TAG_LIST, "size", int_list_payload([SIZE_X, SIZE_Y, SIZE_Z])),
        named(TAG_LIST, "palette", build_palette()),
        named(TAG_LIST, "blocks", build_blocks()),
        named(TAG_LIST, "entities", list_payload(TAG_END, [])),
    ])
    # Unnamed root compound, as vanilla StructureTemplate.save writes it.
    return named(TAG_COMPOUND, "", body)


def main():
    out = os.path.abspath(OUT_PATH)
    os.makedirs(os.path.dirname(out), exist_ok=True)
    with gzip.open(out, "wb") as handle:
        handle.write(build_root())
    print("wrote {} ({} bytes)".format(out, os.path.getsize(out)))


if __name__ == "__main__":
    main()
