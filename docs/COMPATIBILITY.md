# Compatibility, Integrations, and Upgrading

## Network and side requirements (0.4.0)

- **Forge 1.20.1 required on both client and server:** Runic Gods `0.4.0` (Java `17`, Forge `47.2.0`–`47.x`, tested on `47.4.23`), **GeckoLib** (`4.8.3`–`4.x`, `4.8.6` tested), **Lodestone** (`1.20.1-1.6.4.1`, CurseForge file `6213794`), and **Curios** (`5.9.1+1.20.1` / `5.x`, `5.14.1+1.20.1` tested — required by Lodestone).
- **NeoForge 1.21.1 required on both client and server:** Runic Gods `0.4.0` (Java `21`, NeoForge `21.1.150`–`21.1.x`, tested on `21.1.250` and `21.1.268`) and **GeckoLib** (`4.8.3`–`4.x`, `4.9.6` tested). **Lodestone** (`1.8.2` tested) and **Curios** (`9.6.1+1.21.1` tested) are **optional** on NeoForge 1.21.1 — Runic Gods runs cleanly whether they are installed or absent, using native vanilla particle and VFX emitters with full visual parity.
- **Network protocol:** Version **`8`** (`ModNetwork.PROTOCOL_VERSION`, adding `CeremonySyncPacket` and expanded Protocol 8 `HudState`). Client and server must run matching `0.4.0` Runic Gods builds.
- **Sync model:**
  - `runic_gods-server.toml` is authoritative and automatically synchronized to connecting clients.
  - Loaded gods (`SyncGodRenderDataPacket`, `SyncDisplaySnapshotPacket`), player divinity state, active ceremonies (`CeremonySyncPacket`), private status snapshots, and server-written Divine Codex pages sync from server to client on login, respawn, dimension travel, and `/reload`.
  - Keep `runic_gods-common.toml` identical between clients and dedicated servers.

---

## CurseForge File Relations (Authoritative Release Metadata)

Each release artifact's CurseForge dependency relations must match its packaged `mods.toml` / `neoforge.mods.toml` exactly. Never mark optional integrations as required.

| Artifact | Minecraft & Loader | Required Dependencies | Optional Dependencies |
|---|---|---|---|
| `runic_gods-0.4.0.jar` | MC `1.20.1` · Forge `[47.2.0,48)` · Java `17` | `geckolib` (`[4.8.3,5)`), `lodestone` (`[1.20.1-1.6.4.1,1.20.1-1.7)`), `curios` (`[5.9.1+1.20.1,6)`) | All integrations below remain optional (`[0,)`). |
| `runic_gods-neoforge-1.21.1-0.4.0.jar` | MC `1.21.1` · NeoForge `[21.1.150,21.2)` · Java `21` | `geckolib` (`[4.8.3,5)`) | `lodestone`, `curios`, and all integrations below remain optional (`[0,)`). |

---

## Cross-Loader Compatibility Ledger (Runtime-Verified vs Unavailable)

Run `/runic_gods admin integrations` in-game to inspect the live `IntegrationRegistry` status of every dependency and optional mod (`not installed`, `installed, not active`, `active`, `partly working`, `unsupported version`, `failed`, `switched off`).

Where an optional third-party mod has no compatible release on NeoForge 1.21.1, Runic Gods omits that adapter safely and provides complete standalone native behavior—never fabricating compatibility or risking classloading failures.

| Mod (`mod_id`) | Forge 1.20.1 | NeoForge 1.21.1 | Requirement | Behavior, config toggle & fallback notes |
|---|---|---|---|---|
| **GeckoLib** (`geckolib`) | **Runtime-Verified** (`4.8.6`) | **Runtime-Verified** (`4.9.6`) | **Required** | Powers 3D boss entity models and 31-clip animation state machines. |
| **Lodestone** (`lodestone`) | **Runtime-Verified** (`1.6.4.1`) | **Optional — Verified absent & present** (`1.8.2`) | Required (Forge only) | Client semantic VFX ribbons/particles on Forge; NeoForge uses native vanilla VFX emitters cleanly with or without Lodestone. |
| **Curios** (`curios`) | **Runtime-Verified** (`5.14.1+1.20.1`) | **Optional — Verified absent & present** (`9.6.1+1.21.1`) | Required by Lodestone (Forge only) | Runic Gods adds no Curios slots; compatible on NeoForge whether installed or absent. |
| **BrassAmber Battletowers** (`ba_bt`) | **Runtime-Verified ACTIVE** (`3.0.0-beta3.2.1`) | **Unavailable (Forge-only mod)** | Optional | Replaces tower golems with avatars on 1.20.1 (`babtIntegration.enabled`). **Native fallback on both loaders:** Worldgen **Temple Sanctuaries** (`temple_<god>`) + Home Monument **Challenge Rites**. |
| **MCA: Reborn** (`mca`) | **Runtime-Verified ACTIVE** (`7.7.7`) | **Runtime-Verified ACTIVE** (`7.8.4`, `7.7.36-beta.3`) | Optional | Hostile MCA villagers excluded from citizen protection; MCA zombie villagers count as worthy foes. |
| **MCA: Conversations** (`mcaconversations`) | **Runtime-Verified ACTIVE** (`2.1.4`) | **Runtime-Verified ACTIVE** (`2.1.4`) | Optional | Publishes divine milestone social events via `McaConversationsApi v1` (`integrations.mcaIntegrationEnabled`). |
| **MCA: Quests** (`mcaquests`) | **Runtime-Verified ACTIVE** (`2.0.6`) | **Runtime-Verified ACTIVE** (`2.0.6`) | Optional | Completed settlement quests grant patron order standing; ships schema-valid Cleric quest `runic_gods:sacred_pilgrimage`. |
| **MCA: Reputation** (`mcareputation`) | **Runtime-Verified ACTIVE** (`0.7.3`) | **Runtime-Verified ACTIVE** (`0.7.3`) | Optional | Queries authoritative community reputation standing (`resolveCommunity` / `getScoreOrZero`) for pilgrimage civic standing bonus. |
| **MCA: Kingdoms** (`mcakingdoms`) | **Runtime-Verified ACTIVE** (`0.7.0`) | **Runtime-Verified ACTIVE** (`0.7.0`) | Optional | Binds settlement patronage to authoritative `KingdomsService#getSettlementAt` settlement identities without duplicating town management. |
| **MCA: Crime** (`mcacrime`) | **Runtime-Verified ACTIVE** (`1.0.8`) | **Runtime-Verified ACTIVE** (`1.0.8`) | Optional | Registers `CombatExemptionProvider` so divine avatar and apostasy trial encounters are exempt from crime flags. |
| **MCA: Activities** (`mcaactivities`) | **Runtime-Verified ACTIVE** (`0.2.1`) | **Runtime-Verified ACTIVE** (`0.2.1`) | Optional | Respects villager activity leases and awards modest order standing on `ActivityCompletedEvent`. |
| **Townstead** (`townstead`) | **Runtime-Verified ACTIVE** (`0.8.3`) | **Runtime-Verified ACTIVE** (`0.8.2`) & **Degradation Verified** (`0.7.6` → `unsupported version`) | Optional | Reads `TownsteadApiV1` villages for settlement patronage and emits sacred chronicles (`integrations.townsteadIntegrationEnabled`). Pre-0.8 builds degrade cleanly to native village-bell patronage. |
| **Runic Skills** (`runicskills`) | **Runtime-Verified ACTIVE** (`2.5.4`) | **Runtime-Verified ACTIVE** (`2.5.4`, requires NeoForge `21.1.265+`) | Optional | Domain-aligned `SkillLevelUpEvent` grants patron order standing (`integrations.ecosystemIntegrationEnabled`). |
| **Runic Classes** (`runicclasses`) | **Runtime-Verified ACTIVE** (`0.2.1`) | **Unavailable (Forge-only mod)** | Optional | Class-aware Temple Acolyte greetings on 1.20.1; native acolyte greetings on 1.21.1. |
| **Runic Races** (`runic_races`) | **Runtime-Verified ACTIVE** (`1.7.6`) | **Unavailable (Forge-only mod)** | Optional | Culturally aware Temple Acolyte greetings on 1.20.1 (never forcing patron choices); native greetings on 1.21.1. |
| **RPG Lore** (`rpg_lore`) | **Runtime-Verified ACTIVE** (`2.2.2`) | **Runtime-Verified ACTIVE** (`2.2.2`) | Optional | Ships 8 datapack deity chronicles (`runic_gods:*_myth`, 0 errors) unlocked via `LoreAcquisitionService.collect` on site discovery, stele reads, and Sanctuary Scrolls; `base_chance: 0.0` prevents random mob drops. |
| **Guide Tome** (`guidetome`) | **Runtime-Verified Tag** (`1.0.4`) | **Runtime-Verified Tag** (`1.0.4`) | Optional | Registers Divine Codex in `#guidetome:guide_books` (plural on 1.20.1, singular `tags/item/` on 1.21.1) and protects Guide Tome via `#runic_gods:never_offer`. |
| **Magic NPCs** (`magicnpcs`) | **Runtime-Verified ACTIVE** (`1.0.0`) | **Runtime-Verified ACTIVE** (`1.0.0`) | Optional | Reads `SchoolData.getSchool(Entity)` cleanly alongside divine ally and devotion checks. |
| **Ars 'n Spells** (`ars_n_spells`) | **Runtime-Verified ACTIVE** (`3.5.2`) | **Runtime-Verified ACTIVE** (`3.5.2`) | Optional | Staged ceremonies and Nyxara rites restore unified mana via `BridgeManager.addManaForMode(Player, float, ResourceUnit)`. |
| **Iron's Spells 'n Spellbooks** (`irons_spellbooks`) | **Runtime-Verified ACTIVE** (`3.16.5`) | **Runtime-Verified ACTIVE** (`3.16.4`) | Optional | Avatars cast spells from `spell_pool` and drop scrolls; `CONTINUOUS` spells and absent APIs fall back to native domain actions. Player summons count as allies. |
| **Ars Nouveau** (`ars_nouveau`) | **Runtime-Verified ACTIVE** (`4.12.7`) | **Runtime-Verified ACTIVE** (`5.14.0`) | Optional | `IFamiliar` companions count as protected allies and credit their caster. |
| **Immersive Brewing / Enchanting / Tanning / Jewelry** | **Runtime-Verified ACTIVE** (`1.5.0 / 1.3.0 / 1.4.2 / 1.4.1`) | **Runtime-Verified ACTIVE** (`1.5.0 / 1.3.0 / 1.4.2 / 1.4.1`) | Optional | Kettle/alembic brews, enchanting rituals, leatherwork stitching, and jewelry crafting credit Nyxara and Aurex devotion and craft evidence. |
| **Immersive Wool** (`immersive_wool`) | **Runtime-Verified ACTIVE** (`0.1.2`) | **Unavailable (Forge-only mod)** | Optional | `TextileWovenEvent` and `WoolSpunEvent` credit Aurex craft devotion on 1.20.1; vanilla crafting events work natively on both loaders. |
| **Immersive Smithing** (`immersive_smithing`) | **Runtime-Verified** (`1.3.6`) | **Runtime-Verified** (`1.3.6`) | Optional | Quenched items credit Aurex crafting via `ItemCraftedEvent` with no adapter needed. |
| **Corpse** (`corpse`) | **Runtime-Verified ACTIVE** (`1.0.23`) | **Runtime-Verified ACTIVE** (`1.1.22`) | Optional | Retained items leave drops before corpse creation; Mortyss's Rite of Passing can summon loaded non-empty corpses. |
| **Recruits** (`recruits`) | **Runtime-Verified ACTIVE** (`1.15.2`) | **Runtime-Verified ACTIVE** (`1.15.2`) | Optional | Peaceful and owned recruits count as protected allies and credit their commander. |
| **Petting** (`petting`) | **Runtime-Verified ACTIVE** (`5.0.3`) | **Compiled / Reflection-Guarded** (no 1.21.1 artifact locally) | Optional | Tamed pets count as protected allies; avatars and summons reject taming treats. |
| **FTB Teams** (`ftbteams`) | **Runtime-Verified ACTIVE** (`2001.3.2`) | **Compiled / Reflection-Guarded** (no 1.21.1 artifact locally) | Optional | Party members share `PARTY` monument access, beneficial ritual targeting, and weapon friendly-fire protection. |
| **JEI** (`jei`) | **Client Plugin (`15.x`)** (`15.75.0.244` verified server-safe) | **Client Plugin (`19.x`)** (`19.76.1.484` verified server-safe) | Optional (client) | Per-god subtypes for Runes/Sigils/Challenge Tokens and `bind_rune` recipes. |
| **Jade** (`jade`) | **Client Plugin (`11.x`)** (`11.13.4` verified server-safe) | **Client Plugin (`15.x`)** (compiled; 1.21.1 artifact not present locally) | Optional (client) | Monument and Ruined Idol inspection tooltips; strictly client-side isolated. |
| **playerAnimator** (`playeranimator`) | **Client Plugin (`1.0.2+`)** (`1.0.2-rc1` verified server-safe) | **Client Plugin (`2.0.0+`)** (`2.0.4+1.21.1` verified server-safe) | Optional (client) | Kneeling and ritual body animations; safely absent on dedicated servers. |
| **Simply Swords / Better Combat / Apotheosis / Origins / FTB Quests / KubeJS / Lootr / RightClickHarvest** | **Verified in Runecraft RPG profile** (`390` mods, `29` active integrations, `0` Runic Gods errors) | **Compatible** (standard APIs, tags & events; 1.21.1 third-party artifacts not tested locally) | Optional | Standard attributes, tags, advancements, personal `RewardLedger` claims, and public events. |
| **Afterwear / Durability repair mods / `FakePlayer`** | **Mixin-ordered (`0.3.4+`)** | **Native DataComponents + Mixin-ordered** | Compatible | Preserves negative-`hurt` repairs, broken-item preservation, and `FakePlayer` isolation. |

---

## Developer and KubeJS API

All mod events live as nested classes on `com.otectus.runic_gods.compat.RunicGodsEvents` (posted on `MinecraftForge.EVENT_BUS` on Forge 1.20.1 and `NeoForge.EVENT_BUS` on NeoForge 1.21.1), and query/mutation helpers live on `com.otectus.runic_gods.compat.RunicGodsAPI`:

- **Events:**
  - Worship & binding: `PlayerBoundEvent`, `MonumentRaisedEvent`, `PrayerCompleteEvent`, `TierChangeEvent`, `OfferingEvent.Pre` (cancelable & reprices favor via `setFavorValue`), `OfferingEvent.Post`
  - Devotion: `DevotionCompletedEvent`, `VowEndedEvent` (`KEPT`, `BROKEN`, `RENOUNCED`, `ENDED_WITH_BINDING`), `AscendantFeatEvent`
  - **Living Pantheon (0.4.0):** `SacredSiteDiscoveredEvent`, `CeremonyCompletedEvent`, `DivineQuestCompletedEvent`, `DivineOmenEvent`, `OrderStandingChangedEvent`, `WeaponAttunedEvent`
  - Bosses: `BossSpawnedEvent`, `BossDefeatedEvent` (includes `encounterId`, `arenaId`, and `victors` list)
  - Departure: `ApostasyCompleteEvent`, `ApostasyFailedEvent`, `CurseExpiredEvent`, `AtonementEvent`, `FaithReturnEvent`
  - Rivalry: `RivalContestEvent`, `ReconciliationEvent`, `RivalPressureEvent` (cancelable, `LEGACY` mode only)
- **API methods (`RunicGodsAPI`):**
  - Queries: `getPlayerGodId`, `getPlayerTier`, `getPlayerFavor`, `isPlayerBound`, `isPlayerBoundTo`, `hasActiveCurse`, `getScarCount`, `hasTierOrHigher`, `getAllGodIds`, `getGod`, `getGodDisplay`, `getIntegrationState`, `getPlayerData`
  - Mutations: `addFavor(ServerPlayer, float)` and `setFavor(ServerPlayer, float)` (both execute atomically through `WorshipService` and return `WorshipResult`).

---

## Upgrading from 0.2.x / 0.3.x to 0.4.0

Worlds from `0.2.x` and `0.3.x` on **Minecraft 1.20.1 (Forge)** upgrade in place automatically without resetting player progress. **Always back up your world folder before upgrading.**

- **Player schema (`3 → 4`, and `2 → 3 → 4`):** Automatically initializes Living Pantheon state (`DivineQuestState`, `OrderStandingState`, `PilgrimageState`, `AttunementState`, `OmenPlayerState`) while preserving binding, favor, tier, grace clocks, mastery, vows, scars, curses, home monument, monument cooldowns, and any `0.2 → 0.3` `MigrationRecord`.
- **World state (`5 → 6`, and `≤ 4 → 5 → 6`):** Preserves all existing `Arenas`, `PlayerProgress` (kills & weapon pity), `Rewards` ledger claims, `Rivalry` standings, `LegacyWorld` flag, and `LegacyTowers`, while adding `SacredSites`, `SettlementFaith`, `WorldOmen`, and persisted `SeasonalPlots` cooldowns.
- **Existing chunks & Sacred Sites:** Newly generated chunks naturally spawn Shrines and Temple Sanctuaries (respecting `minecraft:villages` exclusion zones so sites never overlap village buildings). In already-explored chunks of existing worlds, players can explore outward with a **Pilgrim's Lantern** or **Sanctuary Scroll**, or operators can register custom shrines/temples in place via `/runic_gods site register <god> <shrine|temple|sanctuary|custom>`.
- **Cross-Minecraft-Version Note:** In-place migration is verified and supported within **Minecraft 1.20.1 Forge (`0.2.x / 0.3.x → 0.4.0`)**. Direct world migration across Minecraft versions (**1.20.1 Forge → 1.21.1 NeoForge**) is **not** claimed or supported due to vanilla 1.20.5+ DataComponents, attachment, and registry changes.
- **Network protocol (`7 → 8`):** Client and server must both update to `0.4.0` (`CeremonySyncPacket` and Protocol 8 `HudState`).
- **Downgrade protection:** If a save written by a newer schema is loaded by an older mod build, Runic Gods refuses to mutate it and preserves the bytes verbatim.
- **Removing a custom god datapack:** Players bound to a removed god enter `Missing deity` state instead of losing data; they can free themselves safely with `/runic_gods faith release` (or operators via `/runic_gods admin faith release <player>`).
