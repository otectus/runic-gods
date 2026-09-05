# Changelog

All notable changes to Runic Gods are documented in this file. The format is based
on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres
to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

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
- **Tests and CI**: 124 JUnit tests, 40 Forge GameTests (`src/main/java/com/otectus/runic_gods/gametest/`). CI matrix ubuntu/windows/macos + gametest lane (`.github/workflows/build.yml`). `gradlew.bat` now propagates Gradle exit code.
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

[Unreleased]: https://github.com/otectus/runic-gods/compare/v0.1.0...HEAD
[0.1.0]: https://github.com/otectus/runic-gods/compare/v1.0.1...v0.1.0
[1.0.1]: https://github.com/otectus/runic-gods/compare/v1.0.0...v1.0.1
[1.0.0]: https://github.com/otectus/runic-gods/releases/tag/v1.0.0
