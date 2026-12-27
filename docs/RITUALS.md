# Rituals

Each tier you reach with a patron god (`Initiate`, `Devout`, `Exalted`, `Ascendant`) unlocks one **Monument Ritual** (`32` built-in rituals across the eight gods, plus legacy `heal_aura` for datapacks).

## How rituals work

1. **Hold your god's relic:** Use either your god's **Deity Sigil** or **Locator** (`Forge Compass`, `Temporal Dial`, etc.) while facing your monument (or a monument you have permission to use).
2. **Choose a ritual:** **Right-click** the monument to cycle through your unlocked rituals, or run `/runic_gods ritual select <ritual>`.
3. **Preview:** **Sneak + Right-click** the monument to inspect the ritual's preview — exact effects, area, duration, targets reached, offhand workpiece, costs, and resulting cooldown.
4. **Perform:** **Sneak + Right-click** again within `10` seconds to cast it.
   - Previews are fingerprinted: swapping your offhand item or changing an option requires a fresh preview.
   - Costs (items, favor, or experience levels) are deducted **only** if the ritual succeeds.

### Ritual rules

- **Allies only:** Area buffs and healing reach only you, your scoreboard or FTB Teams party, your monument's party (`monument party add`), and fellow worshippers of the same god. Healing rituals (`Bloom`, `heal_aura`) also heal villagers, golems, recruits, and tamed animals/familiars — never hostile mobs.
- **No free XP:** No ritual grants free experience levels.
- **Player-owned cooldowns & session auras:** Cooldowns are saved on **you**, not on the monument block, so moving or rebuilding a monument never resets timers. Active area auras (`Anoint Workshop`, `Banner of Strife`, `Edict`, `Warden's Claim`) are server session state: a server restart ends active auras early, and casting the same aura replaces your previous one.
- **Profile cooldown scaling:** Each ritual declares an Adventurer (`adventurer_cooldown`, session-scale) and Classic (`cooldown`, daily/weekly) cooldown, multiplied by `rituals.cooldownMultiplier`.
- **Open-air relic actions:** For rituals that create a return point or toggleable pact (**Timeline Swap**, **Ledger Mark**, **Wild Pact**), **Sneak + Right-click in the air** while holding your god's relic triggers the return or ends the pact early.
- **Ritual options:** Customize parameterized rituals before previewing:
  - `/runic_gods ritual option edict <shelter|vigil|sanctuary>` (Meridian)
  - `/runic_gods ritual option wild_pact <5|10|15>` (Umbriel)

---

## All 33 rituals

### Aurex (`creation`)

| Tier | Ritual (`id`) | Effect, cost, and rules | Cooldown (Adv / Classic) |
|---|---|---|---|
| Initiate | **Temper** (`temper_item`) | Repairs a damaged item in your **offhand** by `25%` of its max durability (`max(1, maxDamage / 4)`), spending `1` unit of its valid repair material from your inventory. | `20m` / `24h` |
| Devout | **Smith's Ward** (`seal_item`) | Grants you **Resistance I** for `10m`. | `40m` / `24h` |
| Exalted | **Forge Oath** (`forge_oath`) | Grants you **Haste II** and **Strength I** for `5m`. | `90m` / `7d` |
| Ascendant | **Anoint Workshop** (`anoint_workshop`) | Creates a `10m` monument aura (`16`-block radius) granting **Haste II** to allies inside. (Does not modify crafting recipes.) | `2h` / `7d` |

### Chronyx (`time`)

| Tier | Ritual (`id`) | Effect, cost, and rules | Cooldown (Adv / Classic) |
|---|---|---|---|
| Initiate | **Time Contract** (`time_contract`) | Immediately starts Chronyx's `route_runner` contract; completing it awards **1.5×** favor (`3.75` base). | `20m` / `24h` |
| Devout | **Timeline Swap** (`timeline_swap`) | Marks your current coordinates for `2m`. **Sneak-use** your relic in the air once to teleport back safely (never rolls back blocks or inventory). | `40m` / `2d` |
| Exalted | **Rewind Tax** (`rewind_tax`) | Costs `2.0` favor to restore your health to the highest value you held during the last `30s`. | `90m` / `7d` |
| Ascendant | **Temporal Storm** (`temporal_storm`) | Grants **Speed II**, **Haste II**, and **Jump Boost I** for `5m` to you and allies within `16` blocks of the monument. | `2h` / `7d` |

### Khelr (`war`)

| Tier | Ritual (`id`) | Effect, cost, and rules | Cooldown (Adv / Classic) |
|---|---|---|---|
| Initiate | **War Vow** (`war_vow`) | Immediately starts Khelr's `hold_the_line` contract; completing it awards **1.5×** favor (`4.5` base). | `20m` / `24h` |
| Devout | **Blood Oath** (`blood_oath`) | Grants you **Strength II** and **Speed I** for `5m`, accompanied by **Hunger II** for `5m`. | `40m` / `2d` |
| Exalted | **Banner of Strife** (`banner_of_strife`) | Places a `3m` rally aura (`12`-block radius) where you stand, granting **Strength I** and **Resistance I** to allies inside. | `90m` / `7d` |
| Ascendant | **Champion's Call** (`call_the_trial`) | Grants you **Strength II**, **Resistance I**, and **Glowing** for `10m`. | `2h` / `7d` |

### Meridian (`order`)

| Tier | Ritual (`id`) | Effect, cost, and rules | Cooldown (Adv / Classic) |
|---|---|---|---|
| Initiate | **Civic Tithe** (`civic_tithe`) | Costs `4` Emeralds to grant you **Hero of the Village I** for `20m`. | `20m` / `24h` |
| Devout | **Edict** (`edict`) | Projects a `10m` protective aura (`24`-block radius around monument). Choose the rule via `/runic_gods ritual option edict <rule>`:<br>- `shelter` (default): Resistance I to allies<br>- `vigil`: nearby hostiles glow through walls<br>- `sanctuary`: blocks natural, patrol, and reinforcement hostile spawns inside | `40m` / `2d` |
| Exalted | **Census** (`census`) | Counts villagers, iron golems, beds, job sites, and bells within `48` blocks of the monument and grants you **Luck I** for `10m`. | `90m` / `7d` |
| Ascendant | **Decree of Silence** (`decree_of_silence`) | Clears **Bad Omen** from allies within `24` blocks of the monument and grants them **Resistance I** and **Hero of the Village I** for `10m`. | `2h` / `7d` |

### Mortyss (`death`)

| Tier | Ritual (`id`) | Effect, cost, and rules | Cooldown (Adv / Classic) |
|---|---|---|---|
| Initiate | **Ledger Mark** (`ledger_mark`) | Arms a ledger mark for `1h`. After your next death, sneak-use your relic in the air within `10m` to teleport back to where you died once. | `20m` / `24h` |
| Devout | **Rite of Passing** (`rite_of_passing`) | Costs `1.0` favor to teleport your own dropped death-item entities or loaded non-empty **Corpse** containers in the same dimension onto your monument (moves entities without duplicating). | `40m` / `2d` |
| Exalted | **Soul Audit** (`soul_audit`) | Counts undead mobs within `32` blocks and applies **Glowing** to them for `1m`. | `90m` / `7d` |
| Ascendant | **Gatekeeper's Ward** (`open_the_gate`) | Grants you **Absorption II**, **Resistance I**, and **Night Vision** for `10m`. | `2h` / `7d` |

### Nyxara (`arcana`)

| Tier | Ritual (`id`) | Effect, cost, and rules | Cooldown (Adv / Classic) |
|---|---|---|---|
| Initiate | **Arcane Study** (`arcane_study`) | Costs `3` experience levels to study an enchanted item or potion in your **offhand** (item is not consumed), advancing Nyxara's enchanting or brewing objective once per distinct type/category. | `20m` / `24h` |
| Devout | **Glyph Sight** (`glyph_whisper`) | Grants you **Night Vision** and **Conduit Power** for `10m`. | `40m` / `7d` |
| Exalted | **Ritual Rewrite** (`ritual_rewrite`) | Pays `1.0–5.0` favor (scaling with remaining cooldown: `1 + remainingMinutes / 15`, capped at `5`) to clear the cooldown of the last other ritual you performed. | `90m` / `7d` |
| Ascendant | **Open the Veil** (`open_the_veil`) | Grants **Strength I**, **Night Vision**, and **Conduit Power** for `5m` to you and allies within `16` blocks of the monument. | `2h` / `7d` |

### Umbriel (`chaos`)

| Tier | Ritual (`id`) | Effect, cost, and rules | Cooldown (Adv / Classic) |
|---|---|---|---|
| Initiate | **The Gamble** (`the_gamble`) | Stakes `1.0` favor on a seeded `7`-outcome table (`6` equal chances of Luck III `10m`, Strength II `5m`, Speed III `10m`, Absorption IV `10m`, Jump Boost IV `5m`, or Invisibility `5m`; `1` chance of nothing). Draw is fixed per counter; re-previewing does not reroll. | `20m` / `24h` |
| Devout | **Wild Pact** (`wild_pact`) | Previews `2` seeded boons (level II, chosen from Luck, Strength, Speed, Resistance) and `1` bane (level I: Hunger, Unluck, or Weakness) for `5`, `10` (default), or `15` minutes (`/runic_gods ritual option wild_pact <5|10|15>`). Sneak-use relic in air to cancel all three together. | `40m` / `2d` |
| Exalted | **Ruin or Glory** (`ruin_or_glory`) | `60%` **Glory** (`10m` Strength III, Speed III, Luck IV, Absorption IV) or `40%` **Ruin** (`5m` Weakness II, Slowness II, Unluck III, Hunger III), seeded before confirmation. | `90m` / `7d` |
| Ascendant | **Break the Chain** (`break_the_chain`) | Purges all harmful effects from you, then grants **Strength III**, **Speed III**, and **Resistance II** for `2m 30s`. | `2h` / `7d` |

### Viren (`life`)

| Tier | Ritual (`id`) | Effect, cost, and rules | Cooldown (Adv / Classic) |
|---|---|---|---|
| Initiate | **Green Oath** (`green_oath`) | Starts a `10m` task to harvest and replant `6` ripe crops for `+2.0` favor. | `20m` / `24h` |
| Devout | **Seasonal Rite** (`seasonal_rite`) | Advances up to `32` crops within `8` blocks (`±2` vertical) of the monument by `1` growth stage (`1` growth per plot per `24,000`-tick day; per-plot cooldown lives in server memory). | `40m` / `7d` |
| Exalted | **Warden's Claim** (`wardens_claim`) | Creates a `10m` monument aura (`16`-block radius) granting **Resistance I** and **Regeneration I** to allies inside. | `90m` / `7d` |
| Ascendant | **Bloom** (`bloom_event`) | Heals allies, villagers, and tamed animals within `24` blocks by `6` HP (`3` hearts) and grants allied players **Regeneration II** (`30s`) and **Absorption I** (`5m`). | `2h` / `7d` |

### Legacy (`heal_aura`)

Available for custom datapack gods (`"type": "heal_aura"` with optional `"amount"` default `4.0` and `"radius"` default `8`): heals allies, villagers, and tamed animals within range while leaving hostiles untouched.
