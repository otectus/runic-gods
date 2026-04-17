# Runic Gods (Forge 1.20.1)

Runic Gods is a datapack-first divine framework for the Runecraft modpack. Players bind themselves to a patron deity, earn favor through prayer and offerings, unlock tiered blessings, and face consequences for apostasy. God bosses manifest at the top of BrassAmber Battletowers — which god spawns depends on the tower type, the biome, and a weighted roll. Each god has an animated boss guardian, themed loot, and rivalry mechanics. Gods are fully data-driven via JSON.

## The Pantheon

| God | Divine Domain | Rivals (primary / secondary) |
|-----|---------------|------------------------------|
| Aurex | Creation | Umbriel / Chronyx |
| Chronyx | Time | Aurex / Meridian |
| Khelr | War | Viren / Meridian |
| Meridian | Order | Umbriel / Nyxara |
| Mortyss | Death | Viren / Nyxara |
| Nyxara | Arcana | Meridian / Mortyss |
| Umbriel | Chaos | Meridian / Aurex |
| Viren | Life | Mortyss / Aurex |

Canonical data lives in `src/main/resources/data/runic_gods/runic_gods/gods/*.json` (schema 2). The mod loads these on world start and datapack `/reload`.

### Divine Weapons

Each god's boss drops a unique divine weapon with a right-click ability and passive effects. Cooldowns are tracked per-weapon via NBT.

| God | Weapon ID | Fallback |
|-----|-----------|----------|
| Aurex | `runic_gods:warhammer_of_creation` | golden sword |
| Chronyx | `runic_gods:chrono_rapier` | diamond sword |
| Khelr | `runic_gods:warblade_of_khelr` | netherite sword |
| Meridian | `runic_gods:gavel_of_order` | iron sword |
| Mortyss | `runic_gods:soul_scythe` | diamond hoe |
| Nyxara | `runic_gods:staff_of_the_veil` | diamond sword |
| Umbriel | `runic_gods:entropy_blade` | diamond sword |
| Viren | `runic_gods:lifewood_bow` | bow |

### Divine Relics

Each god has a craftable relic that reveals the location of its assigned Battletower. Recipes live in `src/main/resources/data/runic_gods/recipes/`:

`arcane_prism` · `chaos_die` · `civic_seal` · `death_bell` · `forge_compass` · `temporal_dial` · `verdant_seed` · `war_horn_shard`

## Features

- **8 gods** with distinct worship mechanics, blessings, rivalries, and apostasy consequences
- **GeckoLib-animated boss entities** that manifest at BrassAmber Battletower tops instead of BABT's stock golems
- **Biome-aware god assignment** — which god claims a tower depends on tower type (Land / Ocean / Core / Nether / End / Sky) and biome, with a configurable wildcard roll for variety
- **Boss phase system** (Idle / Combat / Enraged) with configurable enrage thresholds
- **Arena leash AI** keeps bosses tethered to their tower spawn point
- **Boss respawn system** with configurable timers and chunk-aware deferred spawning
- **4-tier blessing system** (Initiate / Devout / Exalted / Ascendant)
- **Favor decay and rival pressure** between opposing gods
- **Apostasy system** — latent curses, cumulative scars, 3-phase trials
- **Per-god loot tables**
- **Optional integrations** with Iron's Spells n' Spellbooks and SimplySwords (graceful vanilla fallback)

## Requirements

- Minecraft 1.20.1
- Forge 47.2.0+
- GeckoLib 4.8.3+ (required)
- Java 17

### Integrations

Auto-detected if installed:
- **BrassAmber Battletowers** (`ba_bt`) — god bosses replace tower golems (see *Boss spawns*)
- Iron's Spells n' Spellbooks (boss spellcasting)
- SimplySwords (boss weapons)
- Jade / Curios / JEI

## Build

```
./gradlew build
```

Output JAR: `build/libs/runic_gods-<version>.jar`

If `JAVA_HOME` doesn't point at JDK 17, the build uses `org.gradle.java.home` from `gradle.properties`.

## Configuration

All config files live under `config/runic_gods/`:

```
config/runic_gods/
  runic_gods-common.toml   Main mod config (divinity, worship, boss, BABT integration, loot, VFX, etc.)
  runic_gods-server.toml   Server-side config (UI, apostasy trials)
```

### Boss spawns

God bosses replace BrassAmber Battletower golems. When a BABT tower is cleared and its golem would spawn, Runic Gods intercepts the spawn and manifests a god in the golem's place. Assignment weights:

- **Land towers** — weighted by biome (Viren in forests; Mortyss in cold taiga; Meridian in plains; Khelr/Chronyx in deserts and savannas; Umbriel in swamps; Aurex/Khelr in mountains).
- **Core / Nether towers** — Khelr and Mortyss (fire + death themes).
- **End towers** — Nyxara and Umbriel (arcana + chaos).
- **Ocean / Sky towers** — uniform roll across all 8 gods.
- A configurable **wildcard chance** (default 10%) bypasses the biome mapping on any tower and rolls uniformly — prevents monotony.

Tunables live in the `babtIntegration` section of `runic_gods-common.toml`:
- `enabled` — master switch for BABT integration (default `true`).
- `wildcardChance` — probability of bypassing the biome mapping (default `0.10`).

If BABT isn't installed, the integration is silently inert and god bosses can still be spawned manually via `/runic_gods boss spawn <god_id>`.

## Project Layout

```
src/main/java/com/otectus/runic_gods/
  apostasy/       Apostasy handler, latent curses, scar effects, trials
  binding/        God binding logic
  boss/           GodBossEntity, GeckoLib model/renderer, AI goals, phase system
  capability/     PlayerDivinityCapability, blessing state, scar data
  client/         Client-side rendering, HUD overlays, particles
  command/        /runic_gods command tree
  compat/         Mod integrations (BrassAmber Battletowers, Iron's Spells, SimplySwords, Jade)
  config/         ForgeConfigSpec (common + server)
  content/        Blocks (MonumentBlock, RuinedIdolBlock, RuneItem)
  data/           GodDefinition records, RunicGodsDataManager (JSON reload)
  effect/         Custom mob effects
  favor/          Favor calculation and tier progression
  item/           Divine weapons, GodLocatorItem (relics), RunicFragmentItem
  monument/       Monument abilities dispatcher
  network/        SimpleChannel packets
  offering/       Offering processing and validators
  prayer/         Prayer mechanics
  registry/       DeferredRegister for entities, items, blocks, particles
  rivalry/        God rivalry pressure system
  worldstate/     GodWorldState (SavedData), TowerAssignment

src/main/resources/data/runic_gods/
  runic_gods/gods/         8 god definition JSONs (schema 2)
  runic_gods/monuments/    Monument palette JSONs
  runic_gods/events/       Rival event pool JSONs
  runic_gods/effects/      Tier effect JSONs
  runic_gods/offering_validators/
  loot_tables/entities/    Per-god boss loot tables
  recipes/                 Divine relic crafting recipes
  tags/                    Item tags

src/main/resources/assets/runic_gods/
  geo/ animations/         GeckoLib boss geometry & animations
  models/ textures/        Item/block/entity models & textures
  lang/en_us.json          Localization
  particles/ sounds.json   Particle and sound definitions
```

## Commands

All commands require permission level 2 (`/runic_gods`):

| Command | Description |
|---------|-------------|
| `listgods` | List all loaded gods |
| `setrune <god_id>` | Give yourself a rune for a god |
| `getstatus` | Show your divine status, favor, and tier |
| `setfavor <amount>` | Set your favor value |
| `unbind` | Remove your god binding |
| `setstate <state>` | Set blessing state (ACTIVE, HALTED, etc.) |
| `refreshoffering` | Reset offering cooldown timer |
| `apostasy` | Force apostasy from your current god |
| `clearcurse` | Remove active latent curse |
| `clearscars` | Remove all apostasy scars |
| `scarstatus` | Show scar count and cumulative penalties |
| `fullreset` | Reset all divine data |
| `boss spawn <god_id>` | Spawn a god boss at your location |
| `boss kill <god_id>` | Kill a god's boss |
| `boss locate <god_id>` | Show the coordinates of the tower assigned to a god |
| `boss info <god_id>` | Show boss alive status and respawn timer |
| `boss respawnall` | Force respawn all dead bosses |

## Datapack Extensibility

Gods are loaded from `data/<namespace>/runic_gods/gods/<god_id>.json` (schema version 2). Each god JSON defines:

- Display info (name, gender, domains, divine domain, philosophy)
- Binding config (rune item, monument block + variant + skin profile)
- Favor thresholds and decay rate
- Worship mechanics (prayer cooldowns, offering validator, grace hours)
- 4 blessing tiers with effects and monument abilities
- Rival pressure (primary/secondary rivals, effect penalties, event pools)
- Apostasy consequences (latent curse, scar modifiers, 3-phase trials)
- Boss config (HP, armor, damage, speed, weapon, spell pool, phases, respawn delay)

To add a custom god, drop a JSON at the path above in your datapack; it merges with the default pantheon on reload. Custom gods participate in the biome → god mapping via the `BiomeGodMapper` rules (currently hard-coded for the 8 built-in deities; custom gods will show up in the uniform wildcard pool).

## Notes

- The mod id is `runic_gods`. Any leftover `spells_n_gods` references in older docs or external wikis are from the pre-rename codebase.
- Pre-release: world-save compatibility is not preserved across rename commits. Start fresh worlds for now.
