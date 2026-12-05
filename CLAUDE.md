# Runic Gods — Forge 1.20.1 Mod

## Quick Reference
- **Mod ID**: `runic_gods`
- **Package**: `com.otectus.runic_gods`
- **MC**: 1.20.1 | **Forge**: 47.2.0 | **Java**: 17
- **Mappings**: Official
- **Version lives in**: `gradle.properties` (`mod_version`)

## Build
- `./gradlew build` — full build
- `./gradlew compileJava` — compile-only
- `./gradlew test` — run the JUnit suite (448 tests across 87 suites)
- `./gradlew runGameTestServer` — run the Forge GameTests (159 required tests)
- `./gradlew runGameTestServer -PwithBattletowers` — the same with BrassAmber Battletowers 3.0.0-beta3.2.1 on the runtime classpath, adding the 3 `BabtTowerTests` (162 required tests)
- `python tools/gen_dev_art.py --check` — verify development art textures
- `python tools/god_skins.py --preview out.png` — generate front/back/glow review sheet for boss skins
- `python tools/god_skins.py --render3d out.png [--gods ...] [--scale N]` — write a 3/4-view render sheet with vanilla-style face shading for review
- `python tools/validate_resources.py` — tracked resource semantic audit (JSON, models/textures, recipe/tag/loot/advancement ids, god cross-references); CI runs it
- `python tools/config_reference.py --check` — `docs/CONFIGURATION.md` matches the config declarations
- `python /home/otectus/Projects/.mcmod-tools/check_mod.py runic-gods` — optional local consistency check

## Key Dependencies
- **GeckoLib** 4.8.3–4.x — boss entity models and animations (required)
- **Lodestone** (file 6213794) and **Curios** — required (Curios is Lodestone's prerequisite; Runic Gods adds no slots)
- **playerAnimator** 1.0.2-rc1+1.20 — player body animations (optional)
- **Jade** 11.13 and **JEI** 15.20 — compiled `compileOnly`; their plugins are found only by Jade's and JEI's own annotation scans (`JadeClientProviders` isolated under `client/compat/jade`)
- Iron's Spellbooks, SimplySwords, BrassAmber Battletowers, Immersive Brewing/Enchanting/Tanning/Jewelry, Corpse, FTB Teams, Petting, Recruits, and Ars Nouveau — optional adapters; `compat/IntegrationRegistry` reports what each actually does (`/runic_gods admin integrations`)

## New Packages (0.1.0)

Beyond the existing structure, these packages are new or substantially reworked:

- `boss/encounter/` — `BossEncounterController` (state machine), `EncounterState`, `EncounterMemory`, `EncounterContext`, `EncounterScaling`
- `boss/ability/` — `BossAbility`, `BossAbilityProfile`, `BossAbilityRegistry`, `BossAction`
- `boss/ability/profile/` — 8 domain-scoped profiles (CreationProfile, DeathProfile, etc.)
- `boss/archetype/` — `BossArchetype`, `MeleeArchetype`, `RangedBowArchetype`, `RangedCrossbowArchetype`, `CasterArchetype`
- `client/render/boss/` — `GodBossRenderer`, `GodBossAnimationHandler`, etc.
- `data/validation/` — `GodDefinitionValidator`, `Diagnostic`
- `boss/telemetry/` — `EncounterTelemetry`
- `gametest/` — 53 Forge GameTests

## New Packages (0.2.1)

- `worship/` — the single authoritative worship transaction: `WorshipService`, `WorshipCause`, `WorshipRequest`, `WorshipResult`, `WorshipRejection`, `BlessingTransitions`, `FavorSettlement`, `WorshipTickHandler`
- `time/` — `GameClock`, `ServerGameClock` (a fake clock in `src/test` lets tests control elapsed time)
- `recipe/` — `BindRuneRecipe` + `BindRuneRecipeSerializer` (the `runic_gods:bind_rune` crafting recipe type)
- `util/` — `RunicIds`, `SafeEnums`
- `effect/OwnedEffectLedger`, `boss/ParticipationLedger`, `worldstate/BossReconciler`, `monument/PendingConfirmation`, `monument/MonumentCooldowns`

## New Packages (0.3.0)

- `apostasy/` — `TrialRecord` (persisted trial state machine), `TrialFinale` (per-god finales named in god JSON), `Atonement`, `FaithReturn`
- `devotion/` — objectives, vows, feats, mastery and contracts (`DevotionService`, `DevotionCompiler`)
- `monument/ritual/` — 33 rituals behind `RitualService`; `monument/MonumentHalo`
- `rivalry/` — `RivalryService` (CONTESTS mode: rival contests, reconciliation) and `RivalryLedger` (bounded regional standing); the 0.2 scheduler runs only in LEGACY mode
- `status/` — `StatusSnapshot`/`StatusService` (server-composed status screen), `HudState`, `Titles`
- `client/screen/` (status screen, Divine Codex) and `client/hud/` (divine panel, monument hints)
- `codex/` — the Divine Codex's side-neutral structure (`CodexDefinition`, parsed from `assets/<ns>/codex/{chapters,entries}`) and the server-written pages (`CodexService`: `world` and `patron:<god>`, sent as `CodexLine`s by `CodexPagePacket`); `client/codex/` lays the book out (`CodexLayout`), caches server pages per session and revision (`ClientCodex`) and loads the structure (`CodexLibrary`)
- `command/PlayerCommands`, `command/AdminCommands`; `compat/IntegrationRegistry`, `compat/jade`, `compat/jei`
- `advancement/DivineMilestoneTrigger` (`runic_gods:milestone`)

## Working Notes

- **API lookup**: `find_api.py --class <Class> --symbol <method>` cannot see 1.20.1 sources on this machine. Use instead:
  ```bash
  javap -p -cp ~/.gradle/caches/forge_gradle/minecraft_user_repo/.../1.20.1-47.2.0_mapped_official_1.20.1/forge-1.20.1-47.2.0_mapped_official_1.20.1.jar <ClassName>
  ```

- **GameTest results**: Check `run/logs/latest.log` for line `All N required tests passed` (or failure details).

- **GameTest hygiene**:
  - One batch per state-mutating test (batch = isolated world instance).
  - Arena-scoped entity queries (within 12-block box) to avoid stale references.
  - Same-tick reads of synchronous results (no async waits). Encounter telemetry writes off-thread; wait with `EncounterTelemetry.awaitWrites`.
  - The GameTest world (`run/world`) persists between runs and was first saved by 0.2, so AUTO resolves to the Classic profile there. Tests whose outcome depends on the profile pin it with `FaithPolicy.pin(...)` and `unpin()` in a `finally`; state that accumulates across runs (rivalry standing, arenas) is asserted relatively.
  - On a test's first tick, an entity spawned in a neighbouring chunk may not be visible to `getEntity` yet; tests that look up something spawned 8+ blocks away start a few ticks in (`helper.runAfterDelay`).
  - Discard spawned entities before test end.
  - `makeMockPlayer()` is a plain `Player` not in the level (can wear items, take damage, etc.).
  - In 1.20.1, `GameTestHelper.makeMockServerPlayerInLevel()` logs its player in, and the harness `Connection` has no netty channel, so login dies at `Connection.channel() is null` before any mod code runs. Use `gametest/GameTestSupport.mockServerPlayer()` instead: it constructs a `ServerPlayer` directly (never logs in) and overrides `createItemCooldowns()` and both `sendSystemMessage` overloads so nothing on the object tries to reach the absent connection.

- **Vanilla log facts**:
  - "Loaded 7 recipes" line counts recipe types in JSON, not total recipes.

- **git notes**:
  - `gradlew.bat` carries the standard Gradle fail block (`:fail` with `exit /b %EXIT_CODE%`, ending in `:omega`). Do not replace with a tail-less version.

- **check_mod.py expected warnings**:
  - Four expected "no BlockItem" warnings for temporary blocks: `construct_anchor`, `soul_candle`, `lifewood_roots`, `healing_bloom`.

- **Boss rigs**: The `boss.rig` field in god JSON (string, default `"god_boss"`) resolves to `<godNamespace>:geo/<rig>.geo.json` and `<godNamespace>:animations/<rig>.animation.json` via `GodDefinition.modelResource()` and `animationResource()` (the default `god_boss` rig always resolves in `runic_gods`, so a datapack god without a resource pack gets the shared rig directly). All 8 built-in gods declare `"rig": "<god>"`. Every rig must define the shared bone contract (19 bones: body, head, hat, crown, horns, wings, cloak, jacket, left_arm, left_sleeve, left_item, right_arm, right_sleeve, right_item, left_leg, left_pants, right_leg, right_pants, tail), use 64×128 texture (standard 64×64 player-skin net on top, accessory nets in lower half: crown [0,64], horns [32,64], wings [44,64], cloak [0,80], tail [56,80]), and maintain the `animation.god_boss.*` namespace with 31 clips. `GodBossModel.resolve()` uses `{shared geo, shared animation}` when either half of the declared rig is missing from the GeckoLib cache, logging a WARN when it resolves that god's resources. `GodDefinitionValidator` warns on missing assets. `PROTOCOL_VERSION` (`network/ModNetwork.java`, currently `"7"`) carries the two resolved resource locations in `SyncGodRenderDataPacket`. Two tests enforce this: `GeoRigContractTest` (bones, format, 64×128, UV bounds across all rigs) and `AnimationClipsTest` (iterates all rigs).

- **Boss skins**: 64×128 procedural art from `tools/god_skins.py` that does not bake directional shading; edit per-god `SPECS`, run `python tools/gen_dev_art.py`, then `--check`. Accessory bones (crown, horns, wings, cloak, tail) render only when listed in the god JSON's `boss.accessories` array; Nyxara's orb bones always render.

- **Divine Codex content**: chapter and entry JSON under `assets/runic_gods/codex/` only place things; every word is a lang key (`runic_gods.codex.chapter.<id>`, `.desc`; `runic_gods.codex.entry.<id>`, `.<n>`, `.<n>.title`), and every number that data or config can change comes from the server pages, so a balance change never needs a codex edit (the prose names only code constants, such as the 10 s confirmation window; change the prose with the constant). `CodexContentTest`, `LocalizationAuditTest`, `validate_resources.py` (`check_codex`) and the `CodexTests` GameTests guard structure, keys and server pages. To review the rendered book, run `runClient` with `JAVA_TOOL_OPTIONS=-Drunic_gods.codex_snapshots=true`: `client/codex/CodexSnapshots` opens the save named by `runic_gods.codex_snapshots.world` (default `codex_snapshot`; copy any world, such as `run/world`, into `run/saves/`), writes `run/screenshots/codex_*.png` and quits. On Hyprland, set `earlyWindowControl = false` in `run/config/fml.toml` before moving the window, because moving it during Forge's early-window handoff aborts the launch.

- **Visual acceptance harness**: `runClient` with `JAVA_TOOL_OPTIONS=-Drunic_gods.visual_acceptance=<parts>` (`hud,status,codex,items,world,effects,budget,avatars,perf,motion` or `all`) runs `client/VisualAcceptance`: it creates a fresh flat world `run/saves/rg_visual` (delete it between runs), sets state up through the integrated server, writes `run/screenshots/va_*.png`, logs narration text, particle counts, per-frame work and allocation, pose clear times, per-tick limb samples and held-item model transitions (`VA:` lines in `run/logs/latest.log`), saves per-scene flight recordings under `run/visual_acceptance/`, and quits. Never recompile while a client is running: classes it has not loaded yet are replaced and fail with `NoClassDefFoundError`. On Hyprland the window is tiled, so requested window sizes are ignored; smaller GUIs come from GUI scale (GUI 4 on the tiled 1896×1002 window is 474×250, the smallest normal GUI it can show). The harness turns vsync off, because a window on a workspace no monitor shows waits on XWayland's 1 Hz fallback for every vsynced swap (and the client then runs at most 10 ticks a second); its frame figures are the render thread's work per frame, before the swap, and what that work allocated. It keeps the player from dying (resistance, no slimes) and respawns with an error line if they die anyway, since every later capture would otherwise sit behind the death screen.

- **Client state has two lifetimes** (`client/ClientSessionState`): logging out clears everything; a client level unload - which a dimension change also causes - clears only what belongs to the level (tracked avatars, screen effects, VFX, ground markers, the prayer bar). God render data, display names, status and codex pages belong to the connection: the server resends only the player's divinity on a dimension change, so clearing them there left the HUD naming the patron by its id. Binding detection compares with the god `ClientStatus` last heard of, not the client player entity's capability, which a dimension change replaces with an unbound one.

- **Player clips** (`assets/runic_gods/animation/player/*.json`, GeckoLib format read by playerAnimator): write every keyframe as `{"vector": [x, y, z], "easing": "linear"}`. playerAnimator 1.0.2 reads a rotation keyframe given as a bare array as a step (the limb holds, then jumps), though it interpolates position arrays. A looping clip opens in the pose it holds and `PlayerAnimatorBridge` fades it in from nothing; without that flag playerAnimator fades only when replacing a playing animation. `assets/PlayerClipLoopTest` guards both rules.

- **Several client config values at once go through `config/ConfigBatch`**: each `ForgeConfigSpec.ConfigValue.set` saves the whole file and Forge reloads a changed file on its watcher thread, so a burst of sets can lose one (a reload of an earlier write lands between two sets and the next save writes the older value back). `ConfigBatch` writes into the loaded sections, saves once and reads back; every display-settings change, the page reset and the harness go through it.

- **Client data read through `LazyOptional.map` must never return null**: Forge's `map` throws on a null result. An unbound player's god is null, so read the capability with `orElse(null)` and test it, as `PrayerHudOverlay.getPlayerSchoolColor` does.

- **Worship mutation is audited, not just conventional**: `worship/WorshipMutationAuditTest` source-scans every `.java` file under `src/main/java` for `<receiver>.setFavor(`, `.addFavor(`, `.setBlessingState(`, or `.setCurrentTier(` and fails the build if the call site is outside `capability/`, `worship/`, or `client/` (the client package only applies the server's own sync packet to its mirror, so that's a write of already-committed state, not a mutation of it). Route any new favor/state/tier change through `WorshipService`, not the capability setters directly.

- **Tier effects are a replacement snapshot, not a stack**: `EffectParser.effectEntriesForTier()` returns only the entries the player's current `DivineTier` declares, plus any lower-tier entry explicitly marked `"always_on"` in its JSON. Tiers are not layered — a god's authored multipliers at a given tier are the multipliers in effect, not tier1 × tier2 × ... × tierN.

- **Data layer is fail-closed**: `RunicGodsDataManager` holds one `AtomicReference<DataSnapshot>`, swapped only by `commit()`/`setGods()`, so readers never see a half-applied reload. `data/loader/RunicGodsReloadListener` runs `GodDefinitionValidator` before committing; under `strictDataValidation` (default true), any validator `Diagnostic` at `ERROR` severity aborts the whole commit and the previous snapshot stays live.

- **Schema/protocol versions**: `PlayerDivinityData.CURRENT_SCHEMA = 3` (a save with no `SchemaVersion` tag reads as 0; schema < 3 migrates offering history, grandfathers Ascendants and keeps a migration record). `GodWorldState.SCHEMA_VERSION = 5` (arenas keyed by arena id; 0.2 tower records kept under `LegacyTowers`). `network/ModNetwork.PROTOCOL_VERSION = "7"` (7 added `CosmeticParticlesPacket` and `SiteMarkersPacket`). See `docs/COMPATIBILITY.md`.

## Notes
- Datapack-first divine framework for the Runecraft modpack
- Shares mod ID `runic_gods` and package with the Runic Bosses project (same codebase)
- Features: god bindings, blessings, apostasy, boss encounters, transactional BABT integration, Runecraft RPG ecosystem bridges
- Two mixins (`runic_gods.mixins.json`): `mixin/ItemStackDurabilityMixin` (Aurex durability protection) and `mixin/EntityPersistentDataAccessor` (zero-allocation read access via `util/PersistentData`)

## Stabilization additions

See `docs/PACK_AUTHORS.md`, `docs/COMPATIBILITY.md`, and `docs/AVATARS_AND_WEAPONS.md` for Lodestone/Curios, action ownership, persistent weapon cooldowns, and 0.3.0 migration behavior (written at protocol 5 and updated through protocol 7). `runGameTestServer -PwithoutPlayerAnimator` is the optional-animation absence lane.
