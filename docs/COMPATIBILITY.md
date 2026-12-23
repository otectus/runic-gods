# Compatibility, Integrations, and Upgrading

## Network and side requirements

- **Required on both client and server:** Runic Gods (`0.3.4`), **GeckoLib** (`4.8.3`–`4.x`), **Lodestone** (`1.20.1-1.6.4.1`, CurseForge file `6213794`), and **Curios** (`5.9.1+1.20.1` / `5.x`).
- **Network protocol:** Version `7` (`ModNetwork.PROTOCOL_VERSION`). Client and server must run matching Runic Gods builds.
- **Sync model:**
  - `runic_gods-server.toml` is authoritative and automatically synchronized by Forge to connecting clients.
  - Loaded gods (`SyncGodRenderDataPacket`, `SyncDisplaySnapshotPacket`), player divinity state, private status snapshots, and server-written Divine Codex pages sync from server to client on login, dimension travel, and `/reload`.
  - Keep `runic_gods-common.toml` identical between clients and dedicated servers.

## Mod integrations matrix

Run `/runic_gods admin integrations` in-game to inspect the live `IntegrationRegistry` status of every dependency and optional mod (`NOT_INSTALLED`, `AVAILABLE`, `ACTIVE`, `PARTIAL`, `UNSUPPORTED_VERSION`, `FAILED`, `DISABLED`).

| Mod (`mod_id`) | Requirement | Tested version | Behavior and adapter notes |
|---|---|---|---|
| **GeckoLib** (`geckolib`) | Required | `4.8.3`–`4.x` (`4.8.6` tested) | Powers 3D boss entity models and 31-clip animation state machines. Versions outside `4.x` report `UNSUPPORTED_VERSION`. |
| **Lodestone** (`lodestone`) | Required | `1.20.1-1.6.4.1` (file `6213794`) | Powers client semantic VFX particle trails, ribbons, and sigils. Loaded on both sides; rendering subscribers run strictly client-side. |
| **Curios** (`curios`) | Required (by Lodestone) | `5.9.1+1.20.1` (`5.14.1` tested) | Installed as Lodestone's Forge prerequisite. Runic Gods adds no Curios slots. |
| **BrassAmber Battletowers** (`ba_bt`) | Optional | `1.20.1-3.0.0-beta3.2.1` | Replaces tower top golems transactionally with god avatars. Unlocks the golem vault chest and rolls the guardian eye (`ba_bt:entities/<tower>_golem`) on defeat. Controlled by `babtIntegration.enabled`, `babtIntegration.wildcardChance`, and `babtIntegration.collapseConqueredTowers`. |
| **Iron's Spells 'n Spellbooks** (`irons_spellbooks`) | Optional (reflection) | `3.16.4` tested | Avatars cast spells from `spell_pool` and drop matching spell scrolls (`loot.ironsSpellsScrollDropChance`). `CONTINUOUS` channeled spells and missing/unrecognized APIs automatically fall back to the god's native `fallback_ability`. Player-cast `IMagicSummon` allies are protected and credit their summoner. |
| **Simply Swords** (`simplyswords`) | Optional | Any (`[0,)`) | Custom or overridden gods can assign Simply Swords item IDs in `boss.weapon_id` and gate loot via the `runic_gods:mod_loaded` loot condition; optional `#simplyswords:swords` tags enrich equipment rules. Falls back to `fallback_weapon_id` if absent. |
| **Jade** (`jade`) | Optional (client) | `11.13.1`–`11.13.3` (`11.x`) | Displays deity, keeper, access mode, standing, and Ascendant halo status on Monuments, plus former deity/keeper/return hints on Ruined Idols. Client providers load strictly on `Dist.CLIENT`. Non-`11.x` builds report `UNSUPPORTED_VERSION`. |
| **JEI** (`jei`) | Optional (client) | `15.20.0.135`–`15.75.0.244` (`15.x`) | Registers per-god subtypes for Runes, Deity Sigils, and Challenge Tokens; shows `runic_gods:bind_rune` recipes (using server-safe `RegistryAccess.EMPTY` while preserving the unbound rune constraint) and ingredient info pages. Non-`15.x` builds stay off. |
| **playerAnimator** (`playeranimator`) | Optional (client) | `1.0.2-rc1+1.20` | Plays kneeling and ritual body animations on players during prayer and monument rites. Safely absent on servers (`-PwithoutPlayerAnimator`). |
| **Immersive Brewing** (`immersive_brewing`) | Optional (reflection) | `1.4.0` tested | `BrewResultEvent.Post` and `BatchRefinedEvent` credit Nyxara's brewing devotion (`brew_distinct`) across kettle brews and alembic batches. |
| **Immersive Enchanting** (`immersive_enchanting`) | Optional (reflection) | `1.2.0` tested | `RitualResultEvent.Post` (probed across both `immersiveenchanting` and `immersiveenchantment` packages) credits Nyxara's enchanting devotion (`enchant_category`). |
| **Immersive Tanning** (`immersive_tanning`) | Optional (reflection) | `1.4.0` tested | `LeatherworkStitchedEvent` credits Aurex's craft evidence (`must_be_crafted`) and `craft_category` / `commission` objectives with same-tick stack identity dedup. |
| **Immersive Jewelry** (`immersive_jewelry`) | Optional (reflection) | `1.3.2` tested | `JewelryCraftedEvent` credits Aurex's craft evidence (`must_be_crafted`) and `craft_category` / `commission` objectives alongside `#runic_gods:jewelry`. |
| **Immersive Smithing** (`immersive_smithing`) | Event compatible (`AVAILABLE`) | `1.3.2` tested | Fires Forge `ItemCraftedEvent` on quench, feeding Aurex's crafting evidence and equipment objectives directly. |
| **FTB Teams** (`ftbteams`) | Optional (reflection) | `2001.3.2` tested | Party members share `PARTY` monument access, beneficial ritual targeting (`RitualTargets`), and weapon/ability friendly-fire protection (`AbilitySupport`). |
| **Petting** (`petting`) | Optional (reflection) | `5.0.3` tested | `PetHelper` tamed pets count as protected allies and credit their owner; god avatars and runic summons cancel taming treats, `AnimalTameEvent`, and boss bonding via `#forge:bosses` / `#c:bosses`. |
| **Kindred** (`kindred`) | Tag compatible (`AVAILABLE`) | `1.4.2` tested | `runic_gods:god_boss` is listed in `#forge:bosses` and `#c:bosses`, excluding avatars from Kindred bonding. |
| **Better Combat** (`bettercombat`) | Data-only | `1.9.0` tested | Runic Gods ships `data/runic_gods/weapon_attributes/*.json` definitions for all `7` melee divine weapons so Better Combat applies matching swings automatically. |
| **KubeJS** (`kubejs`) | Event/API compatible | `2001.6.5` tested | No bespoke adapter needed; scripts can listen to all `RunicGodsEvents` and call `RunicGodsAPI`. |
| **FTB Quests** (`ftbquests`) | Advancement compatible | `2001.4.22` tested | Quests can track Runic Gods advancements and `runic_gods:milestone` / `runic_gods:god_defeated` triggers; `ftbquests:book` is protected in `#runic_gods:never_offer`. |
| **Recruits** (`recruits`) | Optional (reflection) | `1.15.2` tested | Owned and peaceful recruits count as protected allies (`AbilitySupport`), violate Meridian's `harm_no_citizen` vow when harmed unprovoked, and credit their commander for kills and boss participation. |
| **Ars Nouveau** (`ars_nouveau`) | Optional (reflection) | `4.12.7` tested | `IFamiliar` companions count as protected allies and credit their caster; Ars items (`source_gem`, `magebloom`, `wilden_*`) and `wilden_*` mobs enrich optional offering/devotion tags. |
| **Apotheosis** (`apotheosis`) | Compatible | `7.4.8` tested | Blessing attribute modifiers use standard Forge attributes. |
| **Corpse** (`corpse`) | Optional (reflection) | `1.0.23` tested | Retained items (`death_penalty_reduction`, including `keep_hotbar` / `keep_armor`) leave drops before corpse creation; Mortyss's `reclaim` switches to its `night_vigil` fallback; **Rite of Passing** can locate and summon the player's own loaded, non-empty `CorpseEntity` to their monument. |
| **Gravestone / Tombstone** | Drop-order aware | — | Retained items leave drops before grave mods capture them, and Mortyss's `reclaim` objective switches to `night_vigil`. |
| **Runecraft Core & Numismatic Overhaul** | External bridge (`AVAILABLE`) | `0.1.0+` / `2.0.2` | `RunecraftCore` bridges coin pricing for Meridian's `trade_efficiency` (`TradeDiscounts`), `CivicTithe` coin payments, and `DevotionEvents#onTrade` coin trades; `#runic_gods:trade_currency`, `#runic_gods:never_duplicate` (coins), and `#runic_gods:never_offer` (pouches) coordinate natively. |
| **RightClickHarvest** (`rightclickharvest`) | Event compatible (`AVAILABLE`) | `4.7.2` tested | Posts `BlockEvent.BreakEvent` + `BlockEvent.EntityPlaceEvent` on crop harvest/replant so Viren's `harvest_replant`, `Green Oath`, and harvest bonus drops trigger natively. |
| **MCA Reborn / Runic Skills / Runic Races / Runic Classes / Guide Tome** | Compatible (`AVAILABLE`) | `7.7.1` / `2.4.3+` / `1.7.4+` / `0.1.4+` / `1.0.2` | MCA villagers subclass vanilla `Villager` cleanly; Runic progression mods interoperate via standard Forge attributes/events; `guidetome:guide_tome` is protected in `#runic_gods:never_offer`. |
| **Lootr** (`lootr`) | Compatible | `0.7.35.94` tested | Unique boss rewards are per-player ledger claims rather than world chests, so Lootr never interferes. |
| **Patchouli / Origins / Epic Fight** | Detected (`AVAILABLE`) | — | No custom adapter; the Divine Codex is built into Runic Gods and requires no guidebook mod. |

---

## Developer and KubeJS API

All Forge events live as nested classes on `com.otectus.runic_gods.compat.RunicGodsEvents` (posted on the `MinecraftForge.EVENT_BUS`), and query/mutation helpers live on `com.otectus.runic_gods.compat.RunicGodsAPI`:

- **Events:**
  - Worship & binding: `PlayerBoundEvent`, `MonumentRaisedEvent`, `PrayerCompleteEvent`, `TierChangeEvent`, `OfferingEvent.Pre` (cancelable & reprices favor via `setFavorValue`), `OfferingEvent.Post`
  - Devotion: `DevotionCompletedEvent`, `VowEndedEvent` (`KEPT`, `BROKEN`, `RENOUNCED`, `ENDED_WITH_BINDING`), `AscendantFeatEvent`
  - Bosses: `BossSpawnedEvent`, `BossDefeatedEvent` (includes `encounterId`, `arenaId`, and `victors` list)
  - Departure: `ApostasyCompleteEvent`, `ApostasyFailedEvent`, `CurseExpiredEvent`, `AtonementEvent`, `FaithReturnEvent`
  - Rivalry: `RivalContestEvent`, `ReconciliationEvent`, `RivalPressureEvent` (cancelable, `LEGACY` mode only)
- **API methods (`RunicGodsAPI`):**
  - Queries: `getPlayerGodId`, `getPlayerTier`, `getPlayerFavor`, `isPlayerBound`, `isPlayerBoundTo`, `hasActiveCurse`, `getScarCount`, `hasTierOrHigher`, `getAllGodIds`, `getGod`, `getGodDisplay`, `getIntegrationState`, `getPlayerData`
  - Mutations: `addFavor(ServerPlayer, float)` and `setFavor(ServerPlayer, float)` (both execute atomically through `WorshipService` and return `WorshipResult`).

Example KubeJS server script:

```js
ForgeEvents.onEvent('com.otectus.runic_gods.compat.RunicGodsEvents$PlayerBoundEvent', event => {
  let player = event.getPlayer()
  let godId = event.getGodId()
  console.log(`${player.getName().getString()} bound to ${godId}`)
})
```

---

## Upgrading from 0.2.x and world maintenance

Worlds from `0.2.0`, `0.2.1`, and `0.2.2` upgrade in place without resetting player progress. **Always back up your world folder before upgrading.**

- **Player schema (`2 → 3`):** Preserves a verbatim `MigrationRecord` (inspect via `/runic_gods admin migration <player>`), clamps pre-0.3 favor above `favor.cap` while recording the original value, marks legacy deadlines as `REAL_TIME`, seeds the offering ledger, grandfathers existing Ascendants into their god's feat, and upgrades active `0.2` apostasy trial flags into `TrialRecord`.
- **Downgrade protection:** If a save written by a newer schema is loaded by an older mod build, Runic Gods refuses to mutate it and preserves the bytes verbatim so newer data cannot be lost.
- **World state (`≤ 4 → 5`):** Migrates legacy single-tower records (`LegacyTowers` kept for inspection via `/runic_gods admin migration world`) into dimension+anchor keyed arenas, preserves `BossProgress` (kills & weapon pity) and pending reward claims, and sets `LegacyWorld = true`.
- **Legacy profile auto-selection:** Because upgraded worlds set `LegacyWorld = true`, `progression.profile = AUTO` automatically resolves to `CLASSIC` so existing timers and rules stay familiar. To adopt the `0.3.x` play-time rules on an upgraded world, change `progression.profile = "ADVENTURER"` in `<world>/serverconfig/runic_gods/runic_gods-server.toml`.
- **Pre-0.3.1 conquered Battletowers:** Any tower whose avatar died before `0.3.1` settles automatically the next time a Survival/Adventure player walks within `difficulty.bossSpawnTriggerRange` (`8` blocks) of the arena center—unlocking the golem chest, awarding the guardian eye, and collapsing/retiring the tower if `collapseConqueredTowers = true`.
- **Upgrading past 0.3.0:** Runic Gods `0.3.1`–`0.3.4` keep player schema `3` and world schema `5`, while updating `PROTOCOL_VERSION` to `7` (`CosmeticParticlesPacket` and `SiteMarkersPacket`). `0.3.3` adds a hotfix in `WorshipService.submit` that rejects invalidated capabilities on dead players (`WorshipRejection.Reason.NO_ACTOR`) rather than reconstructing temporary data and re-running `FaithClock` deadline conversion logs. `0.3.4` relocates `ItemStackDurabilityMixin` inside `ItemStack.hurt`'s positive-damage branch (`if (pAmount > 0)` before `Enchantments.UNBREAKING`) and passes non-positive wear deltas through unchanged, restoring full compatibility with negative-`hurt` repair kits (such as Iron Repair Kits) and broken-item preservation mods (such as Afterwear).
- **Removing a custom god datapack:** Players bound to a removed god enter `Missing deity` state instead of losing data; they can free themselves safely with `/runic_gods faith release` (or operators via `/runic_gods admin faith release <player>`). Restoring the datapack restores their full binding and blessings.
