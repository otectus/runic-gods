# Runic Gods Technical and Design Audit

## Executive Summary

**Audit snapshot:** `otectus/runic-gods`, default branch `main`, inspected at repository tree commit `23ed3ce307d625ffa72959b0c30eba3862422c41`. The repository identifies the target as **Minecraft Java Edition 1.20.1 on Forge**, with Java 17, GeckoLib 4, and optional integrations including BrassAmber Battletowers, Iron’s Spells ’n Spellbooks, Simply Swords, Jade, Curios, and JEI. The current design centers on eight deities—Aurex, Chronyx, Khelr, Meridian, Mortyss, Nyxara, Umbriel, and Viren—and replaces BrassAmber Battletowers golems with deity bosses. fileciteturn3file0L1-L7

The project has a **promising architecture but is not release-hardened**. Its strongest engineering choices are a data-driven `GodDefinition` layer, separated AI `Goal` classes, explicit client-bound network packet directions, GeckoLib animation integration, persistent boss/world state, and some unit testing. The main weakness is that the 1.0-era pantheon rewrite was incomplete: multiple runtime paths still refer to the removed Deus/Velox/Venatas-era design. That creates several concrete gameplay defects rather than merely stale comments. The changelog confirms that the previous nine-god pantheon was replaced by the current eight-god Runecraft pantheon, while code searches still find Velox-specific ranged logic and legacy weapon assumptions. fileciteturn51file0L1-L10 fileciteturn51file3L39-L53

The most serious findings are:

| Priority | Finding | Consequence |
|---|---|---|
| **Critical** | Boss statistics are re-applied after NBT load and `applyGodStats()` explicitly sets health to maximum | A damaged boss can heal to full after unload/reload or server restart; phase state can then become internally inconsistent |
| **High** | BrassAmber golem event is canceled before successful replacement is guaranteed | Towers can end up with **neither the original golem nor a Runic Gods boss**, especially once a chosen god is already globally assigned |
| **High** | Viren uses `lifewood_bow`, but ranged-goal selection still searches for legacy `bow_of_agility`/Velox identifiers | The current bow-wielding boss falls back to melee-oriented AI instead of its intended ranged encounter |
| **High** | Aurex JSON requests `warhammer_of_creation`, but the registered current item is `worldshaper_hammer` | Aurex equips the golden-sword fallback and cannot drop the intended configured weapon |
| **High** | Vanilla spell fallback handles old domains such as `holy`, `fire`, `ice`, `lightning`, `blood`, etc., not the current `creation`, `time`, `war`, `order`, `death`, `arcana`, `chaos`, `life` domains | Without Iron’s Spells—or if its reflective integration fails—the eight current gods lose most of their intended magical differentiation |
| **High** | Per-god entity loot-table resources exist but the shared `god_boss` entity does not dispatch to them; death instead calls a separate programmatic loot routine | The data-authored per-god loot architecture appears effectively bypassed |
| **Medium** | Many exposed boss/favor configuration options have no consumers outside `RunicGodsConfig` | Modpack authors can change documented settings with no gameplay effect |
| **Medium** | Custom datapack gods are excluded from `BiomeGodMapper.ALL_GODS` | The purported data-driven extension model stops at spawning; custom gods do not enter the BABT wildcard pool |
| **Medium** | Dependency metadata is too permissive | A 1.20.1 binary can be offered to later Minecraft versions and effectively arbitrary GeckoLib versions instead of failing fast with a useful loader message |
| **Medium** | Core textures are placeholder clones | The eight bosses, glow maps, locators, and many signature weapons do not visually communicate deity identity |
| **Low–Medium** | Prayer progress is sent to clients every server tick | Avoidable packet traffic at scale |
| **Low** | Only `en_us.json` is present and sound subtitle keys are not localized | Poor accessibility/localization completeness |

These are primarily **source-proven defects**, not speculative style complaints. For example, Viren explicitly declares `runic_gods:lifewood_bow`, while `GodBossEntity.initCombatGoals()` checks only legacy strings `bow_of_agility` and `crossbow_of_the_wild`; the latter even retains comments naming removed gods Velox and Venatas. fileciteturn44file0L1-L7 fileciteturn43file0L1-L7

There is also a notable release-engineering problem. The source build configuration contains a Linux-specific `org.gradle.java.home=/usr/lib/jvm/java-17-openjdk`, making source builds unnecessarily dependent on one filesystem layout. That should be removed so the Gradle JVM comes from `JAVA_HOME`, IDE/Gradle toolchains, or CI setup. Separately, Forge currently lists **47.4.23 as the latest Minecraft 1.20.1 Forge release and 47.4.10 as recommended**, while Runic Gods describes itself as compatible with Forge 47.2.0+. A release matrix should therefore explicitly test both its minimum and the current recommended/latest branches rather than merely compiling against one configuration. citeturn2search4

The dependency metadata also deserves immediate tightening. Forge’s official 1.20.x documentation states that `mods.toml` dependency `versionRange` values are used to determine acceptable dependency versions and illustrates pinning Minecraft compatibility with bounded ranges. Runic Gods’ broad Minecraft range beginning at 1.20.1 is inappropriate for a mod whose code and mappings target 1.20.1, and the GeckoLib dependency should express the actual GeckoLib 4 minimum. GeckoLib’s own documentation classifies Minecraft 1.19.3+ as GeckoLib 4 territory. citeturn2search0turn2search5

From a design perspective, the principal issue is **insufficient encounter identity**. The code possesses useful generic mechanics—spellcasting, melee combos, shields, leaps, strafing, repositioning, enrage, leash logic—but nearly every deity runs through the same shared `GodBossEntity` goal stack. This can produce eight stat/spell variants of one boss instead of eight recognizable fights. `SpellcastingGoal`, for example, uniformly gives all gods the same 15-tick casting wind-up and uses a weighted spell pool, then uniformly shortens cooldown by 40% when enraged. fileciteturn42file0L1-L7

The best reference projects point in the opposite direction. Mowzie Studios explicitly describes Mowzie’s Mobs in terms of **unique AI, atmosphere, and fluid animation**; Meet Your Fight gives bosses distinct patterns, explicit crafted summon items, advancements, and themed rewards; Cataclysm couples large encounters to purpose-built structures and powerful signature gear; Formidulus scopes itself around one carefully tuned Souls-like boss, a dedicated structure, soundtrack, special-ability loot, and difficulty-dependent behavior. citeturn3search8turn3search0turn3search5turn4search20

**Overall assessment:** technically **alpha/beta-quality despite its 1.x labeling**. The core framework is worth preserving, but the next release should be a correctness and identity pass rather than another feature expansion. The highest-value sequence is: persistence correctness → BABT transactional spawning → weapon/ranged/spell cleanup → real loot dispatch → dependency/build hardening → per-god AI differentiation → asset replacement → automated compatibility testing.

No runtime screenshots are included. I could perform a detailed static/source audit and inspect project CI/configuration, but not complete a trustworthy end-to-end Minecraft client/server reproduction in the available execution environment. I therefore do not fabricate visual evidence; reproduction procedures below are written so they can be automated as Forge GameTests or executed manually in a clean 1.20.1 instance.

## Scope, Architecture, and Code Quality

### Architectural model

At a high level, Runic Gods is attempting a good separation between **content data**, **world integration**, **runtime boss behavior**, and **presentation**:

```mermaid
flowchart TD
    A["Datapack god JSON<br/>GodDefinition"] --> B["RunicGodsDataManager"]
    B --> C["BiomeGodMapper"]
    B --> D["GodBossEntity"]
    B --> E["GodRenderData"]

    F["BrassAmber Battletowers<br/>EntityJoinLevelEvent"] --> C
    C --> G["GodBossSpawner"]
    G --> H["BossSpawnAnimationHandler"]
    H --> D

    D --> I["Boss AI Goals"]
    I --> I1["Melee / combo"]
    I --> I2["Spellcasting"]
    I --> I3["Leap / shield"]
    I --> I4["Strafe / reposition"]
    I --> I5["Arena leash"]

    I2 --> J{"Iron's Spells available?"}
    J -->|yes| K["IronsSpellsCompat"]
    J -->|no / failed| L["Vanilla fallback"]

    D --> M["GodWorldState"]
    D --> N["Programmatic death loot"]

    E --> O["S2C render-data sync"]
    O --> P["GeckoLib renderer / particles"]
```

This decomposition is materially better than putting every feature into one entity class. The dedicated `SpellcastingGoal` handles eligibility, per-spell range filtering, weighted choice, a casting commitment window, VFX, cooldown assignment, and post-cast repositioning; `GodBossEntity` separately orchestrates the overall priority stack. fileciteturn42file0L1-L7 fileciteturn43file0L1-L7

The network surface is also relatively disciplined. `ModNetwork` registers its current packets explicitly as `PLAY_TO_CLIENT`: divinity synchronization, prayer progress, boss visual effects, divine VFX, player animation, and god-render-data synchronization. There are no registered client-to-server gameplay-action packets in that channel, substantially reducing the obvious packet-forgery attack surface. fileciteturn47file0L1-L7

Administrative commands are protected at the root by Brigadier's `source.hasPermission(2)`, so ordinary players cannot invoke the debugging/administrative tree merely by sending command text. fileciteturn48file1L12-L22

### Where the architecture has drifted

The central problem is **two partially coexisting architectures**:

1. the current eight-deity data-driven Runic Gods model; and
2. legacy code written around Deus, Velox, Venatas, old divine schools, and old weapon identifiers.

The repository changelog explicitly states that the older nine-god pantheon—Deus, Velox, Celia, Bella, Bricoleur, Ingenium, Venatas, Magnus, Glacia—was removed and replaced with eight mechanically distinct Runecraft deities. Yet current source still contains a Velox-specific `BossBowAttackGoal`, Velox comments in `DivineBowItem`, and hard-coded ranged detection for `bow_of_agility`; the current Viren data uses `lifewood_bow`. fileciteturn51file0L1-L10 fileciteturn51file3L39-L53 fileciteturn51file4L55-L64 fileciteturn44file0L1-L7

The same drift appears in magic. `DomainColors` knows current domains such as creation, arcana, war, and life, but `ModIntegrationLayer.applyVanillaFallback()` switches on the older spell-school names `holy`, `fire`, `ice`, `lightning`, `blood`, `nature`, `ender`, `eldritch`, and `evocation`. Any current deity whose `divine_domain` is `creation`, `time`, `war`, `order`, `death`, `arcana`, `chaos`, or `life` therefore reaches `applyDefault()` rather than its own thematic behavior. fileciteturn52file0L1-L20 fileciteturn54file0L1-L7

This is an important code-quality lesson for the project: **god identity should not be encoded as scattered strings in Java**. Boss role, attack archetype, fallback spell behavior, loot profile, and spawn eligibility should all be either data fields or registered strategy identifiers.

### Data-driven design is only partially data-driven

`GodDefinition` JSON successfully controls substantial content. Viren's data, for example, specifies favor progression, prayer timings, blessings, rivalry effects, apostasy trials, boss stats, weapon, boss-bar style, texture, ten spell entries, cooldown, leash, respawn delay, and enrage multipliers. fileciteturn44file0L1-L7

But several Java systems bypass or duplicate that data:

- `BiomeGodMapper` hardcodes the built-in gods rather than deriving available spawn candidates from the loaded god registry.
- Ranged AI selection derives behavior from substrings in weapon IDs.
- Vanilla magic behavior derives behavior from a hard-coded domain switch.
- Config duplicates boss values already present in deity JSON.
- Loot is split between apparently unused data loot tables and Java-side random drops.
- `getTitledName()` uses literal `"God"`, `"Goddess"`, and `"Divine"` strings rather than localization keys. fileciteturn43file0L1-L7

A stronger schema would make those decisions explicit:

```json
{
  "boss": {
    "combat_archetype": "runic_gods:ranged_bow",
    "fallback_spell_profile": "runic_gods:life",
    "loot_table": "runic_gods:entities/god_boss_viren",
    "spawn_tags": ["forest", "lush", "life"]
  }
}
```

Java would then resolve those identifiers through registries rather than infer them from weapon-name substrings.

### Test quality

The repository does contain focused tests for pieces such as scar data, biome mapping, god definitions, JSON utilities, offering history, prayer sessions, and tower assignment. That is a useful baseline. The critical deficit is that the high-risk boundaries are not integration-tested: boss NBT persistence, BABT event cancellation/replacement, entity spawning, per-god combat archetypes, loot dispatch, network synchronization, data reload, and optional-mod absence/presence. The architecture is exactly the sort that would benefit from Forge GameTests and automated dedicated-server smoke tests.

The most valuable new test is not another POJO/unit test. It is this:

```text
spawn boss -> damage to 51% -> save/unload -> reload -> assert HP remains 51%
```

That single test would have caught the highest-impact persistence bug described below.

## Prioritized Reproducible Defects and Patch Notes

### Defect register

Severity here reflects player impact and likelihood, not code-change size. “Source-proven” means the problematic path follows directly from the inspected code; the reproduction procedure remains valuable for regression testing even where I could not launch the game locally.

| Priority | Defect | Reproduction | Severity | Recommended fix |
|---|---|---|---|---|
| **P0** | Boss is healed when stats are re-applied after load | Spawn a boss; reduce HP substantially; unload/reload its chunk or restart server; inspect HP | **Critical** | Separate one-time spawn initialization from attribute reconstruction after NBT load; never blindly `setHealth(max)` during reload |
| **P1** | Enraged persistence becomes inconsistent after reload | Push boss below enrage threshold; save/reload | **High** | Persist/rebuild transient enrage modifiers and recompute phase after attributes/health restore |
| **P1** | BABT golem canceled before replacement is guaranteed | Have selected god already assigned; make BABT golem enter world; mapper selects same god | **High** | `trySpawn` must return a result; cancel the original event **only after successful replacement** |
| **P1** | Viren does not qualify for ranged-bow AI | Spawn Viren; inspect goal behavior/range; compare `lifewood_bow` to ranged-ID checks | **High** | Introduce `combat_archetype`; at minimum recognize `lifewood_bow` |
| **P1** | Aurex configured weapon does not exist | Spawn Aurex; inspect held item; kill repeatedly | **High** | Change JSON/README from `warhammer_of_creation` to registered `worldshaper_hammer`, or restore the intended registered ID |
| **P1** | Current pantheon has no domain-specific vanilla spell fallback | Run without Iron's Spells; fight each god; compare casts | **High** | Implement all eight current domain profiles; preferably make fallback attacks data/strategy driven |
| **P1** | Per-god loot tables appear unreachable from shared entity | Kill each god with only Runic Gods installed; compare drops to `god_boss_<god>.json` resources | **High** | Explicitly dispatch `getDefaultLootTable()`/custom death loot by `godId` |
| **P2** | BABT custom gods cannot join wildcard spawning | Add valid ninth god via datapack; set wildcard chance to 100%; sample towers | **Medium** | Build wildcard candidate list dynamically from `RunicGodsDataManager` |
| **P2** | Several user-facing config values are no-ops | Change base health/leash/enrage/favor-threshold config dramatically; restart; compare | **Medium** | Remove duplicate config or make it an explicit override layer |
| **P2** | Minecraft/GeckoLib metadata admits unsupported combinations | Install JAR with later Minecraft or old GeckoLib | **Medium** | Bound Minecraft to 1.20.1 and GeckoLib to known-compatible 4.x versions |
| **P2** | Source build assumes Linux JDK filesystem path | Clone on Windows/macOS and run wrapper with Java 17 configured normally | **Medium** | Delete hard-coded `org.gradle.java.home`; rely on toolchains/`JAVA_HOME` |
| **P3** | Subtitle localization entries are absent | Enable subtitles and trigger Runic Gods sounds | **Low** | Add every `subtitles.runic_gods.*` entry to `en_us.json` |
| **P3** | Boss/item presentation uses cloned placeholder textures | Compare the eight boss skins and signature item icons | **Medium design quality** | Replace with deity-specific palettes, silhouettes, emissives, and icons |

### Boss reload heals the encounter

`readAdditionalSaveData()` restores `GodId`, phase, spell cooldown, and emergence state, then deliberately sets `statsApplied = false`. On the next server AI tick, `customServerAiStep()` calls `applyGodStats()`. That method recalculates maximum health and then executes:

```java
healthAttr.setBaseValue(scaledHealth);
this.setHealth((float) scaledHealth);
```

This means stat reconstruction is also an unconditional **heal-to-full operation**. fileciteturn43file0L1-L7 fileciteturn45file0L1-L2

This should be treated as a release blocker because persistence is normal gameplay, not an obscure edge case. Chunk unloads and server restarts must not reset an encounter.

A minimal repair is:

```java
public void applyGodStats(boolean initializeHealth) {
    GodDefinition god = getGodDefinition();
    if (god == null) return;

    GodDefinition.BossDefinition def = god.boss();
    double difficultyMul = RunicGodsConfig.COMMON.bossDifficultyMultiplier.get();

    AttributeInstance health = getAttribute(Attributes.MAX_HEALTH);
    if (health != null) {
        health.setBaseValue(def.maxHealth() * difficultyMul);

        if (initializeHealth) {
            setHealth(getMaxHealth());
        } else if (getHealth() > getMaxHealth()) {
            setHealth(getMaxHealth());
        }
    }

    // remaining attributes...
}
```

A cleaner version makes first spawn explicit:

```java
private boolean needsInitialHealth = true;

public void initializeForGod(String godId) {
    setGodId(godId);
    applyGodStats(true);
    needsInitialHealth = false;
}

@Override
public void readAdditionalSaveData(CompoundTag tag) {
    super.readAdditionalSaveData(tag);
    setGodId(tag.getString("GodId"));
    // Restore state...
    statsApplied = false;
    needsInitialHealth = false;
}
```

The enrage system needs a companion fix. Its damage/speed boosts are **transient attribute modifiers** applied by `applyEnrageBuffs()`. After load, the code restores the `ENRAGED` enum/synced state but does not necessarily reconstruct those transient modifiers. Combined with the heal-to-full bug, the entity can conceptually be “enraged,” display enraged behavior/VFX and receive its shortened spell cooldown while having full HP and lacking the intended damage/speed modifiers. fileciteturn45file0L1-L2

The regression suite should test all phase boundaries across save/load.

### BABT replacement is not transactional

The integration currently behaves conceptually like this:

```mermaid
flowchart TD
    A["BABT golem joins level"] --> B["Map tower/biome to god"]
    B --> C["Cancel BABT golem"]
    C --> D{"Can Runic Gods spawn selected god?"}
    D -->|yes| E["Spawn boss"]
    D -->|no: already assigned / invalid data| F["Nothing remains"]
```

The cancellation must move after successful validation:

```mermaid
flowchart TD
    A["BABT golem joins level"] --> B["Resolve eligible god"]
    B --> C{"Eligible replacement?"}
    C -->|no| D["Leave BABT golem intact"]
    C -->|yes| E["Attempt replacement"]
    E --> F{"Entity/state commit succeeded?"}
    F -->|yes| G["Cancel BABT golem"]
    F -->|no| D
```

The reason this matters especially here is `GodWorldState`: assignment is globally tracked per god, and the spawner refuses an already-assigned god. fileciteturn29file0L1-L7

Recommended API:

```java
public enum BossSpawnResult {
    SPAWNED,
    GOD_ALREADY_ASSIGNED,
    UNKNOWN_GOD,
    ENTITY_ADD_FAILED
}

BossSpawnResult result =
    GodBossSpawner.trySpawnForGod(level, pos, godId, towerType);

if (result == BossSpawnResult.SPAWNED) {
    event.setCanceled(true);
}
```

An even better fix performs **eligibility filtering before random selection**. A tower should choose from the unassigned gods legal for its biome/tower type, rather than choose first and discover afterward that the result cannot spawn.

Also check the return value from `level.addFreshEntity(boss)` before marking that boss as spawned in persistent world state. Persistent state should be the result of a successful world mutation, not an assumption that the mutation succeeded.

### Legacy ranged-AI detection breaks Viren

Viren’s current boss record specifies:

```json
"weapon_id": "runic_gods:lifewood_bow",
"fallback_weapon_id": "minecraft:bow"
```

and otherwise describes a ranged/nature spell kit. fileciteturn44file0L1-L7

But `GodBossEntity.initCombatGoals()` recognizes:

```java
if (weaponId.contains("bow_of_agility")) {
    // Velox
    ...
} else if (weaponId.contains("crossbow_of_the_wild")) {
    // Venatas
    ...
}
```

Those are removed-pantheon identifiers. fileciteturn43file0L1-L7

Do **not** simply add a third substring and leave the architecture this way. Weapon names are content IDs, not behavior types.

Preferred schema:

```json
"combat_style": "runic_gods:ranged_bow"
```

Then:

```java
switch (bossDef.combatStyle()) {
    case "runic_gods:ranged_bow" -> registerBowGoals();
    case "runic_gods:ranged_crossbow" -> registerCrossbowGoals();
    case "runic_gods:caster" -> registerCasterGoals();
    default -> registerMeleeGoals();
}
```

That also gives custom datapack gods a documented way to select AI without naming their weapon after a built-in item.

### Aurex has a broken weapon reference

Aurex declares `runic_gods:warhammer_of_creation` with `minecraft:golden_sword` as its fallback. fileciteturn35file0L1-L7

The current item registry instead registers the creation weapon as `worldshaper_hammer`. fileciteturn36file0L1-L7

`ModIntegrationLayer.getWeaponForGod()` resolves the primary registry ID and then uses the fallback when that resolution fails. Consequently, the current data path makes Aurex hold a golden sword rather than its signature weapon. fileciteturn37file0L1-L7

This is a particularly cheap and high-impact fix:

```diff
- "weapon_id": "runic_gods:warhammer_of_creation",
+ "weapon_id": "runic_gods:worldshaper_hammer",
```

The README’s weapon reference should change in the same commit so documentation does not reintroduce the bad identifier. fileciteturn3file0L1-L7

Add a startup validation pass for every god definition:

```text
ERROR runic_gods:aurex:
boss.weapon_id references missing item runic_gods:warhammer_of_creation
```

Invalid content references should fail loudly during data reload, not silently degrade to a generic golden sword.

### Current deity domains collapse to the generic fallback

The current fallback implementation claims to provide effects “themed by divine domain,” but its switch contains only old spell-school names:

```java
switch (divineDomain.toLowerCase()) {
    case "holy"       -> applyHoly(...);
    case "fire"       -> applyFire(...);
    case "ice"        -> applyIce(...);
    case "lightning"  -> applyLightning(...);
    case "blood"      -> applyBlood(...);
    case "nature"     -> applyNature(...);
    case "ender"      -> applyEnder(...);
    case "eldritch"   -> applyEldritch(...);
    case "evocation"  -> applyEvocation(...);
    default           -> applyDefault(...);
}
```

fileciteturn54file0L1-L7

Aurex uses `creation`, and Viren uses `life`; the current pantheon uses analogous new domain names throughout. fileciteturn35file0L1-L7 fileciteturn44file0L1-L7

That means **Iron’s Spells is effectively doing more than adding enhanced integration: its absence changes boss identity**. The optional dependency path needs to be a first-class, tested gameplay mode.

Near-term mapping could be:

| Current domain | Suggested vanilla fallback identity |
|---|---|
| Creation | construct/earth shockwave, temporary defensive blocks only if grief-safe, knock-up |
| Time | Slowness, short position rewind or projectile slowdown |
| War | physical burst, Strength, knockback shockwave |
| Order | suppression zone, Weakness, projectile denial |
| Death | Wither/drain with strong telegraph |
| Arcana | magic bolts, displacement, enchant particles |
| Chaos | deliberately variable but bounded spell set |
| Life | roots/slowness, regeneration/self-heal, summoned natural allies |

Long term, move these from one giant Java switch to registered `BossAbility` strategies referenced by data.

### Loot should have one authoritative path

The repository contains per-god entity loot-table resources such as `god_boss_aurex.json` through the equivalent files for the eight deities, while `GodBossEntity.die()` explicitly invokes `ModIntegrationLayer.dropBossLoot()`. Code search did not identify a shared-entity `getDefaultLootTable()` dispatch to those deity-specific resources. fileciteturn2file0L1-L7 fileciteturn38file0L1-L7

The current programmatic routine handles selected drops such as the configured divine weapon, optional integration loot, and fragments rather than making the per-god JSON table authoritative. fileciteturn37file0L1-L7

Because there is one entity type, `runic_gods:god_boss`, eight differently named instance-specific loot files will not select themselves automatically. The entity should dispatch by its deity ID.

Conceptually:

```java
@Override
protected ResourceLocation getDefaultLootTable() {
    ResourceLocation god = ResourceLocation.tryParse(getGodId());
    if (god == null) {
        return new ResourceLocation(MODID, "entities/god_boss");
    }

    return new ResourceLocation(
        MODID,
        "entities/god_boss_" + god.getPath()
    );
}
```

The exact 1.20.1 mapped override signature should be confirmed against the Forge/Mojang mappings used by the project before applying this verbatim, but the architectural requirement is clear: **one source of truth for loot**.

Optional-mod additions can then be handled through Forge global-loot mechanisms, conditional loot entries, or a small post-table augmentation layer rather than replacing the core loot system.

### Configuration is misleading

`RunicGodsConfig` exposes options including boss base health, armor, attack damage, movement speed, leash radius, enrage threshold/multipliers, spell cooldown, and favor thresholds. Searches for several representative fields—`bossBaseHealth`, `bossLeashRadius`, `bossEnrageHealthPercent`, and `thresholdInitiate`—only found their definitions in the config class rather than runtime consumers. fileciteturn30file0L1-L7 fileciteturn31file0L1-L7 fileciteturn32file0L1-L7 fileciteturn33file0L1-L7 fileciteturn34file0L1-L7

Meanwhile `applyGodStats()` directly consumes each deity's JSON boss stats, with only the global difficulty multiplier layered over selected values. fileciteturn43file0L1-L7

Choose one rule and document it. For this mod, the cleanest rule is:

> **God JSON/datapacks define per-god numbers; TOML defines only global policy/multipliers and feature toggles.**

Delete the redundant no-op TOML values rather than maintaining two simultaneous balance sources.

### Build and dependency metadata

The source build should not pin Gradle to `/usr/lib/jvm/java-17-openjdk`. That path is not portable to Windows, macOS, many Linux distributions, or necessarily GitHub-hosted environments. Keep Java 17 as the requirement, but let the build resolve it through a toolchain:

```groovy
java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(17)
    }
}
```

Forge's 1.20.x documentation explicitly supports expressing a Java feature/version requirement in mod metadata as well. citeturn2search0

For `mods.toml`, prefer a fail-fast compatibility policy similar to:

```toml
[[dependencies.runic_gods]]
modId="minecraft"
mandatory=true
versionRange="[1.20.1,1.20.2)"
ordering="NONE"
side="BOTH"

[[dependencies.runic_gods]]
modId="forge"
mandatory=true
versionRange="[47.2.0,48)"
ordering="NONE"
side="BOTH"

[[dependencies.runic_gods]]
modId="geckolib"
mandatory=true
versionRange="[4.8.3,5)"
ordering="AFTER"
side="BOTH"
```

Exact GeckoLib upper bounds should follow the particular API assumptions in this source, but `[0,)` is not meaningful compatibility validation for a codebase written against GeckoLib 4. GeckoLib documents GeckoLib 4 as its line for Minecraft 1.19.3 and above and describes substantial differences from GeckoLib 3. citeturn2search5turn2search12

## Gameplay, Balance, Assets, Localization, and UX

### Boss identity needs to move above the stat layer

The generic boss framework has enough components to build good encounters:

- melee combos,
- leap attack,
- shield/push,
- weighted ranged spellcasting,
- tactical repositioning,
- strafing/dodging,
- hard and soft arena-return behavior,
- an enrage state,
- boss-bar/VFX feedback. fileciteturn43file0L1-L7

The problem is **composition**. Every deity enters essentially the same priority stack, while data mainly changes stats, weapon, spell pool, and enrage numbers. This creates mechanical breadth without sufficiently strong encounter grammar.

Each deity should have **two or three exclusive rules that alter player decision-making**, not merely a differently colored damaging spell.

Recommended encounter identities:

| God | Core encounter rule | Phase change | Counterplay |
|---|---|---|---|
| **Aurex / Creation** | Builds temporary runic terrain or constructs that reshape safe lanes | Constructs combine into larger hazards | Destroy anchors / exploit newly created cover |
| **Chronyx / Time** | Leaves temporal echoes and delayed repeats of prior attacks | Attack timings desynchronize at low HP | Read ground telegraphs rather than animation alone |
| **Khelr / War** | Escalating melee pressure and punishable combo finishers | Longer/high-risk chains | Perfect spacing; punish recovery windows |
| **Meridian / Order** | Divides arena into legal/illegal zones and suppresses repeated tactics | More sectors become constrained | Rotate position and vary offense |
| **Mortyss / Death** | Applies recoverable attrition marks rather than unavoidable burst | Converts accumulated marks into summons/drain | Cleanse/break marked objects before threshold |
| **Nyxara / Arcana** | Spell-combination boss with recognizable schools/sequences | Combines two telegraphs at once | Identify cast language and respond correctly |
| **Umbriel / Chaos** | Randomized **sequence ordering**, not randomized damage | Sequence pool broadens | Learn component attacks; randomness changes order only |
| **Viren / Life** | Roots/terrain growth plus self-heal objects | Arena becomes overgrown | Prioritize healing blooms and maintain ranged mobility |

The key distinction for Umbriel is important: **randomness should vary pattern order, not fairness**. Every individual attack still needs stable startup, hitbox, damage, and counterplay.

### Telegraphing and AI state

`SpellcastingGoal` commits to a spell after a 15-tick, 0.75-second wind-up and finishes the cast even if its target subsequently leaves range, provided the target is still alive. That is defensible as anti-cheese, but it makes line-of-sight and range matter only at cast acquisition. fileciteturn42file0L1-L7

A better ruleset distinguishes spells:

```json
{
  "spell_id": "...",
  "telegraph_ticks": 24,
  "requires_los_at_release": true,
  "tracking": "locked_position",
  "interruptible": false,
  "recovery_ticks": 16
}
```

This produces learnable attack grammar:

**tell → commitment → impact → recovery.**

The project would benefit from an explicit high-level state machine over the lower-level Minecraft goals:

```mermaid
stateDiagram-v2
    [*] --> Dormant
    Dormant --> Engage: target acquired

    Engage --> AttackSelect
    AttackSelect --> Telegraph
    Telegraph --> Execute
    Execute --> Recovery
    Recovery --> Reposition
    Reposition --> AttackSelect

    AttackSelect --> Defensive: pressure / trigger
    Defensive --> Recovery

    Engage --> PhaseTransition: HP threshold
    AttackSelect --> PhaseTransition: HP threshold
    Recovery --> PhaseTransition: HP threshold

    PhaseTransition --> Enraged
    Enraged --> AttackSelect

    Engage --> LeashReturn: outside arena
    Enraged --> LeashReturn: outside arena
    LeashReturn --> AttackSelect

    Engage --> Defeated: HP <= 0
    Enraged --> Defeated: HP <= 0
    Defeated --> [*]
```

That structure also avoids goal-priority pathologies where leap, shield, casting, reposition, melee, and strafe become a black box of mutually preempting `canUse()` decisions.

Two established game-AI references are useful here: Damian Isla’s *Handling Complexity in the Halo 2 AI* (GDC 2005) for separating high-level behavioral arbitration from lower-level actions, and Craig Reynolds’ *Steering Behaviors for Autonomous Characters* (GDC 1999) for movement/repositioning concepts. Runic Gods does not need a wholesale AI framework replacement; it needs explicit encounter state layered over its existing goals.

### Balance

Aurex is configured at 350 maximum HP, 12 armor, 12 attack damage, 0.26 movement speed, 0.7 knockback resistance, a 60-tick spell cooldown, 32-block leash, 25% enrage threshold, 1.5× enraged damage, and 1.2× enraged speed. Viren is 300 HP, 8 armor, 10 attack, 0.28 speed, 0.5 knockback resistance, 65-tick spell cooldown, the same 32-block leash, and a 1.4×/1.2× final phase. Both use 72,000-tick respawn delays. fileciteturn35file0L1-L7 fileciteturn44file0L1-L7

Raw HP should not be the primary difficulty lever. The code already shows the danger: enraged bosses cast at only 60% of their regular cooldown and receive damage/speed multipliers. fileciteturn42file0L1-L7 The interaction of faster spells + faster movement + increased damage can create a sudden difficulty cliff rather than a readable final phase.

A better final phase changes **one axis of pressure plus one new mechanic**. For example:

- +20% action frequency, not simultaneously +damage +speed +40% cast rate;
- one new combo finisher;
- one changed arena rule;
- stronger visual/audio cadence.

For multiplayer, add explicit encounter scaling rather than relying only on a global difficulty multiplier. A bounded model such as:

\[
H_n = H_1\left(1 + 0.55(n-1)^{0.75}\right)
\]

would make additional players matter without multiplying health linearly. Damage should scale much less aggressively than health, because more players already increase the boss's target-switching complexity. The exact coefficients should come from measured time-to-kill data, not be adopted blindly.

Useful telemetry for balancing:

```text
boss id
player count at engage
effective player gear tier
fight duration
damage received per player
boss casts by ability
player deaths
boss healing
leash resets
kill / wipe / disengage
```

No personal identifiers are required; local debug CSV/log output is enough for testing.

### Loot and progression

A signature-boss mod should avoid making its core identity reward a low-probability slot-machine result. Runic Gods currently has a Java-side chance-based divine weapon path, and the Aurex identifier error can make its intended weapon unreachable through that mechanism. fileciteturn37file0L1-L7

Recommended structure:

**First kill:** guaranteed deity token/core + progression advancement + one meaningful themed reward.

**Repeat kills:** fragments, crafting materials, cosmetic variants, enchantment/rune resources, and a controlled chance of alternative signature items.

**Bad-luck protection:** if a rare weapon is not guaranteed, accumulate a hidden or visible pity counter so a player cannot experience ten identical hour-scale respawn cycles with no progression.

The 72,000-tick respawn delay is particularly important here. A long retry timer and low signature-drop probability multiply into poor UX. Long boss recovery makes sense when it protects world-state fantasy; it does not pair well with repetitive RNG farming.

Meet Your Fight provides a particularly useful counter-model: bosses are called through crafted summoning items, and each boss is tied to unique goodies and advancements. That gives players explicit agency over when to retry rather than tying the entire loop to natural rediscovery. citeturn3search0turn3search7

Runic Gods could preserve tower discovery while allowing repeats:

```text
First encounter:
BABT tower discovery -> deity manifests -> defeat -> unlock runic sigil recipe

Repeat encounter:
craft deity sigil -> return to assigned tower/monument -> summon rematch
```

That keeps the world-integrated first encounter but removes farming frustration.

### Assets

The resource tree shows unusually high SHA reuse among supposedly deity-specific resources. The eight normal boss skins plus the default boss skin share identical file hashes; the corresponding glowing textures likewise share a common hash. Multiple locator and divine-weapon item textures also share identical hashes. fileciteturn2file0L1-L7

That is strong evidence that these are placeholders, not merely visually similar art.

This matters mechanically. Players need to identify a boss from silhouette/color/motion before reading its nameplate. The asset plan should therefore prioritize:

1. **silhouette** — horns, weapon, cloak, crown, wings, runes;
2. **motion language** — Chronyx should not idle/cast exactly like Khelr;
3. **palette/emissive shape** — useful but secondary to silhouette;
4. **spell glyph** — each deity gets a persistent graphical motif;
5. **sound motif** — recognizable wind-up and phase transition.

A single reusable GeckoLib rig is not inherently a problem. GeckoLib explicitly supports complex keyframed animation, concurrent animation, easings, and resource-driven animation features. citeturn2search1turn2search2 The problem is using one rig **and** one visual skin vocabulary **and** largely one AI vocabulary.

Distinct animation clips on one skeleton are a cost-effective first step before commissioning eight completely separate models.

### Sound and localization

The sound implementation does **not** appear broken simply because custom `.ogg` files are absent: `sounds.json` intentionally references Minecraft sound resources. The actual functional localization issue is that its Runic Gods subtitle keys are not represented in the sole `en_us.json` language file.

Add keys such as:

```json
{
  "subtitles.runic_gods.boss.cast": "A god invokes runic power",
  "subtitles.runic_gods.boss.enrage": "A god becomes enraged",
  "subtitles.runic_gods.monument.activate": "Runes resonate"
}
```

Then avoid English literals in entity naming. `GodBossEntity.getTitledName()` currently constructs `"God " + displayName`, `"Goddess " + displayName`, or `"Divine " + displayName` and returns a literal component. fileciteturn43file0L1-L7

Use:

```java
return Component.translatable(
    "entity.runic_gods.god_boss.title." + genderKey,
    Component.translatable(god.localization().nameKey())
);
```

The repository currently provides only `en_us.json`. For a mod built around text-heavy religion, blessings, curses, prayer, and boss identity, localization should be treated as a content feature rather than post-release polish. Twilight Forest's official repository, for comparison, explicitly directs translation contributions through Crowdin as well as pull requests, a useful model for a larger localized mod. citeturn4search13

## Compatibility, Performance, Security, and Testing

### Compatibility matrix

The README's intended baseline is Minecraft 1.20.1, Forge 47.2.0+, Java 17, and GeckoLib 4.8.3+. fileciteturn3file0L1-L7 As of the audit date, Forge's official download service lists Forge **47.4.10 as recommended** and **47.4.23 as latest** for Minecraft 1.20.1. citeturn2search4

| Environment | Expected status | Audit judgment | Required test |
|---|---|---|---|
| MC 1.20.1 + Forge 47.2.x | Intended minimum family | **Supported target, unverified runtime here** | Full client + dedicated server |
| MC 1.20.1 + Forge 47.4.10 | Current recommended Forge | **Must support before release** | CI/GameTest mandatory |
| MC 1.20.1 + Forge 47.4.23 | Current latest Forge | **Should support or document exception** | Smoke test + boss encounter |
| MC 1.20.2+ Forge | Metadata may currently admit it | **Treat unsupported** | Tighten metadata so loader rejects |
| NeoForge 1.20.1 | No dedicated port/API promise | **Unsupported unless separately validated** | Separate build/port if desired |
| Fabric / Quilt | Forge codebase | **Unsupported** | None unless a platform abstraction is added |
| Windows 10/11 runtime | Java/Forge target is viable | **Expected** | Client + dedicated server |
| Windows source build | Hard-coded Linux JDK path | **At risk / likely broken as configured** | `gradlew.bat build` |
| Linux x86-64 | Primary apparent development target | **Expected** | Build + server |
| macOS Intel | Java 17 viable, source JDK path not | **Runtime likely; source build needs path fix** | Build + client smoke |
| macOS Apple Silicon | Java 17 ecosystem available | **Needs explicit verification** | ARM64 JDK build + client |
| Dedicated server | Architecture mostly server-conscious | **Should be supported; needs CI smoke test** | Headless Forge boot |
| GeckoLib 4.8.3+ compatible 4.x | Intended | **Target** | Render/animation smoke |
| GeckoLib 3.x | Current metadata may be too permissive | **Unsupported** | Loader should reject |
| BrassAmber Battletowers | Major encounter source | **High-risk integration** | Spawn-replacement regression suite |
| Iron's Spells absent | Explicitly optional | **Playable in intent, mechanically degraded by current fallback bug** | Mandatory no-Iron’s test |
| Iron's Spells present | Optional reflective integration | **Needs version matrix** | At least minimum + current supported release |
| Simply Swords absent/present | Optional | **Needs loot tests both ways** | Drop-table regression |
| Jade / JEI / Curios | Optional UX integrations | **Low core risk** | Basic startup/client smoke |

Forge's official documentation makes dependency version ranges a loader-level contract; incorrect ranges therefore harm UX by allowing combinations that should have been rejected before class loading. citeturn2search0

### CI matrix to add

The minimum useful GitHub Actions matrix is:

```yaml
strategy:
  fail-fast: false
  matrix:
    os: [ubuntu-latest, windows-latest, macos-latest]
    java: [17]

steps:
  - uses: actions/checkout@v4
  - uses: actions/setup-java@v4
    with:
      distribution: temurin
      java-version: ${{ matrix.java }}
  - uses: gradle/actions/setup-gradle@v4
  - run: ./gradlew build
```

Windows requires the corresponding wrapper command if the shell is not normalized.

Then add a Linux-only game/integration lane:

```text
unit tests
  ↓
Forge GameTests
  ↓
dedicated-server boot smoke test
  ↓
datapack validation
  ↓
optional-mod matrix
  ├── core + GeckoLib
  ├── + BABT
  ├── + Iron's Spells
  └── + BABT + Iron's Spells + other supported integrations
```

### Essential automated gameplay tests

The release gate should include these tests:

| Test | Assertion |
|---|---|
| Boss NBT health persistence | Damage persists exactly across save/load |
| Enrage NBT persistence | Phase, modifiers, VFX state, and cooldown policy agree |
| All eight spawn | Each built-in god produces valid entity + weapon + texture reference |
| Weapon registry validation | Every primary/fallback weapon ID resolves |
| Ranged archetype | Viren fires ranged attacks rather than using generic melee AI |
| No-Iron’s spell mode | Every deity executes a non-generic thematic fallback |
| BABT replacement success | Successful boss spawn cancels original golem |
| BABT replacement failure | Failed boss spawn **does not** cancel original golem |
| Assignment exhaustion | More towers than available gods do not become empty |
| Custom god wildcard | Registered custom deity appears when permitted |
| Loot dispatch | Each deity resolves its intended loot table |
| Dedicated-server boot | No client-only class loading crash |
| Datapack reload | Valid modified definitions synchronize to clients |
| Invalid datapack | Bad item/spell/domain IDs produce actionable diagnostics |
| Localization audit | Every translatable/subtitle key exists in `en_us` |
| Optional dependency absence | Core game boots with each optional mod removed |

### Performance and memory

No obvious unbounded world-state structure was found in the inspected boss state. `GodWorldState` tracks a very small number of deity assignments, so it is not the memory concern. fileciteturn29file0L1-L7

The more important performance concerns are **packet and particle frequency**.

`PrayerManager` stores active sessions in a concurrent map and removes sessions when players disappear, which avoids an obvious stale-session leak. However, while a session is active it sends a `PrayerProgressPacket` every server tick, in addition to spawning prayer effects periodically. At 20 TPS this is twenty progress messages per praying player per second for a value that can mostly be extrapolated by the client from a synchronized start time. fileciteturn49file0L1-L7

Replace it with:

```text
S2C prayer-start(startServerTick, duration)
client interpolates bar locally
S2C prayer-cancel OR prayer-complete
optional 1 Hz reconciliation packet
```

That reduces steady-state prayer packet volume by roughly an order of magnitude while improving UI smoothness.

Spellcasting is also particle-call heavy. During each 15-tick cast, `SpellcastingGoal` emits an expanding spiral whose particle count increases through the wind-up, adds extra enchant particles after the halfway point, and emits a twenty-particle completion burst. The legacy vanilla fallback adds its own multi-ring effects and begins with 24 separate spiral positions. fileciteturn42file0L1-L7 fileciteturn54file0L1-L7

That is acceptable for a rare solo boss, but becomes significant if several bosses are loaded or a multiplayer encounter raises cast frequency. Introduce client graphics levels:

```text
FULL     100% boss particles
REDUCED   40–50%
MINIMAL   telegraphs only; preserve gameplay-critical shapes
```

Do not let “reduced particles” remove hazard telegraphs.

The client ambient handler iterates `level.entitiesForRendering()` each client tick and filters to nearby `GodBossEntity` instances before emitting ambient effects. This is simple and probably tolerable for normal entity counts, but event-driven tracking or maintaining a small client set of active bosses would avoid scanning the entire render-entity collection every tick. fileciteturn50file0L1-L7

The boss death sequence also deliberately ramps server particle counts as `deathTime` increases, followed by a 60-particle final burst and explosion emitters. fileciteturn45file0L1-L2 Again, not intrinsically problematic, but it reinforces the need to profile packet/particle load rather than considering particles “client-only”; server-issued particle calls have networking cost.

### Security assessment

**Overall security risk: low**, with some robustness hardening recommended.

The strongest positive finding is that all packets registered in `ModNetwork` are explicitly `PLAY_TO_CLIENT`; there is no current custom C2S packet whose handler trusts player-supplied deity IDs, coordinates, damage, favor, or loot claims. fileciteturn47file0L1-L7

Administrative command access is permission-gated at level 2. fileciteturn48file1L12-L22

The optional Iron’s Spells compatibility layer uses reflection against known integration APIs rather than reflecting arbitrary class/method names supplied by remote clients. That raises **compatibility/maintenance** risk, not an obvious code-execution vulnerability.

The primary defensive improvements should therefore be robustness controls:

- Put limits on synchronized god-definition counts/string sizes if custom datapacks can become large.
- Validate all `ResourceLocation` fields at data-load time.
- Reject invalid weapon/spell/texture identifiers cleanly.
- Version the network protocol intentionally when packet schemas change.
- Fuzz JSON/data reload with missing, oversized, and malformed fields.
- Never permit future C2S “pray,” “cast,” “spawn,” or “claim loot” messages to carry authoritative results; the server should derive all outcomes.

`SyncGodRenderDataPacket` deserves size-bound testing because custom god definitions could expand the map sent to every joining player, but this is presently a modpack/server-content trust issue rather than a demonstrated remote exploit. `ModNetwork.sendGodRenderDataTo()` constructs the render-data map from all loaded gods and sends it to the player. fileciteturn47file0L1-L7

## Comparative Study and Best Practices

Five particularly useful Minecraft references span several approaches: world-generated endgame bosses, high-animation overworld encounters, explicit summoning, progression-heavy adventure content, and tightly scoped Souls-like design.

| Mod | Relevant platform/version | Encounter approach | Loot/progression lesson | AI/presentation lesson | What Runic Gods should emulate |
|---|---|---|---|---|---|
| **L_Ender’s Cataclysm** | Official project currently has a 1.20.1 Forge build as well as newer NeoForge work | Difficult bosses embedded in major structures/dungeons | Powerful gear gives clear payoff for difficult encounters | Encounters are tied strongly to location and spectacle | Give each god an arena identity and unmistakable signature reward |
| **Mowzie’s Mobs** | Official 1.20.1 Forge release remains available | Distinct powerful creatures tied to world environments | Creature rewards reinforce creature identity | Creator explicitly emphasizes unique AI, atmosphere, fluid animation | Build separate attack grammars and animation language per god |
| **Meet Your Fight** | 1.20.1 Forge; also newer loader support | Bosses are deliberately summoned with craftable items | Each boss has unique goodies and advancements | Distinct patterns; player controls encounter timing | Add repeatable deity summons and advancement-driven onboarding |
| **Twilight Forest** | Mature Forge adventure project with active multi-version development | Bosses belong to a larger exploration/progression ecosystem | Encounters matter because they are part of an adventure arc | Strong environmental/contextual identity | Tie deity discovery and worship progression to encounter completion; emulate mature localization workflow |
| **Formidulus** | Fabric rather than Forge, but directly comparable boss design | One purpose-built Souls-like boss and structure | Special-ability weapons/support loot; balanced around a declared gear tier | Narrow scope enables stronger animation, OST, difficulty-specific behavior | Treat every god as if it were the mod’s only boss during encounter design |

Cataclysm's official CurseForge project describes difficult dungeons, challenging boss fights, and powerful items, and as of this audit lists a Minecraft 1.20.1 Forge release alongside its newer line. citeturn3search5

Mowzie Studios describes its own design standard as “unique AI, rich atmosphere, and fluid animations”; its official CurseForge listing has a 1.20.1 Forge release. citeturn3search8turn3search6

Meet Your Fight's official project description is especially relevant to Runic Gods: it uses craftable summoning items rather than waiting for bosses to appear, explicitly says the bosses have their own patterns, offers unique weapons/curios/tools, and integrates advancements. citeturn3search0turn3search7

Formidulus offers the opposite architectural lesson from Runic Gods' eight-boss breadth. Its official source describes one Souls-like boss, a dedicated structure and OST, special-ability rewards, Netherite-tier balance expectations, and boss/minion behavior affected by game difficulty. That narrow scope creates a useful benchmark: every Runic Gods deity should receive approximately the same design scrutiny that a single-boss mod can afford its one encounter. citeturn4search20

Twilight Forest is useful not because Runic Gods should copy its architecture wholesale, but because it treats content as a larger maintained ecosystem; its official repository even exposes a dedicated localization contribution process through Crowdin. citeturn4search13

### Cross-project best practices

The comparison suggests six concrete principles.

**Encounter access should be intentional.** Runic Gods’ BABT replacement is interesting for first discovery, but relying exclusively on tower generation/world state is poor for repeat attempts. Meet Your Fight demonstrates the UX value of explicit summons. citeturn3search0

**A boss needs a recognizable decision loop, not just more moves.** Mowzie’s stated emphasis on unique AI is the correct standard. Eight bosses can technically share leap/shield/spell/reposition classes, but each should activate and combine those tools according to a different encounter-level controller. citeturn3search8

**Arena and boss should be designed together.** Cataclysm's positioning of difficult bosses in substantial structures makes terrain part of the encounter rather than incidental scenery. citeturn3search5 Runic Gods already knows the tower context; it should exploit it with controlled encounter bounds, safe spawn geometry, anti-fall safeguards, and deity-specific arena hazards.

**Signature loot should communicate completion.** Cataclysm emphasizes powerful gear, Meet Your Fight emphasizes unique goodies, and Formidulus explicitly supplies special-ability items. citeturn3search5turn3search0turn4search20 A Runic Gods first kill should never feel like “three fragments and bad RNG.”

**Difficulty should be a design contract.** Formidulus states that it is balanced around Netherite armor and changes boss/minion behavior with world difficulty. citeturn4search20 Runic Gods should similarly document an expected tier—e.g. enchanted diamond for entry gods, Netherite for late gods—and test against that tier.

**Content extension needs stable identifiers rather than Java string guesses.** This is where Runic Gods can actually exceed its comparators: its deity JSON system could enable highly customizable modpacks. To realize that advantage, spawning, AI archetypes, fallback ability profiles, loot, and progression must all consume registered/data-driven identifiers.

## Enhancement Roadmap and Limitations

### Release-focused roadmap

Effort estimates are **engineering person-days**, excluding external waiting/review time. Art estimates assume an experienced Minecraft/Blockbench asset creator. Risk measures chance of regression/save incompatibility rather than implementation difficulty alone.

| Phase | Work | Estimated effort | Risk | Exit criteria |
|---|---|---:|---|---|
| **Correctness hotfix** | Boss reload health/enrage; BABT transactional replacement; Aurex ID; Viren ranged AI | **2–4 days** | High because persistence/spawning are stateful | Regression tests pass; no empty BABT towers; damaged bosses survive reload correctly |
| **Release engineering** | Remove hard-coded Java path; tighten `mods.toml`; CI on Linux/Windows/macOS; Forge minimum/recommended/latest lanes | **2–3 days** | Low | Reproducible clean build on all three OS families |
| **Loot/config cleanup** | Make per-god loot tables authoritative; rename/split drop config; eliminate dead config values | **2–4 days** | Medium | Every config field has a tested consumer; every deity has deterministic loot-table resolution |
| **Pantheon migration cleanup** | Search/remove legacy Deus/Velox/Venatas identifiers; current-domain fallback abilities; remove obsolete docs/code/assets | **3–5 days** | Medium | No removed deity/weapon/domain names remain except migration notes |
| **Data-driven spawn/AI** | Dynamic custom-god pool; explicit combat archetype and fallback ability registries; validation diagnostics | **4–7 days** | Medium–High | A third-party datapack deity can spawn, fight, render, and loot without Java edits |
| **Boss identity pass** | Per-god state machines, telegraphs, arena rules, phase mechanics, multiplayer tuning | **8–15 days** | High | Blind playtesters can identify boss/counterplay from behavior, not nameplate |
| **Asset identity pass** | Eight differentiated skins/emissives; signature item icons; dedicated animation sets; sound motifs | **10–25 artist-days** | Medium | No placeholder-cloned boss/signature textures; silhouettes/palettes distinct |
| **Performance/accessibility** | Particle tiers; prayer packet reduction; profiling; subtitle/localization completeness | **3–6 days** | Low | No material server tick/network regression under 4-player stress test |
| **Compatibility certification** | BABT/Iron’s/SimplySwords/Jade/Curios/JEI matrix; dedicated server; save-upgrade tests | **4–7 days** | Medium | Published compatibility table matches automated/manual results |

### Recommended release sequence

The next public build should be a **correctness release**, not a content release:

```mermaid
flowchart LR
    A["Persistence fixes"] --> B["BABT spawn transaction"]
    B --> C["Weapon / ranged / domain migration"]
    C --> D["Loot authority"]
    D --> E["Metadata + cross-OS CI"]
    E --> F["Integration GameTests"]
    F --> G["1.20.1 compatibility release"]
    G --> H["Per-god AI redesign"]
    H --> I["Asset/audio pass"]
    I --> J["Expanded content"]
```

Adding a ninth boss before correcting the shared architecture would compound every existing defect: another hard-coded spawn candidate, another branch in fallback logic, another texture clone, another loot-table dispatch issue, and another set of strings to migrate later.

### Code-health targets

A strong next-generation internal API would look roughly like:

```java
public record BossDefinition(
    double maxHealth,
    double armor,
    double attackDamage,
    ResourceLocation weaponId,
    ResourceLocation combatArchetype,
    ResourceLocation abilityProfile,
    ResourceLocation lootTable,
    List<SpellEntry> spellPool,
    PhaseDefinition phases
) {}
```

With registries such as:

```java
BossArchetypeRegistry.register(
    id("ranged_bow"),
    BossArchetypes::createBowController
);

BossAbilityRegistry.register(
    id("life"),
    LifeBossAbilities::new
);
```

Then the data path becomes:

```mermaid
flowchart LR
    A["God JSON"] --> B["Schema validation"]
    B --> C["GodDefinition"]
    C --> D["Boss archetype registry"]
    C --> E["Ability-profile registry"]
    C --> F["Loot-table dispatch"]
    C --> G["Spawn tags / biome rules"]

    D --> H["GodBossEntity"]
    E --> H
    F --> H
    G --> I["Tower integration"]

    J["Custom datapack"] --> A
```

The design goal should be:

> **Adding a custom god should require data and assets, not a Java switch statement.**

That is the architectural promise already implied by Runic Gods’ datapack-first structure; the audit’s most important recommendation is to make the entire encounter pipeline actually honor it.

### Release acceptance criteria

A 1.1-style stabilization release should not ship until all of the following are true:

- A boss damaged to any HP percentage keeps that percentage/value across chunk unload and server restart.
- Reloading an enraged boss restores a coherent HP, phase, modifiers, AI, and visual state.
- A failed Runic Gods replacement can never delete a BABT boss/golem.
- Every built-in weapon ID resolves at data-load time.
- Viren demonstrably uses ranged combat.
- Every current divine domain has a purposeful no-Iron’s fallback.
- Every deity resolves one authoritative loot table and has a meaningful first-kill reward.
- No user-visible config entry is a no-op.
- Custom deity wildcard spawning is either implemented or documentation stops claiming it.
- Minecraft/Forge/GeckoLib metadata rejects unsupported combinations before game initialization.
- `gradlew build` succeeds from clean checkouts on Linux, Windows, and macOS with a normal Java 17 installation.
- Dedicated-server boot is automated.
- At least the persistence, BABT, loot, and ranged-AI cases have integration tests.
- All subtitle keys resolve.
- Boss/signature-item placeholder clones are clearly labeled as development art or replaced before claiming polished content.

### Open questions and audit limitations

The audit was able to establish the highest-impact defects by tracing source, content data, project metadata, repository history, and official ecosystem documentation, but it did **not** complete an instrumented Minecraft client/server run. Consequently, I have deliberately distinguished source-proven control-flow/data defects from issues that still need runtime confirmation, and I have not invented screenshots or crash traces.

In particular, actual frame-time impact of the particle systems, the precise compatibility envelope across every Iron’s Spells/BrassAmber/Simply Swords release, render behavior on all GPU/OS combinations, and real multiplayer time-to-kill balance require an executable test pack and profiler. Those should be measured rather than inferred.

The official Forge state has also advanced since the project's apparent original 47.2.x baseline: Forge currently lists 47.4.10 as recommended and 47.4.23 as latest for Minecraft 1.20.1. citeturn2search4 That makes a current 47.4.x compatibility lane particularly important before presenting “Forge 47.2.0+” as an unlimited compatibility guarantee.

The comparable-mod survey intentionally favors original project pages/source repositories over repost sites. Cataclysm, Mowzie’s Mobs, Meet Your Fight, Twilight Forest, and Formidulus collectively demonstrate the direction Runic Gods should take: **intentional encounter access, boss-specific behavioral grammar, strong arena context, deterministic progression value, signature audiovisual identity, and explicit compatibility contracts**. citeturn3search5turn3search8turn3search0turn4search13turn4search20

The result is a clear engineering priority: Runic Gods does not primarily need more systems. It needs its existing systems—data-driven gods, BABT spawning, shared boss framework, spell compatibility, loot, configuration, and GeckoLib presentation—to become **internally consistent with the current eight-god pantheon and testable as one coherent product**.