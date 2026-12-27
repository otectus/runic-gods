# Changelog

All notable changes to Runic Gods are documented in this file. The format is based
on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres
to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [0.4.0] — 2026-12-27 — The Living Pantheon & NeoForge 1.21.1

Major content expansion and full **NeoForge 1.21.1** port with core feature parity across both **Minecraft 1.20.1 (Forge)** and **Minecraft 1.21.1 (NeoForge)**. Updates network protocol to **`8`**, player save schema to **`4`**, and world save schema to **`6`** with lossless in-place migration for Forge 1.20.1 `0.2.x` and `0.3.x` worlds.

### Highlights

- **Full NeoForge 1.21.1 Port:** Native NeoForge `21.1.x` / Java `21` edition (`ModDevGradle`, `DataComponents`, `AttachmentType`, `CustomPacketPayload` + `StreamCodec`, singular datapack folders, and native vanilla VFX without requiring Lodestone or Curios) shipping at full parity with Forge 1.20.1.
- **Sacred Sites & Worldgen:** Sixteen data-driven structures (**8 Roadside Shrines** and **8 Temple Sanctuaries** with hidden underground reliquary chambers, loot tables, and **Inscribed Steles**) generate across biome-matched Overworld regions for all eight deities, using `minecraft:villages` exclusion zones (`2` chunks for shrines, `4` chunks for temples) to prevent village collisions while staying within settlement recognition range. Temple Sanctuaries also provide a standalone Avatar summoning route without BrassAmber Battletowers.
- **Staged In-World Ceremonies:** Server-authoritative ceremony state machine (`CeremonyManager`, `CeremonySyncPacket`) with multiplayer altar locks, automatic **Sacred Brazier** ignition, floating offering presentation, re-validated commit checks, and clean cancellation on movement, altar destruction, death, dimension travel, or disconnect.
- **Divine Quests, Omens, Religious Orders & Temple Acolytes:** Data-driven multi-stage pilgrimage/atonement quests with idempotent `RewardLedger` (`QUEST_REWARD`) delivery, periodic personal/world omens, eight **Religious Orders** with five standing ranks, **Temple Acolyte** NPCs wearing eight unique ceremonial robe skins, and deduplicated persistent **Settlement Patronage**.
- **Weapon Reworks & 3-Tier Attunement:** Reworked underwhelming weapon passives (**Masterwork Tempering** on Worldshaper's Hammer, **Temporal Stagger** on Chrono-Rapier with rhythmic cooldown, **Veil Echo** on Staff of the Veil, **Verdant Mend** ally healing/cleanse on Lifewood Crossbow, live Sanguine Pact HUD countdown, and Entropy Blade next-outcome tooltip) plus permanent 3-tier **Weapon Attunement** (`/runic_gods attune`) that pauses cleanly on deity switch and enforces a `50%` combined cooldown floor.

### Added

- **Sacred Blocks & Architectural Models:** `sacred_altar` (`SacredAltarBlockEntity`), `sacred_brazier` (lit/unlit states), `inscribed_stele` (`InscribedSteleBlockEntity`), and `sanctuary_pillar` — all with authored 3D Java block models, deity-aware blockstates, and crafted recipes.
- **Ceremonial Items:** `ceremonial_incense`, `pilgrim_lantern`, `order_insignia`, and `sanctuary_scroll` with 16×16 pixel-art icons and recipes.
- **Temple Acolytes (`runic_gods:divine_acolyte`):** Humanoid priests and pilgrims with 8 deity-specific 64×64 robe textures, persistent NBT roles, ceremonial exchanges, quest/order interaction, and unaffiliated-friendly greetings.
- **Datapack Registries & Commands:** Atomic, fail-closed loaders for `sacred_sites/`, `quests/`, `omens/`, and `orders/`; player commands `/runic_gods site <list|locate|register>`, `/runic_gods quest [list|accept|abandon]`, `/runic_gods order [list|join|insignia]`, `/runic_gods attune`, and operator `/runic_gods admin omen trigger <omen>`.
- **Expanded HUD, Status & Divine Codex:** Added Sanguine Pact countdown, active Divine Quest summary, and active Omen indicator to `DivineHudOverlay`; added Quest, Sacred Site, Omen, Order standing, and Settlement Patronage sections to `StatusService`; added 5 new Codex entries (`sacred_sites`, `staged_ceremonies`, `quests_and_omens`, `orders_and_acolytes`, `weapon_attunement`) inside the existing 13 chapters.
- **Ecosystem & MCA Integrations (optional, reflection-guarded):** Added configurable adapters (`integrations.mcaIntegrationEnabled`, `integrations.townsteadIntegrationEnabled`, `integrations.ecosystemIntegrationEnabled`) for **MCA: Conversations** (`McaConversationsApi v1`), **MCA: Quests** (+ schema-valid Cleric quest `runic_gods:sacred_pilgrimage`), **MCA: Reputation**, **MCA: Kingdoms**, **MCA: Crime**, **MCA: Activities**, **Townstead** (`0.8+`, with clean `UNSUPPORTED_VERSION` fallback for `0.7.x`), **Runic Skills**, **RPG Lore** (+ 8 datapack deity chronicles with `base_chance: 0.0`), **Guide Tome** (`#guidetome:guide_books`), **Magic NPCs**, and **Ars 'n Spells** on **both** loaders, plus Forge-only adapters for **Runic Classes**, **Runic Races**, and **Immersive Wool**.
- **Public API Events (`RunicGodsEvents`):** Added `SacredSiteDiscoveredEvent`, `CeremonyCompletedEvent`, `DivineQuestCompletedEvent`, `DivineOmenEvent`, `OrderStandingChangedEvent`, and `WeaponAttunedEvent`.
- **Configuration:** Added server `livingPantheon.*` controls (`sacredSitesEnabled`, `ceremonyDurationTicks`, `questsEnabled`, `omensEnabled`, `omenMinIntervalTicks`, `acolyteSpawnsEnabled`, `settlementPatronageEnabled`) and common `integrations.*` toggles (`mcaIntegrationEnabled`, `townsteadIntegrationEnabled`, `ecosystemIntegrationEnabled`).

### Changed

- **God Locators:** Fall back to guiding players toward their deity's nearest **Temple Sanctuary** or **Roadside Shrine** when no Battletower or Challenge Rite arena is recorded.
- **Weapon Ready Notifications (`WeaponReadyNotifier`):** Only notify when the player still carries the weapon whose ability expired.
- **Seasonal Rite Plot Cooldowns (`RitualLibrary`, `GodWorldState`):** Persisted in `GodWorldState` (Schema 6) instead of volatile memory so server restarts cannot bypass per-plot cooldowns.
- **NeoForge 1.21.1 Item Protection (`offering_protected.json`, `OfferingProtection`):** Replaced the removed vanilla `#minecraft:music_discs` tag with optional `#c:music_discs` plus a `DataComponents.JUKEBOX_PLAYABLE` check and `minecraft:heavy_core` so tag loading succeeds with zero warnings and all 1.21.1 music discs stay protected.

### Migration & Compatibility

- **Forge 1.20.1 Player Save Schema `3 → 4` and World Save Schema `5 → 6`:** Upgrade in place automatically on Forge 1.20.1; all existing bindings, favor, tiers, mastery, vows, scars, home monuments, monument cooldowns, arenas, boss progress, and pending reward claims are preserved. Cross-Minecraft-version world migration (`1.20.1 → 1.21.1`) is not claimed or supported.
- **Network Protocol `7 → 8`:** Client and server must both run `0.4.0`.
- **Platform Differences:** Forge-only third-party mods (`ba_bt`, `runicclasses`, `runic_races`, `immersive_wool`) are safely omitted on NeoForge 1.21.1 with standalone native fallbacks. See [Compatibility](docs/COMPATIBILITY.md).

## [0.3.5] — 2026-12-23

MCA Reborn and citizen-protection compatibility release while keeping network protocol 7 and saved data (player schema 3, world schema 5) fully compatible with 0.3.1–0.3.4.

### Fixed

- **Hostile MCA Reborn villagers no longer trigger citizen protection (`ModEntityRelations`, `DevotionEvents`, `IntegrationRegistry`).** Added a reflective `VillagerEntityMCA#isHostile()` check (with no static MCA dependency) and reported its live status in `/runic_gods admin integrations`. Hostile MCA villagers (such as outlaws, bandits, and cultists) are no longer treated as friendly citizens, so fighting them no longer violates `harm_no_citizen` vows, blocks aimed divine weapon abilities, or treats them as allies, while peaceful MCA and vanilla villagers remain protected.
- **Enemy golems (Shulkers) and self-defense against attacking villagers/golems (`ModEntityRelations`, `DevotionEvents`).** `ModEntityRelations.isFriendlyCitizen` now excludes `Enemy` entities (preventing `Shulker`, which extends `AbstractGolem`, from being treated as a friendly citizen by divine weapon targeting), and `DevotionEvents.onHurt` now delegates to `ModEntityRelations.isFriendlyCitizen` so defending yourself against an Iron Golem or villager actively targeting you no longer breaks `harm_no_citizen`.

### Changed

- **MCA Reborn zombie villagers in `#runic_gods:worthy_mobs`.** Added optional (`required: false`) entries for `mca:male_zombie_villager` and `mca:female_zombie_villager` alongside `minecraft:zombie_villager` so MCA zombie villagers count toward Khelr's worthy-foe devotion objective.

## [0.3.4] — 2026-12-23

Durability compatibility and hot-path hardening release fixing cross-mod durability repair failures and broken-item deletion while keeping network protocol 7 and saved data (player schema 3, world schema 5) fully compatible with 0.3.1–0.3.3.

### Fixed

- **Cross-mod durability repairs and Afterwear broken-item deletion (`ItemStackDurabilityMixin`, `DurabilityDamage`).** Relocated `ItemStackDurabilityMixin`'s `@ModifyVariable` from `@At("HEAD")` into vanilla `ItemStack.hurt`'s positive-damage branch (`if (pAmount > 0)`) immediately before `GETSTATIC Enchantments.UNBREAKING`, and changed `DurabilityDamage.apply` to pass non-positive amounts (`amount <= 0`) through unchanged instead of rewriting them to `0`. Previously (since `0.2.1`), negative-amount `ItemStack.hurt` repairs (such as **Iron Repair Kits** and Duct Tape) silently left damaged items unrepaired while still draining or consuming the kit, and attempting to repair an **Afterwear** broken item (`damage >= maxDamage`) caused vanilla `ItemStack.hurt` to return `true` ("broken") and permanently delete the item.
- **Spurious breakage return when Aurex scales positive wear to `0`.** Moving `ItemStackDurabilityMixin` inside `if (pAmount > 0)` ensures zero-scaled hits take vanilla's `if (pAmount <= 0) return false;` early exit instead of falling through to `setDamageValue` and `l >= getMaxDamage()`. It also orders Runic Gods strictly after upstream `HEAD` cancellers and wear-negators (such as Relicera, RunicSkills, ImmersiveSmithing, and ImmersiveTanning) and vanilla's `isDamageableItem()` check.
- **`FakePlayer` durability isolation, scar overflow guard, and stale carry cleanup.** `DurabilityDamage.apply` now excludes `net.minecraftforge.common.util.FakePlayer` (preventing automated machines sharing a player's UUID from inheriting divine wear multipliers), caps positive scaled wear to prevent 32-bit signed overflow in `currentDamage + pAmount` under apostasy scar multipliers, and clears leftover `runic_gods_durability_remainder` carry via non-allocating `PersistentData.peek` whenever the net modifier returns to `1.0`.

### Performance

- **Durability hot-path allocations and atomic writes.** `ScarEffectHandler.getDurabilityPenaltyMultiplier` now reads `PlayerDivinityCapability.DIVINITY` with `orElse(null)` instead of `getOrCreate`, `ScarData` active counts and penalty totals use loop-based aggregation instead of streams, and `EffectProfileCache.discardIfStale()` checks `AtomicLong.get()` before calling `getAndSet`.

## [0.3.3] — 2026-12-12

Hotfix release preventing worship settlement from running against invalidated capabilities on dead players while keeping network protocol 7 and saved data (player schema 3, world schema 5) fully compatible with 0.3.1–0.3.2.

### Fixed

- **Dead-player worship settlement and repeated clock-conversion logs.** `WorshipService.submit` now resolves `PlayerDivinityCapability.DIVINITY` directly and rejects the transaction with `WorshipRejection.Reason.NO_ACTOR` when the capability is absent or invalidated instead of falling back to `PlayerDivinityCapability.getOrCreate(...)`. Previously, once a dead player entity was removed (~1 second after death) and before the respawn clone revived its capabilities, the periodic `WorshipTickHandler` settlement operated on a throwaway `PlayerDivinityData` instance—discarding its work and repeatedly re-running `FaithClock.convertIfNeeded` (logging `"Converted divinity deadlines from ..."` on every 5-second interval under the `ONLINE` clock).

## [0.3.2] — 2026-12-05

Modpack integration, stability, and dedicated-server hardening release focused on full interoperability with the **Runecraft RPG** modpack while keeping network protocol 7 and saved data (player schema 3, world schema 5) fully compatible with 0.3.1.

### Fixed

- **Dedicated-server isolation for Jade and JEI.** Extracted Jade block component providers into `client/compat/jade/JadeClientProviders` loaded reflectively behind `FMLEnvironment.dist.isClient()`, and replaced `Minecraft.getInstance().level` usage in `RunicGodsJeiPlugin` with `RegistryAccess.EMPTY`, eliminating client class references from common compatibility plugins.
- **`keep_hotbar` and `keep_armor` death retention.** `DeathRetention` now snapshots hotbar (`0–8`) and armor (`0–3`) `ItemStack` identities at `LivingDeathEvent` (excluding Curse of Vanishing and respecting `keepInventory`) and deterministically retains matching drops alongside `itemRetentionChance`.
- **Fast-kill avatar reward eligibility.** Short fights that end before the 10-second polling threshold now clamp `GodBossEntity`'s effective presence requirement (`effectiveRequiredPresence`) to the observed fight duration (minimum 20 ticks) and credit initial 20-tick presence when an in-arena fighter lands a valid hit. Out-of-arena snipers and late tourists in long fights remain excluded.
- **Avatar damage reduction for environment vs. companions.** `GodBossEntity.hurt` now reduces non-player and environmental damage (`source.getEntity() == null`, lava, cactus, etc.) by 75% unless bypassing invulnerability, while letting player-credited summons, pets, familiars, and recruits deal full damage.
- **Effect source attribution & offhand Chrono-Rapier passive.** Passed source entities to two-argument `addEffect(instance, source)` calls across divine weapon passives, active abilities (`AoeBurstAbility`, `TargetedDebuffAbility`, `SelfBuffAbility`, `ProjectileBarrageAbility`, `EntropyRotationAbility`), Stormstrike/Ensnaring projectiles, and monument rituals so `MobEffectEvent.Added` credits Nyxara (`afflict_distinct`), Viren (`heal_allies`), and boss support participation. Chrono-Rapier's Ender Pearl damage immunity now checks both mainhand and offhand.
- **Mortyss *Reclaim* and *Rite of Passing* with `corpse`.** Added `corpse` and `yigd` to `DevotionService.requirementMet("inventory_drops")` so Mortyss's `reclaim` switches to its `night_vigil` fallback when grave/corpse mods intercept drops; decoupled recent death-drop tracking (`DevotionEvents.recentDrops`) from `reclaim` being active; and added optional `CorpseCompat` reflection so **Rite of Passing** moves loaded, non-empty `CorpseEntity` containers belonging to the caster to their monument without copying items.
- **Same-tick craft deduplication and Grove modded soils.** Used stack identity timestamps (`System.identityHashCode(stack) + "@" + gameTime`) in `DevotionEvents` so shift-clicking multiple distinct crafts still counts while preventing double-crediting across craft/enchant bridges, and allowed `#runic_gods:natural_ground` alongside `#minecraft:dirt` in Viren's `grove` apostasy trial finale.

### Added

- **Runecraft RPG ecosystem integrations:**
  - `ImmersiveCompat`: reflection listeners for **Immersive Brewing** (`BrewResultEvent.Post`, `BatchRefinedEvent` → Nyxara brewing), **Immersive Enchanting** (`RitualResultEvent.Post` across `immersiveenchanting` / `immersiveenchantment` packages → Nyxara enchanting), **Immersive Tanning** (`LeatherworkStitchedEvent` → Aurex craft evidence & devotion), and **Immersive Jewelry** (`JewelryCraftedEvent` → Aurex craft evidence & devotion).
  - `FtbTeamsCompat`: FTB Teams party membership respected in monument `PARTY` access checks, beneficial ritual target selection (`RitualTargets`), and weapon friendly-fire/ally rules (`AbilitySupport`).
  - `ModEntityRelations`: unified owner/citizen resolution for **Petting** tamed pets, **Recruits** hired/peaceful followers (including `harm_no_citizen` protection), **Ars Nouveau** familiars, and **Iron's Spellbooks** player-cast summons (keeping hostile mob summons targetable), plus `AnimalTameEvent` and `petting` item interaction guards on avatars and runic summons.
  - `IntegrationRegistry` entries and runtime probes for Immersive Brewing/Enchanting/Tanning/Jewelry/Smithing, FTB Teams, Petting, Recruits, Ars Nouveau, Corpse, Runecraft Core, Numismatic Overhaul, RightClickHarvest, Kindred, MCA Reborn, Runic Skills, Runic Races, Runic Classes, and Guide Tome.
- **Tags & data compatibility:**
  - `data/forge/tags/entity_types/bosses.json` and `data/c/tags/entity_types/bosses.json` listing `runic_gods:god_boss` (preventing Petting/Kindred boss bonding).
  - `#runic_gods:trade_currency`, `#runic_gods:jewelry`, and `#runic_gods:leatherwork` item tags, alongside expanded optional (`required: false`) entries across `worthy_mobs`, `natural_ground`, `never_offer`, `never_duplicate`, `artisan_equipment`, `arcane_artifacts`, `alchemical`, `combat_trophies`, `deathbound_relics`, `harvested_goods`, and Aurex/Nyxara devotion categories (while keeping `DevotionEvents#onTrade`'s `cost.is(Items.EMERALD)` and `CivicTithe` call sites intact for `RunecraftCore` mixins).
- **Tests:** `PersistentDataTest`, `DeathRetentionSlotsTest`, `BossVictorPresenceTest`, and `ClientPluginIsolationTest` (448 JUnit tests across 87 suites; 159 standard GameTests + 162 Battletowers GameTests).

### Performance

- **Non-allocating persistent data reads (`util/PersistentData`) & summon fast-path tags.** Completed the `EntityPersistentDataAccessor` rollout across `SummonExpiryHandler` (with new `runic_gods_boss_summon` tag and join migration), `ApostasyTrialManager` (`runic_gods_trial_summon` tag), `EffectEventHandler`, `EvidenceTracker`, `DevotionService`, `AbilitySupport`, `WeaponSummons`, `DivineWeaponItem`, `GodBossEntity`, `WeaponProjectiles`, `DivineCooldowns`, `EntropyRotationAbility`, `DurabilityDamage`, `DeathRetention`, and `RuneTooltipClient` so read-only checks never allocate an empty `CompoundTag` on untouched entities.
- Network protocol 7 and saved data remain compatible with 0.3.1.

## [0.3.1] — 2026-12-02

Fixes found running 0.3.0 in the Runecraft RPG modpack, chiefly with BrassAmber Battletowers and Iron's Spells, together with the visual pass from `docs/visual_review_plan.md`: readable and bounded overlays, keyboard and narrator access to the status screen and the codex's pictures, consistent particle controls and budgets, information that no longer depends on particles or colour, finished icons and use states, and in-game display settings. Network protocol 7: client and server must match. No save migration; see [the upgrade guide](docs/COMPATIBILITY.md#upgrading-from-02x-and-world-maintenance).

### Modpack compatibility — 2026-12-02

#### Fixed

- **Defeating a Battletower's avatar left the tower's top chest locked, and the tower never fell.** BABT learns of its guardian's death from the golem itself, which tells the tower's obelisk entity as it dies; a replaced golem never dies. The avatar's defeat now does the same, so the obelisk unlocks and fills the golem chest and starts the collapse as it would for its golem.
- **The guardian eye never dropped from a god-held tower**, so BABT's tower progression ended there (each monolith asks for the previous tower's eye). The avatar rolls the tower golem's own loot table, `ba_bt:entities/<tower>_golem`, once per tower.
- **Towers whose avatar fell under 0.3.0 are settled** when a survival or adventure player next comes near where it fell: the vault opens, that player is handed the eye, and, unless `collapseConqueredTowers` is off, the tower collapses.
- A collapsing tower's arena is retired instead of respawning its avatar above the rubble; its god may claim another tower. `babtIntegration.collapseConqueredTowers=false` keeps conquered towers standing and their avatars returning, as in 0.3.0.
- A BABT golem read back from a chunk (one left standing because no god was free, or older than the install) could be replaced during chunk loading. Only freshly spawned golems are replaced now.
- Avatars could drown: an Ocean tower's guardian room lies underwater, where its own golem breathes and swims. Gods now breathe water too.
- **Iron's Spells casts skipped the spell's pre-cast check**, so a targeted spell (slow, blight, root, haste, sunbeam, earthquake, devour, …) had no target or the one left from an earlier cast: a slow could do nothing, and an avatar's haste or blessing of life could land on the player it last targeted. When another spell's cast data was left over, `teleport` threw and logged an error instead of casting. A cast now runs the sequence Iron's own casting mobs run for an instant spell: clear the cast data, pre-cast check, cast, complete.
- Spells Iron's Spells channels over time (`CONTINUOUS`) did little or nothing when an avatar cast them (one tick of the channel at most), while still counting as cast, so their fallback never ran either. Avatars now decline them and use the fallback; the loader warns about such an entry.
- Six built-in spell entries named spells Iron's Spells 3.16.4 does not register (`frost_storm`, `arcane_blast`, `darkness`, `soul_reaper`), logging six warnings on every reload.
- Seven sounds were silent: `divine_impact`, `divine_gavel`, `divine_blessing`, `boss_emerge`, `boss_enrage`, `apostasy_begin` and `prayer_complete` pointed at vanilla sound files by their event names (`block/anvil/land`), which are not where vanilla keeps them. They reference the vanilla events now.
- The Iron's Spells scroll dropped outside the death-loot capture, so grave and corpse mods never saw it.
- Weapon abilities asked only the wielder whether a target was an ally. Mods such as Recruits declare alliance on the follower's side; it is asked both ways now.

#### Changed

- **Built-in spell pools.** Chronyx: `frost_storm` → `slow`, `electrocute` → `ball_lightning`. Khelr: `blaze_storm` → `flaming_barrage`, `fire_breath` → `scorch`. Mortyss: `darkness` → `sculk_tentacles`, `soul_reaper` → `eldritch_blast`, `ray_of_siphoning` → `acupuncture`. Nyxara: `arcane_blast` → `magic_arrow`, `frost_storm` → `blizzard`. Umbriel: `frost_storm` → `blizzard`. Levels, weights, ranges and fallbacks are unchanged.
- The codex describes a defeated tower in terms of the world's setting, and its *This World* page says whether conquered towers fall.
- **Versions.** `mod_version` 0.3.1.

#### Added

- `babtIntegration.collapseConqueredTowers` (default `true`).
- `runGameTestServer -PwithBattletowers`: BrassAmber Battletowers 3.0.0-beta3.2.1 on the runtime classpath, with `BabtTowerTests` driving a real tower obelisk and golem chest.
- `tools/validate_resources.py` checks `sounds.json`: subtitles, the mod's own files, and vanilla files and events against the local 1.20.1 asset index.


### Combat presentation follow-up — 2026-10-26

#### Vanilla particle enrichment

- Layered restrained vanilla combat accents alongside the eight deity signatures: forge flames/ash, temporal end rods/portals, war crits/sparks, Order enchant/glow, Death flames/souls, arcane witch/portal/contact breath, Chaos sparks/sculk charges with Entropy outcome variants, and Life spores/composter flecks (see [VFX profiles](docs/PACK_AUTHORS.md#vfx-profiles)).
- `VanillaVfxAccents` uses at most one third of the existing shared particle grant, with six accents per burst or two on a telegraph. Profile counts, geometry and transition budgets stay unchanged. Accents honor **Trails & sigils**, both particle preferences, distance and owner cleanup; native particles have short capped lifetimes. Lodestone-disabled mode retains only their small share.
- Extended the combat client fixture with all-domain telegraph/impact/phase captures, settings/cleanup assertions and a 16-global/4-owner budget case. Added registry, budget, outcome and lifetime regression coverage. No new particle types, assets, dependencies or protocol changes.

#### Fixed

- Semantic outlines and ribbons were almost black: Lodestone's mesh builder expects RGB in 0–255, unlike its particle color builder. Corrected the double normalization. Soft particle sprites now use luminance transparency, removing their opaque black square backgrounds.
- Entity removal was cutting defeat effects off at 20 ticks. A received defeat effect now finishes its bounded coda; other owned visuals clear on removal.
- Interrupting an attack with cosmetic effects disabled could leave its telegraph active. Tell cleanup now happens before cosmetic admission; active hazard boundaries no longer replay a charging animation.
- Instantaneous attacks now show their complete path immediately. Boss bolts stop visually at their first entity/block contact, and Rift Walk's arrival follows an adjusted teleport destination.

#### Added and changed

- Eight cached, unfilled combat signatures: Aurex's forge frames, Chronyx's clock dial, Khelr's chevrons, Meridian's grid, Mortyss's soul crescent, Nyxara's arcane seal, Umbriel's fractures and Viren's leaves.
- Phase/enrage/defeat effects unfold in three beats sharing one authored particle count. Defeat sigils gather and rise after the avatar falls; ordinary impacts remain brief. Domain profiles retain their palettes and have tailored event/weapon tuning.
- Distinct weapon cue selectors, arrival/charge impacts, individual guardian seals, confirmed barrage contacts, Entropy outcome accents and confirmed spark paths, plus explicit Lifewood impact events. Original generic weapon profile selectors still work.
- Dark-backed danger outlines keep the exact server geometry. Combat effects can replace ambient decoration within the existing descriptor caps. Particle budgets and local effect controls remain in force.
- The Display option is labeled **Trails & sigils**, with its expanded purpose explained. The opt-in visual acceptance harness adds a `combat` fixture; focused math, geometry and admission regressions accompany it. See [VFX profiles](docs/PACK_AUTHORS.md#vfx-profiles) and `client/VisualAcceptance`.

### Added

- **Display settings in game.** The mod list's *Config* button and the status screen's *Display* button open the client presentation settings - HUD, codex and effects pages of vanilla option widgets, each with a description - with a placement preview of the real panel, prayer bar and hint, and a per-page reset. Only the player's client configuration is edited.
- **A reading pane on the status screen.** Tab reaches the status text; Up and Down step through whole lines (Page Up/Down, Home, End jump) with the line marked, and the narrator reads the tab, the position and the full line. A refresh the player asked for is announced once; nothing is re-read between key presses. A *Codex* button opens the guide's entry for the tab shown.
- **Keyboard and narrator access to codex pictures.** Recipes and featured items are focusable: Left and Right step through them, Up and Down through ingredient alternatives, Space pauses, and small controls do the same by mouse. The narrator reads the recipe drawn - position, result, shape, every row, alternatives and leftovers. Hovering, focusing or pausing holds everything shown; `ui.codexAutoCycle=false` makes them entirely manual.
- **Codex reading options.** `ui.codexLayout` (`SPREAD` or `SINGLE` page), `ui.codexLargeText` (one more screen pixel per font pixel, crisp at every GUI scale) and `ui.codexLineSpacing`. A resize or option change reopens the book at the same content.
- **A Challenge Rite site outline** that needs neither particles nor colour: a ring with eight ticks round the evaluated floor, a cylinder showing the centre's headroom, a crossed square on each floor gap and a tall box round each cell without enough air, for fifteen seconds. The chat lists the failing cells by coordinates, and the codex explains the central clearance.
- **A dashed outline for ritual auras** whose particle ring is not drawn (Minimal, persistent effects off, or over budget), so the area stays visible without looking like a danger outline.
- **`vfx.emissiveIntensity`** (0-1): the brightness of avatars' glowing eyes, runes and trim; 0 skips the glow pass.
- **`vfx.playerAnimations`**: the player's own switch for body animations; turning it (or the common switch) off fades out any active pose.
- **HUD placement and backing options:** `ui.hudBackgroundOpacity`, `ui.prayerOffsetX`/`Y` and `ui.hintOffsetX`/`Y`.
- **Patron marks on bound runes, sigils and challenge tokens**, through the `runic_gods:patron` model predicate: each built-in god's glyph, and the shared divine rune for datapack gods, tinted in the god's colour. The three roles have distinct outer forms (tablet, medallion on a bail, milled coin).
- **Lifewood use states:** the bow's nocked and half-drawn stages before its full draw, the crossbow's three charging stages, and a firework-loaded crossbow (the `firework` predicate).
- **The Death Mark explained** in the codex (*Facing an Avatar*): stacks, renewal and putting out soul candles.
- **Runic Gods: Classic Density**, an optional built-in resource pack with the world blocks and monument fronts drawn at 16×16. The 64×64 originals remain the default.
- `tools/finished_art.py` (finished procedural art), `tools/weapon_touchups.py` with `art/weapons/touchups.json`, and an opt-in visual acceptance harness (`-Drunic_gods.visual_acceptance=...`).

### Changed

- **Readable text.** HUD lines, status details, weapon numbers and cooldowns, functional tooltips and warnings in chat use light colours that keep 4.5:1 contrast on their backing (curse, warning, scar and detail tones in `util/TextPalette`); dark codes remain only on decorative lore. The HUD panel, the monument hint and the prayer label sit on a dark backing (80% by default) that keeps that contrast over snow.
- **Bounded overlays.** The divine panel wraps long lines, keeps its offsets inside the screen, and draws itself smaller rather than losing lines off screen; the prayer bar narrows on small screens; the monument hint wraps and names the keys the player bound. No overlay can leave the viewport.
- **Independent switches.** Prayer readiness follows `hudPrayer` even with `hudFavor` off, and the boss-fight edge tint follows the master HUD switch and F1. World-space danger outlines stay independent of all of them.
- **Status screen.** The selected tab stays focusable and is framed and underlined; the scrollbar can be dragged; a shortcut line is shown.
- **Codex details.** A picture's caption shows the whole name (a second line, with an ellipsis and the full name in its tooltip if still longer); page numbers have readable contrast; link icons are drawn at full size; Back returns to the spread left; search lists every result with a count, names each entry's chapter, includes the server pages already received, and says what it searches.
- **Finished icons.** The ten devotional and crafting icons and the Death Mark icon are finished art without development stamps, in one lighting model, keeping their silhouettes. Five weapon sprites have small recorded touch-ups for recognition on dark slots, and the resting Lifewood bow gains its string.
- **Monument fronts** set each patron mark into the basalt like carved enamel, lit as the wheel is.
- **Glyph tells and cloud motes** are neutral masks tinted with each domain's VFX shade, so they match the god's other effects; Meridian's reads on snow and Mortyss's in the dark. Effect clouds use the new `runic_gods:domain_mote` particle. Legacy domain names resolve through one alias table for colours and effects alike (`ice` → order, `eldritch` → death, `ender` → chaos, `evocation` → arcana, `blood` → death), so a datapack god with a legacy domain may change colour.
- **Particle controls and budgets.** Ritual bursts, growth sparkles, aura rings and an avatar's departure reach clients as one `CosmeticParticlesPacket` each and are expanded under each client's switches and tier; they, effect-cloud motes, ruined-idol ambience and the halo now share the per-tick budget with the semantic effects. Glyph tells are exempt from cosmetic settings and sent past Minecraft's particle limiter. `/runic_vfx_stats` reports the new counters.
- **The shield** is shown as a ward round the avatar - a two-tone ring with six ticks - instead of a near-invisible second pass of the whole model.
- **The prayer pose** loops seamlessly: the clip opens in the kneeling pose it holds, entered by a half-second fade from standing, instead of standing up again every 1.5 seconds.
- **The divine panel** keeps its wrapped, measured lines until something it shows changes (at most four times a second, for its timers) instead of laying them out on every frame.
- **The codex** draws its cover and pages in one batch. Vanilla's nine-slice tiling issued a draw call and fresh vertex objects for every tile - about eight hundred a frame - which was most of the book's frame time and allocation; the tiles and pixels are the same.
- **Tutorial tips** name the keys the player bound, and mention the status key once it is bound.
- **Versions.** Network protocol 6 → 7.

### Fixed

- A client never applied a divinity sync while it believed itself unbound: the handler read the previous god through `LazyOptional.map`, which throws on a null result, so a player's binding, tier and favor never reached their own HUD in that session.
- The prayer bar threw on every frame while the patron's render data had not arrived, for the same reason.
- Turning player animations off could leave a pose behind: a STOP was refused once animations were disabled.
- The prayer, binding, offering, tier-up and apostasy poses jumped from keyframe to keyframe, because playerAnimator 1.0.2 reads a rotation keyframe written as a bare array as a step. Every keyframe of every player clip (the six casting clips too, which nothing plays yet) now names linear easing, and the kneel fades in from standing instead of dropping into place in one frame.
- A dimension change cleared the client's whole session, so until the next login the HUD named the patron by its id in the wrong colour and the server's status and codex pages were gone. Only the left level's state is cleared now.
- The ruined idol's smoke ignored every particle setting, and effect-cloud motes and the halo were outside the particle budget.
- The Challenge Rite stopped checking at the first blocked centre cell, so its preview could not mark the rest.
- A rune tooltip's scar line was hard-coded English.


## [0.3.0] — 2026-10-24

The faith release. Binding, worship and departure become a complete loop a player can learn in-game and finish without operator help. Every god gains devotion, real rituals and a reachable avatar. Saves from 0.2.x migrate in place. Network protocol 6: client and server must match.

### Added

- **Progression profiles.** The server setting `progression.profile` takes `AUTO`, `ADVENTURER`, `CLASSIC` or `CUSTOM`.
  - Adventurer: online-play clocks, no offline favor loss, prayer keeps blessings active, short nonlethal curses, session-length ritual cooldowns.
  - Classic: the 0.2 real-time rules.
  - `AUTO` picks Adventurer for new worlds and Classic for worlds upgraded from 0.2.
  - `/runic_gods admin config effective` prints the rules the running profile expands into.
- **Devotion.** Each god has three objectives (24 in all, plus a vanilla fallback for Mortyss's grave objective), a vow and an Ascendant feat with a peaceful and a combat road. Mastery titles are earned on top.
  - Objectives are guarded against farming: reversible crafts, summoned or spawner mobs, self-healing and repeat crops do not count.
  - Data lives in `data/<ns>/runic_gods/devotion/`.
  - Commands: `/runic_gods devotion`, `vow` and `title`.
- **Rituals.** All 32 named rituals and the legacy heal aura were audited and rebuilt as 33 previewed, confirmable rituals.
  - Every ritual's preview shows its costs, targets and duration, and costs are paid only on success.
  - Area rituals reach allies only. Nothing heals a hostile creature, and no ritual grants free experience.
  - The eight required upgrades include Temper with an offhand workpiece, Time Contract, Timeline Swap, the Edict's selectable rule, Ledger Mark, Rite of Passing, a seeded Gamble and Seasonal Rite growth.
  - A god's locator now works as a ritual relic alongside its sigil, so peaceful players can perform rituals. See `docs/rituals.md`.
- **Challenge Rite.**
  - At Devout, sneak-use your monument with a god's challenge token to call its avatar to a validated 17×17 site.
  - The token is spent only when the avatar appears and is refunded if it leaves without a victory.
  - Token recipes and advancements are included. Every avatar is now reachable without BrassAmber Battletowers.
- **Arenas and rewards.**
  - Arenas are keyed by a stable arena id: several arenas per god are possible, and identical coordinates in two dimensions are separate arenas.
  - Rewards are personal claims kept in a ledger with deterministic ids. They are delivered on victory, at login or at the monument, so a full inventory never loses them.
  - Participation credit counts damage and support, requires presence, gives a reconnect grace and credits pets and summons.
  - Weapon pity is per player.
  - `/runic_gods rewards [claim]`.
- **Themed departure trials.**
  - Trials are persisted state machines: preview, active, paused, succeeded, failed, cancelled, recovery required.
  - Time counts only while the player is online, and every phase opens with a warning.
  - Each god's finale is named in its JSON (`apostasy.trials.finale`): mend, route, duel, edict, escort, sequence, gamble, grove, or the 0.2 `legacy` pursuer.
  - Phases 1–2 can be cancelled. A disconnect pauses (or fails, by configuration). A dimension change restarts the phase.
  - A trial whose god or phase is gone waits in recovery instead of breaking.
- **Atonement, return and release.**
  - Completed devotion and kept vows lift a curse, then cleanse a scar (`/runic_gods atone`).
  - Sneak-using your ruined idol returns you to your former god with no new cooldown.
  - `/runic_gods faith release` frees a player whose god's datapack was removed, with no trial, scar, curse or cooldown.
- **Rivalry as contests.**
  - `rivalry.mode` defaults to CONTESTS: bring a rival god's token to your own monument to contest its avatar.
  - Victories build bounded regional standing.
  - Rival worshippers who pray together reconcile once a day per pair.
  - The 0.2 pressure scheduler remains as an opt-in LEGACY mode, and its Bad Omen requires `legacyRaidOmen`.
- **Status and guidance.**
  - Server-composed status screen with eight tabs, opened by sneak-using the monument with an empty hand, an optional key or `/runic_gods status`.
  - Repositionable, scalable HUD with independent toggles.
  - A crosshair hint that says what the next monument use will do.
  - First-steps toasts and the monument halo.
- **The Divine Codex**, a complete in-game guide. It is given on first join and craftable from a book and a gold nugget.
  - 13 chapters and 57 entries cover every system, from the first rune to departure, rivalry, divine weapons and troubleshooting.
  - Recipes are drawn as crafting grids and items shown large. A search box covers the whole book.
  - The server writes each god's patron page and a page of this world's rules. Patron pages cover worship numbers, offerings, recipes, every tier's blessings and ritual, devotion, departure, the avatar and its weapon. The rules page follows the running profile. Datapack gods and changed settings are therefore always described correctly.
  - The book sizes itself to the screen and keeps your place. It supports the keyboard, the mouse wheel and narration.
  - Resource packs can add chapters and entries under `assets/<namespace>/codex/`; the format is documented in `codex/CodexDefinition`.
- **Commands.**
  - Player commands under `/runic_gods`: help, status, gods, god, offerings, prayer cancel, trials, rewards, codex, ritual select and option, devotion, vow, title, atone, faith release, monument access and party.
  - Operator tools under `/runic_gods admin`: inspect, favor set or add with a logged reason, repair, trial recover, faith release, migration, rewards deliver and recover, previewed scoped reset, diagnose, arenas and reconcile, encounter reset, dump, config effective, integrations.
  - See `docs/commands.md`.
- **Integrations.**
  - `IntegrationRegistry` reports each integration as NOT_INSTALLED, AVAILABLE, ACTIVE, PARTIAL, UNSUPPORTED_VERSION, FAILED or DISABLED.
  - Real Jade 11.13 plugin: monument and ruined-idol tooltips.
  - Real JEI 15.20 plugin: per-god subtypes, the bind-rune recipe and information pages.
  - Iron's Spells is probed for casting or lookup support.
  - See `docs/integrations.md`.
- **Advancements and events.**
  - The `runic_gods:milestone` criterion trigger and 13 milestone advancements.
  - New events: `DevotionCompletedEvent`, `VowEndedEvent`, `AscendantFeatEvent`, `AtonementEvent`, `FaithReturnEvent`, `RivalContestEvent`, `ReconciliationEvent`, and the cancelable `RivalPressureEvent`.
  - `BossDefeatedEvent` now carries the encounter id, arena id and victors.
- **Datapack tooling.** Content compiles into a snapshot validated against live registries: blessings, rituals, devotion and offering validators. Durations carry units (`"24h"`, `"20m"`).
  - `docs/datapack.md` is the schema reference.
  - `docs/examples/halvane-datapack` is a working custom god that the test suite compiles.
  - `tools/validate_resources.py` is a portable resource semantic audit that CI runs, replacing the old hard-coded `C:\Projects\.mcmod-tools` check.
- **Documentation.** New: `docs/player-guide.md`, `docs/commands.md`, `docs/integrations.md`, `docs/migration.md`, `docs/datapack.md`, `docs/rituals.md`, `docs/verification-0.3.0.md`. The configuration reference now includes descriptions and list keys.

### Changed

- **Binding.**
  - A bound rune used on an empty armor stand raises the monument, through one transaction with an interaction adapter that cannot double-commit.
  - Invalid, equipped or claimed stands are left intact.
  - Monuments carry an identity, an owner, an access mode (`private`, `faith`, `party`) and a party list, and keep them when moved.
- **Offerings.**
  - A plain use offers exactly one unit. A sneak-use previews offering the whole stack and needs confirmation.
  - Repeats lose worth per category and recover over time.
  - Some gods require evidence: crafted by the player, the player's own kill, or remains of undead the player defeated.
  - Valuables are protected from accidental offering, and runes, sigils, tokens and locators can never be offered.
  - Unknown ids and types are rejected.
- **Blessings.**
  - Compiled with stable identities: tiers replace rather than stack, and an upgrade, downgrade or reload never leaves stale effects.
  - Nyxara's and Meridian's previously ignored fields now apply.
  - Viren's Ascendant tier is safe.
  - Trade discounts, cooldown reduction, death retention, nourishment, harvest and experience bonuses run as data-driven effects.
  - Mob effects are leased by source, so cleanup never removes another mod's or a beacon's effect.
- **Favor.** Capped at each god's `favor.cap` (100 for the built-in gods).
- **Curses and scars.**
  - Adventurer curses are nonlethal, with a respawn grace.
  - A curse's damage multiplier is finally applied.
  - Scars never take a player below 10 maximum health, and only active scars count.
- **Divine weapons.**
  - Abilities follow a strict targeting policy: never the wielder, allies, pets or protected players.
  - Teleports and dashes post `EntityTeleportEvent` before moving.
  - Failed abilities explain themselves and spend no cooldown or durability.
  - Tooltips show real, localized numbers, with a 0.9 cooldown affinity for the weapon's patron.
  - Umbriel's blade uses a seeded `entropy_rotation`.
- **Command root.** The `/runic_gods` root is open to players; each operator branch checks permission level 2 itself.
- **Encounter telemetry** writes off the server thread with a bounded queue. Worship settlement is staggered across ticks instead of firing for every player at once.
- **Versions.**
  - Network protocol 5 → 6.
  - Player record schema 2 → 3.
  - World state schema 4 → 5.
  - God definition schema 3 (schema-2 files still load).

### Fixed

- Returning from the End wiped all divinity data: Forge copies no capabilities on a non-death clone.
- Rebinding after a departure cooldown left the player stuck in UNBOUND_COOLDOWN with no tier.
- The latent curse's damage multiplier was never applied. A failed trial's curse used the default definition instead of the god's.
- Bare god ids (`aurex`) and namespaced ids were treated as different gods in several apostasy, scar and API checks. `RunicGodsAPI.hasTierOrHigher` returned true for an unknown tier name.
- The ruined idol showed a raw id. 13 effect-summary lang keys were missing, and the localization audit never checked `runic_gods.*` keys.
- An undelivered death-retention record was replaced, losing items, when the player died again before respawning.
- Kill objectives, kill-credit offerings and kill-heal counted the player's own weapon summons, avatars' summons and trial pursuers, so they could be summoned and farmed.
- The bind-rune recipe consumed the locator, although the codex promises it back and it is the god's ritual relic.
- Trial summons could be placed in a loaded but not entity-ticking chunk, where they stood frozen and the trial could not see them.
- `/runic_gods admin dump` showed raw attribute and effect keys instead of their names.
- The creative tab showed no sigils on a dedicated-server client and lacked tokens and the codex. The boss-name fallback and the prayer HUD used English literals, and the HUD read the server registry on the client.
- Ritual options (the Edict's rule, the Wild Pact's length) and monument access had no way to be set.
- Rituals:
  - `temper_item` could never find a workpiece (it looked in the sigil's hand);
  - `arcane_study` took levels for favor it never granted;
  - `timeline_swap`, `ritual_rewrite` and `break_the_chain` cleared every effect, including other mods';
  - `bloom_event` and `heal_aura` healed hostile mobs;
  - `soul_audit`, `census` and `rewind_tax` granted free experience.
- Startup logs claimed integration capabilities that did not exist, and the Jade plugin was a stub.
- Meridian's rival pressure applied Bad Omen and could start raids. LEGACY rivalry messages were hard-coded English and its effects were not owned.
- Every boss leap logged "Unknown boss action clip 'attack'".
- A datapack god without its own rig resolved the shared rig in its own namespace, so the client logged an incomplete rig for it every time.
- The JEI and Jade plugins registered even under a host version the registry reported as unsupported.
- The configuration reference listed wrong enum values and omitted list keys and descriptions. Config comments named a nonexistent `/runic_gods config effective` command.
- 25 unused lang keys were removed. The root advancement no longer claims towers.

### Removed

- `binding/BindingHandler` (replaced by `BindingService`), `monument/MonumentAbilities` (replaced by `monument/ritual/`), the Jade stub and the separate scar HUD (merged into the divine HUD).

### Migration

- Player records from schema 0–2 keep a verbatim `MigrationRecord`, including any favor above the new cap. They also get the following:
  - their 0.2 deadlines stay on the real-time clock;
  - their offering history seeds the new ledger;
  - Ascendants are grandfathered;
  - a 0.2 trial becomes a 0.3 trial record.
- World state keeps the 0.2 tower records under `LegacyTowers` and marks the world legacy, so `AUTO` stays Classic.
- A record from a newer build is kept read-only instead of being overwritten.
- See `docs/migration.md` for the recovery process.

### Verification

The full record is in `docs/verification-0.3.0.md`.

- `./gradlew test`: 386 JUnit tests, 0 failures.
- `./gradlew runGameTestServer`: "All 157 required tests passed", with and without playerAnimator.
- Resource audit, art manifest and configuration-reference checks pass.
- The reobfuscated jar was launched on a real Forge 1.20.1-47.2.0 dedicated server with only GeckoLib, Lodestone and Curios. The example datapack loaded beside the pantheon with no diagnostics, and the server stopped cleanly. With Jade 11.13.1 added, the server loaded the Jade plugin without errors.
- Not verified: a rendered client session, Jade and JEI loaded in a client, Iron's Spells, Simply Swords or BrassAmber Battletowers jars at runtime, the brief's end-to-end playthroughs, and a before/after performance benchmark.

## [0.2.2] — 2026-09-06

Stabilization and presentation release, including native 16×16 divine weapon textures.

### Added

- Required, verified Forge 1.20.1 Lodestone dependency (file 6213794), Curios prerequisite, and development Mixin remapping. Dedicated-server startup is exercised with and without playerAnimator.
- Semantic VFX descriptors, 8 visual languages, resource-pack profiles selectable through optional datapack `vfx_profile`, deterministic expansion, cached geometry, independent cosmetic budgets and accessibility controls. Protocol 5 requires matching client and server versions.
- Original art for all nine divine weapons and two bow/crossbow use-state sprites at native 16×16 item resolution, plus six world blocks at 64×64. Weapon conversion uses bicubic downsampling, a 64/255 alpha cutoff and a one-pixel transparent margin; unchanged full-resolution sources and historical prompts remain recorded. Expanded rig/animation/asset regression checks, accurate source provenance and `python tools/preview_weapons.py` support repeatable asset review.
- Controlled eight-god Forge profiling fixtures and bounded per-encounter timing/counter instrumentation.

### Changed

- Boss goals claim exclusive action windows. Committed aim, anticipation, contact and recovery remain server-authoritative; targeting has visible-threat hysteresis and bounded path retries.
- Ranged goals share draw/recovery rules and fire physical arrows. Caster positioning no longer competes with unrestricted melee movement.
- Weapon implementations share bounded server primitives and semantic presentation. Datapack `weapon_ability` now overrides built-in melee behavior. Barrages deliver separately timed pulses, movement checks full-body collision, and summon lifetimes/ownership are enforced.
- All rigs have coherent pose ownership and bounded root motion; cached animation descriptors and resource resolution avoid per-frame recreation.

### Fixed

- Strict reload retains the last good snapshot for syntax, IO, parser, validator and malformed-directory failures. Even degraded mode rejects an unencodable render snapshot before publication; definition, packet and aggregate payload bounds are enforced.
- Encounter reset removes casts, summons, hazards, death marks and temporary structures; target loss and leash handling apply during transitions too.
- Guaranteed signature rewards go to eligible participants and pity advances only after successful item creation.
- Persisted weapon cooldowns survive player clones, relogging and stack transfers. Temporary Sanguine Pact buffs expire while stored; health sacrifice cannot be absorbed. Chronyx fractional cooldown acceleration is preserved.
- Bow Infinity/creative ammunition handling, straight-flight arrow expiry, protected-player/pet filtering, actual-damage lifesteal, undead bonus damage and ender-pearl immunity.
- Bow/crossbow ability cooldowns preserve normal draw/loading through Minecraft's native use-item gate; special projectile effects require successful damage and canceled projectile spawns do not consume resources.
- Aurex durability protection now reaches vanilla item damage, preserves fractional one-point uses across tool swaps and player clones, and applies apostasy wear without bypassing Unbreaking, creative immunity or break callbacks.
- Passive healing uses authored health-per-second values and current conditions at server tick cadence; it no longer rounds fractional rates into the same regeneration potion level.
- Monument ambience resolves synchronized client god data; screen effects render once per HUD and do not multiply with overlay count. Old integrated-server data no longer overrides a remote server's rendering sync.

Validation results and remaining manual checks were recorded in the 0.2.2 stabilization pass. This entry does not claim a complete rendered encounter matrix or an equivalent before/after frame-time benchmark.

## [0.2.1] — 2026-09-06

Correctness and integration release: no new gods, no new content. Saves from 0.2.0 migrate automatically.

### Added

- **Survival rune-binding path**: an unbound rune is now craftable (`data/runic_gods/recipes/rune.json`, 4 amethyst shards around a smooth stone). Each god's locator item (`forge_compass`, `temporal_dial`, `war_horn_shard`, `civic_seal`, `death_bell`, `arcane_prism`, `chaos_die`, `verdant_seed`) binds the rune to that god through a new `runic_gods:bind_rune` recipe type (`recipe/BindRuneRecipe`); a rune that already carries a `GodId` tag will not match the recipe, so a bound rune cannot be re-bound. Binding a god no longer requires a boss encounter or BrassAmber Battletowers — `ba_bt` is now an optional dependency in `mods.toml`. Deity sigils are unaffected: they remain a boss-progression item crafted from `runic_fragment`s dropped by a god's boss.
- **Monument gesture interaction**: `content/MonumentBlock` reads the held item and sneak state instead of opening a menu — empty hand toggles prayer, a held item previews an offering and commits on a repeat use, sneak+empty shows status, sneak+matching deity sigil previews/executes the monument ability (only while the blessing state is ACTIVE), and sneak+apostasy item previews/starts a trial.

### Changed

- **Tier effects are a replacement snapshot, not a stack**: `EffectParser` now applies only the entries a player's current tier declares, plus any lower-tier entry marked `"always_on"`. Previously tiers stacked, which multiplied every authored value by the ones below it (e.g. Aurex's authored 0.5 arrived as 0.234).
- **Boss rewards are participation-gated**: `boss/ParticipationLedger` tracks damage per player over an encounter; a player must land at least 5% of the boss's max health (minimum 1.0 absolute) to be considered a fighter and receive rewards.
- **Worship is a single transaction**: all favor, blessing-state, and tier mutation now goes through `worship/WorshipService`, enforced by a source-scanning test (`WorshipMutationAuditTest`) that fails the build on a direct `setFavor`/`addFavor`/`setBlessingState`/`setCurrentTier` call outside `capability/`, `worship/`, or `client/`.
- **Data layer is fail-closed**: `RunicGodsDataManager` now holds data behind one `AtomicReference<DataSnapshot>` swapped atomically on reload; under `strictDataValidation` (default true), a validator `ERROR` diagnostic aborts the whole commit and the previous snapshot stays live.
- Network protocol: 3 → 4 (`network/ModNetwork.PROTOCOL_VERSION`).
- Saved-data schema: `PlayerDivinityData` gains a `SchemaVersion` NBT root tag (`CURRENT_SCHEMA = 2`; a save with no tag reads as 0). `GodWorldState.SCHEMA_VERSION`: 3 → 4, with tower records migrated forward on load.
- Tests: 262 JUnit tests (was 142), 53 Forge GameTests (was 51).

### Fixed

- **Latent curse expiry**: `LatentCurseTickHandler` guarded the expiry check on `hasLatentCurse()`, which the deadline itself flips to false the moment it passes — skipping the expiry the instant it became due, so an expired curse was never lifted. The guard is now on curse metadata instead.
- **Orphaned apostasy trials**: clearing an orphaned trial now keeps the player's god and favor rather than resetting them.
- **Death-item retention**: the retention scratch space written on death is now stored under the player's persisted NBT subtag; previously it lived elsewhere in per-entity data that is discarded with the old entity on respawn, so retained items never reached the respawned player.

### Removed

- **Rivalry event datapacks**: all 17 `data/runic_gods/runic_gods/events/*.json` files are deleted. `rivalry/EventScheduler` builds events from hard-coded pressure thresholds, so datapack gods can no longer contribute event pools.
- **`action_rule` offering-validator kind**: removed; the five built-in validators that used it are rewritten to `item_rule` (`offering/OfferingValidatorRegistry`).
- **`ConditionalCombatEffect.Condition.KILL_STREAK`**: removed; the condition always evaluated false.

## [0.2.0] — 2026-09-05

Per-god rigs, client-side fallback, and animator/validator improvements.

### Added

- **Per-god rigs**: Each of the 8 built-in gods now has a dedicated geometry and animation pair (geo and animation files) named after the god. Every rig preserves the shared bone contract (19 required bones), 64×128 texture atlas (standard 64×64 player-skin net on top, accessory nets in lower half: crown [0,64], horns [32,64], wings [44,64], cloak [0,80], tail [56,80]), and animation.god_boss.* clip namespace with 31 clips. Non-default rigs are declared via the new `boss.rig` JSON field (string, default `"god_boss"`).
- **Rig fallback and validation**: `GodBossModel` resolves the rig per entity and automatically falls back to the shared geo+animation pair when either is missing from the GeckoLib cache, logging once per god. `GodDefinitionValidator` warns (never errors) when a declared rig's assets cannot be found on load.
- **Tests**: 142 JUnit tests (was 131). New `GeoRigContractTest` enforces the bone contract, texture size (64×128), and UV bounds across all rigs; `AnimationClipsTest` iterates all rigs. GameTests unchanged at 51.
- **Development art**: `gen_dev_art.py` now picks the per-god geo for skin and glow-map generation, and validates that all cube UVs fit in the 64×128 atlas during both `--generate` and `--check` passes.
- **Authored boss skins**: `tools/god_skins.py` procedurally paints `boss_<god>.png` and `boss_<god>_glowing.png` (64×128) for all 8 gods (and `default`) from per-god costume specs. The style renders classical-deity figures: a real face with eyes/brows/mouth, hair or hoods on the hat layer, draped robes with folds and patterned trim, and per-domain accessories (crowns, horns, wings, cloaks, tails, orbs). Boss skins no longer bake directional shading; the game applies its own per-face shading.
- **Emissive boss layers**: `GodBossEmissiveLayer` draws the `_glowing.png` sheet (eyes, runes, trim, orbs) additively at full brightness via `RenderType.eyes`. GeckoLib's `AutoGlowingGeoLayer` expects a `_glowmask` file and rewrites the base texture, which rendered the bosses black; the custom layer avoids this.
- **Accessory bone declarations**: All 8 god JSONs now declare `boss.accessories` (e.g., aurex has `["crown"]`, khelr has `["cloak", "horns"]`), allowing selective bone rendering based on the god's domain and costume.

### Changed

- **Idle animation variants removed**: `GodBossEntity` no longer plays per-god idle variants (`idle_aurex`, `idle_chronyx`, etc.); idle is always `animation.god_boss.idle`. Non-default idle flourish/look-around clips remain in the shared animation file.
- **Network protocol**: 2 → 3. `SyncGodRenderDataPacket` now carries the two resolved resource locations (modelResource and animationResource) so clients can resolve the rig in advance of entity spawn.
- **Boss skin generation**: `gen_dev_art.py` now imports and delegates to `god_skins.py` for `paint_skin()` and `paint_glow()`, so boss skins no longer carry the DEV stamp (they are authored art, not placeholders). Items, blocks, and effects remain stamped placeholders; particles are placeholder art without stamps.

### Fixed

- **Accessory UV overlap**: Moved crown, horns, wings, cloak, and tail UV nets from the jacket/pants/sleeve/hat regions (where they corrupted overlays) to the lower half of the 64×128 atlas.
- **Geometry corrections**: Khelr and Aurex arms/legs returned to 4-wide cubes with `inflate` on sleeves/pants for bulk (Khelr's 6-wide legs now separate); Umbriel's left arm is standard 4×12 at −3 offset, right arm raised +1; Nyxara's body is 6×12 (closed 1px waist gap); Chronyx retains standard 12-tall body and legs; Viren's tail starts at ground level. Every sleeve/pants/jacket/hat overlay again matches its base cube's size and origin.

## [0.1.0] — 2026-09-03

First correctness pre-release. Version reset from 1.0.1 to 0.1.0 to signal breaking changes and data-driven schema maturity. This release makes the mod's architecture explicit: gods define their own stats, spells, loot, and encounter behavior; config contains only global policy. World saves from 1.0.1 are **not** compatible.

### Added

- **Boss persistence**: Health percentage and phase survive chunk reload/restart. Encounter state (DORMANT, ENGAGE, ATTACK_SELECT, TELEGRAPH, EXECUTE, RECOVERY, REPOSITION, DEFENSIVE, PHASE_TRANSITION, ENRAGED, LEASH_RETURN, DEFEATED) is preserved across unloads.
- **Load-time validation**: God definition JSONs are validated on load with strict/degraded modes. Log format `runic_gods data: [ERROR] <god> | <field> | <message>`, summary `loaded N gods, rejected M, W warnings`. Command `/runic_gods validate` replays diagnostics.
- **Transactional BrassAmber Battletowers replacement**: Golem is cancelled only after a boss is actually added. Spawn pool is data-driven from `boss.spawn_tags` (tower and biome tags with optional weights); datapack gods enter pools automatically.
- **Data-driven identity**: Every god JSON now defines `boss.combat_archetype` (melee|ranged_bow|ranged_crossbow|caster), `boss.ability_profile` (domain-scoped or custom), per-spell `telegraph_ticks`, `requires_los_at_release`, `tracking`, `interruptible`, `recovery_ticks`, `fallback_ability`. All built-in spells have in-domain fallback abilities so the mod plays fully without Iron's Spells.
- **Loot authority**: Per-god loot tables are authoritative via `getDefaultLootTable()`. First kill grants a deity sigil and the signature weapon; repeat kills roll the weapon with `signature_weapon_repeat_chance`/`signature_weapon_pity`. Progress stored per player in world saved data (`BossProgress` record).
- **Encounter controller** (`BossEncounterController`): Explicit state machine (12 states) that gates all goals and decides when actions fire. Bounded multiplayer scaling `H_n = H_1(1 + 0.55(n−1)^0.75)` health, 0.15 coefficient for damage. Optional telemetry CSV (`debug.telemetryCsvEnabled`). Command `/runic_gods boss state <god>` shows live state.
- **Per-god encounter rules**: Each god defines `boss.encounter.*` keys with domain-specific mechanics (Creation: walls/beams; Time: time-scaling; War: charges; Order: geometry; Death: summons; Arcana: spells; Chaos: random; Life: healing). Temporary grief-safe blocks (construct_anchor, soul_candle, lifewood_roots, healing_bloom) in encounters. Effect `death_mark`.
- **Client/network protocol 2**: 8 packets (SyncDivinity, PrayerProgress, PrayerStart, PrayerEnd, BossVisualEffect, DivineVfx, PlayerAnimation, SyncGodRenderData). Prayer progress sent ~1×/s with start/end packets. Client `particleTier` FULL/REDUCED/MINIMAL.
- **Config rule**: God JSON defines per-god numbers; TOML defines global policy, multipliers, toggles. Every config field now has a documented consumer (JUnit `ConfigConsumerAuditTest` enforces this).
- **Tests and CI**: 131 JUnit tests, 40 Forge GameTests (`src/main/java/com/otectus/runic_gods/gametest/`). CI matrix ubuntu/windows/macos + gametest lane (`.github/workflows/build.yml`). `gradlew.bat` now propagates Gradle exit code.
- **Assets**: 35 animation clips on the shared rig, per-god telegraph/phase sounds with subtitles, glyph particle `divine_glyph`. Boss titles translatable.
- **New packages**: `boss/encounter`, `boss/ability`, `boss/ability/profile`, `boss/archetype`, `client/render/boss`, `data/validation`, `boss/telemetry`, `gametest`.

### Changed

- Aurex's weapon ID: `warhammer_of_creation` → `worldshaper_hammer` (matches game asset).
- Viren's combat archetype: `melee` → `ranged_bow` (bow-wielding archetype).
- Pantheon weapon table: Updated all weapon IDs to match registered items.
- Rename: `StructureRecord` → `TowerAssignment` (semantics: `center` is spawn point, `bounds` is leash AABB). NBT layout unchanged.
- `GodWorldState` method names: `getStructure`/`getAllStructures`/etc. → `getTower`/`getAllTowers`/etc. NBT root key `"Structures"` → `"Towers"` (**breaks saves**).
- Saved-data schema: 2 → 3 (added `BossProgress` per player per god; see `GodWorldState`).
- Network protocol: 1 → 2 (added 8 packets, restructured packet IDs).

### Removed

- **Legacy pantheon code**: `compat/compat.gods` (9-god system from older codebase) cleaned up. Only 8 Runecraft-native gods remain.
- **Config removals** (god JSON now owns these): `favorDecayPerDay`, `thresholdInitiate`, `thresholdDevout`, `thresholdExalted`, `thresholdAscendant`, `prayerMinSeconds`, `prayerCooldownSeconds`, `offeringGraceHours`, `bossBaseHealth`, `bossBaseArmor`, `bossBaseAttackDamage`, `bossBaseMovementSpeed`, `bossLeashRadius`, `bossEnrageHealthPercent`, `bossEnrageDamageMultiplier`, `bossEnrageSpeedMultiplier`, `bossSpellCooldownTicks`, `bossRespawnDelayTicks`, `usePlayerSkin`, `offlineSkinFallback`, `chunkAnchorRadius`, `allowMonumentMoving`, `unboundDurationHours`, `oneGodPerPlayer`, `bindingRequiresMonument`.

### Fixed

- Brassamy Battletowers integration now transactional (golem cancel is deferred until boss spawn succeeds).
- God-id command arguments (`setrune`, `boss spawn`, `boss kill`, `boss locate`, `boss info`, `boss state`) now use Brigadier's `ResourceLocationArgument`, parsing both bare ids (e.g., `aurex`) and namespaced ids (e.g., `runic_gods:aurex`, or custom-namespace datapack gods). The resolver falls back from `minecraft` to `runic_gods` namespace for bare arguments.

## [1.0.1] — 2026-04-17

### Added
- **BrassAmber Battletowers integration.** God bosses now replace BABT's golem bosses at tower tops. Assignment is biome-aware with a configurable wildcard roll. New `compat/` classes: `BrassAmberBattletowersCompat`, `BiomeGodMapper`, `GodBossSpawner`, `TowerType`.
- Config section `babtIntegration` — `enabled` master switch, `wildcardChance` (default 0.10) for bypassing biome mapping.
- `BiomeGodMapperTest` — unit tests for tower pools + wildcard behavior.
- Previous pass: `CHANGELOG.md`, GitHub issue templates (`bug_report`, `feature_request`), pull-request template, and JUnit 5 tests (`RunicGodsJsonUtilTest`, `GodDefinitionTest`, `TowerAssignmentTest` — renamed from `StructureRecordTest`).

### Changed
- Renamed `StructureRecord` → `TowerAssignment`. Same fields and NBT layout, new semantics: `center` is the tower spawn position, `bounds` is a leash-radius AABB.
- `GodWorldState` method names updated: `getStructure`/`getAllStructures`/`findStructureForGod`/`setStructure`/`registerStructure` → `getTower`/`getAllTowers`/`findTowerForGod`/`setTower`/`registerTower`. NBT root key `"Structures"` → `"Towers"` (**breaks pre-change saves**).
- Renamed world-state saved-data key from `sng_world_state` to `runic_gods_world_state`. **Breaking:** pre-rename worlds lose their stored favor/apostasy state; start fresh worlds.
- README rewritten for the Runic Gods pantheon (Aurex, Chronyx, Khelr, Meridian, Mortyss, Nyxara, Umbriel, Viren).

### Removed
- **Custom god-temple structure system** deleted entirely. Gone: `GodTempleStructure`, `GodTempleStructurePiece`, `SchematicLoader`, `ModStructures`, `ModStructurePieces`, `StructureProtectionHandler`, `ShrineConfig`. All 8 `worldgen/structure/*.json` and `worldgen/structure_set/*.json` removed, along with biome tag entries for `has_structure/god_temple*`.
- The `/runic_gods structure …` command subtree (`structure list`, `structure protect on/off`).
- `structure` block removed from each of the 8 god JSONs.
- Structure-related config keys: `structuresEnabled`, `structureProtection`, `protectFromExplosions`, `protectFromPistons`, `structureSpacing`, `structureSeparation`, `structureMinDistFromSpawn`, `debugStructurePlacement`.
- Schematic migration from legacy `config/spells_n_gods/schematics/` — no longer relevant.
- Stray "legacy from old Spells n' Gods" code comment in `monument/MonumentAbilities.java`.

## [1.0.0] — pre-rename baseline

Initial repackaging from `com.otectus.spells_n_gods` to `com.otectus.runic_gods`,
bringing the mod in line with the Runecraft-native pantheon design.

- Package rename: `com.otectus.spells_n_gods` → `com.otectus.runic_gods`.
- Mod id rename: `spells_n_gods` → `runic_gods`.
- Pantheon replaced: the previous 9 generic stat-buff gods (Deus, Velox, Celia, Bella, Bricoleur, Ingenium, Venatas, Magnus, Glacia) were removed in favor of 8 mechanically distinct Runecraft-native deities.
- Added GitHub Actions build workflow (`.github/workflows/build.yml`).
- Retained legacy schematics-folder migration in `RunicGodsMod.java` for users upgrading from `config/spells_n_gods/`.

[Unreleased]: https://github.com/otectus/runic-gods/compare/v0.3.4...HEAD
[0.3.4]: https://github.com/otectus/runic-gods/compare/v0.3.3...v0.3.4
[0.3.3]: https://github.com/otectus/runic-gods/compare/v0.3.2...v0.3.3
[0.3.2]: https://github.com/otectus/runic-gods/compare/v0.3.1...v0.3.2
[0.3.1]: https://github.com/otectus/runic-gods/compare/v0.3.0...v0.3.1
[0.3.0]: https://github.com/otectus/runic-gods/compare/v0.2.2...v0.3.0
[0.2.2]: https://github.com/otectus/runic-gods/compare/v0.2.1...v0.2.2
[0.2.1]: https://github.com/otectus/runic-gods/compare/v0.2.0...v0.2.1
[0.2.0]: https://github.com/otectus/runic-gods/compare/v0.1.0...v0.2.0
[0.1.0]: https://github.com/otectus/runic-gods/compare/v1.0.1...v0.1.0
[1.0.1]: https://github.com/otectus/runic-gods/compare/v1.0.0...v1.0.1
[1.0.0]: https://github.com/otectus/runic-gods/releases/tag/v1.0.0
