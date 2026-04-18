# Changelog

All notable changes to Runic Gods are documented in this file. The format is based
on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres
to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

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

[Unreleased]: https://github.com/otectus/runic-gods/compare/v1.0.1...HEAD
[1.0.1]: https://github.com/otectus/runic-gods/compare/v1.0.0...v1.0.1
[1.0.0]: https://github.com/otectus/runic-gods/releases/tag/v1.0.0
