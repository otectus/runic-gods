"""Generate the configuration reference from ForgeConfigSpec declarations."""
from pathlib import Path
import argparse
import re

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "src/main/java/com/otectus/runic_gods/config/RunicGodsConfig.java"
CONFIG_DIR = SOURCE.parent
OUTPUT = ROOT / "docs/CONFIGURATION.md"
INTRO = """# Configuration

Generated from `RunicGodsConfig.java`; run `python tools/config_reference.py --check` to detect drift. Keys include their TOML section; the description is the comment written into the TOML file.

## Files and reload timing

| Scope | Path | Synced | Takes effect |
| --- | --- | --- | --- |
| Common | `config/runic_gods/runic_gods-common.toml` | Keep identical across client and server | Restart after changing common values (except live-read checks where noted) |
| Client | `config/runic_gods/runic_gods-client.toml` | Client only (each player chooses their own) | Immediately when saved or changed in-game via Display Settings / Mod Config |
| Server | `<world>/serverconfig/runic_gods/runic_gods-server.toml` | Server authoritative; NeoForge syncs to connecting clients | When saved / reloaded (`ConfigReloadHandler` re-derives online players' scars and effects) |

To apply the same server configuration to every new world automatically, place your customized `runic_gods-server.toml` inside `defaultconfigs/runic_gods/runic_gods-server.toml` in the instance or server root.

## Progression profiles

`progression.profile` expands into concrete rules (`FaithPolicy`). Run `/runic_gods admin config effective` in-game to print the active resolved rules. Switching profiles converts each player's remaining deadlines to the new clock on their next settlement without resetting favor, tiers, or scars.

| Rule | `ADVENTURER` (new worlds) | `CLASSIC` (upgraded 0.2.x worlds) | `CUSTOM` |
| --- | --- | --- | --- |
| Maintenance clock | `ONLINE` (play time) | `REAL_TIME` (wall clock) | `progression.custom.maintenanceClock` |
| Offline favor decay | `false` | `true` (capped by `worship.favorOfflineCatchUpHours`) | `progression.custom.offlineDecay` |
| Prayer renews grace | `true` | `false` (offerings and devotion only) | `progression.custom.prayerMaintains` |
| Faith-change cooldown | `30` minutes of play | `divinity.apostasyCooldownDays` (`21` real days) | `progression.custom.faithCooldownMinutes` |
| Latent curse duration | `20` minutes of play | Each god's `duration_hours` (`72h` built-in) | `progression.custom.curseMinutes` (`0` = god's own) |
| Curse severity & trial finale | Softened (nonlethal) + god's own finale | Full god curse + `legacy` pursuer finale | `progression.custom.classicDepartures` |
| Ritual cooldowns | Session-scale (`adventurer_cooldown`) | Daily/weekly (`cooldown`) | `progression.custom.classicRitualCooldowns` |

Client VFX controls further restrict the common presentation switches. Minecraft's particle setting and distance/emission budgets also apply. Essential danger outlines remain visible at every tier and with cosmetic Lodestone emission disabled (Lodestone itself remains a required dependency on Forge 1.20.1; NeoForge 1.21.1 uses native vanilla VFX emitters and does not require Lodestone). Screen shake and flashes default off. See [Pack Authors](PACK_AUTHORS.md#vfx-profiles) for VFX profile authoring and fallback rules, and [Commands](COMMANDS.md) for `/runic_gods admin config effective`.

Boss difficulty explicitly scales base health and damage; the default remains `1.0`. `data.strictDataValidation = true` retains the entire previous snapshot on any definition error. Anonymous encounter telemetry (`debug.telemetryCsvEnabled`) is opt-in and written off the server thread to `runic_gods/telemetry/encounters.csv`.
"""

STRING = re.compile(r'"((?:[^"\\]|\\.)*)"')


def call_args(text: str, start: int) -> tuple[str, int]:
    """The raw argument text of the call whose '(' is at text[start], honouring string literals."""
    depth, i = 0, start
    in_string = False
    while i < len(text):
        c = text[i]
        if in_string:
            if c == "\\":
                i += 1
            elif c == '"':
                in_string = False
        elif c == '"':
            in_string = True
        elif c == "(":
            depth += 1
        elif c == ")":
            depth -= 1
            if depth == 0:
                return text[start + 1:i], i + 1
        i += 1
    raise ValueError("unbalanced call")


def split_args(raw: str) -> list[str]:
    parts, depth, current, in_string = [], 0, [], False
    i = 0
    while i < len(raw):
        c = raw[i]
        if in_string:
            current.append(c)
            if c == "\\" and i + 1 < len(raw):
                current.append(raw[i + 1])
                i += 1
            elif c == '"':
                in_string = False
        elif c == '"':
            in_string = True
            current.append(c)
        elif c in "([{":
            depth += 1
            current.append(c)
        elif c in ")]}":
            depth -= 1
            current.append(c)
        elif c == "," and depth == 0:
            parts.append("".join(current).strip())
            current = []
        else:
            current.append(c)
        i += 1
    if current:
        parts.append("".join(current).strip())
    return parts


def enum_constants(name: str) -> str:
    path = CONFIG_DIR / f"{name}.java"
    if not path.exists():
        return name
    body = path.read_text(encoding="utf-8-sig")
    block = body[body.index("{", body.index(f"enum {name}")) + 1:]
    block = re.sub(r"/\*.*?\*/", "", block, flags=re.S)
    block = re.sub(r"//[^\n]*", "", block)
    constants = re.split(r"[;}]", block, maxsplit=1)[0]
    return ", ".join(re.findall(r"\b([A-Z][A-Z0-9_]*)\b(?=\s*(?:\(|,|$))", constants.strip()))


TOKEN = re.compile(r'builder\.push\("([^"]+)"\)|builder\.pop\(\)|\.comment\(|\.(define(?:Enum|InRange|ListAllowEmpty|List)?)\(')


def generate():
    source = SOURCE.read_text(encoding="utf-8-sig")
    sections = re.split(r"public static final class (Common|Client|Server) \{", source)
    output = [INTRO.rstrip()]
    for index in range(1, len(sections), 2):
        name, body = sections[index:index + 2]
        output += [f"\n## {name}\n", "| TOML key | Default | Accepted values | Description |",
                   "| --- | --- | --- | --- |"]
        path, comment, position = [], "", 0
        while True:
            match = TOKEN.search(body, position)
            if not match:
                break
            if match.group(1):
                path.append(match.group(1))
                position = match.end()
                continue
            if match.group(0) == "builder.pop()":
                path.pop()
                position = match.end()
                continue
            raw, position = call_args(body, match.end() - 1)
            if match.group(0) == ".comment(":
                # Each literal is one TOML comment line; indented continuations read as one sentence here.
                comment = re.sub(r"\s+", " ", " ".join(s.replace('\\"', '"') for s in STRING.findall(raw))).strip()
                continue
            kind = match.group(2)
            arguments = split_args(raw)
            # A key is a string literal, or a one-element List.of("key") path.
            key = STRING.search(arguments[0]).group(1)
            default = arguments[1] if len(arguments) > 1 else ""
            if default in ("List::of", "List.of()", "() -> List.of()"):
                default = "List.of()"
            elif default.startswith("() ->"):
                default = default[5:].strip()
            if kind == "defineInRange":
                allowed = f"{arguments[2]} to {arguments[3]}"
            elif kind == "defineEnum":
                enum = default.split(".")[0]
                default = default.split(".")[-1]
                allowed = enum_constants(enum)
            elif kind in ("defineList", "defineListAllowEmpty"):
                default = "[]" if default == "List.of()" else "[" + ", ".join(STRING.findall(default)) + "]"
                allowed = "list of strings"
            else:
                allowed = "true, false" if default in ("true", "false") else "value"
            description = comment.replace("|", "\\|")
            output.append(f"| `{'.'.join(path + [key])}` | `{default}` | {allowed} | {description} |")
            comment = ""
        if path:
            raise ValueError(f"Unbalanced configuration sections in {name}")
    return "\n".join(output) + "\n"


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args()
    expected = generate()
    if args.check:
        if not OUTPUT.exists() or OUTPUT.read_text(encoding="utf-8") != expected:
            raise SystemExit("Configuration reference is stale; run tools/config_reference.py")
        print("Configuration reference matches Forge declarations")
    else:
        OUTPUT.write_text(expected, encoding="utf-8")
        print(f"Wrote {OUTPUT.relative_to(ROOT)}")
