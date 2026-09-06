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
| Aurex | `runic_gods:worldshaper_hammer` | golden sword |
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
- **Boss persistence** — health percentage and phase survive chunk reload/restart
- **4-tier blessing system** (Initiate / Devout / Exalted / Ascendant)
- **Favor decay and rival pressure** between opposing gods
- **Apostasy system** — latent curses, cumulative scars, 3-phase trials
- **Per-god loot tables** with first-kill deity sigil and signature weapon drops (repeat rolls with pity timer)
- **Optional integrations** with Iron's Spells n' Spellbooks and SimplySwords (graceful vanilla fallback)

## Requirements

- Minecraft 1.20.1 (only)
- Forge 47.2.0–47.x
- GeckoLib 4.8.3–4.x (required)
- Java 17
- Dedicated server supported

### Integrations

Auto-detected if installed:
- **BrassAmber Battletowers** (`ba_bt`) — god bosses replace tower golems (see *Boss spawns*)
- Iron's Spells n' Spellbooks — boss spellcasting
- SimplySwords — boss weapons
- Jade / Curios / JEI

## Build

```
./gradlew build
```

Output JAR: `build/libs/runic_gods-<version>.jar`

Tests and validation:

```
./gradlew test                    # Run 142 JUnit tests
./gradlew runGameTestServer       # Run 40 Forge GameTests
python tools/gen_dev_art.py --check   # Verify development art
python C:\Projects\.mcmod-tools\check_mod.py runic-gods  # Consistency check
```

CI runs on Ubuntu, Windows, and macOS (`.github/workflows/build.yml`).

## Configuration

All config files live under `config/runic_gods/`:

```
config/runic_gods/
  runic_gods-common.toml   Main mod config (divinity, worship, boss, BABT integration, loot, VFX, etc.)
  runic_gods-server.toml   Server-side config (UI, apostasy trials)
```

### Config fields

**COMMON** (all multipliers and toggles are applied on top of per-god JSON values):

| Field | Default | Notes |
|-------|---------|-------|
| `allowApostasy` | true | Enable the apostasy/scar system |
| `apostasyCooldownDays` | 21 | Cooldown between apostasy events (0–3650) |
| `favorDecayPausedWhilePraying` | true | Favor decay stops during active prayer |
| `prayerReconcileIntervalTicks` | 20 | Server sends prayer sync packet (client interpolates) |
| `rivalPressureEnabled` | true | Master toggle for rival pressure effects |
| `primaryRivalPressureMultiplier` | 1.0 | Multiplier for primary rival pressure (0.0–100.0) |
| `secondaryRivalPressureMultiplier` | 0.5 | Multiplier for secondary rival pressure (0.0–100.0) |
| `allowMonumentBreaking` | false | Allow monument blocks to break (creative/operator always can) |
| `bossDifficultyMultiplier` | 1.0 | Global multiplier on boss HP and damage (0.1–5.0: 0.5=Easy, 1.0=Normal, 1.5=Hard, 2.0=Nightmare) |
| `bossSpawnTriggerRange` | 8.0 | Distance in blocks to trigger boss spawn (4.0–32.0) |
| `bossSpawnAnimationEnabled` | true | Play rising-from-ground spawn animation |
| `bossScreenEffectsEnabled` | true | Enable camera shake and screen vignette during fights |
| `worshipVfxEnabled` | true | Enable particle effects for prayer, offerings, tier-ups |
| `monumentAmbientParticles` | true | Enable ambient particles around monuments |
| `playerAnimationsEnabled` | true | Enable player body animations during rituals (requires playerAnimator) |
| `bossAmbientParticlesEnabled` | true | Enable ambient floating particles around bosses |
| `bossesEnabled` | true | Master toggle for the boss encounter system |
| `bossRespawnDelayMultiplier` | 1.0 | Multiplies each god's JSON `respawn_delay_ticks` (0.0–100.0) |
| `sigilSummonEnabled` | true | Allow deity sigil to call a rematch at the god's tower |
| `babtIntegrationEnabled` | true | Master switch for BrassAmber Battletowers integration |
| `babtWildcardChance` | 0.10 | Bypass biome mapping and roll uniformly from all gods (0.0–1.0) |
| `dropIronsScrollChance` | 0.15 | Drop chance for Iron's Spells scrolls (0.0–1.0) |
| `locatorCooldownTicks` | 100 | Cooldown between relic uses (0–72000) |
| `locatorCraftingEnabled` | true | Enable locator crafting recipes |
| `multiplayerScalingEnabled` | true | Enable party scaling for boss encounters |
| `scalingHealthCoefficient` | 0.55 | Health scaling coefficient (0.0–5.0) |
| `scalingHealthExponent` | 0.75 | Health scaling exponent (0.1–2.0) |
| `scalingDamageCoefficient` | 0.15 | Damage scaling coefficient (0.0–5.0) |
| `debugBossSpawning` | false | Log boss spawn events at INFO level |
| `telemetryCsvEnabled` | false | Append CSV rows to `<gamedir>/runic_gods/telemetry/encounters.csv` |
| `debugModCompat` | false | Log mod compatibility at INFO instead of DEBUG |
| `strictDataValidation` | true | Reject god definitions that fail validation (false loads degraded) |

**CLIENT** (vfx section):

| Field | Default | Notes |
|-------|---------|-------|
| `particleTier` | FULL | Client particle budget (FULL, REDUCED ~45%, MINIMAL none) |

**SERVER** (ui and apostasy sections):

| Field | Default | Notes |
|-------|---------|-------|
| `enableHud` | true | Enable divine status HUD overlay |
| `enableApostasyTrials` | true | Enable apostasy trial phases |

### Boss spawns

God bosses replace BrassAmber Battletower golems. When a BABT tower is cleared and its golem would spawn, Runic Gods intercepts the spawn and manifests a god in the golem's place. Assignment is data-driven via `boss.spawn_tags` in each god's JSON.

**Spawn tag scheme** (`boss/spawn_tags`):

- Tower types: `tower:land`, `tower:ocean`, `tower:core`, `tower:nether`, `tower:end`, `tower:sky`, `tower:any`
- Biomes: `biome:jungle`, `biome:forest`, `biome:savanna`, `biome:badlands`, `biome:sandy`, `biome:hot`, `biome:taiga`, `biome:snowy`, `biome:cold`, `biome:swamp`, `biome:mushroom`, `biome:mountain`, `biome:hill`, `biome:plains`
- Optional weight: `biome:plains=2` (default 1)

Example (Aurex spawns in creation-themed biomes and land towers):

```json
"spawn_tags": [
  "tower:land",
  "tower:ocean",
  "tower:sky",
  "biome:savanna",
  "biome:badlands",
  "biome:sandy",
  "biome:hot",
  "biome:mountain=2",
  "biome:hill=2",
  "biome:plains=2"
]
```

Wildcard roll (default `babtWildcardChance` 10%): On any tower, bypass the tag mapping and roll uniformly across all gods — prevents monotony.

## Datapack schema

All new keys with types and defaults; validation behaviour is strict by default (`strictDataValidation` config flag):

### `boss` object

| Key | Type | Default | Notes |
|-----|------|---------|-------|
| `max_health` | double | 300.0 | Boss max HP |
| `armor` | double | 8.0 | Boss armor value |
| `attack_damage` | double | 10.0 | Boss melee damage |
| `movement_speed` | double | 0.3 | Boss movement speed |
| `knockback_resistance` | double | 0.5 | Knockback resistance (0–1) |
| `weapon_id` | string | `minecraft:iron_sword` | Boss weapon item ID |
| `fallback_weapon_id` | string | `minecraft:iron_sword` | Fallback if weapon_id is missing |
| `boss_bar_color` | string | `purple` | Boss bar color (purple, red, green, blue, yellow, white, pink) |
| `boss_bar_overlay` | string | `progress` | Boss bar overlay (progress, notched_6, notched_10, notched_12, notched_20) |
| `skin_texture` | string | `runic_gods:textures/entity/boss_default.png` | Boss texture resource location |
| `enraged_skin_texture` | string | null | Optional enraged phase texture |
| `rig` | string | `god_boss` | GeckoLib geometry/animation pair name; resolves to `<godNamespace>:geo/<rig>.geo.json` and `animations/<rig>.animation.json`. If either is missing, client falls back to shared `god_boss` rig and logs once. |
| `combat_archetype` | string | `runic_gods:melee` | Combat behavior type (melee, ranged_bow, ranged_crossbow, caster) |
| `ability_profile` | string | domain-derived or `runic_gods:default` | Spell/ability pool identifier |
| `loot_table` | string | `runic_gods:entities/god_boss_<god_id>` | Loot table ID |
| `signature_weapon_repeat_chance` | double | 0.25 | Probability weapon drops on repeat kills |
| `signature_weapon_pity` | int | 3 | Missed rolls before weapon is guaranteed |
| `spell_pool` | array | [] | Array of spell entries (see below) |
| `spell_cooldown_ticks` | int | 35 | Ticks between spell casts |
| `leash_radius` | double | 32.0 | Arena radius to tether boss |
| `respawn_delay_ticks` | int | 72000 | Ticks until boss respawns after death |
| `accessories` | array | [] | Item IDs worn as accessories |
| `phases` | object | `{}` | Phase configuration (see below) |
| `encounter` | object | `{}` | Encounter-specific rules (domain-dependent; see *Encounters*) |
| `spawn_tags` | array | `["tower:any"]` | Tag-based spawn pool assignment |

### `spell_pool` entry

| Key | Type | Default | Notes |
|-----|------|---------|-------|
| `spell_id` | string | required | Iron's Spells spell ID (e.g., `irons_spellbooks:divine_smite`) |
| `min_level` | int | 1 | Spell minimum level |
| `max_level` | int | 1 | Spell maximum level |
| `weight` | int | 1 | Relative frequency in random selection |
| `range` | double | 16.0 | Range at which the boss uses the spell (blocks) |
| `fallback_ability` | string | optional | Domain-scoped ability ID (e.g., `runic_gods:creation/shockwave`) for vanilla fallback |
| `telegraph_ticks` | int | 15 | Tick duration for attack telegraph (animation/sound cue) |
| `requires_los_at_release` | bool | false | Spell only casts if target is line-of-sight |
| `tracking` | string | `target` | Tracking mode (target, locked_position, none) |
| `interruptible` | bool | false | Spell can be interrupted by damage |
| `recovery_ticks` | int | 0 | Recovery ticks after spell ends |

### `phases` object

| Key | Type | Default | Notes |
|-----|------|---------|-------|
| `enrage_health_percent` | double | 0.25 | Health threshold to trigger enrage phase (0–1) |
| `enrage_damage_multiplier` | double | 1.0 | Damage multiplier in enraged state; the eight built-in gods set both to 1.0; the final phase changes only the action rate, and a datapack that sets a value above 1.0 opts back into the old stat boost |
| `enrage_speed_multiplier` | double | 1.0 | Speed multiplier in enraged state; the eight built-in gods set both to 1.0; the final phase changes only the action rate, and a datapack that sets a value above 1.0 opts back into the old stat boost |
| `final_phase_action_rate_multiplier` | double | 1.2 | Action rate multiplier when entering final phase (can be ≤1.0) |

### `encounter` object

Domain-specific rules. Per-god profiles define available keys (read the four Battle 8b profiles and 8 Battle 8c profiles in `boss/ability/profile/`):

- **Creation** (Aurex): `wall_interval_ticks`, `wall_anchor_count`, `anchor_ttl_ticks`, `pulse_interval_ticks`, `pulse_lift`, `beam_link_range`, `beam_interval_ticks`, `beam_damage_mult`
- **Time** (Chronyx): time-based phase transitions and action rate scaling
- **War** (Khelr): melee charge distances and positioning
- **Order** (Meridian): rules about field/arena geometry
- **Death** (Mortyss): summon rules and debuff mechanics
- **Arcana** (Nyxara): spell pool weighting
- **Chaos** (Umbriel): randomized behavior
- **Life** (Viren): healing/regen thresholds

See the 8 god JSONs under `src/main/resources/data/runic_gods/runic_gods/gods/` for concrete examples.

## Encounters

Eight distinct boss types with unique mechanics, phase transitions, and counterplay.

| God | Combat Archetype | Domain | Phase 2 Trigger | Counterplay |
|-----|------------------|--------|-----------------|-------------|
| **Aurex** (Creation) | Melee | creation | 25% health | Destroy energy beams linking construct anchors; interrupt wall formations |
| **Chronyx** (Time) | Melee | time | 25% health | Manage temporal slowdown windows; exploit locked positions |
| **Khelr** (War) | Melee | war | 25% health | Dodge charge attacks; control arena positioning |
| **Meridian** (Order) | Melee | order | 25% health | Disrupt ordered attack patterns; exploit geometry |
| **Mortyss** (Death) | Melee | death | 25% health | Avoid death mark effect; manage summon count |
| **Nyxara** (Arcana) | Caster | arcana | 25% health | Interrupt spell casts; counter arcane effects |
| **Umbriel** (Chaos) | Melee | chaos | 25% health | Adapt to randomized behavior; manage chaos debuffs |
| **Viren** (Life) | Ranged (bow) | life | 25% health | Close distance when healing; manage lifewood summons |

Each god's `encounter` JSON object contains domain-specific rules (wall spawning, pulse effects, summon counts, etc.). Full details are in the god definition files and the corresponding `BossAbilityProfile` implementation.

## Loot and progression

### First kill

When a player kills a god boss for the first time:
- **Deity sigil** drops (8 fragments crafted around the god's locator recipe)
- **Divine weapon** (god-specific, with right-click ability and NBT cooldown tracking)
- Vanilla loot (vanilla item drops defined in the god's loot table)

### Repeat kills

On subsequent kills:
- Signature weapon rolls with `signature_weapon_repeat_chance` (default 0.25)
- If the roll misses, `missesSinceWeapon` counter increments
- After `signature_weapon_pity` (default 3) misses, weapon is guaranteed on next kill
- Vanilla loot rolls normally

Progress is stored per player in world saved data (`worldstate/GodWorldState.java`, `BossProgress` record).

### Deity sigil and rematch

Craft a deity sigil (8 rune fragments + god's locator item around a central item in crafting grid). Use at the god's tower to force a rematch:
- Boss respawns immediately if dead and `sigilSummonEnabled` is true
- Sigil is consumed
- Full reset of the boss encounter state (health, phase, etc.)

### Loot conditions

Loot tables can use the `runic_gods:mod_loaded` condition (value: `"modid"`) for conditional drops. Example: "drop this only if Iron's Spells is loaded". Provided for datapack authors to extend loot without Java.

### Advancements

New advancements under `data/runic_gods/advancements/` with trigger `runic_gods:god_defeated` (fire on boss death).

## Commands

All commands require permission level 2 (`/runic_gods`). God-id arguments (`setrune`, `boss spawn`, `boss kill`, `boss locate`, `boss info`, `boss state`) accept either the bare god id (e.g., `aurex`) or the fully namespaced id (e.g., `runic_gods:aurex`, or custom-namespace datapack gods):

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
| `boss state <god_id>` | Show live encounter state (state, ticks, phase, scaled players) |
| `boss progress <player> [reset]` | Show a player's kill/weapon-miss history per god, or reset it |
| `boss respawnall` | Force respawn all dead bosses |
| `validate` | Re-run load-time validation and show diagnostics |

## Datapack Extensibility

Custom gods are fully supported. Drop a JSON at `data/<namespace>/runic_gods/gods/<god_id>.json` (schema version 2); it merges with the default pantheon on reload. Custom gods participate in:

- **Worship**: Binding, blessings (all 4 tiers), favor decay, prayer/offering cooldowns
- **Rivalry**: Pressure effects and event pools
- **Apostasy**: Latent curses, scars, and trial phases
- **Boss encounters**: All combat mechanics, spellcasting, loot
- **Tower spawning**: Via `boss.spawn_tags` (wildcard roll includes custom gods)
- **Rendering**: Per-god skins, boss bar colors, damage effects
- **Localization**: Display name and description keys

To participate in the biome-aware tower mapping, custom gods must be added to the hard-coded assignment rules in `compat/BiomeGodMapper.java` (or rely on the 10% wildcard roll to place them randomly).

## Development Art

All textures are development art generated from `tools/gen_dev_art.py`. A manifest is at `src/main/resources/assets/runic_gods/textures/dev_art_manifest.json`. Skins carry a vertical "DEV" label in an unused UV area; items carry a corner checker stamp.

## Notes

- The mod id is `runic_gods`. Any leftover `spells_n_gods` references in older docs or external wikis are from the pre-rename codebase.
- Pre-release: world-save compatibility is not preserved across versions. Start fresh worlds.
