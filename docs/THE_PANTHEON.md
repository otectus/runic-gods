# The Pantheon

Runic Gods ships with eight built-in patron deities. You serve one god at a time, and each god sets its own favor thresholds, prayer timings, offering rules, four tiers of blessings and rituals, three devotion objectives, a vow, a trial finale, a curse, and a signature avatar encounter.

For custom datapack gods, see [Pack Authors](PACK_AUTHORS.md) — any loaded datapack god automatically receives its own patron page inside the in-game Divine Codex and joins the pantheon identically.

## Pantheon overview

![Open Divine Codex table of contents indexing Getting Started, Monuments, Worship, and The Pantheon](/screenshots/docs/runic-gods/divine-codex-home-screen.webp "Server-synced Divine Codex provides full searchable chapters in game.")

| God | Domain (`divine_domain`) | Title | Rivals (Primary / Secondary) | Locator | Offering focus | Trial finale | Signature weapon |
|---|---|---|---|---|---|---|---|
| **Aurex** | `creation` | The Architect | Umbriel / Chronyx | Forge Compass | Self-crafted, unused equipment | `mend` | Worldshaper's Hammer |
| **Chronyx** | `time` | The Temporal Knight | Aurex / Meridian | Temporal Dial | Clocks, amethyst, redstone, copper, common offerings | `route` | Chrono-Rapier |
| **Khelr** | `war` | The Warmonger | Viren / Meridian | War Horn Shard | Kill-credited combat trophies | `duel` | Warblade of Khelr |
| **Meridian** | `order` | The High Arbiter | Umbriel / Nyxara | Civic Seal | Emeralds, gold, bells, written books, common offerings | `edict` | Gavel of Order |
| **Mortyss** | `death` | The Pale Reaper | Viren / Nyxara | Death Bell | Deathbound undead remains | `escort` | Soul Scythe |
| **Nyxara** | `arcana` | The Archmagus | Meridian / Mortyss | Arcane Prism | Lapis, amethyst, books, rare offerings | `sequence` | Staff of the Veil |
| **Umbriel** | `chaos` | The Trickster | Meridian / Aurex | Chaos Die | Ender pearls, gunpowder, TNT, chorus fruit, rare offerings | `gamble` | Entropy Blade |
| **Viren** | `life` | The Verdant Warden | Mortyss / Aurex | Verdant Seed | Crops, saplings, bone meal, honeycomb, common offerings | `grove` | Lifewood Bow |

All eight built-in gods use the same tier thresholds (`10` Initiate, `35` Devout, `70` Exalted, `95` Ascendant) and a favor cap of `100`. Blessings at each tier **replace** the previous tier rather than stacking.

---

## Aurex — The Architect

- **ID:** `runic_gods:aurex` | **Domains:** `creation`, `form`, `crafting`
- **Philosophy:** *"What is made must endure."*
- **Rivals:** Umbriel (primary), Chronyx (secondary)
- **Binding items:** Forge Compass + Gold Ingot + `minecraft:iron_block` + Unbound Rune
- **Prayer & maintenance:** `12s` prayer (`300s` cooldown, `+1.0` favor); grace `8h` play (Adventurer) / `72h` (Classic); decay `2.0/day`
- **Offerings (`runic_gods:crafted_unused_high_quality`):** Must be **crafted by you** (crafting table, furnace, or supported Immersive Smithing / Tanning / Jewelry stations) and **undamaged**. Accepts `#runic_gods:artisan_equipment` (tools, weapons, trimmable armor, shield, bow, crossbow, fishing rod, shears, flint & steel, brush, spyglass, clock, compass); denies `#runic_gods:mass_produced` and `#runic_gods:smithed_upgrades` (netherite upgrades). Base value `1.5`, `+0.3` per enchantment weight, diminishing factor `0.8`, min `0.05`.

### Aurex tiers and rituals

| Tier | Favor | Active blessings | Unlocked ritual | Cooldown (Adv / Classic) |
|---|---|---|---|---|
| **Initiate** | `10` | `durability_multiplier 0.9` (10% slower wear), `+1.0` Armor | [Temper](RITUALS.md#aurex-creation) (`temper_item`) | `20m` / `24h` |
| **Devout** | `35` | `durability_multiplier 0.8` (20% slower wear), `+2.0` Armor, `0.3` HP/s regen | [Smith's Ward](RITUALS.md#aurex-creation) (`seal_item`) | `40m` / `24h` |
| **Exalted** | `70` | `durability_multiplier 0.65` (35% slower wear), `+4.0` Armor, `0.5` HP/s regen | [Forge Oath](RITUALS.md#aurex-creation) (`forge_oath`) | `90m` / `7d` |
| **Ascendant** | `95` + Feat | `durability_multiplier 0.5` (50% slower wear), `+6.0` Armor, `0.8` HP/s regen | [Anoint Workshop](RITUALS.md#aurex-creation) (`anoint_workshop`) | `2h` / `7d` |

### Aurex devotion, departure, and avatar

- **Objectives:**
  - *Novel Equipment* (`craft_category`): Craft `2` distinct equipment kinds across crafting tables or Immersive Tanning / Immersive Jewelry stations (`+1.5` favor, `15m` cooldown, `3h` window, limit `6`).
  - *Careful Repair* (`repair`): Repair `1` damaged item at an anvil (`+1.5` favor, `20m` cooldown, `2h` window, limit `4`).
  - *Commission* (`commission`, contract): Craft requested iron/utility gear within `20m` (`+3.0` favor, `30m` cooldown, limit `4`).
- **Vow:** *Vow of Thrift* (`no_item_break`) — `1h` play without breaking an item (`+4.0` favor / `-1.0` stake, `30m` cooldown).
- **Ascendant Feat:** Complete all `3` objectives and keep `1` vow, **or** defeat Aurex's avatar.
- **Apostasy:** Phases `60s` / `120s` (`2` Iron Golems) / `180s` (`mend` finale under Adventurer; Warden pursuer under Classic/`legacy`). Classic curse (`72h`): Weakness II, Unluck I, `1.15×` damage, `1.2×` hunger drain. Scar: `-3%` max HP, `-5%` XP, `+10%` death loss, `-0.02` luck, `+15%` durability wear.
- **Avatar:** `350` HP, `12` Armor, `12` Attack, `0.26` Speed, `0.7` KB Res, melee archetype. Drops `runic_gods:worldshaper_hammer` plus `1` roll of either `2–5` Gold Ingots or `1–3` Netherite Scraps, and `50%` chance for `1–3` Runic Fragments. Tower tags: `land`, `ocean`, `sky` (prefers mountains, hills, plains, hot/dry biomes).

---

## Chronyx — The Temporal Knight

![Chronyx the Temporal Knight duel with expanding blue time ring floor indicator](/screenshots/docs/runic-gods/chronyx-temporal-telegraph.webp "Chronyx manipulates attack cadence and timed bursts during arena encounters.")

- **ID:** `runic_gods:chronyx` | **Domains:** `time`, `change`, `causality`
- **Philosophy:** *"All things move. Even gods."*
- **Rivals:** Aurex (primary), Meridian (secondary)
- **Binding items:** Temporal Dial + Gold Ingot + `minecraft:clock` + Unbound Rune
- **Prayer & maintenance:** `8s` prayer (`240s` cooldown, `+1.0` favor); grace `8h` play (Adventurer) / `48h` (Classic); decay `2.5/day`
- **Offerings (`runic_gods:timed_objectives_only`):** Accepts `#runic_gods:offerings/common` plus `clock`, `amethyst_shard`, `amethyst_block`, `redstone`, `copper_ingot`. Base value `0.5` (`4.0×` for `#runic_gods:offerings/rare`), diminishing factor `0.8`, min `0.05`.

### Chronyx tiers and rituals

| Tier | Favor | Active blessings | Unlocked ritual | Cooldown (Adv / Classic) |
|---|---|---|---|---|
| **Initiate** | `10` | `cooldown_reduction 0.9` (10% shorter), `+0.01` Movement Speed | [Time Contract](RITUALS.md#chronyx-time) (`time_contract`) | `20m` / `24h` |
| **Devout** | `35` | `cooldown_reduction 0.8` (20% shorter), `+0.02` Movement Speed | [Timeline Swap](RITUALS.md#chronyx-time) (`timeline_swap`) | `40m` / `2d` |
| **Exalted** | `70` | `cooldown_reduction 0.7` (30% shorter), `+0.03` Speed, `+0.15` Attack Speed, reactive on hurt (`8s` CD: Speed II + Haste II for `3s`) | [Rewind Tax](RITUALS.md#chronyx-time) (`rewind_tax`) | `90m` / `7d` |
| **Ascendant** | `95` + Feat | `cooldown_reduction 0.55` (45% shorter), `+0.04` Speed, `+0.25` Attack Speed, reactive on hurt (`8s` CD: Speed II + Haste II for `3s`) | [Temporal Storm](RITUALS.md#chronyx-time) (`temporal_storm`) | `2h` / `7d` |

### Chronyx devotion, departure, and avatar

- **Objectives:**
  - *Route Runner* (`timed_route`, contract): Reach a seeded waypoint `48–96` blocks away (`+2.5` favor, `20m` cooldown, limit `5`).
  - *Cadence* (`rhythm`): Hit a Target Block with projectiles `5` times spaced `1.5–4.5s` (`30–90` ticks) apart (`+1.5` favor, `15m` cooldown, `1h` window).
  - *Time to Spare* (`reserved_time`): Finish `2` Chronyx contracts with ≥`40%` time remaining (`+1.5` favor, `30m` cooldown, `3h` window).
- **Vow:** *Vow of the Straight Path* (`no_teleport`) — `1h` play without teleporting (`+4.0` favor / `-1.0` stake, `30m` cooldown).
- **Ascendant Feat:** Complete all `3` objectives and keep `1` vow, **or** defeat Chronyx's avatar.
- **Apostasy:** Phases `45s` / `100s` (`4` Endermen) / `180s` (`route` finale under Adventurer; Warden pursuer under Classic/`legacy`). Classic curse (`72h`): Slowness III, Mining Fatigue II, `1.2×` damage, `1.3×` hunger drain. Scar: `-3%` max HP, `-6%` XP, `+10%` death loss, `-0.03` luck, `+12%` durability wear.
- **Avatar:** `300` HP, `8` Armor, `12` Attack, `0.35` Speed, `0.4` KB Res, melee archetype. Drops `runic_gods:chrono_rapier` plus `1` roll of either `2–5` Diamonds or `1–3` Bottles o' Enchanting, and `50%` chance for `1–3` Runic Fragments. Tower tags: `land`, `ocean`, `sky` (prefers hot/arid/mountain/hill biomes).

---

## Khelr — The Warmonger

![Khelr the Warmonger enraged inside a fiery bastion courtyard arena](/screenshots/docs/runic-gods/khelr-warlord-enrage-phase.webp "Defeat the Warmonger avatar's enrage phase to unlock Ascendant favor and weapons.")

- **ID:** `runic_gods:khelr` | **Domains:** `war`, `strife`, `honor`
- **Philosophy:** *"Peace is earned only through strength."*
- **Rivals:** Viren (primary), Meridian (secondary)
- **Binding items:** War Horn Shard + Gold Ingot + `minecraft:iron_sword` + Unbound Rune
- **Prayer & maintenance:** `8s` prayer (`240s` cooldown, `+1.0` favor); grace `8h` play (Adventurer) / `48h` (Classic); decay `2.5/day`
- **Offerings (`runic_gods:combat_trophies_no_cheese`):** Requires **player kill credit** (no spawners or summons). Accepts `#runic_gods:combat_trophies`; denies `#runic_gods:mass_produced`. Base value `0.6` (`4.0×` for `#runic_gods:offerings/rare`), diminishing factor `0.8`, min `0.05`.

### Khelr tiers and rituals

| Tier | Favor | Active blessings | Unlocked ritual | Cooldown (Adv / Classic) |
|---|---|---|---|---|
| **Initiate** | `10` | `+1.0` Attack Damage, `+0.1` Knockback Resistance | [War Vow](RITUALS.md#khelr-war) (`war_vow`) | `20m` / `24h` |
| **Devout** | `35` | `+2.0` Attack Damage, `+0.2` Knockback Resistance, `outnumbered`: `+15%` damage | [Blood Oath](RITUALS.md#khelr-war) (`blood_oath`) | `40m` / `2d` |
| **Exalted** | `70` | `+3.0` Attack Damage, `+0.3` Knockback Resistance, `low_health`: `+25%` damage & `15%` resistance | [Banner of Strife](RITUALS.md#khelr-war) (`banner_of_strife`) | `90m` / `7d` |
| **Ascendant** | `95` + Feat | `+5.0` Attack Damage, `+0.4` Knockback Resistance, `low_health`: `+40%` damage & `25%` resistance | [Champion's Call](RITUALS.md#khelr-war) (`call_the_trial`) | `2h` / `7d` |

### Khelr devotion, departure, and avatar

- **Objectives:**
  - *Worthy Foes* (`distinct_kills`): Kill `4` distinct `#runic_gods:worthy_mobs` species, excluding spawners (`+1.5` favor, `15m` cooldown, `2h` window).
  - *Shield-Bearer* (`protect_ward`, contract): Defend a nearby ally (`8` blocks) against `4` attackers within `6m` (`+3.0` favor, `30m` cooldown, limit `4`).
  - *Hold the Line* (`hold_ground`, contract): Kill `6` hostiles within a `24`-block ring over `5m` (`+3.0` favor, `30m` cooldown, limit `4`).
- **Vow:** *Vow of the Sworn Guardian* (`keep_ward`) — Keep a nearby ally (`8` blocks) alive for `30m` play (`+4.0` favor / `-1.0` stake, `30m` cooldown).
- **Ascendant Feat:** Complete all `3` objectives and keep `1` vow, **or** defeat Khelr's avatar.
- **Apostasy:** Phases `45s` / `100s` (`2` Ravagers) / `180s` (`duel` finale under Adventurer; Warden pursuer under Classic/`legacy`). Classic curse (`72h`): Weakness II, Slowness II, `1.3×` damage, `1.3×` hunger drain. Scar: `-4%` max HP, `-5%` XP, `+12%` death loss, `-0.02` luck, `+10%` durability wear.
- **Avatar:** `350` HP, `12` Armor, `16` Attack, `0.32` Speed, `0.6` KB Res, melee archetype (enrages at `30%` HP). Drops `runic_gods:warblade_of_khelr` plus `1` roll of either `2–5` Netherite Scraps or `1–3` Diamonds, and `50%` chance for `1–3` Runic Fragments. Tower tags: `land`, `ocean`, `sky`, `core=3`, `nether=2`.

---

## Meridian — The High Arbiter

- **ID:** `runic_gods:meridian` | **Domains:** `order`, `society`, `law`
- **Philosophy:** *"Systems outlive heroes."*
- **Rivals:** Umbriel (primary), Nyxara (secondary)
- **Binding items:** Civic Seal + Gold Ingot + `minecraft:bell` + Unbound Rune
- **Prayer & maintenance:** `12s` prayer (`300s` cooldown, `+1.0` favor); grace `8h` play (Adventurer) / `72h` (Classic); decay `2.0/day`
- **Offerings (`runic_gods:systemic_trade_and_tithe`):** Accepts `#runic_gods:offerings/common` plus `emerald`, `emerald_block`, `gold_ingot`, `bell`, `written_book`. Base value `0.6` (`4.0×` for `#runic_gods:offerings/rare`), diminishing factor `0.8`, min `0.05`.

### Meridian tiers and rituals

| Tier | Favor | Active blessings | Unlocked ritual | Cooldown (Adv / Classic) |
|---|---|---|---|---|
| **Initiate** | `10` | `trade_efficiency` (`10%` discount), `+1.0` Armor | [Civic Tithe](RITUALS.md#meridian-order) (`civic_tithe`) | `20m` / `24h` |
| **Devout** | `35` | `trade_efficiency` (`20%` discount), `+2.0` Armor | [Edict](RITUALS.md#meridian-order) (`edict`) | `40m` / `2d` |
| **Exalted** | `70` | `trade_efficiency` (`30%` discount), `+4.0` Armor, `+4.0` Max Health | [Census](RITUALS.md#meridian-order) (`census`) | `90m` / `7d` |
| **Ascendant** | `95` + Feat | `trade_efficiency` (`40%` discount), `+6.0` Armor, `+6.0` Max Health | [Decree of Silence](RITUALS.md#meridian-order) (`decree_of_silence`) | `2h` / `7d` |

### Meridian devotion, departure, and avatar

- **Objectives:**
  - *Fair Trader* (`varied_trades`): Trade with villagers for `4` distinct goods (`+1.5` favor, `20m` cooldown, `3h` window).
  - *Civic Tithe* (`delivery`, contract): Deliver requested village supplies to your monument within `30m` (`+3.0` favor, `30m` cooldown, limit `4`).
  - *Town Warden* (`settlement_defense`): Defeat `5` hostiles within `48` blocks of a village meeting bell (`+2.0` favor, `20m` cooldown, `1h` window).
- **Vow:** *Vow of Fair Dealing* (`harm_no_citizen`) — `1h` play harming no villager, wandering trader, iron golem, or peaceful recruit (`+4.0` favor / `-1.0` stake, `30m` cooldown).
- **Ascendant Feat:** Complete all `3` objectives and keep `1` vow, **or** defeat Meridian's avatar.
- **Apostasy:** Phases `60s` / `120s` (`3` Vindicators) / `180s` (`edict` finale under Adventurer; Warden pursuer under Classic/`legacy`). Classic curse (`72h`): Weakness II, Bad Omen II, `1.15×` damage, `1.2×` hunger drain. Scar: `-2%` max HP, `-5%` XP, `+10%` death loss, `-0.05` luck, `+10%` durability wear.
- **Avatar:** `320` HP, `14` Armor, `10` Attack, `0.26` Speed, `0.7` KB Res, melee archetype. Drops `runic_gods:gavel_of_order` plus `1` roll of either `2–5` Emeralds or `1–3` Diamonds, and `50%` chance for `1–3` Runic Fragments. Tower tags: `land`, `ocean`, `sky` (prefers `plains=3`).

---

## Mortyss — The Pale Reaper

![Mortyss the Pale Reaper channeling cyan soul floor sigils at twilight](/screenshots/docs/runic-gods/mortyss-death-sigil-phase.webp "Endure Mortyss's soul-mark phases to claim the Soul Scythe and Ascendant tier.")

- **ID:** `runic_gods:mortyss` | **Domains:** `death`, `transition`, `souls`
- **Philosophy:** *"Nothing escapes the ledger."*
- **Rivals:** Viren (primary), Nyxara (secondary)
- **Binding items:** Death Bell + Gold Ingot + `minecraft:soul_soil` + Unbound Rune
- **Prayer & maintenance:** `10s` prayer (`300s` cooldown, `+1.0` favor); grace `8h` play (Adventurer) / `60h` (Classic); decay `2.0/day`
- **Offerings (`runic_gods:souls_graves_deathbound`):** Requires **deathbound credit** (undead you slew yourself). Accepts `#runic_gods:deathbound_relics`. Base value `0.6`, diminishing factor `0.8`, min `0.05`.

### Mortyss tiers and rituals

| Tier | Favor | Active blessings | Unlocked ritual | Cooldown (Adv / Classic) |
|---|---|---|---|---|
| **Initiate** | `10` | `death_penalty_reduction` (`25%` XP / `15%` items kept), Night Vision | [Ledger Mark](RITUALS.md#mortyss-death) (`ledger_mark`) | `20m` / `24h` |
| **Devout** | `35` | `death_penalty_reduction` (`50%` XP / `30%` items), `+2.0` Max HP, Night Vision, respawn blessing (`10s` Resistance II, Regen II, Fire Res) | [Rite of Passing](RITUALS.md#mortyss-death) (`rite_of_passing`) | `40m` / `2d` |
| **Exalted** | `70` | `death_penalty_reduction` (`75%` XP / `50%` items), `+4.0` Max HP, `+2.0` Attack, Night Vision, respawn blessing | [Soul Audit](RITUALS.md#mortyss-death) (`soul_audit`) | `90m` / `7d` |
| **Ascendant** | `95` + Feat | `death_penalty_reduction` (`100%` XP / `75%` items), `+6.0` Max HP, `+3.0` Attack, Night Vision, respawn blessing | [Gatekeeper's Ward](RITUALS.md#mortyss-death) (`open_the_gate`) | `2h` / `7d` |

### Mortyss devotion, departure, and avatar

- **Objectives:**
  - *Lay to Rest* (`distinct_kills`): Slay `8` undead (max `3` per undead species) (`+1.5` favor, `15m` cooldown, `2h` window).
  - *Remembrance* (`memorial`): Return to your last death site (`4` blocks) and place a candle or flower (`+2.0` favor, `1h` cooldown, `30d` window).
  - *Reclaim* (`recover_belongings`): Recover ≥`50%` of your dropped items within `10m` (`+2.0` favor, `30m` cooldown). Automatically switches to *Night Vigil* (kill `5` undead at night, max `2` per type) if `keepInventory` or grave/corpse mods (`gravestone`, `tombstone`, `corpse`, `yigd`) prevent item drops.
- **Vow:** *Vow of the Still Heart* (`no_death`) — `1h` play without dying (`+4.0` favor / `-1.0` stake, `30m` cooldown).
- **Ascendant Feat:** Complete all `3` objectives and keep `1` vow, **or** defeat Mortyss's avatar.
- **Apostasy:** Phases `60s` / `120s` (`4` Wither Skeletons) / `180s` (`escort` finale under Adventurer; Warden pursuer under Classic/`legacy`). Classic curse (`72h`): Wither II, Hunger II, `1.25×` damage, `1.5×` hunger drain. Scar: `-5%` max HP, `-8%` XP, `+12%` death loss, `-0.04` luck, `+12%` durability wear.
- **Avatar:** `320` HP, `8` Armor, `14` Attack, `0.28` Speed, `0.5` KB Res, melee archetype (applies `Death Mark` stacks and spawns Soul Candles). Drops `runic_gods:soul_scythe` plus `1` roll of either `2–5` Nether Stars or `1–3` Wither Skeleton Skulls, and `50%` chance for `1–3` Runic Fragments. Tower tags: `land`, `ocean`, `sky`, `core=2`, `nether=2` (prefers cold/taiga/swamp/mushroom biomes).

---

## Nyxara — The Archmagus

![Nyxara the Archmagus hovering above a luminous violet arcane star glyph](/screenshots/docs/runic-gods/nyxara-arcane-star-phase.webp "Spellcasting patrons like Nyxara test ranged mobility across enchanted courtyards.")

- **ID:** `runic_gods:nyxara` | **Domains:** `magic`, `arcana`, `knowledge`
- **Philosophy:** *"Power is curiosity made dangerous."*
- **Rivals:** Meridian (primary), Mortyss (secondary)
- **Binding items:** Arcane Prism + Gold Ingot + `minecraft:lapis_block` + Unbound Rune
- **Prayer & maintenance:** `10s` prayer (`280s` cooldown, `+1.0` favor); grace `8h` play (Adventurer) / `48h` (Classic); decay `2.5/day`
- **Offerings (`runic_gods:mana_expenditure_or_scrolls`):** Accepts `#runic_gods:offerings/rare` plus `lapis_lazuli`, `lapis_block`, `amethyst_shard`, `book`, `enchanted_book`. Base value `0.6` (`4.0×` for `#runic_gods:offerings/rare`), diminishing factor `0.8`, min `0.05`.

### Nyxara tiers and rituals

| Tier | Favor | Active blessings | Unlocked ritual | Cooldown (Adv / Classic) |
|---|---|---|---|---|
| **Initiate** | `10` | `cooldown_reduction 0.95` (5% shorter), `+0.05` Attack Speed, `+10%` XP | [Arcane Study](RITUALS.md#nyxara-arcana) (`arcane_study`) | `20m` / `24h` |
| **Devout** | `35` | `cooldown_reduction 0.9` (10% shorter), `+0.1` Attack Speed, Night Vision, `+10%` XP | [Glyph Sight](RITUALS.md#nyxara-arcana) (`glyph_whisper`) | `40m` / `7d` |
| **Exalted** | `70` | `cooldown_reduction 0.8` (20% shorter), `+0.15` Attack Speed, Night Vision, `+20%` XP | [Ritual Rewrite](RITUALS.md#nyxara-arcana) (`ritual_rewrite`) | `90m` / `7d` |
| **Ascendant** | `95` + Feat | `cooldown_reduction 0.7` (30% shorter), `+0.2` Attack Speed, `+3.0` Attack Damage, Night Vision, `+20%` XP | [Open the Veil](RITUALS.md#nyxara-arcana) (`open_the_veil`) | `2h` / `7d` |

### Nyxara devotion, departure, and avatar

- **Objectives:**
  - *Arcane Breadth* (`enchant_category`): Enchant `2` different item categories at an enchanting table, anvil, or Immersive Enchanting ritual (`+1.5` favor, `15m` cooldown, `3h` window).
  - *Alchemist* (`brew_distinct`): Brew `3` different effect potions at a brewing stand or Immersive Brewing station (`+1.5` favor, `20m` cooldown, `3h` window).
  - *Spell Variety* (`afflict_distinct`): Inflict `3` distinct harmful effects on hostiles (`+1.5` favor, `20m` cooldown, `2h` window).
- **Vow:** *Vow of the Clear Mind* (`no_potions`) — `1h` play without drinking potions or eating golden apples (`+4.0` favor / `-1.0` stake, `30m` cooldown).
- **Ascendant Feat:** Complete all `3` objectives and keep `1` vow, **or** defeat Nyxara's avatar.
- **Apostasy:** Phases `50s` / `110s` (`3` Evokers) / `180s` (`sequence` finale under Adventurer; Warden pursuer under Classic/`legacy`). Classic curse (`72h`): Wither II, Darkness I, `1.25×` damage, `1.3×` hunger drain. Scar: `-4%` max HP, `-6%` XP, `+10%` death loss, `-0.03` luck, `+12%` durability wear.
- **Avatar:** `280` HP, `6` Armor, `14` Attack, `0.30` Speed, `0.4` KB Res, `caster` archetype. Drops `runic_gods:staff_of_the_veil` plus `1` roll of either `2–5` Amethyst Shards or `1–3` Enchanted Books, and `50%` chance for `1–3` Runic Fragments. Tower tags: `land`, `ocean`, `sky`, `end=3` (prefers jungle, forest, swamp, mushroom biomes).

---

## Umbriel — The Trickster

![Umbriel the Trickster glowing star sigil telegraph in an amethyst-walled arena](/screenshots/docs/runic-gods/umbriel-chaos-ring-telegraph.webp "Bosses project ground sigil telegraphs before unleashing signature divine attacks.")

- **ID:** `runic_gods:umbriel` | **Domains:** `chaos`, `freedom`, `entropy`
- **Philosophy:** *"Certainty is the enemy of possibility."*
- **Rivals:** Meridian (primary), Aurex (secondary)
- **Binding items:** Chaos Die + Gold Ingot + `minecraft:ender_pearl` + Unbound Rune
- **Prayer & maintenance:** `8s` prayer (`240s` cooldown, `+1.0` favor); grace `8h` play (Adventurer) / `72h` (Classic); decay `2.0/day`
- **Offerings (`runic_gods:voluntary_risk_gambles`):** Accepts `#runic_gods:offerings/rare` plus `ender_pearl`, `gunpowder`, `tnt`, `chorus_fruit`. Base value `0.6` (`4.0×` for `#runic_gods:offerings/rare`), diminishing factor `0.8`, min `0.05`.

### Umbriel tiers and rituals

| Tier | Favor | Active blessings | Unlocked ritual | Cooldown (Adv / Classic) |
|---|---|---|---|---|
| **Initiate** | `10` | `luck_manipulation` (`+1` Luck), `+1.0` Luck attribute | [The Gamble](RITUALS.md#umbriel-chaos) (`the_gamble`) | `20m` / `24h` |
| **Devout** | `35` | `luck_manipulation` (`+2` Luck, `10%` bonus drops), `+2.0` Luck attribute | [Wild Pact](RITUALS.md#umbriel-chaos) (`wild_pact`) | `40m` / `2d` |
| **Exalted** | `70` | `luck_manipulation` (`+3` Luck, `10%` bonus drops), `+3.0` Luck, `+2.0` Attack Damage | [Ruin or Glory](RITUALS.md#umbriel-chaos) (`ruin_or_glory`) | `90m` / `7d` |
| **Ascendant** | `95` + Feat | `luck_manipulation` (`+4` Luck, `25%` bonus drops), `+4.0` Luck, `+3.0` Attack Damage | [Break the Chain](RITUALS.md#umbriel-chaos) (`break_the_chain`) | `2h` / `7d` |

### Umbriel devotion, departure, and avatar

- **Objectives:**
  - *Umbriel's Wager* (`wager`, contract): Stake `1.0` favor and defeat `3` hostiles within `4m` (`+3.0` favor payout, `30m` cooldown, limit `4`).
  - *Risk Taker* (`risk_kills`): Defeat hostiles under `3` distinct risks (`low_health`, `unarmored`, `darkness`, `burning`, `airborne`) (`+2.0` favor, `20m` cooldown, `2h` window).
  - *Marked Hunt* (`marked_hunt`, contract): Defeat `4` hostiles within `4m` while carrying a random debuff without curing with milk (`+3.0` favor, `30m` cooldown, limit `4`).
- **Vow:** *Vow of the Gambler's Mark* (`carry_mark`) — Carry a random debuff (`45m` play) without curing it (`+5.0` favor / `-1.5` stake, `30m` cooldown).
- **Ascendant Feat:** Complete all `3` objectives and keep `1` vow, **or** defeat Umbriel's avatar.
- **Apostasy:** Phases `45s` / `100s` (`4` Witches) / `180s` (`gamble` finale under Adventurer; Warden pursuer under Classic/`legacy`). Classic curse (`72h`): Unluck III, Nausea I, `1.2×` damage, `1.3×` hunger drain. Scar: `-3%` max HP, `-5%` XP, `+10%` death loss, `-0.06` luck, `+14%` durability wear.
- **Avatar:** `300` HP, `6` Armor, `12` Attack, `0.32` Speed, `0.4` KB Res, melee archetype. Drops `runic_gods:entropy_blade` plus `1` roll of either `2–5` Ender Pearls or `1–3` Diamonds, and `50%` chance for `1–3` Runic Fragments. Tower tags: `land`, `ocean`, `sky`, `nether=1`, `end=2` (prefers `swamp=3`, `mushroom=3`).

---

## Viren — The Verdant Warden

![Viren the Verdant Warden boss circling inside a mossy courtyard telegraph ring](/screenshots/docs/runic-gods/viren-nature-arena-telegraph.webp "Clean arena telegraphs give melee and ranged builds fair counterplay windows.")

- **ID:** `runic_gods:viren` | **Domains:** `life`, `nature`, `growth`
- **Philosophy:** *"Take only what you return."*
- **Rivals:** Mortyss (primary), Aurex (secondary)
- **Binding items:** Verdant Seed + Gold Ingot + `minecraft:oak_sapling` + Unbound Rune
- **Prayer & maintenance:** `15s` prayer (`360s` cooldown, `+1.0` favor); grace `8h` play (Adventurer) / `96h` (Classic); decay `1.5/day`
- **Offerings (`runic_gods:sustainable_harvest_and_replant`):** Accepts `#runic_gods:offerings/common` plus `oak_sapling`, `bone_meal`, `wheat`, `carrot`, `potato`, `honeycomb`. Base value `0.4` (`4.0×` for `#runic_gods:offerings/rare`), diminishing factor `0.8`, min `0.05`.

### Viren tiers and rituals

| Tier | Favor | Active blessings | Unlocked ritual | Cooldown (Adv / Classic) |
|---|---|---|---|---|
| **Initiate** | `10` | `0.3` HP/s regen, Nourishment (`1` food/`30s` up to `14`), `15%` bonus harvest drop | [Green Oath](RITUALS.md#viren-life) (`green_oath`) | `20m` / `24h` |
| **Devout** | `35` | `0.6` HP/s regen, `+4.0` Max HP, Nourishment (`1` food/`25s` up to `16`), `15%` bonus harvest | [Seasonal Rite](RITUALS.md#viren-life) (`seasonal_rite`) | `40m` / `7d` |
| **Exalted** | `70` | `0.9` HP/s regen, `+6.0` Max HP, Resistance I, Nourishment (`1` food/`20s` up to `18`), `35%` bonus harvest | [Warden's Claim](RITUALS.md#viren-life) (`wardens_claim`) | `90m` / `7d` |
| **Ascendant** | `95` + Feat | `1.2` HP/s regen, `+8.0` Max HP, Resistance I, `in_natural_biome` `15%` damage resistance, Nourishment (`1` food/`15s` up to `18`), `35%` bonus harvest | [Bloom](RITUALS.md#viren-life) (`bloom_event`) | `2h` / `7d` |

### Viren devotion, departure, and avatar

- **Objectives:**
  - *Harvest and Replant* (`harvest_replant`): Harvest `8` ripe crops and replant each plot within `60s` (`+1.5` favor, `10m` cooldown, `30m` window).
  - *Tend the Wounded* (`heal_allies`): Heal `20` points of missing health on allies via healing/regeneration potions, Stormstrike ally arrows, or ally regeneration effects, max `10` per target (`+2.0` favor, `20m` cooldown, `2h` window).
  - *Restore the Wild* (`plant_habitat`): Plant `8` saplings or flowers of ≥`3` kinds on `#runic_gods:natural_ground` (`+2.0` favor, `30m` cooldown, `2h` window).
- **Vow:** *Vow of the Green Hand* (`harm_no_wildlife`) — `1h` play harming no passive animal (`+4.0` favor / `-1.0` stake, `30m` cooldown).
- **Ascendant Feat:** Complete all `3` objectives and keep `1` vow, **or** defeat Viren's avatar.
- **Apostasy:** Phases `60s` / `120s` (`6` Wolves) / `180s` (`grove` finale under Adventurer; Warden pursuer under Classic/`legacy`). Classic curse (`72h`): Poison II, Hunger II, `1.2×` damage, `1.6×` hunger drain. Scar: `-5%` max HP, `-4%` XP, `+8%` death loss, `-0.03` luck, `+10%` durability wear.
- **Avatar:** `300` HP, `8` Armor, `10` Attack, `0.28` Speed, `0.5` KB Res, `ranged_bow` archetype. Drops `runic_gods:lifewood_bow` plus `1` roll of either `2–5` Golden Apples or `1–3` Emeralds, and `50%` chance for `1–3` Runic Fragments. Tower tags: `land`, `ocean`, `sky` (prefers jungle, forest, taiga, snowy/cold biomes).
