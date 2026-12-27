# Avatars and Divine Weapons

Every god manifests a three-dimensional animated **Avatar** (`runic_gods:god_boss`) that can be challenged for **Deity Sigils**, **Runic Fragments**, domain loot, and **Divine Weapons**.

## Finding and summoning avatars

### 1. Temple Sanctuaries & Challenge Rite (always available, no other mods needed)

Runic Gods 0.4.0 offers **two standalone paths** to challenge every deity's Avatar without needing BrassAmber Battletowers:

- **Temple Sanctuary Summoning:** Discover any deity's worldgen **Temple Sanctuary** (`temple_<god>`), hold that deity's **Challenge Token**, and **Sneak + Right-click** the temple's central **Sacred Altar**. After a staged sanctuary ceremony (igniting all surrounding Sacred Braziers), the deity's Avatar manifests directly inside the `17×17` colonnaded courtyard.
- **Home Monument Challenge Rite:** Any worshipper at **Devout** standing (`challenge.minimumTier = 2`) or higher can summon their patron's avatar directly at their own monument:

1. Craft your patron's **Challenge Token** (Gold Ingots, Locator, and god material).
2. Ensure the arena site in front of your monument is fit:
   - Centered `10` blocks in front of the monument's facing direction (`RADIUS = 8` circular disc inside a `17×17` footprint; up to `15%` outer floor gaps or outer clutter are tolerated).
   - At least `6` blocks of completely clear air above the center (`CENTER_RADIUS = 3`, zero obstructions allowed), and `3` blocks of clear air over the rest of the floor.
   - Loaded, inside the world border, un-protected against you, and at least `48` blocks clear of any other arena center.
3. **Sneak + Right-click** your monument with the token to check the site and preview the fight.
   - If blocks are missing or overhead clearance is blocked, Runic Gods draws world-space markers for `15` seconds (visible even with minimal particles) and prints exact coordinates in chat.
4. **Sneak + Right-click** again within `10` seconds to summon the avatar.

- The token is consumed **only** after the avatar spawns. If everyone leaves or dies and the encounter times out without a victory, the avatar departs and your Challenge Token is returned as a pending reward.
- Disabled on **Peaceful** difficulty. Each player may run at most `1` active Challenge Rite at a time, and up to `challenge.maxConcurrent` (`4`) Challenge Rite encounters may run simultaneously across the server.

### 2. BrassAmber Battletowers integration (optional)

When **BrassAmber Battletowers** (`ba_bt`) is installed and `babtIntegration.enabled = true`:
- Approaching a tower top (`difficulty.bossSpawnTriggerRange = 8.0` blocks) replaces the tower's guardian golem transactionally with a god avatar matching the tower/biome `spawn_tags` (with a `10%` wildcard chance, `babtIntegration.wildcardChance`).
- By default (`boss.maxArenasPerGod = 1`), each god claims at most one active tower at a time (`0` allows unlimited towers). Challenge Rite arenas never count against this cap.
- Defeating a tower avatar unlocks and fills the tower's golem chest and drops the golem's guardian eye (`ba_bt:entities/<tower>_golem`) once per tower.
- With `babtIntegration.collapseConqueredTowers = true` (default), BABT collapses the tower as normal and retires the arena so the god can claim another tower later. With `false`, the tower remains standing and the avatar respawns after its `respawn_delay_ticks` (`72000` ticks = `1` real hour).

### 3. God Locators and Deity Sigil rematches

![Divine Codex Locators chapter illustrating the Civic Seal gold crafting pattern](/screenshots/docs/runic-gods/divine-codex-locator-recipes.webp "Craftable god Locators track known arenas and channel monument rituals.")

- **God Locators** (`Forge Compass`, `Temporal Dial`, etc.): Right-click in the air (`100`-tick cooldown) to check the nearest **recorded** arena of that god (either a discovered Battletower or an active Challenge Rite). Reports distance, compass direction, coordinates, and whether the avatar is present, waiting, or respawning.
- **Deity Sigils:** On a world where conquered towers stay standing (and `boss.sigilSummonEnabled = true`), right-clicking a Deity Sigil within `48` blocks (or inside the bounds) of that god's dead tower arena consumes `1` sigil and summons an immediate rematch.

## Encounter mechanics

- **Danger outlines and accessibility:** Every telegraphed attack draws unfilled geometric danger outlines on the ground (`32`-block / `96`-block visibility) regardless of particle tier or Lodestone cosmetic switches. Telegraphs fill toward white as impact approaches, while persistent hazards show a steady outline; center diamonds denote interruptible casts and crosses denote committed attacks.
- **Non-player & environmental damage reduction (`0.3.2`):** In `GodBossEntity.hurt`, non-player and environmental damage sources (`source.getEntity() == null`, lava, cactus, etc.) deal **75% reduced damage** (`0.25×`) unless bypassing invulnerability (fall damage is ignored completely), while **player-credited summons, tamed pets, Ars Nouveau familiars, Iron's Spellbooks player summons, and Recruits deal full 100% damage**.
- **Phases and enrage:** Avatars switch to Phase 2 / Enrage at `25%` health (`30%` for Khelr), gaining faster action cadence (`final_phase_action_rate_multiplier`).
- **Multiplayer scaling:** When `scaling.multiplayerScalingEnabled = true`, avatar health scales by `H_n = H_1 × (1 + 0.55 × (n - 1)^0.75)` and damage by `0.15` coefficient, plus global `difficulty.bossDifficultyMultiplier` (`1.0` default).
- **Leash and reset:** Avatars remain bound to their `32`-block leash radius. If every player leaves or falls for `boss.resetAfterSeconds` (`120s`), tower avatars reset to full health and Phase 1; Challenge Rite avatars despawn and refund the summoner's token.
- **Temporary arena blocks & Death Mark:**
  - **Aurex** raises **Construct Anchors** (`construct_anchor`) that link pulses.
  - **Mortyss** summons **Soul Candles** (`soul_candle`) and inflicts **Death Mark** (`runic_gods:death_mark`, up to `10` stacks). Breaking/extinguishing a Soul Candle removes `1` stack from all fighters in the arena.
  - **Viren** raises **Lifewood Roots** (`lifewood_roots`) and **Healing Blooms** (`healing_bloom`) that heal the avatar unless broken.
- **Iron's Spells fallback:** With Iron's Spells installed, avatars cast spells from their `spell_pool` and drop matching scrolls (`loot.ironsSpellsScrollDropChance = 0.15`). Without it (or for channeled spells), avatars seamlessly execute their domain's native fallback abilities.

## Victory rewards and pity system

### Participation eligibility

To qualify as a victor, a player must be in Survival or Adventure (not Creative or Spectator) and meet:
- **Contribution (`rewards.damageFraction = 0.01`):** Deal at least `1%` of the avatar's max health (minimum `1.0` damage, including damage via tamed pets, familiars, recruits, or player summons), **or** provide healing/support worth at least `2%` of the avatar's max health (minimum `4.0` HP / `2` hearts) to active fighters.
- **Presence (`rewards.presenceSeconds = 10`):** Spend at least `10` seconds in the arena during the fight (automatically clamped to shorter fight durations with a `1`-second floor so fast kills by in-arena fighters still reward them).
- **Reconnect grace (`rewards.reconnectGraceSeconds = 120`):** Eligible fighters who disconnect shortly before victory still receive their reward claims on login.

### Reward modes (`rewards.mode`)

- **`PERSONAL` (default):** Every eligible victor receives their own personal reward rolls:
  - **First victory** over a god's avatar guarantees `1×` **Deity Sigil** and `1×` **Signature Weapon** for that god.
  - **Repeat victories** roll each player's own `25%` weapon drop chance with personal pity (`signature_weapon_pity = 3`: guaranteed on the 4th kill if the previous 3 missed).
- **`SHARED`:** Every eligible victor still receives their own first-victory **Deity Sigil**, while `1` weapon roll happens per victory (by the killer, or top contributor).

Rewards that do not fit in your inventory are stored safely in the world's `RewardLedger` and delivered automatically when you visit your monument, log in, or run `/runic_gods rewards claim`.

### Standard boss loot drops

In addition to personal sigil/weapon claims, each built-in avatar's entity loot table rolls:
- `50%` chance for `1–3` **Runic Fragments** (tagged with `SourceGod`)
- `1` roll picking one god-specific treasure (`2–5` primary **or** `1–3` secondary):
  - **Aurex:** Gold Ingots or Netherite Scraps
  - **Chronyx:** Diamonds or Bottles o' Enchanting
  - **Khelr:** Netherite Scraps or Diamonds
  - **Meridian:** Emeralds or Diamonds
  - **Mortyss:** Nether Stars or Wither Skeleton Skulls
  - **Nyxara:** Amethyst Shards or Enchanted Books
  - **Umbriel:** Ender Pearls or Diamonds
  - **Viren:** Golden Apples or Emeralds

---

## Divine Weapons

All nine divine weapons are **Epic**, **fire-resistant**, have `3000` durability, mining level `5` (above Netherite), enchantability `22`, and are repaired at an anvil with **Runic Fragments**.

![Divine Codex chapter detailing Gavel of Order and shared weapon safety/cooldown mechanics](/screenshots/docs/runic-gods/divine-codex-weapons-guide.webp "Learn exact cooldown rules and signature abilities for all nine divine weapons.")

- **Shared cooldown persistence:** Ability cooldowns are tracked on both the player and the `ItemStack` using overworld game time—dropping, trading, or relogging cannot reset them.
- **Patron affinity, attunement & blessings:** Worshippers of a weapon's patron god recover its ability `10%` faster, and **Weapon Attunement** (`/runic_gods attune`) scales cooldown recovery (`0.90×` / `0.82×` / `0.75×`), bonus attack damage (`+1` / `+2` / `+3`), and domain passives across **Devoted**, **Exalted**, and **Ascendant** tiers while aligned. `cooldown_reduction` blessings (Chronyx / Nyxara) shorten recovery further.
- **Strict safety checks & durability cost:** Abilities never hit you, allies, FTB Teams or scoreboard teammates, tamed pets (including Petting companions), Ars Nouveau familiars, recruits, owned summons, villagers, golems, or PvP-protected players. Executing a melee divine ability costs `2` durability (`3` durability for Lifewood Bow's **Stormstrike** and Lifewood Crossbow's **Ensnaring Shot**). If an ability has no valid target, safe path, or summon space, it displays the reason in the action bar and **spends no cooldown or durability**.

### Divine weapons reference

Melee attack values below show **total in-game Attack Damage** (player base `1` + weapon modifier) and attack speed.

| Weapon (`id`) | God | Damage / Speed | Ability (`Cooldown`) | Passive |
|---|---|---|---|---|
| **Worldshaper's Hammer** (`worldshaper_hammer`) | Aurex | `15` (`+14`) / `0.9` spd | **Divine Mandate** (`24s`): `5`-block AoE shockwave dealing `8` dmg, `0.8` knockback, `10s` Glowing; grants self `6s` Resistance I. | **Masterwork Tempering:** `+25%` damage vs armored foes and constructs/golems; worthy kills mend your most damaged worn armor piece (`3s` cooldown, doubled at Attunement II+); grants brief Resistance I on hit at Attunement II+. |
| **Chrono-Rapier** (`chrono_rapier`) | Chronyx | `9` (`+8`) / `1.6` spd | **Rift Walk** (`15s`): Safely teleport up to `16` blocks along your gaze; `6` dmg + `3s` Blindness in `4`-block arrival radius. | **Temporal Stagger:** Every 3rd melee hit (or falling crit) inflicts Slowness II & Mining Fatigue II (`2.5s`, `3.5s` at Attunement II+); immune to Ender Pearl self-damage while held (mainhand or offhand). |
| **Warblade of Khelr** (`warblade_of_khelr`) | Khelr | `13` (`+12`) / `1.4` spd | **Inferno Charge** (`20s`): Safe `6`-block dash hitting targets on path for `10` dmg + `6s` fire; grants self `4s` Fire Resistance. | Melee hits ignite targets for `3s` (`4s` + brief Fire Resistance at Attunement II+). |
| **Gavel of Order** (`gavel_of_order`) | Meridian | `10` (`+9`) / `1.2` spd | **Prophet's Judgment** (`30s`): Summons `3` friendly Vex allies for `15s` (drop nothing) + grants self `15s` Luck I and Resistance I. | Hostiles (`Enemy`) within `8` blocks (`12` at Attunement II+) in line of sight glow while held. |
| **Soul Scythe** (`soul_scythe`) | Mortyss | `8` (`+7`) / `2.2` spd | **Sanguine Pact** (`18s`): Sacrifice `4` hearts (`8` HP) for `8s` of `30%` actual-damage lifesteal (up to `3` hearts/s) + `4s` Wither I on hit (live countdown shown on the Divine HUD). | Slaying a worthy hostile mob heals `1` heart (`2` HP). |
| **Staff of the Veil** (`staff_of_the_veil`) | Nyxara | `7` (`+6`) / `1.0` spd | **Eldritch Barrage** (`14s`): Fires `5` timed magic bolts (`0.5s` apart, `5` dmg each) at the nearest visible hostile within `12` blocks (blocked by cover). | **Veil Echo:** Periodic arcane pulse (`+3` dmg, `+5` at Attunement II+, `1.5s` cooldown) on melee strike; `+15%` (`+20%` at Attunement I+) bonus XP from melee kills. |
| **Entropy Blade** (`entropy_blade`) | Umbriel | `16` (`+15`) / `0.8` spd | **Entropy** (`22s`): Unleashes the announced outcome in a `6`-block radius (`8` base dmg) from a seeded, non-repeating 5-outcome cycle, then reveals the next outcome in action bar and item tooltip. | Melee hits inflict Slowness I for `2s`. |
| **Lifewood Bow** (`lifewood_bow`) | Viren | `14`-tick full draw (`30%` faster) | **Stormstrike** (`12s`, Sneak + Right-click): Instant straight arrow + `4s` Speed II; deals `+6` dmg + Slowness IV (`2s`) to hostiles, **or** heals `4` HP (`6` HP at Attunement II+) + `3s` Regen I on allies. | Straight no-gravity arrows (`+1` base damage, scaled by Attunement); Speed I while held. |
| **Lifewood Crossbow** (`lifewood_crossbow`) | Viren | Vanilla crossbow draw | **Ensnaring Shot** (`16s`, Sneak + Right-click when loaded): Fires a `3.5` base-damage bolt (`~11` dmg) that roots (`Slowness 127` for `4s`) and inflicts **Poison II** (`6s`) on hostiles, **or** **Verdant Mend** on allies (heals `4–6` HP, cleanses Poison/Wither, grants Absorption + Regen). | Supports firework rockets (with firework visual state); Attunement scales bolt damage. |

> **Note on Lifewood Crossbow:** `runic_gods:lifewood_crossbow` is a fully implemented Life-domain divine weapon registered by the mod, while Viren's built-in avatar configuration (`viren.json`) assigns `runic_gods:lifewood_bow` as her `weapon_id` drop. Pack makers can award `lifewood_crossbow` via custom god overrides, loot tables, or quest rewards.

### Entropy Blade outcomes

Each player has their own deterministic seeded rotation (`EntropyRotationAbility`), so relogging preserves the upcoming outcome and the same outcome never repeats twice in a row:
1. **Frost:** `8` dmg (`100%`), Slowness IV (`3s`), and `140` freeze ticks.
2. **Displacement:** `4` dmg (`50%`) and radial knockback launch away from you.
3. **Hex:** `4` dmg (`50%`), Weakness II (`8s`), and Glowing (`8s`).
4. **Spark:** Strikes up to `3` nearest targets with arc lightning lines (`12` dmg to closest, `4.8` dmg to up to `2` others).
5. **Tempest:** `4` dmg (`50%`) and Levitation I (`1.5s`).
