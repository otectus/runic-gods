"""Semantic audit of the mod's resources: everything the game would only report at runtime.

    python tools/validate_resources.py           # report problems, exit non-zero on any error

Checks, without a running game:
  - every JSON file under src/main/resources parses;
  - item/block models point at textures that exist, blockstates at models that exist;
  - recipes, tags, loot tables and advancements name only runic_gods items/blocks that are registered;
  - advancement parents exist and their triggers are vanilla or this mod's own;
  - every translation key the data files use (advancements, curse messages) exists in en_us.json;
  - god definitions: rivals, offering validators, weapons, rigs, skins, devotion files and trial finales resolve;
  - the example datapacks under docs/examples parse and cross-reference the same way, so the documented
    custom god keeps working (CustomGodExampleTest compiles it against the real rules).
  - the Divine Codex (assets/runic_gods/codex): every chapter and entry names translated text, real items and
    recipes the mod ships, chapters that exist and see-also entries that exist (CodexContentTest checks the same).
  - sounds.json: every subtitle is translated, our own sound files exist, and a reference into the minecraft
    namespace names a real vanilla file or event. Vanilla's files are not where its event names suggest
    (block.anvil.land plays random/anvil_land.ogg), so the vanilla side is checked against the 1.20.1 asset
    index when ForgeGradle has downloaded one, and reported as unchecked otherwise.

The registered ids are read from the registry classes, so the audit needs no build. Vanilla ids
(minecraft:*) and other mods' ids are assumed valid; tags (#...) are checked only when they are this mod's.
"""
from __future__ import annotations

import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / "src/main/resources"
ASSETS = RES / "assets/runic_gods"
DATA = RES / "data/runic_gods"
REGISTRY = ROOT / "src/main/java/com/otectus/runic_gods/registry"
EXAMPLES = ROOT / "docs/examples"
PACK_FORMAT = 15
MOD = "runic_gods"
FINALES = {"mend", "route", "duel", "edict", "escort", "sequence", "gamble", "grove", "legacy"}
OWN_TRIGGERS = {"runic_gods:god_defeated", "runic_gods:milestone"}

errors: list[str] = []
warnings: list[str] = []


def error(where: Path | str, message: str) -> None:
    errors.append(f"{rel(where)}: {message}")


def warn(where: Path | str, message: str) -> None:
    warnings.append(f"{rel(where)}: {message}")


def rel(path: Path | str) -> str:
    try:
        return Path(path).resolve().relative_to(ROOT).as_posix()
    except ValueError:
        return str(path)


def registered(file: str) -> set[str]:
    source = (REGISTRY / file).read_text(encoding="utf-8")
    return set(re.findall(r'\.register\("([a-z0-9_]+)"', source))


ITEMS = registered("ModItems.java") | registered("ModBlocks.java")
BLOCKS = registered("ModBlocks.java")


def load_all() -> dict[Path, object]:
    loaded = {}
    for path in sorted([*RES.rglob("*.json"), *EXAMPLES.rglob("*.json"), *EXAMPLES.glob("*/pack.mcmeta")]):
        try:
            loaded[path] = json.loads(path.read_text(encoding="utf-8"))
        except (json.JSONDecodeError, UnicodeDecodeError) as exc:
            error(path, f"invalid JSON: {exc}")
    return loaded


def own_item(raw: str, where: Path, context: str) -> None:
    if not isinstance(raw, str) or raw.startswith("#"):
        return
    namespace, _, path = raw.partition(":") if ":" in raw else ("minecraft", "", raw)
    if namespace == MOD and path not in ITEMS:
        error(where, f"{context} names unregistered item '{raw}'")


def check_models(files: dict[Path, object]) -> None:
    textures = ASSETS / "textures"
    for path, model in files.items():
        if ASSETS / "models" not in path.parents or not isinstance(model, dict):
            continue
        for key, texture in model.get("textures", {}).items():
            if not isinstance(texture, str) or texture.startswith("#"):
                continue
            namespace, _, name = texture.partition(":") if ":" in texture else ("minecraft", "", texture)
            if namespace == MOD and not (textures / f"{name}.png").exists():
                error(path, f"texture '{texture}' ({key}) does not exist")
        parent = model.get("parent")
        if isinstance(parent, str) and parent.startswith(MOD + ":"):
            if not (ASSETS / "models" / f"{parent.split(':', 1)[1]}.json").exists():
                error(path, f"parent model '{parent}' does not exist")
    for path, state in files.items():
        if ASSETS / "blockstates" not in path.parents or not isinstance(state, dict):
            continue
        variants = []
        for value in state.get("variants", {}).values():
            variants.extend(value if isinstance(value, list) else [value])
        for part in state.get("multipart", []):
            apply = part.get("apply", [])
            variants.extend(apply if isinstance(apply, list) else [apply])
        for variant in variants:
            model = variant.get("model") if isinstance(variant, dict) else None
            if isinstance(model, str) and model.startswith(MOD + ":"):
                if not (ASSETS / "models" / f"{model.split(':', 1)[1]}.json").exists():
                    error(path, f"model '{model}' does not exist")
    for item in sorted(registered("ModItems.java")):
        if not (ASSETS / "models/item" / f"{item}.json").exists():
            warn(ASSETS / "models/item", f"registered item '{item}' has no item model")


def walk_items(node: object, where: Path, context: str) -> None:
    if isinstance(node, dict):
        for key in ("item", "result"):
            value = node.get(key)
            if isinstance(value, str):
                own_item(value, where, context)
        for value in node.values():
            walk_items(value, where, context)
    elif isinstance(node, list):
        for value in node:
            walk_items(value, where, context)


def check_data(files: dict[Path, object], lang: dict[str, str]) -> None:
    advancements = {p.relative_to(DATA / "advancements").with_suffix("").as_posix()
                    for p in files if DATA / "advancements" in p.parents}
    for path, data in files.items():
        if DATA not in path.parents:
            continue
        section = path.relative_to(DATA).parts[0]
        if section in ("recipes", "loot_tables"):
            walk_items(data, path, section[:-1])
        elif section == "tags" and isinstance(data, dict):
            kind = path.relative_to(DATA / "tags").parts[0]
            for value in data.get("values", []):
                raw = value.get("id") if isinstance(value, dict) else value
                if not isinstance(raw, str):
                    continue
                if raw.startswith("#"):
                    tag = raw[1:]
                    if tag.startswith(MOD + ":"):
                        target = DATA / "tags" / kind / f"{tag.split(':', 1)[1]}.json"
                        if not target.exists():
                            error(path, f"tag reference '{raw}' does not exist")
                elif raw.startswith(MOD + ":"):
                    pool = BLOCKS if kind == "blocks" else ITEMS if kind == "items" else None
                    if pool is not None and raw.split(":", 1)[1] not in pool:
                        error(path, f"tag value '{raw}' is not registered")
        elif section == "advancements" and isinstance(data, dict):
            parent = data.get("parent")
            if isinstance(parent, str) and parent.startswith(MOD + ":") and parent.split(":", 1)[1] not in advancements:
                error(path, f"parent advancement '{parent}' does not exist")
            display = data.get("display", {})
            icon = display.get("icon", {}).get("item")
            if icon:
                own_item(icon, path, "icon")
            for field in ("title", "description"):
                key = display.get(field, {}).get("translate") if isinstance(display.get(field), dict) else None
                if key and key not in lang:
                    error(path, f"{field} key '{key}' is not translated")
            for name, criterion in data.get("criteria", {}).items():
                trigger = criterion.get("trigger", "")
                if not trigger.startswith("minecraft:") and trigger not in OWN_TRIGGERS:
                    error(path, f"criterion '{name}' uses unknown trigger '{trigger}'")
            for recipe in data.get("rewards", {}).get("recipes", []):
                if recipe.startswith(MOD + ":") and not (DATA / "recipes" / f"{recipe.split(':', 1)[1]}.json").exists():
                    error(path, f"rewards unknown recipe '{recipe}'")


def resolve(raw: str, namespace: str = MOD) -> str:
    return raw if ":" in raw else f"{namespace}:{raw}"


def example_packs() -> list[Path]:
    return sorted(path.parent for path in EXAMPLES.glob("*/pack.mcmeta"))


def content_roots() -> list[tuple[str, Path]]:
    """(namespace, <data>/<namespace>/runic_gods) for the mod and every example pack."""
    roots = [(MOD, DATA / MOD)]
    for pack in example_packs():
        for namespace in sorted((pack / "data").iterdir()):
            if (namespace / "runic_gods").is_dir():
                roots.append((namespace.name, namespace / "runic_gods"))
    return roots


def check_examples(files: dict[Path, object]) -> None:
    for pack in example_packs():
        meta = files.get(pack / "pack.mcmeta")
        if not isinstance(meta, dict) or meta.get("pack", {}).get("pack_format") != PACK_FORMAT:
            error(pack / "pack.mcmeta", f"pack_format must be {PACK_FORMAT} (Minecraft 1.20.1 data packs)")
        for path, data in files.items():
            if pack / "data" not in path.parents:
                continue
            parts = path.relative_to(pack / "data").parts
            if len(parts) > 1 and parts[1] in ("recipes", "loot_tables"):
                walk_items(data, path, parts[1][:-1])


def check_gods(lang: dict[str, str]) -> None:
    roots = content_roots()
    gods = {f"{ns}:{path.stem}": (ns, root, path) for ns, root in roots for path in (root / "gods").glob("*.json")}
    validators = {f"{ns}:{p.stem}" for ns, root in roots for p in (root / "offering_validators").glob("*.json")}
    for god_id, (namespace, root, path) in sorted(gods.items()):
        god = json.loads(path.read_text(encoding="utf-8"))
        if resolve(god.get("id", ""), namespace) != god_id:
            error(path, f"declares id '{god.get('id')}' but lives in {path.name}")
        for role in ("primary", "secondary"):
            rival = god.get("rivals", {}).get(role)
            if rival and resolve(rival, namespace) not in gods:
                error(path, f"{role} rival '{rival}' is not a defined god")
        validator = god.get("worship", {}).get("offering", {}).get("validator")
        if validator and resolve(validator, namespace) not in validators:
            error(path, f"offering validator '{validator}' does not exist")
        boss = god.get("boss", {})
        weapon = boss.get("weapon_id")
        if weapon:
            own_item(weapon, path, "boss.weapon_id")
        rig = boss.get("rig", "god_boss")
        if namespace == MOD or rig != "god_boss":
            for folder, suffix in (("geo", ".geo.json"), ("animations", ".animation.json")):
                if not (ASSETS / folder / f"{rig}{suffix}").exists():
                    warn(path, f"rig '{rig}' has no {folder}/{rig}{suffix}; the shared rig is used")
        for key in ("skin_texture", "enraged_skin_texture"):
            texture = boss.get(key)
            if texture and texture.startswith(MOD + ":"):
                if not (ASSETS / texture.split(":", 1)[1]).exists():
                    error(path, f"boss.{key} '{texture}' does not exist")
        curse_key = god.get("apostasy", {}).get("latent_curse", {}).get("curse_message_key")
        if curse_key and curse_key not in lang and namespace == MOD:
            error(path, f"curse message key '{curse_key}' is not translated")
        finale = god.get("apostasy", {}).get("trials", {}).get("finale")
        if finale and finale not in FINALES:
            error(path, f"unknown trial finale '{finale}'")
        devotion = root / "devotion" / path.name
        if not devotion.exists():
            warn(path, "no devotion file: the god has no objectives, vow or feat")
        elif resolve(json.loads(devotion.read_text(encoding="utf-8")).get("god", ""), namespace) != god_id:
            error(devotion, f"names a god other than {god_id}")


def check_codex(files: dict[Path, object], lang: dict[str, str]) -> None:
    codex = ASSETS / "codex"
    chapters, entries = {}, {}
    for path, data in files.items():
        if codex not in path.parents or not isinstance(data, dict):
            continue
        folder = path.relative_to(codex).parts[0]
        key = f"{MOD}:{path.stem}"
        (chapters if folder == "chapters" else entries)[key] = (path, data)

    def item(raw, path, what):
        rid = raw if ":" in raw else f"minecraft:{raw}"
        if rid.startswith(MOD + ":") and rid.split(":", 1)[1] not in ITEMS:
            error(path, f"{what} names unregistered item '{raw}'")

    def text(key, path, what):
        if key and key not in lang:
            error(path, f"{what} key '{key}' is not translated")

    for cid, (path, data) in chapters.items():
        item(data.get("icon", ""), path, "icon")
        text(f"{MOD}.codex.chapter.{path.stem}", path, "chapter title")
        text(f"{MOD}.codex.chapter.{path.stem}.desc", path, "chapter description")
    for eid, (path, data) in entries.items():
        chapter = data.get("chapter", "")
        chapter = chapter if ":" in chapter else f"{MOD}:{chapter}"
        if chapter not in chapters:
            error(path, f"names unknown chapter '{chapter}'")
        item(data.get("icon", ""), path, "icon")
        text(f"{MOD}.codex.entry.{path.stem}", path, "entry title")
        for page in data.get("pages", []):
            text(page.get("text"), path, "page text")
            text(page.get("title"), path, "page title")
            for raw in ([page["item"]] if "item" in page else page.get("items", [])):
                item(raw, path, "spotlight")
            for raw in ([page["recipe"]] if "recipe" in page else page.get("recipes", [])):
                rid = raw if ":" in raw else f"minecraft:{raw}"
                ns, name = rid.split(":", 1)
                if ns == MOD and not (DATA / "recipes" / f"{name}.json").exists():
                    error(path, f"draws missing recipe '{raw}'")
        for target in data.get("see_also", []):
            tid = target if ":" in target else f"{MOD}:{target}"
            if tid not in entries:
                error(path, f"see_also names unknown entry '{target}'")


def vanilla_sounds() -> tuple[set[str], set[str]] | None:
    """(event names, sound file paths) of vanilla 1.20.1, from ForgeGradle's asset cache, or None."""
    cache = Path.home() / ".gradle/caches/forge_gradle/assets"
    index_path = cache / "indexes/5.json"
    if not index_path.is_file():
        return None
    try:
        objects = json.loads(index_path.read_text(encoding="utf-8"))["objects"]
        entry = objects["minecraft/sounds.json"]["hash"]
        events = json.loads((cache / "objects" / entry[:2] / entry).read_text(encoding="utf-8"))
    except (OSError, KeyError, json.JSONDecodeError):
        return None
    files = {key[len("minecraft/sounds/"):-len(".ogg")] for key in objects
             if key.startswith("minecraft/sounds/") and key.endswith(".ogg")}
    return set(events), files


def check_sounds(files: dict[Path, object], lang: dict[str, str]) -> None:
    path = ASSETS / "sounds.json"
    sounds = files.get(path)
    if not isinstance(sounds, dict):
        return
    vanilla = vanilla_sounds()
    if vanilla is None:
        warn(path, "no local 1.20.1 asset index; minecraft sound references were not checked")
    for event, body in sounds.items():
        if not isinstance(body, dict):
            error(path, f"{event}: not an object")
            continue
        subtitle = body.get("subtitle")
        if subtitle and subtitle not in lang:
            error(path, f"{event}: subtitle '{subtitle}' is not translated")
        for sound in body.get("sounds", []):
            name, kind = (sound, "file") if isinstance(sound, str) else (sound.get("name"), sound.get("type", "file"))
            if not isinstance(name, str):
                error(path, f"{event}: sound entry without a name")
                continue
            namespace, _, target = name.partition(":") if ":" in name else ("minecraft", "", name)
            if namespace == MOD:
                if kind == "event":
                    if target not in sounds:
                        error(path, f"{event}: names unknown event '{name}'")
                elif not (ASSETS / "sounds" / f"{target}.ogg").is_file():
                    error(path, f"{event}: sound file '{name}' does not exist")
            elif namespace == "minecraft" and vanilla is not None:
                events, oggs = vanilla
                if kind == "event" and target not in events:
                    error(path, f"{event}: '{name}' is not a vanilla sound event")
                elif kind != "event" and target not in oggs:
                    error(path, f"{event}: vanilla file 'sounds/{target}.ogg' does not exist"
                                f" (reference the event with \"type\": \"event\")")


def main() -> int:
    files = load_all()
    lang_path = ASSETS / "lang/en_us.json"
    lang = files.get(lang_path, {}) if isinstance(files.get(lang_path), dict) else {}
    check_models(files)
    check_data(files, lang)
    check_examples(files)
    check_gods(lang)
    check_codex(files, lang)
    check_sounds(files, lang)
    for line in warnings:
        print(f"WARN  {line}")
    for line in errors:
        print(f"ERROR {line}")
    print(f"validate_resources: {len(files)} JSON files, {len(ITEMS)} registered items, "
          f"{len(errors)} error(s), {len(warnings)} warning(s)")
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())
