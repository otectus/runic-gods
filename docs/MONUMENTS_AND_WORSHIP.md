# Monuments and Worship

Faith in Runic Gods centers on your **Monument**, your **Favor**, your **Grace** window, and the **Devotion** tasks you perform in daily play.

## Shrines and Monuments

### Raising a monument

1. Craft an **Unbound Rune** and bind it to your chosen god (see [Getting Started](GETTING_STARTED.md#core-crafting-recipes)).
2. Place an empty **Armor Stand** on dry, solid ground where you have permission to build.
   - The stand cannot hold any armor or items, and cannot be a marker or invulnerable decorative stand.
3. Right-click the stand while holding the **Bound Rune** within reach.

The stand and rune are consumed, a carved Monument block rises facing you, and you become bound to that god. Your newest raised monument becomes your **home monument**.

### Moving, protecting, and sharing monuments

- **Protection:** By default (`monument.allowMonumentBreaking = false`), other players, explosions, and pistons cannot break or push a monument.
- **Relocation:** Sneak while breaking your own monument (when `binding.allowOwnerRelocation = true`) to pick it up whole. The dropped item keeps its god, owner, access mode, and party list. Ritual cooldowns stay on you, so relocating never resets timers.
- **Replacement monuments:** If `binding.allowReplacementMonuments = true`, a bound player may bind a new monument to their *current* god without losing favor or tiers; the new monument becomes their home monument.
- **Recovering a lost binding:** If your own monument still stands while your binding was lost, sneak-right-click it with an empty hand to rebind at no cost.
- **Access control:** Monuments start `private`. You can inspect any monument's owner, god, and access mode by sneak-using it with an empty hand (or looking at it with Jade installed). To share a monument you own, look at it (within `6` blocks) or stand with your home monument loaded and run:
  - `/runic_gods monument access private` — only you (and operators)
  - `/runic_gods monument access faith` — anyone bound to the same god
  - `/runic_gods monument access party` — you plus up to `16` players added with `/runic_gods monument party add <player>` (and `remove <player>`), as well as members of your **FTB Teams** party automatically (`FtbTeamsCompat`) when FTB Teams is installed
- **Ascendant Halo:** Once a monument's owner completes their patron's Ascendant feat, the monument displays a glowing halo above it (players can toggle `ui.monumentHalo` in Display Settings).

## Favor, tiers, grace, and decay

### Tiers and replacement

Each god defines four favor thresholds (default `10` **Initiate**, `35` **Devout**, `70` **Exalted**, `95` **Ascendant**) and a cap (`100` for all built-in gods).

- **Blessings replace, not stack:** When you cross into a higher tier, its blessing list replaces the previous tier's set. Only datapack entries marked `"always_on": true` carry upward across tiers.
- **Ascendant Feat requirement:** Reaching `95` favor alone does not unlock Ascendant. You must also complete your god's Ascendant feat (either all three devotion objectives + one kept vow, or defeating that god's avatar).
- **Demotion:** If favor decays below a tier's threshold, your tier drops accordingly.

### Blessing states

| State | Meaning |
|---|---|
| `Unbound` | Not serving any god. |
| `Active` | Bound, grace active, and tier ≥ Initiate — blessings and rituals work normally. |
| `Halted` | Your grace window ran out — favor and tier remain, but blessings pause until you worship again. |
| `Forsworn` | You recently abandoned a god and are waiting out the faith-change cooldown before binding anew. |
| `Missing deity` | The datapack defining your god is no longer loaded; use `/runic_gods faith release` to clear it safely. |

### Adventurer vs Classic clocks

New worlds use the **Adventurer** profile (`ONLINE` clock), while worlds upgraded from `0.2.x` keep **Classic** (`REAL_TIME` clock) unless changed in `runic_gods-server.toml` (`progression.profile`).

- **Under Adventurer:** Grace (`8h` for built-in gods), decay, faith cooldowns (`30m`), and ritual cooldowns count **only time spent online**. Completing a prayer, making an offering, or finishing a devotion objective renews grace.
- **Under Classic:** Grace (`48–96h` depending on god) and favor decay run on **wall-clock time**, including while offline (up to `worship.favorOfflineCatchUpHours = 72h` per settlement). Only offerings and devotion objectives renew grace; prayers grant favor without refreshing grace.
- In both profiles, `worship.favorDecayPausedWhilePraying = true` pauses favor decay while you are actively praying at your monument.

## Prayer

Right-click your monument with an **empty hand** to begin praying.

![Deity Monument Shrine screen displaying Patron Favor progress, blessings, and Ritual controls](/screenshots/docs/runic-gods/shrine-monument-prayer-overlay.webp "Pray at your built Monument Shrine to raise Favor, check vows, and cast patron Rituals.")

- Stay within `4` blocks of the monument until the prayer bar finishes (`8–15s` depending on the god).
- Taking damage, moving too far away, dying, changing dimensions, breaking the monument, right-clicking again, or running `/runic_gods prayer cancel` ends the prayer early with no favor and no cooldown.
- Prayer cooldowns (`240–360s`) always count **play time** on every profile.
- **Reconciliation:** If two worshippers of rival gods complete their prayers within `8` blocks and `30` seconds (`600` ticks) of each other under `CONTESTS` rivalry mode, they reconcile for bonus favor (`+2.0` each, once per pair per in-game day).

## Offerings

### Offering items and bulk confirmation

- **Quick offer (plain Use):** Right-click your monument holding an accepted item to offer **1 unit** immediately.
- **Bulk offer (Sneak-Use):** Sneak-right-click to preview offering up to `offerings.bulkOfferMaxUnits` (`64`). The preview shows the exact unit count taken, total favor earned, diminishing-returns percentage, and any remainder kept. Sneak-use again within `10` seconds to confirm.
- Items with crafting remainders (such as buckets) return their remainder item.
- When your favor is already at cap, offerings ask for confirmation and only renew your grace timer.

### Valuable item protection and prohibited items

When `offerings.protectValuables = true` (default), plain-use refuses items that are:
- Named, enchanted, written/enchanted books, or filled containers
- Divine weapons or tagged in `#runic_gods:offering_protected` (Elytra, Totem, Nether Star, Dragon Egg, Beacon, Conduit, Heart of the Sea, Trident, Netherite Ingot/Block, music discs)

You can still offer protected items intentionally by using **Sneak-Use** to preview and confirm. Items in `#runic_gods:never_offer` (runes, monuments, ruined idols, runic fragments, sigils, challenge tokens, locators) can never be offered.

### Proof requirements and diminishing returns

Some gods verify **how** you obtained an offering:
- **Crafted yourself (`must_be_crafted`, Aurex):** Tracked when you craft at a crafting table, smelt in a furnace, quench at an **Immersive Smithing** trough, stitch leatherwork at an **Immersive Tanning** station (`LeatherworkStitchedEvent`), or craft jewelry at an **Immersive Jewelry** bench (`JewelryCraftedEvent`), with same-tick stack-identity deduplication (`0.3.2`). Smithing-table upgrades do not trigger Forge craft events in 1.20.1, so netherite upgrades are excluded via `#runic_gods:smithed_upgrades`.
- **Combat kill credit (`requires_kill_credit`, Khelr):** Dropped by hostiles you killed yourself (spawner mobs and player-owned summons never grant credit).
- **Deathbound (`requires_deathbound`, Mortyss):** Taken from undead mobs you defeated yourself.

Repeating offerings of the same category reduces each successive item's value (`diminishing_factor = 0.8`, floor `0.05`). Category weariness recovers with a half-life of `60` minutes of play under Adventurer (`12` real hours under Classic). Check `/runic_gods offerings` or your status **Worship** tab to see current category percentages.

## Devotion, vows, feats, and titles

### Passive objectives and contracts

Each god defines three **Devotion Objectives**:
- **Passive objectives** track normal gameplay automatically (crafting distinct equipment including **Immersive Tanning** / **Immersive Jewelry** recipes, anvil repairs, trading varied goods, brewing distinct potions including **Immersive Brewing** kettles/alembics, slaying distinct mobs, enchanting across **Immersive Enchanting** rituals, harvesting & replanting crops within `60s`, healing allies with potions, planting diverse flora, placing a memorial at your death spot, or recovering half your death drops).
- **Contracts** are started deliberately via `/runic_gods devotion begin <objective>` (or started with a `1.5×` favor bonus by Chronyx's **Time Contract** and Khelr's **War Vow** rituals). Only one contract runs at a time; abandon it anytime with `/runic_gods devotion abandon`. Failing or letting a wager's timer expire forfeits any staked favor.

Automation (fake players/machines) and spawner/summoned mobs never grant devotion credit. If `keepInventory` is enabled or a grave/corpse mod (`gravestone`, `tombstone`, `corpse`, or `yigd`) intercepts inventory drops (`DevotionService.requirementMet("inventory_drops")`), Mortyss's *Reclaim* objective automatically switches to *Night Vigil*.

### Vows

Every god offers an optional **Vow** (`/runic_gods vow swear`):
- Keeping a restriction (no breaking tools, no teleporting, keeping an ally alive, harming no villagers/golems, no deaths, no potions/golden apples, carrying a random mark without milk, harming no passive animals) for its full duration grants `+4.0` to `+5.0` favor, counts toward **Atonement**, and helps unlock the **Ascendant Feat**.
- Breaking the vow early deducts its stake (`1.0`–`1.5` favor). You can cancel cleanly at any time with `/runic_gods vow renounce` for zero reward and zero penalty.

### Mastery and horizontal titles

Runic Gods records your lifetime mastery per god (objectives completed, contracts finished, vows kept, avatar victories, flawless victories, and feat completion). Mastery unlocks five permanent cosmetic titles (`/runic_gods title`, `/runic_gods title set <title>`):

| Title | Requirement |
|---|---|
| `Devoted of <God>` | Complete `10` devotion objectives for that god |
| `Vowkeeper of <God>` | Keep `3` vows for that god |
| `Breaker of <God>'s Avatar` | Defeat that god's avatar at least once |
| `Flawless before <God>` | Defeat that god's avatar without taking any damage |
| `Ascendant of <God>` | Complete that god's Ascendant feat |

## Blessing effect types reference

| Blessing type | What it does |
|---|---|
| `attribute_modifier` | Grants vanilla/modded attribute bonuses (max health, armor, attack damage, attack speed, movement speed, knockback resistance, luck) |
| `potion_effect` | Maintains a specific mob effect while your blessing is `Active` (tracked by `OwnedEffectLedger` so external/beacon potions are untouched) |
| `passive_regen` | Heals fractional HP every `5` ticks (`0–20` HP/s cap); optional `requires_satiation` (≥`18` food) or `scales_with_environment` (double under open sky) |
| `nourishment` | Restores food periodically up to a cap (`max_food`) |
| `harvest_bonus` | Percentage chance for bonus drops when harvesting ripe crops |
| `experience_bonus` | Bonus percentage multiplier on experience gained |
| `trade_efficiency` | Percentage discount (`trade_discount`, `0–60%`) on villager trade emerald prices (and coin prices when bridged by Runecraft Core) |
| `cooldown_reduction` | Shortens divine weapon ability cooldowns and vanilla items listed in `blessings.cooldownReducibleItems` (default `ender_pearl`, `chorus_fruit`), `multiplier` `0.2–1.0` |
| `durability_multiplier` | Scales positive item durability wear inside `ItemStack.hurt` (immediately before `Enchantments.UNBREAKING`, `0.5` = half wear). Non-positive repair deltas pass through untouched (preserving repair kits and Afterwear broken items), and `FakePlayer` machines are excluded (`0.3.4`). |
| `death_penalty_reduction` | Retains a fraction of XP and inventory items on death, plus optional deterministic `keep_hotbar` (slots `0–8`) and `keep_armor` (slots `0–3`) preservation. At `LivingDeathEvent`, Runic Gods snapshots matching stack identities (excluding Curse of Vanishing and skipping when `keepInventory` is true) and pulls retained drops at `LivingDropsEvent` (`HIGH` priority) before grave or corpse mods capture remaining drops. |
| `conditional_combat` | Bonus `damage_bonus` (`0–1000%`) and `damage_resistance` (`0–95%`) while a condition holds: `low_health` (`< 50%` HP), `critical_health` (`< 25%` HP), `last_stand` (`< 20%` HP and hit within `10s`), `outnumbered` (`≥ 3` hostiles targeting you within `16` blocks), `bloodied` (while hurt), or `in_natural_biome` (`#runic_gods:natural_biomes` under open sky or on `#runic_gods:natural_ground`) |
| `luck_manipulation` | Grants the Luck mob effect (`luck_amplifier`, `0–9`) and optional `bonus_drop_chance` (`0–100%`) |
| `reactive_effects` | Triggers temporary buffs on `hurt` or `respawn` with an internal cooldown |
| `transgression` | Rule-bending abilities with trade-offs (`shadow_sight`, `phase_walk`, `soul_leech`, `void_touch`, `ethereal_form`) |
