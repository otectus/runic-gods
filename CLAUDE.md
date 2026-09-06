# Runic Gods — Forge 1.20.1 Mod

## Quick Reference
- **Mod ID**: `runic_gods`
- **Package**: `com.otectus.runic_gods`
- **MC**: 1.20.1 | **Forge**: 47.2.0 | **Java**: 17
- **Mappings**: Official
- **Version lives in**: `gradle.properties` (`mod_version=0.2.0`)

## Build
- `./gradlew build` — full build
- `./gradlew compileJava` — compile-only
- `./gradlew test` — run 142 JUnit tests
- `./gradlew runGameTestServer` — run 51 Forge GameTests
- `python tools/gen_dev_art.py --check` — verify development art textures
- `python tools/god_skins.py --preview out.png` — generate front/back/glow review sheet for boss skins
- `python tools/god_skins.py --render3d out.png [--gods ...] [--scale N]` — write a 3/4-view render sheet with vanilla-style face shading for review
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
- `gametest/` — 51 Forge GameTests across 13 files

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
  - `gradlew.bat` carries the standard Gradle fail block (`:fail` with `exit /b %EXIT_CODE%`, ending in `:omega`). Do not replace with a tail-less version.

- **check_mod.py expected warnings**:
  - Four expected "no BlockItem" warnings for temporary blocks: `construct_anchor`, `soul_candle`, `lifewood_roots`, `healing_bloom`.

- **Boss rigs**: The `boss.rig` field in god JSON (string, default `"god_boss"`) resolves to `<godNamespace>:geo/<rig>.geo.json` and `<godNamespace>:animations/<rig>.animation.json` via `GodDefinition.modelResource()` and `animationResource()`. All 8 built-in gods declare `"rig": "<god>"`. Every rig must define the shared bone contract (19 bones: body, head, hat, crown, horns, wings, cloak, jacket, left_arm, left_sleeve, left_item, right_arm, right_sleeve, right_item, left_leg, left_pants, right_leg, right_pants, tail), use 64×128 texture (standard 64×64 player-skin net on top, accessory nets in lower half: crown [0,64], horns [32,64], wings [44,64], cloak [0,80], tail [56,80]), and maintain the `animation.god_boss.*` namespace with 31 clips. `GodBossModel.resolveRig()` returns `{shared geo, shared animation}` when either half of the declared rig is missing from the GeckoLib cache, logging once per god at WARN level. `GodDefinitionValidator` warns on missing assets. Protocol version 3 carries the two resolved resource locations in `SyncGodRenderDataPacket`. Two tests enforce this: `GeoRigContractTest` (bones, format, 64×128, UV bounds across all rigs) and `AnimationClipsTest` (iterates all rigs).

- **Boss skins**: 64×128 procedural art from `tools/god_skins.py` that does not bake directional shading; edit per-god `SPECS`, run `python tools/gen_dev_art.py`, then `--check`. Accessory bones (crown, horns, wings, cloak, tail) render only when listed in the god JSON's `boss.accessories` array; Nyxara's orb bones always render.

## Notes
- Datapack-first divine framework for the Runecraft modpack
- Shares mod ID `runic_gods` and package with the Runic Bosses project (same codebase)
- Features: god bindings, blessings, apostasy, boss encounters, transactional BABT integration
- No mixins
