# Pack Author Guide

Runic Gods is designed around datapacks and optional resource packs. Custom gods added via datapack receive full pantheon integration: binding recipes, monuments, blessings, monument rituals, devotion objectives/vows/feats, Challenge Rite and Battletower avatars, Divine Codex patron pages, and JEI subtypes—without writing Java.

> **Working example pack:** A complete, tested example datapack (**Halvane**, `runic_example:halvane`) lives in [`examples/halvane-datapack`](examples/halvane-datapack) and is compiled automatically on every build by `CustomGodExampleTest` and `tools/validate_resources.py`. Copy that folder into `<world>/datapacks/` and run `/reload` to test it in-game.

## Datapack and resource-pack layout

`pack_format` for Minecraft `1.20.1` is **`15`**.

| Content | Path (1.20.1 Forge) | Path (1.21.1 NeoForge) | Reload method | Schema |
|---|---|---|---|---|
| God definition | `data/<ns>/runic_gods/gods/<name>.json` | same | `/reload` | `3` |
| Devotion definition | `data/<ns>/runic_gods/devotion/<name>.json` | same | `/reload` | `1` |
| Offering validator | `data/<ns>/runic_gods/offering_validators/<name>.json` | same | `/reload` | `1`–`2` |
| Sacred Site definition | `data/<ns>/runic_gods/sacred_sites/<name>.json` | same | `/reload` | `1` |
| Divine Quest definition | `data/<ns>/runic_gods/quests/<name>.json` | same | `/reload` | `1` |
| Divine Omen definition | `data/<ns>/runic_gods/omens/<name>.json` | same | `/reload` | `1` |
| Religious Order definition | `data/<ns>/runic_gods/orders/<name>.json` | same | `/reload` | `1` |
| Monument presentation (optional) | `data/<ns>/runic_gods/monuments/<name>.json` | same | `/reload` | `1` |
| Shared effect (optional) | `data/<ns>/runic_gods/effects/<name>.json` | same | `/reload` | `1` |
| Structure NBT templates | `data/<ns>/structures/<name>.nbt` | `data/<ns>/structure/<name>.nbt` | Worldgen / `/reload` | — |
| Recipes (bind rune, sigil, token) | `data/<ns>/recipes/*.json` | `data/<ns>/recipe/*.json` | `/reload` | — |
| Loot tables | `data/<ns>/loot_tables/**/*.json` | `data/<ns>/loot_table/**/*.json` | `/reload` | — |
| Tags (items, blocks, entities) | `data/<ns>/tags/<plural>/*.json` | `data/<ns>/tags/<singular>/*.json` | `/reload` | — |
| VFX profile (resource pack) | `assets/<ns>/vfx/<name>.json` | same | `F3+T` | — |
| Custom boss rig (resource pack) | `assets/<ns>/geo/<rig>.geo.json` + `animations/<rig>.animation.json` | same | `F3+T` | — |
| Boss skin / acolyte robe (resource pack) | `assets/<ns>/textures/entity/*.png` + `acolyte/*.png` | same | `F3+T` | — |
| Divine Codex chapters & entries (resource pack) | `assets/<ns>/codex/chapters/*.json`, `entries/*.json` | same | `F3+T` | `1` |

### Atomic validation and diagnostics

- Datapack reloads are **atomic and fail-closed**: when `data.strictDataValidation = true` (default), **any** syntax or validation error in gods, devotion, offering validators, monuments, or effects aborts the entire reload and leaves the previous snapshot active.
- Diagnostics print to the log as `runic_gods data: [LEVEL] <god> | <field> | <message>`, and `/runic_gods validate` replays them in-game.
- Bare IDs inside a god's own files (e.g. validator, rivals, devotion `god`) resolve in the declaring file's namespace, while item, tag, and mob effect IDs default to `minecraft:`. Always write explicit namespaces (`namespace:path`) to avoid warnings.

---

## Complete custom god example (inline JSON)

Below is a complete, minimal copy-pasteable custom god (`mypack:solaris`) showing every required file.

### 1. God definition (`data/mypack/runic_gods/gods/solaris.json`)

```json
{
  "schema": 3,
  "id": "mypack:solaris",
  "display_name": "Solaris",
  "gender": "female",
  "domains": ["hearth", "hospitality", "harvest"],
  "philosophy": "No traveller leaves my door hungry.",
  "divine_domain": "life",
  "rivals": {
    "primary": "runic_gods:umbriel",
    "secondary": "runic_gods:khelr"
  },
  "binding": {
    "rune_item": "runic_gods:rune",
    "monument": {
      "block": "runic_gods:monument",
      "variant": "default",
      "statue_profile": "skin_owner",
      "fallback_profile": "MHF_Steve"
    }
  },
  "favor": {
    "thresholds": { "initiate": 10, "devout": 35, "exalted": 70, "ascendant": 95 },
    "cap": 100,
    "decay_per_day": 2.0
  },
  "worship": {
    "prayer": { "min_seconds": 10, "cooldown_seconds": 300, "favor": 1.0 },
    "offering": {
      "grace_hours": 72,
      "adventurer_grace": "8h",
      "diminishing_returns": true,
      "validator": "mypack:hearth_offering"
    }
  },
  "blessings": {
    "initiate": {
      "effects": [
        { "type": "nourishment", "interval_seconds": 30, "max_food": 14, "amount": 1 },
        { "type": "attribute_modifier", "attribute": "minecraft:generic.max_health", "amount": 2.0, "operation": "addition" }
      ],
      "monument_ability": { "type": "heal_aura", "cooldown": "24h", "adventurer_cooldown": "20m" }
    },
    "devout": {
      "effects": [
        { "type": "nourishment", "interval_seconds": 25, "max_food": 16, "amount": 1 },
        { "type": "attribute_modifier", "attribute": "minecraft:generic.max_health", "amount": 4.0, "operation": "addition" },
        { "type": "trade_efficiency", "trade_discount": 0.1 }
      ],
      "monument_ability": { "type": "seasonal_rite", "cooldown": "7d", "adventurer_cooldown": "40m" }
    },
    "exalted": {
      "effects": [
        { "type": "nourishment", "interval_seconds": 20, "max_food": 18, "amount": 1 },
        { "type": "attribute_modifier", "attribute": "minecraft:generic.max_health", "amount": 6.0, "operation": "addition" },
        { "type": "trade_efficiency", "trade_discount": 0.15 },
        { "type": "passive_regen", "heal_per_second": 0.3 }
      ],
      "monument_ability": { "type": "anoint_workshop", "cooldown": "7d", "adventurer_cooldown": "90m" }
    },
    "ascendant": {
      "effects": [
        { "type": "nourishment", "interval_seconds": 15, "max_food": 18, "amount": 1 },
        { "type": "attribute_modifier", "attribute": "minecraft:generic.max_health", "amount": 8.0, "operation": "addition" },
        { "type": "trade_efficiency", "trade_discount": 0.2 },
        { "type": "passive_regen", "heal_per_second": 0.6 }
      ],
      "monument_ability": { "type": "bloom_event", "cooldown": "7d", "adventurer_cooldown": "2h" }
    }
  },
  "apostasy": {
    "latent_curse": {
      "effects": [
        { "effect_id": "minecraft:hunger", "amplifier": 0 },
        { "effect_id": "minecraft:weakness", "amplifier": 0 }
      ],
      "damage_multiplier": 1.1,
      "hunger_drain": 1.5,
      "duration_hours": 48
    },
    "scar_modifiers": {
      "health_reduction": 0.02,
      "xp_penalty": 0.03,
      "death_penalty_increase": 0.05,
      "luck_reduction": 0.02,
      "durability_penalty": 0.05
    },
    "trials": {
      "finale": "mend",
      "phase_1": { "duration_seconds": 60 },
      "phase_2": { "duration_seconds": 120, "pursuer_type": "minecraft:zombie", "pursuer_count": 4 },
      "phase_3": { "duration_seconds": 150, "pursuer_type": "minecraft:ravager" }
    }
  },
  "boss": {
    "spawn_tags": ["tower:land", "biome:plains", "biome:forest"],
    "max_health": 260.0,
    "armor": 8.0,
    "attack_damage": 8.0,
    "movement_speed": 0.28,
    "knockback_resistance": 0.5,
    "weapon_id": "minecraft:iron_axe",
    "fallback_weapon_id": "minecraft:iron_sword",
    "boss_bar_color": "yellow",
    "boss_bar_overlay": "progress",
    "skin_texture": "runic_gods:textures/entity/boss_default.png",
    "combat_archetype": "runic_gods:melee",
    "loot_table": "mypack:entities/god_boss_solaris",
    "spell_pool": [
      {
        "spell_id": "irons_spellbooks:heal",
        "min_level": 3,
        "max_level": 3,
        "weight": 10,
        "range": 999.0,
        "fallback_ability": "runic_gods:life/heal",
        "telegraph_ticks": 20
      },
      {
        "spell_id": "irons_spellbooks:root",
        "min_level": 3,
        "max_level": 3,
        "weight": 10,
        "range": 16.0,
        "fallback_ability": "runic_gods:life/roots",
        "telegraph_ticks": 20
      }
    ],
    "spell_cooldown_ticks": 80,
    "leash_radius": 28.0,
    "respawn_delay_ticks": 72000,
    "phases": {
      "enrage_health_percent": 0.25,
      "enrage_damage_multiplier": 1.0,
      "enrage_speed_multiplier": 1.0
    }
  }
}
```

### 2. Devotion definition (`data/mypack/runic_gods/devotion/solaris.json`)

```json
{
  "schema": 1,
  "god": "mypack:solaris",
  "objectives": [
    {
      "id": "bring_in_the_harvest",
      "type": "harvest_replant",
      "category": "harvest",
      "name": "Bring in the harvest",
      "description": "Harvest eight ripe crops and replant each plot within a minute.",
      "favor": 1.5,
      "goal": 8,
      "cooldown": "10m",
      "window": "30m",
      "params": { "replant_ticks": 1200 }
    },
    {
      "id": "tend_the_hurt",
      "type": "heal_allies",
      "category": "healing",
      "name": "Tend the hurt",
      "description": "Heal twenty health on allies with healing or regeneration potions.",
      "favor": 2.0,
      "goal": 20,
      "cooldown": "20m",
      "window": "2h",
      "params": { "per_target_cap": 10 }
    },
    {
      "id": "open_door",
      "type": "varied_trades",
      "category": "trade",
      "name": "An open door",
      "description": "Trade with villagers for four different goods.",
      "favor": 1.5,
      "goal": 4,
      "cooldown": "20m",
      "window": "2h"
    }
  ],
  "vow": {
    "id": "guest_right",
    "type": "harm_no_citizen",
    "name": "Guest-right",
    "description": "For an hour of play, harm no villager, wandering trader, or iron golem.",
    "duration": "1h",
    "reward": 4.0,
    "stake": 1.0,
    "cooldown": "30m"
  },
  "ascendant_feat": {
    "any_of": [
      { "objectives": "all", "vows_kept": 1 },
      { "avatar": true }
    ]
  }
}
```

### 3. Offering validator (`data/mypack/runic_gods/offering_validators/hearth_offering.json`)

```json
{
  "schema": 2,
  "id": "mypack:hearth_offering",
  "type": "item_rule",
  "rules": {
    "accept_tags": ["runic_gods:offerings/common"],
    "accept_items": [
      "minecraft:bread",
      "minecraft:baked_potato",
      "minecraft:pumpkin_pie",
      "minecraft:honey_bottle",
      "minecraft:campfire"
    ],
    "deny_tags": [],
    "must_be_crafted": false,
    "requires_kill_credit": false,
    "requires_deathbound": false,
    "must_be_unused": false
  },
  "value_scoring": {
    "base_value": 0.5,
    "tag_multipliers": { "runic_gods:offerings/rare": 4.0 },
    "diminishing_factor": 0.8,
    "minimum_unit_value": 0.05
  }
}
```

### 4. Recipes (`data/mypack/recipes/*.json`)

**Binding recipe (`bind_rune_solaris.json`)** — uses `runic_gods:bind_rune` so only unbound runes match (including a `GodLocatorItem` in `ingredients` returns the locator to the crafting grid):

```json
{
  "type": "runic_gods:bind_rune",
  "god": "mypack:solaris",
  "ingredients": [
    { "item": "minecraft:campfire" },
    { "item": "minecraft:gold_ingot" },
    { "item": "minecraft:bread" }
  ],
  "result": {
    "item": "runic_gods:rune",
    "count": 1,
    "nbt": "{GodId:\"mypack:solaris\"}"
  }
}
```

**Challenge Token (`challenge_token_solaris.json`) & Deity Sigil (`deity_sigil_solaris.json`)** — any standard recipe producing `runic_gods:challenge_token` or `runic_gods:deity_sigil` with `{GodId:"mypack:solaris"}` NBT:

```json
{
  "type": "minecraft:crafting_shaped",
  "pattern": [" G ", "ECE", " G "],
  "key": {
    "G": { "item": "minecraft:gold_ingot" },
    "E": { "item": "minecraft:emerald" },
    "C": { "item": "minecraft:campfire" }
  },
  "result": {
    "item": "runic_gods:challenge_token",
    "count": 1,
    "nbt": "{GodId:\"mypack:solaris\"}"
  }
}
```

---

## Schema reference notes

- **Durations:** Written as `"45s"`, `"20m"`, `"24h"`, `"7d"`, or `"600t"` (ticks).
- **Blessing `death_penalty_reduction` fields:** Supports `xp_retention` (float fraction), `item_retention` (float fraction), and optional booleans `keep_hotbar` (preserves hotbar slots `0–8`) and `keep_armor` (preserves armor slots `0–3`), both excluding Curse of Vanishing and respecting `keepInventory`. Built-in `mortyss.json` leaves `keep_hotbar` and `keep_armor` `false`; packs can enable either in datapack overrides.
- **Blessing `always_on` & `stacking`:** Tier blessings replace lower tiers (`initiate` → `devout` → `exalted` → `ascendant`) unless an effect sets `"always_on": true`. An entry may also declare `"stacking": "additive"` (default `"replace"`) on `attribute_modifier` and `passive_regen`. `BlessingCompiler` strictly rejects unimplemented legacy fields (`speed_bonus`, `stacks_on_action`, `max_stacks`, `trade_efficiency` `experience_bonus`/`suppress_negative`/`efficiency`, `luck_manipulation` `critical_proc_chance`/`volatility`).
- **Supported `divine_domain` values:** `creation`, `time`, `war`, `order`, `death`, `arcana`, `chaos`, `life` (legacy names `holy`, `fire`, `ice`, `lightning`, `eldritch`, `nature`, `ender`, `evocation`, and `blood` resolve automatically through `DomainColors.ALIASES`).
- **Supported `combat_archetype` IDs:** `runic_gods:melee`, `runic_gods:ranged_bow`, `runic_gods:ranged_crossbow`, `runic_gods:caster`.
- **Supported `boss.ability_profile` & `fallback_ability` IDs:**
  - Profiles: `runic_gods:creation`, `runic_gods:time`, `runic_gods:war`, `runic_gods:order`, `runic_gods:death`, `runic_gods:arcana`, `runic_gods:chaos`, `runic_gods:life`, `runic_gods:default`.
  - Built-in fallback actions: `creation/shockwave`, `creation/knockup`, `creation/raise_wall`, `time/slow_bolt`, `time/slow_zone`, `time/chrono_zone`, `war/strength_burst`, `war/shockwave`, `war/finisher`, `war/shout`, `order/suppression_zone`, `order/decree_bolt`, `death/drain_bolt`, `death/wither_pulse`, `arcana/magic_bolt`, `arcana/displace`, `arcana/bolt`, `arcana/orb`, `arcana/rift`, `chaos/random_bolt`, `chaos/blink`, `life/roots`, `life/heal`, `life/summon`, `life/plant_bloom`, `default/bolt`, `default/nova`.
- **Avatar validation bounds (`GodDefinitionValidator`):** `max_health` `1–100000`, `attack_damage` `0–1000`, `armor` `0–1000`, `movement_speed` `0.01–2`, `knockback_resistance` `0–1`, `leash_radius` `4–128`, `spell_cooldown_ticks` `1–72000`, `spell_pool` max `64` entries, `enrage_health_percent` strictly between `0` and `1` (`0 < x < 1`).
- **Weapon abilities (`weapon_ability`):** Custom or overridden gods can override melee weapon abilities (`aoe_burst`, `dash`, `teleport`, `summon`, `projectile_barrage`, `self_buff`, `targeted_debuff`, `entropy_rotation`). Bounds: cooldown `1–72,000` ticks, radius `0–32`, range/distance `0–64`, count `≤ 8`, damage/sacrifice `0–100`, knockback `0–4`, effect arrays `≤ 16`.
- **Devotion `requires` & `params`:** Objectives may set `"requires": "inventory_drops"` with `"fallback": { ... }`. Supported objective `type`s: `craft_category`, `repair`, `commission`, `delivery`, `timed_route`, `rhythm`, `reserved_time`, `distinct_kills`, `protect_ward`, `hold_ground`, `varied_trades`, `brew_distinct`, `afflict_distinct`, `settlement_defense`, `memorial`, `recover_belongings`, `enchant_category`, `wager`, `risk_kills`, `marked_hunt`, `harvest_replant`, `heal_allies`, `plant_habitat`. Supported vow `type`s: `no_item_break`, `no_teleport`, `keep_ward`, `harm_no_citizen`, `no_death`, `no_potions`, `carry_mark`, `harm_no_wildlife`.
- **Loot condition (`runic_gods:mod_loaded`):** Gates loot pools on an installed mod ID, e.g. `{"condition": "runic_gods:mod_loaded", "mod_id": "simplyswords"}`.

## Tags reference

| Tag | Purpose |
|---|---|
| `#runic_gods:offerings/common`, `#runic_gods:offerings/rare` | Shared common and high-multiplier offering pools |
| `#runic_gods:offering_protected` | Protected from quick single-click offerings (requires sneak preview) |
| `#runic_gods:never_offer` | Cannot be offered (runes, monuments, idols, fragments, sigils, tokens, locators, guide books, money bags, tower/ender eyes) |
| `#runic_gods:never_duplicate` | Excludes relics, coins, treasure bags, eyes, and rare trophies |
| `#runic_gods:apostasy_items` | Items accepted when sneak-using your monument to begin apostasy (defaults to `runic_gods:runic_fragment`) |
| `#runic_gods:artisan_equipment`, `#runic_gods:mass_produced`, `#runic_gods:smithed_upgrades` | Used by Aurex's offering rule |
| `#runic_gods:jewelry`, `#runic_gods:leatherwork` | Groups jewelry and stitched leatherwork equipment across Immersive mods and vanilla |
| `#runic_gods:trade_currency` | Currencies excluded from villager barter-loop rejection in `varied_trades` (alongside Emeralds / RunecraftCore coins) |
| `#runic_gods:combat_trophies`, `#runic_gods:deathbound_relics` | Used by Khelr's and Mortyss's offering rules |
| `#runic_gods:arcane_artifacts`, `#runic_gods:alchemical`, `#runic_gods:harvested_goods` | Item offering pools for eldritch/arcane artifacts, alchemical goods, and harvested crops/flora |
| `#runic_gods:worthy_mobs` (entity tag) | Hostile creatures counted by Khelr's *Worthy Foes* objective |
| `#runic_gods:natural_ground` (block tag) | Ground blocks accepted by Viren's *Restore the Wild* objective, `in_natural_biome` ground checks, and `grove` finale |
| `#runic_gods:natural_biomes` (biome tag) | Biomes matched by `conditional_combat` (`in_natural_biome`) effects alongside `#runic_gods:natural_ground` |
| `#forge:bosses`, `#c:bosses` (entity tags) | Marks `runic_gods:god_boss` as an untameable/non-bondable boss |

## Resource packs: VFX profiles, boss rigs, and skins

### VFX profiles

Set `"vfx_profile": "<ns>:<name>"` in a god JSON and supply `assets/<ns>/vfx/<name>.json`. Missing profiles fall back through `<god_id>` → `runic_gods:domains/<domain>` → `runic_gods:default`. Profiles customize color and decorative density without altering server-owned hitboxes, timings, or danger outlines:

```json
{
  "pattern": "life",
  "color": "#4FD478",
  "accent": "#C9FFE0",
  "particle_count": 16,
  "lifetime_ticks": 24,
  "scale": 0.12,
  "opacity": 0.5,
  "overrides": {
    "event:idle": { "particle_count": 3, "opacity": 0.3 },
    "event:telegraph": { "particle_count": 8, "scale": 0.065 },
    "state:enraged": { "particle_count": 20 }
  }
}
```

- **Patterns:** `construction`, `clock`, `war`, `grid`, `soul`, `arcane`, `fracture`, `life`
- **Bounds:** `particle_count` `0–64` (int), `lifetime_ticks` `4–40` (int), `scale` `0.025–0.3`, `opacity` `0.05–0.65`, hex colors `#RRGGBB`, max `128` overrides per profile.
- **Selector precedence:** `ability:<id>/event:<ev>` → `ability:<id>` → `state:<st>/event:<ev>` → `event:<ev>` → `state:<st>` → base.

### Boss rigs, skins, and Classic Density pack

- **Shared rig fallback:** Omitting `boss.rig` uses the built-in `runic_gods:god_boss` GeckoLib rig automatically (no resource pack required). If you supply a custom rig (`<ns>:geo/<rig>.geo.json` and `<ns>:animations/<rig>.animation.json`), it must use GeckoLib format `1.12.0`, maintain the `animation.god_boss.*` clip set (`31` clips), and define all `19` required contract bones under `root`: `body`, `head`, `hat`, `crown`, `horns`, `wings`, `cloak`, `jacket`, `left_arm`, `left_sleeve`, `left_item`, `right_arm`, `right_sleeve`, `right_item`, `left_leg`, `left_pants`, `right_leg`, `right_pants`, `tail` (the built-in `god_boss` rig also defines `root`, `wing_left`, and `wing_right`).
- **Textures & accessories:** Skins use a `64×128` UV layout (`64×64` standard player net in the upper half; accessory nets for `crown`, `horns`, `wings`, `cloak`, `tail` in the lower half). Only accessories listed in `boss.accessories` render.
- **Built-in resource pack:** **Runic Gods: Classic Density** (included under Resource Packs) draws the `6` world blocks and `10` monument fronts at `16×16` vanilla pixel density instead of the default `64×64`.

---

## Living Pantheon datapack schemas (0.4.0)

All four Living Pantheon registries load atomically on world start and `/reload`, and malformed JSON entries fail closed with diagnostics without breaking valid entries. Note Minecraft `1.21.1` uses **singular** vanilla datapack folders (`structure/`, `recipe/`, `loot_table/`, `tags/item/`, `tags/block/`), while `1.20.1` uses plural folders.

### 1. Sacred Site (`data/<ns>/runic_gods/sacred_sites/<id>.json`)

```json
{
  "god_id": "runic_gods:aurex",
  "kind": "temple",
  "structure_id": "runic_gods:temple_aurex",
  "radius": 18,
  "pilgrimage_favor": 6.0,
  "order_standing": 12,
  "lore_key": "runic_gods.stele.aurex.temple",
  "allow_avatar_summon": true
}
```

- `kind`: `"shrine"`, `"temple"`, `"sanctuary"`, or `"custom"`.
- Worldgen rarity and spacing live in standard Minecraft structure sets (`data/<ns>/worldgen/structure_set/*.json`), structures (`worldgen/structure/*.json`), template pools (`worldgen/template_pool/*.json`), and biome tags (`tags/worldgen/biome/*.json`).

### 2. Divine Quest (`data/<ns>/runic_gods/quests/<id>.json`)

```json
{
  "god_id": "runic_gods:aurex",
  "title_key": "runic_gods.quest.pilgrimage_aurex.title",
  "description_key": "runic_gods.quest.pilgrimage_aurex.desc",
  "min_tier": 0,
  "repeatable": true,
  "cooldown_ticks": 48000,
  "stages": [
    { "type": "visit_site", "target": "runic_gods:aurex", "count": 1, "description_key": "runic_gods.quest.pilgrimage_aurex.stage.1" },
    { "type": "read_stele", "target": "runic_gods:aurex", "count": 1, "description_key": "runic_gods.quest.pilgrimage_aurex.stage.2" },
    { "type": "perform_ritual", "target": "runic_gods:aurex", "count": 1, "description_key": "runic_gods.quest.pilgrimage_aurex.stage.3" }
  ],
  "rewards": {
    "favor": 8.0,
    "order_standing": 20,
    "items": [
      { "item": "runic_gods:ceremonial_incense", "count": 2 },
      { "item": "runic_gods:sanctuary_scroll", "count": 1, "god_id": "runic_gods:aurex" }
    ]
  }
}
```

- Supported stage `type` values: `visit_site`, `read_stele`, `offer`, `perform_ritual`, `defeat_mobs`, `defeat_avatar`, `atone`.

### 3. Divine Omen (`data/<ns>/runic_gods/omens/<id>.json`)

```json
{
  "god_id": "runic_gods:aurex",
  "scope": "personal",
  "category": "manifestation",
  "min_tier": 1,
  "duration_ticks": 2400,
  "cooldown_ticks": 48000,
  "peaceful_safe": true,
  "effect_id": "minecraft:haste",
  "effect_amplifier": 0,
  "favor_bonus": 1.0,
  "title_key": "runic_gods.omen.omen_aurex.title",
  "message_key": "runic_gods.omen.omen_aurex.msg"
}
```

- `scope`: `"personal"` or `"world"`; `category`: `"manifestation"`, `"rivalry"`, `"blessing"`, `"atonement"`.

### 4. Religious Order (`data/<ns>/runic_gods/orders/<id>.json`)

```json
{
  "god_id": "runic_gods:aurex",
  "name_key": "runic_gods.order.order_aurex.name",
  "motto_key": "runic_gods.order.order_aurex.motto",
  "rival_orders": ["runic_gods:order_umbriel", "runic_gods:order_mortyss"],
  "representative_title": "order_aurex"
}
```
