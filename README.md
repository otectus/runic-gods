# Runic Gods 0.4.0 — The Living Pantheon

Runic Gods is a datapack-first divine progression and religious worldbuilding mod for Minecraft, shipping with full core feature parity on **both** platforms:

- **Minecraft 1.20.1 — Forge** (`runic_gods-0.4.0.jar`, Java 17)
- **Minecraft 1.21.1 — NeoForge** (`runic_gods-neoforge-1.21.1-0.4.0.jar`, Java 21)

## What's in Runic Gods

- **The Living Pantheon (`0.4.0`):** Explore biome-matched **Roadside Shrines** and **Temple Sanctuaries** (with hidden reliquaries and **Inscribed Steles**), meet robed **Temple Acolytes**, perform server-authoritative **Staged Ceremonies** that ignite nearby **Sacred Braziers**, complete multi-stage **Divine Quests**, experience periodic **Divine Omens**, rise through eight **Religious Orders**, shape **Settlement Patronage**, and unlock 3-tier **Weapon Attunement**.
- **Faith & Worship:** Bind to one of eight distinct patron gods at a monument you raise—or stay unaffiliated and still visit shrines, read lore, and earn peaceful visitor respite. Prayer, offerings, ceremonies, and devotion objectives advance you through four tiers of blessings and 33 monument rituals.
- **Leaving & Rivalry:** Departing a patron is a deliberate, previewed three-phase trial with domain-specific finales, atonement, and a way back through ruined idols.
- **Standalone Avatars & Weapons:** Every god has a 3D animated GeckoLib avatar with telegraphed attacks, phases, multiplayer scaling, and pity-backed personal rewards. Challenge avatars directly inside worldgen **Temple Sanctuaries**, via Home Monument **Challenge Rites**, or atop **BrassAmber Battletowers** (Forge 1.20.1).
- **Datapacks & Extensibility:** Gods, devotion, offering rules, sacred sites, quests, omens, orders, recipes, loot, and structures are JSON/NBT data-driven with atomic fail-closed validation.

The in-game **Divine Codex** teaches all of this in thirteen searchable chapters (including new Living Pantheon entries for Sacred Sites, Staged Ceremonies, Quests & Omens, Religious Orders & Acolytes, and Weapon Attunement). The server writes each god's reference page and the world's active rules directly from its live definitions.

## Documentation

Full guides for players, server owners, and modpack authors live in [the documentation index](docs/README.md):

- [Getting Started](docs/GETTING_STARTED.md) — installation (Forge 1.20.1 & NeoForge 1.21.1), dependencies, controls, and your first ten minutes
- [The Living Pantheon](docs/LIVING_PANTHEON.md) — sacred sites, staged ceremonies, ceremonial items, divine quests, omens, religious orders, temple acolytes, settlement patronage, and weapon attunement
- [The Pantheon](docs/THE_PANTHEON.md) — all eight patron gods, alignment bonuses, curses, and offerings
- [Monuments & Worship](docs/MONUMENTS_AND_WORSHIP.md) — building monuments, prayer, devotion tiers, and the Divine Codex
- [Rituals](docs/RITUALS.md) — all 33 tier rituals across every patron god
- [Avatars & Weapons](docs/AVATARS_AND_WEAPONS.md) — Temple Sanctuary summoning, Challenge Rites, Battletowers, divine weapons, and attunement
- [Departure & Rivalry](docs/DEPARTURE_AND_RIVALRY.md) — apostasy trials, scars, atonement, and patron rivalries
- [Commands](docs/COMMANDS.md), [Configuration](docs/CONFIGURATION.md), [Compatibility](docs/COMPATIBILITY.md), [Pack Authors](docs/PACK_AUTHORS.md), and [FAQ & Troubleshooting](docs/FAQ.md)

## The Pantheon

| God | Domain | Religious Order | Rivals (primary / secondary) | Trial finale |
|---|---|---|---|---|
| **Aurex** | Creation | Guild of the Golden Anvil | Umbriel / Chronyx | Mend the broken construct |
| **Chronyx** | Time | Keepers of the Hourglass | Aurex / Meridian | Run the seeded route |
| **Khelr** | War | Vanguard of the Warblade | Viren / Meridian | Duel the champion |
| **Meridian** | Order | Magistrates of the Civic Seal | Umbriel / Nyxara | Keep the edict |
| **Mortyss** | Death | Wardens of the Quiet Ledger | Viren / Nyxara | Escort the lost soul |
| **Nyxara** | Arcana | Scholars of the Veil | Meridian / Mortyss | Speak the arcane sequence |
| **Umbriel** | Chaos | Fools of the Shifting Die | Meridian / Aurex | The coin flip |
| **Viren** | Life | Circle of the Verdant Root | Mortyss / Aurex | Replant the withered grove |

## Requirements

| Platform | Loader & Java | Required Dependencies | Protocol |
|---|---|---|---|
| **Minecraft 1.20.1 (Forge)** | Forge `47.2.0`–`47.x`, Java `17` | **GeckoLib** `4.8.3+`, **Lodestone** `1.20.1-1.6.4.1` (file `6213794`), **Curios** `5.9.1+1.20.1` | Protocol `8` |
| **Minecraft 1.21.1 (NeoForge)** | NeoForge `21.1.150`–`21.1.x`, Java `21` | **GeckoLib** `4.8.3+` (Lodestone & Curios not required) | Protocol `8` |

Everything else is optional and self-reported via `/runic_gods admin integrations` (MCA Reborn & MCA add-ons, Townstead, Runic Skills, RPG Lore, Guide Tome, Iron's Spells 'n Spellbooks, Ars Nouveau, Ars 'n Spells, Magic NPCs, Immersive workshops, FTB Teams, Jade, JEI, playerAnimator, Simply Swords, Corpse, Petting, Recruits, and Forge-only integrations such as BrassAmber Battletowers, Runic Classes, Runic Races, and Immersive Wool). See the full [Cross-Loader Compatibility Matrix](docs/COMPATIBILITY.md).

## Configuration

| File | Location | Scope |
|---|---|---|
| Common | `config/runic_gods/runic_gods-common.toml` | Read on both sides (`integrations.*`, `babtIntegration.*`, boss & debug toggles); keep identical across a pack. |
| Client | `config/runic_gods/runic_gods-client.toml` | HUD layout/toggles, codex reading layout, particle tier/budgets, animations, accessibility. Editable in-game via Display Settings. |
| Server | `<world>/serverconfig/runic_gods/runic_gods-server.toml` | Gameplay policy (`progression.profile`, `livingPantheon.*`, binding, blessings, offerings, devotion, rituals, challenge, rewards, apostasy, rivalry). |

The [configuration reference](docs/CONFIGURATION.md) is generated directly from `RunicGodsConfig.java`.

## Upgrading

Worlds from `0.2.x` and `0.3.x` (Forge 1.20.1) upgrade in place automatically: player records migrate to **schema 4** and world state migrates to **schema 6** with zero data loss. Always back up your world before upgrading. See [Compatibility & Upgrading](docs/COMPATIBILITY.md#upgrading-from-02x--03x-to-040).

## Building and verifying

```bash
# Forge 1.20.1 (root checkout, Java 17)
./gradlew build
./gradlew test
./gradlew runGameTestServer
python3 tools/validate_resources.py
python3 tools/config_reference.py --check

# NeoForge 1.21.1 (neoforge-1.21.1 branch/worktree, Java 21)
./gradlew build
./gradlew test
./gradlew runGameTestServer
python3 tools/validate_resources.py
python3 tools/config_reference.py --check
```
