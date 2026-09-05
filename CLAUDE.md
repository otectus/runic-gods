# Runic Gods — Forge 1.20.1 Mod

## Quick Reference
- **Mod ID**: `runic_gods`
- **Package**: `com.otectus.runic_gods`
- **MC**: 1.20.1 | **Forge**: 47.2.0 | **Java**: 17
- **Mappings**: Official
- **Version lives in**: `gradle.properties` (`mod_version=0.1.0`)

## Build
- `./gradlew build` — full build
- `./gradlew compileJava` — compile-only
- `./gradlew test` — run 124 JUnit tests
- `./gradlew runGameTestServer` — run 40 Forge GameTests
- `python tools/gen_dev_art.py --check` — verify development art textures
- `python C:\Projects\.mcmod-tools\check_mod.py runic-gods` — consistency check (missing models, lang, textures)

## Key Dependencies
- **GeckoLib** 4.8.3–4.x — boss entity models and animations (required)
- **playerAnimator** 1.0.2-rc1+1.20 — player body animations (optional)
- Jade, Curios, JEI, Iron's Spellbooks, SimplySwords — optional runtime integrations

## New Packages (0.1.0)

Beyond the existing structure, these packages are new or substantially reworked:

- `boss/encounter/` — `BossEncounterController` (state machine), `EncounterState`, `EncounterMemory`, `EncounterContext`, `EncounterScaling`
- `boss/ability/` — `BossAbility`, `BossAbilityProfile`, `BossAbilityRegistry`, `BossAction`
- `boss/ability/profile/` — 8 domain-scoped profiles (CreationProfile, DeathProfile, etc.)
- `boss/archetype/` — `BossArchetype`, `MeleeArchetype`, `RangedBowArchetype`, `RangedCrossbowArchetype`, `CasterArchetype`
- `client/render/boss/` — `GodBossRenderer`, `GodBossAnimationHandler`, etc.
- `data/validation/` — `GodDefinitionValidator`, `Diagnostic`
- `boss/telemetry/` — `EncounterTelemetry`
- `gametest/` — 40 Forge GameTests across 13 files

## Working Notes

- **API lookup**: `find_api.py --class <Class> --symbol <method>` cannot see 1.20.1 sources on this machine. Use instead:
  ```bash
  javap -p -cp ~/.gradle/caches/forge_gradle/minecraft_user_repo/.../1.20.1-47.2.0_mapped_official_1.20.1/forge-1.20.1-47.2.0_mapped_official_1.20.1.jar <ClassName>
  ```

- **GameTest results**: Check `run/logs/latest.log` for line `All N required tests passed` (or failure details).

- **GameTest hygiene**:
  - One batch per state-mutating test (batch = isolated world instance).
  - Arena-scoped entity queries (within 12-block box) to avoid stale references.
  - Same-tick reads of synchronous results (no async waits).
  - Discard spawned entities before test end.
  - `makeMockPlayer()` is a plain `Player` not in the level (can wear items, take damage, etc.).

- **Vanilla log facts**:
  - "Loaded 7 recipes" line counts recipe types in JSON, not total recipes.

- **git notes**:
  - Never revert `gradlew.bat` with `git checkout` (it carries an uncommitted exit-code fix until committed).

- **check_mod.py expected warnings**:
  - Four expected "no BlockItem" warnings for temporary blocks: `construct_anchor`, `soul_candle`, `lifewood_roots`, `healing_bloom`.

## Notes
- Datapack-first divine framework for the Runecraft modpack
- Shares mod ID `runic_gods` and package with the Runic Bosses project (same codebase)
- Features: god bindings, blessings, apostasy, boss encounters, transactional BABT integration
- No mixins
