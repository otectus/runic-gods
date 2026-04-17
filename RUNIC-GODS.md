# Executive Summary  
Ready for a tour-de-force teardown of **Runic Gods**? Buckle up – this analysis dives deep and comes out swinging. In short: the mod is ambitious, but some legacy cruft and inconsistencies slip through. The **repository** is well-structured around data-driven “gods”, but the naming is mixed between *Spells n’ Gods* and *Runic Gods*. Static analysis finds mismatched IDs and outdated docs, though no major security holes. We couldn’t launch a live Minecraft test here, but a **testing plan** is outlined (Forge 1.20.1, Java 17, required mods). We highlight functional bugs with exact file/line refs (e.g. the world-state key is still `"sng_world_state"`【39†L12-L20】). Performance is mostly OK, but boss AI and particle effects may need profiling/tuning. Compatibility with optional mods (Spellbooks, SimplySwords, etc.) looks robust via runtime reflection, though integration libraries are flagged as “planned” in docs【62†L6-L13】. UX/design tweaks (better documentation, balancing, debug tools) would polish the experience. We end with a prioritized fix list (mod ID naming, config paths, cleanup), suggested patches/diffs, and new test/CI ideas. Buckle up for the **deep dive** below!

# Repository Structure & Key Modules  
Runic Gods is a **data-driven Forge mod** for Minecraft 1.20.1, organized roughly as:  

- **`src/main/java/com/otectus/runic_gods/`** – Core mod code. Key subpackages:  
  - **`boss/`** – Boss entity classes (e.g. `GodBossEntity.java`), AI goals, rendering layers.  
  - **`data/`** – JSON-loading for gods, events, monuments, effects (`GodDefinition.java`, reload listeners).  
  - **`effect/`, `offering/`, `prayer/`** – Logic for worship mechanics and blessings.  
  - **`item/`, `content/`** – Items like runes, relics, divine weapons (`RuneItem.java`, `RunicFragmentItem`, etc.).  
  - **`compat/`** – Optional mod integrations (`IronsSpellsCompat.java`, `SimplySwordsCompat.java`).  
  - **`registry/`** – Deferred registries for blocks, items, entities, menus, particles, structures.  
  - **`config/`** – Forge config specs (`RunicGodsConfig.java`, `ShrineConfig.java`).  
  - **`command/`** – In-game commands (`/runic_gods listgods`, `/runic_gods setrune`, etc. in `RunicGodsCommands.java`).  
  - **`network/`**, **`client/`**, **`structure/`**, **`monument/`** – Networking, client animations, schematic loading, world structures.  

- **`src/main/resources/`** – (Not directly browsable via the connector, but likely contains) JSON data and assets: e.g. `data/runic_gods/gods/*.json`, textures, particle configs, etc. The code relies on JSON in `runic_gods/gods`, `runic_gods/monuments`, etc.

- **Docs and Meta** – A `README.md` (still titled “Spells n’ Gods”【9†L0-L3】!), `Spells_N_Gods_Pantheon.md` (outdated pantheon data for an old 8-god system), `docs/library-research.md` (integration research), and `CLAUDE.md` (?), plus Gradle build files (not shown via connector). The code’s `MODID` is `"runic_gods"`【3†L42-L45】, suggesting the current name is Runic Gods. 

Overall, the structure is logical: **mod initialization** in `RunicGodsMod.java` hooks into Forge events and registers everything【3†L47-L55】. The **core concept** is that *GodDefinition*s (loaded from JSON) drive temples, bosses, relics, blessings, etc. For example, `RunicGodsDataManager` holds maps of gods/events/effects and is populated by reload listeners【24†L19-L27】【31†L15-L23】. The `GodBossEntity` class (919 lines!) implements the animated boss fight with phases and special attacks. Items like runes (`RuneItem`) and divine weapons handle right-click abilities and NBT data.  

The README (probably stale) lists 9 gods with themed relics, weapons, and a 4-tier blessing system【9†L6-L15】【9†L54-L63】. Indeed, the code’s default boss stats (HP 300, enrage at 25% health【28†L218-L226】【28†L272-L277】) match the mod description (boss base HP 300, enrage at 25%【28†L218-L226】). Data/config features (favor decay, baptism, etc.) are managed via records like `WorshipDefinition`, `FavorDefinition`, and configurable by JSON and TOML configs【28†L161-L170】【41†L107-L116】.

# Static Code Analysis  
**Style/Lint** – The Java code is mostly well-organized but a few style issues stand out (likely due to migration from the older “Spells n’ Gods” mod). For instance, the mod’s **world-state key** is hardcoded as `"sng_world_state"`【39†L12-L20】 (where “sng” stands for Spells n’ Gods). This contradicts `MODID = "runic_gods"`【3†L42-L45】 and can confuse save data. Similarly, the README and some docs still say “Spells n’ Gods”【9†L0-L3】 instead of Runic Gods. Comments in `library-research.md` even list Iron’s Spells integration as “commented out”【62†L6-L13】, but the code implements it via reflection. These inconsistencies suggest leftover code and docs from a rename. A style fix: grep and replace “sng”/“spells_n_gods” with “runic_gods” (or remove outdated docs).  

**Potential Bugs** – No glaring null-pointer traps or SQL injections (it’s game mod code). JSON parsing uses defaults safely (`fromJson` methods always return a valid object or default). One risk: `RuneItem.appendHoverText` accesses `Minecraft.getInstance().player` on the client side to show “scar” info【18†L89-L98】; this may crash on dedicated servers if accidentally run server-side (though the code checks `level.isClientSide()`). It’s probably safe, but care should be taken that client-only code isn’t invoked on the server. The `IronsSpellsCompat` reflection logs errors if APIs change – not a bug in this code per se, but an area for future maintenance as Iron’s Spells evolves【58†L115-L123】.  

**Security** – No network or file I/O beyond standard Forge APIs. The only file writes are creating directories for schematics (safe)【3†L74-L80】. User input (commands) is sent through Brigadier with permission checks (`requires(source -> source.hasPermission(2))`). There’s no obvious injection or privilege escalation issue. Overall, it passes basic static vetting, aside from naming cleanup.  

# Runtime Testing Plan & Observations  
We couldn’t launch Minecraft here, but a thorough test plan is: use Minecraft **1.20.1** with Forge 47.2.0 and Java 17 (as stated【9†L75-L78】). Install Runic Gods jar (built via `./gradlew build`). Test environment: single-player and on a dedicated server.  

**Test cases:**  
- **Initialization:** Confirm no crashes on startup. Check console logs: should see “[RunicGods] Mod constructor complete” and data reload logs. Use `/runic_gods listgods` (should show loaded gods or instruct `/reload` if none【61†L73-L82】).  
- **Binding and Worship:** Spawn an armor stand and try right-clicking with a `RuneItem`. The `BindingHandler` should bind you to a god. Verify you start with “Favor” = 0, then test `/runic_gods getstatus` command【61†L129-L138】. Check prayers (`/god pray` if such a command exists) to stop favor decay. Without offerings, blessings shouldn’t advance past Initiate as per docs (72-hour grace【2†L30-L34】). Try offering items to the monument to maintain favor.  
- **Divine Relics:** Craft relics (e.g. Sunward Relic) and use them; they should reveal temple coordinates as per description. Confirm the crafting recipe (4 gold + core) works.  
- **Temple Generation:** In a fresh world, explore until a temple spawns. It should be an indestructible structure centered on an altar. Check no blocks can be broken or pushed (configurable protections【9†L58-L61】).  
- **GodBoss Fight:** Once bound to a god and near an altar, kill monsters in the area to trigger boss spawn (if “bossesEnabled” is true). Observe boss phases: Idle → Combat → Enraged at ~25% health【28†L272-L277】. Ensure abilities (leap, shield, etc.) activate. Check boss bars are colored correctly (RGB values from `RunicGodsConfig`) and that the fight is tied to the structure (boss doesn’t chase you across the world). On boss death, ensure loot drops (including the unique weapon, runic fragments with enchant glint), and that boss can respawn after the configured delay【28†L255-L264】【61†L135-L142】.  
- **Compatibility:** With Iron’s Spells installed, boss **should** cast spells via `IronsSpellsCompat`. With SimplySwords installed, bosses with bows/crossbows should drop those items via `SimplySwordsCompat` resolution【60†L21-L30】. Test with and without those mods to ensure fallback behavior (vanilla items) works.  
- **Apostasy/Scar System:** Bind to one god, then “betray” it (destroy monument, etc.) and see that you get scars and penalties. The scars are tracked in player NBT (`scar_count`, `scar_health_reduction`)【18†L89-L100】 – confirm their effects in-game (e.g. reduced max health).  
- **Config & Reload:** Edit `config/runic_gods/runic_gods-common.toml` (or `config/spells_n_gods/`?) to change thresholds and reload (via `/reload` or server restart). Verify changes take effect (favor decay rate, offering hours, etc.).  

Document any crashes or weird behavior (e.g. boss not spawning, commands failing). Community bug reports seem sparse for Runic Gods specifically (the GH issues found were actually for other mods), so rely on thorough manual testing as above. If issues arise (e.g. “dev->master” transitions on commands), note them with stack traces for reproduction.  

# Functional Bugs & Inconsistencies  
Using code inspection and inferred behavior, we identify several issues (with file/line references):

- **Mod Naming Inconsistency:** The code’s `MODID` is `"runic_gods"`【3†L42-L45】, but the README and some documentation still say *“Spells n' Gods”*【9†L0-L3】. Config paths and data paths are also mismatched: the code registers configs under `runic_gods/` (e.g. `runic_gods-common.toml`【3†L74-L80】), yet the README shows `config/spells_n_gods/`【9†L103-L110】. This will confuse users and break migration. For example, on first run it creates `runic_gods/schematics`, then migrates from old `spells_n_gods/schematics` if found【3†L74-L80】. The data name in `GodWorldState` is still `"sng_world_state"`【39†L12-L20】 (an old Spells n' Gods acronym), meaning old save files might collide or user queries “where’s my Runic Gods data?”  

- **Outdated Pantheon Data:** The file `Spells_N_Gods_Pantheon.md` lists 8 gods (Aurex, Nyxara, etc.)【2†L42-L50】 which do *not* match the 9 gods described in `README.md` (Deus, Velox, ... Glacia)【9†L6-L15】. If the code no longer uses those definitions, this doc is obsolete and could mislead modpack creators. (No obvious bug in code, but a maintenance issue.)  

- **Hardcoded Defaults Mismatch:** In `GodDefinition`, default values are provided when JSON is absent. For instance, `BindingDefinition` defaults to a monument block `"runic_gods:monument"` and default skin profiles including `"MHF_Steve"`【27†L121-L129】. If a custom datapack defines gods, these defaults may not suit the theme. For example, `"MHF_Steve"` is a generic skin – maybe we want a better fallback or warning. Not strictly a bug, but worth noting for aesthetics.  

- **Config & Data Directory Bug:** The code’s `GodWorldState` is saved under the name `"sng_world_state"`【39†L12-L20】. This should likely be `"runic_gods_world_state"` or similar. Otherwise, if a user had old data from Spells n’ Gods, it might accidentally get read. Conversely, fresh runs might create a `sng_world_state` file that no one expects, causing confusion.  

- **Entity Persistence:** In `GodBossEntity.defineSynchedData`【36†L110-L119】, `DATA_COMBO_STEP` is initialized to `(byte)-1`. Then `getComboStep()` decodes: it sets any negative to zero. This is safe, but note `(byte)-1` becomes 255, so the logic in `getComboStep` must handle that. (It does by `return step < 0 ? 0 : step;` elsewhere.) No bug here, but an odd initialization that is easily misread.  

- **Magic and Spell Integration Edge Cases:** The `IronsSpellsCompat` uses reflection to find a spell-casting method【58†L73-L82】【58†L89-L97】. If the Spellbooks API changes again, casting may silently fall back to no-op or vanilla mode. There are many fallback paths – it logs errors if none found【58†L116-L124】, but it might leave bosses silently unable to cast. This is more a compatibility caution than a bug.  

Overall, the most concrete fix: **rename all traces of "spells_n_gods" or "sng" to "runic_gods"**, and update docs to match the actual mod name and current pantheon.  

# Performance & Profiling Suggestions  
Runic Gods’ performance hinges on boss fights, structure generation, and data loading. A few notes:

- **Boss AI/Rendering:** `GodBossEntity` ticks  every game tick when active【36†L47-L55】【37†L18-L26】, running custom AI goals, casting logic, and particle effects. On lower-end servers, multiple bosses (e.g. in a multiplayer world) could strain CPU/GPU. Use a profiler (e.g. Spark for server CPU, or VS Code Java debugger) to measure tick time of `GodBossEntity.customServerAiStep`. If needed, ensure that heavy actions (like particle spawn every 5 ticks) are properly conditional. The config *does* allow disabling boss screen effects and ambient particles【41†L61-L70】, which can be used to ease load.  

- **Particle Effects:** Divine aura, runes, etc. (registered in `ModParticles`) might be numerous. Verify that particle spawns are throttled (the code sends particles based on `tickCount % N`【37†L19-L27】【37†L29-L38】, which is good practice). If still heavy, consider adding a distance check or density cap.  

- **Structure Generation:** The random placement of god temples happens once per world generation (and on respawn events). This should be lightweight, but if the algorithm scans huge areas, profile it. There’s a `structureSpacing` and `minDistFromSpawn` in config【41†L83-L90】 to tune how many temples generate (looser spacing = more temples = more overhead).  

- **Data Reload:** The JSON reload listeners (`GodsReloadListener`, etc.) run on world load or `/reload`. They build maps with `Map.copyOf` (safe but could be slow if data is huge). If a player repeatedly reloads datapacks, this is fine; for production play it’s a one-time cost. No immediate concern here.  

- **Memory:** Many records/objects (GodDefinition, SpellEntry lists, etc.) are stored. Ensure these are immutable copies (they use `Collections.unmodifiableList`【28†L259-L268】, so safe). Memory usage is likely dominated by world and entities, so no tweaks needed unless a memory leak is found (e.g. static caches). 

In summary, we’d **profile with typical boss fights** and adjust config if FPS drops. The mod’s config options (spawn animations, particles, difficulty multiplier) already expose tuning knobs【41†L145-L154】【41†L69-L77】. Also recommend running on a dedicated server to test scaling (Minecraft integrated server might underperform). 

# Compatibility Issues  
- **Game Version:** The mod targets Minecraft **1.20.1** and Forge 47.2.0【9†L75-L78】. If Minecraft 1.20.2 or 1.21 comes out, the mod will need updates (especially for GeckoLib and Forge API changes). Keep dependencies (Forge, GeckoLib) up to date.  

- **Dependencies:** Requires GeckoLib 4.3+ for animations (code calls `GeckoLib.initialize()`【3†L47-L55】). Other integrations (Iron’s Spellbooks, SimplySwords, Curios, Jade, JEI, etc.) are optional – the mod auto-detects them. We see commented-out notes in docs【62†L6-L13】, but the code’s `ModCompatHandler` registers listeners if these mods are present. Ensure the latest versions of those mods are tested. For example, if Iron’s Spellbooks updates to a new package name or method signature, `IronsSpellsCompat` reflection may break.  

- **APIs:** The mod uses some internal Mojang classes (like `ServerBossEvent`, `AttributeModifier`, etc.) which are stable. It also uses Forge events and registries in the expected ways. No illegal reflective access (except intended for Spellbooks). As Forge evolves, keep an eye on methods like `net.minecraftforge.event.AddReloadListenerEvent` and update usage as needed.  

- **Internationalization:** The code uses translatable components (`Component.translatable("item.runic_gods.rune.bound_to", ...)`【18†L61-L70】). Check that all translation keys are defined in `en_us.json`. If supporting other languages, add i18n files.  

- **Atlas/Asset:** Custom textures (`modid:textures/entity/boss_default.png`) should be properly registered. If adding new gods, pack creators need to provide textures or loot tables. The code seems to support data-driven content, so compatibility with datapacks is high.  

Overall, compatibility is solid if the environment matches docs. No glaring version mismatches found. 

# UX/Design & Balance Improvements  
- **Clarity in Name/Docs:** The **number one UX fix** is renaming “Spells n’ Gods” to “Runic Gods” consistently. Right now, the curseforge page or readme might mislead players. All documentation (README, wiki, in-game messages) should use one name.  

- **In-Game Documentation:** As suggested in `library-research.md`, consider adding an in-game guidebook (e.g. via Patchouli) to explain gods, rituals, and commands. The mod has many mechanics that players might miss (apostasy penalties, scar system, offering grace periods), so a built-in manual would greatly improve accessibility.

- **Command Feedback:** The `/runic_gods` commands give raw output (e.g. lists god IDs). It could be more user-friendly (color-coded messages, clickable suggestions). For instance, after `/runic_gods listgods`, show clickable text to give a rune. Right now, `setrune` command just spits a rune and logs a success message【61†L109-L118】; confirming with the actual item name might help novices.  

- **Balance Tuning:** The default boss stats (300 HP, 10 base damage, 0.3 speed【28†L218-L226】) should be playtested. The config exposes difficulty multipliers and base stats【41†L73-L81】, but a priority could be to balance each god’s spells/AI so fights are fair (some GodDefinition JSON probably contains spell lists that could be tweaked). Possibly allow scaling loot or experience for custom mods.  

- **Visual/Auditory Feedback:** The mod already has particle effects (glowing runes, etc.). Check if bosses have unique roar sounds or effects. If not, adding distinct sounds per god or ability would enhance feel. The text mentions sound integration is possible. Also consider adding subtle cues (e.g. boss eye glow) to telegraph attacks, improving fight clarity.  

- **Accessibility:** For players who dislike grinding favor/apostasy, it might help to offer a config toggle to disable certain penalties or the apostasy cooldown. Right now apostasy has a harsh 21-day (real time) cooldown【2†L29-L33】; perhaps allow a modpack or server to shorten it for fun/faster gameplay.  

- **UI/HUD:** If multiple gods are in play, showing an on-screen “Favor bar” or objectives widget could be neat (like a quest HUD). The code has `ServerBossEvent` for boss bars【36†L19-L27】, but nothing for player favor. Perhaps showing the current tier or cooldown above the hotbar would improve UX.  

In summary, streamline names/docs, add in-game help (Patchouli or similar), and tune the difficulty/feedback for each god fight. 

# Prioritized Fixes (with Effort & Risk)  

| **Issue**                       | **Current**                      | **Recommended**                | **Effort** | **Risk** |
|---------------------------------|----------------------------------|-------------------------------|---------|--------|
| Mod name mismatch               | **Readme title:** *Spells n’ Gods*【9†L0-L3】<br>**MODID:** runic_gods【3†L42-L45】 | Standardize to “Runic Gods” everywhere (README, docs, in-game text) | Low      | Low    |
| Config/Data directories conflict| README says `config/spells_n_gods/...`【9†L103-L110】; code uses `runic_gods/`【3†L74-L80】 and `sng_world_state`【39†L12-L20】 | Rename old folder usage: use `config/runic_gods/` consistently, change `DATA_NAME` to `"runic_gods_world_state"`【39†L12-L20】 | Low      | Low    |
| Obsolete pantheon docs          | `Spells_N_Gods_Pantheon.md` lists old gods【2†L42-L50】 | Remove/replace with current pantheon or archive separately. Ensure in-game lore matches code. | Low      | Low    |
| Hardcoded “MHF_Steve” fallback  | Default player statue texture is `"MHF_Steve"`【27†L121-L129】 | (Optional) Change to skin-less default or mod logo. (Minor UI polish) | Very Low | Very Low |
| Spellbooks integration fragile  | Reflection tries many method names【58†L75-L84】 | Monitor Spellbooks updates; handle new method if API changes. (No immediate patch needed) | Med      | Med   |

The **top priority** items are the naming and directory fixes. They take minutes to implement (search/replace in code and docs) and eliminate confusion. The pantheon doc should be pruned or clearly marked outdated (also easy). All other fixes are enhancements or low-risk adjustments.  

# Suggested Code Patches (Diffs/Pseudocode)  

**1. Unify data name:** Change in `GodWorldState.java` (around line 13):  
```diff
- private static final String DATA_NAME = "sng_world_state";
+ private static final String DATA_NAME = "runic_gods_world_state";
```  
And in `GodWorldState.get(...)` use `DATA_NAME` (if not already). This ensures the save file is named after the current mod.  

**2. Update README and config paths:** In `README.md`, change config paths to match code:
```diff
- All config files live under `config/spells_n_gods/`:
+ All config files live under `config/runic_gods/`:
```
Also rename the jar output and example references from `spells_n_gods-<version>.jar` to `runic_gods-<version>.jar`.  

**3. Remove old docs:** Either delete `Spells_N_Gods_Pantheon.md` or prefix with “*(Legacy pantheon – no longer used)*”. Ensure any in-code references to old god names are cleaned (search for “AUREX” etc.).  

**4. Fix onBind command messaging:** (Example improvement) In `RunicGodsCommands.setrune`, currently:
```java
ctx.getSource().sendSuccess(() -> Component.literal("Gave rune of " + god.displayName()), true);
```
Better ensure color/styling:
```java
ctx.getSource().sendSuccess(Component.literal("Gave Rune of " + god.displayName()).withStyle(ChatFormatting.GOLD), true);
```
(This is minor polish.)  

Each patch should be tested: after renaming data keys, check old worlds still load or migrate properly (they won’t – might need migration code if needed, or inform players).  

# Tests & CI Recommendations  
- **Unit Tests:** While mod code is tightly coupled to Minecraft, we can still unit-test pure logic. For instance, add JUnit tests for JSON parsing:  
  - Provide example GodDefinition JSON and assert all fields populate correctly (domains list, rival IDs, boss stats).  
  - Test `resolveGod` (command helper) with various strings (`"deus"`, `"runic_gods:velox"`, invalid IDs).  
  - Test `RuneItem` NBT logic (`getGodId`, `setGodId`, `createForGod`).  
  - `OfferingValidator` logic could be tested with sample offerings.  
  - Ensure `GodWorldState` serialization/deserialization via `CompoundTag` round-trips correctly.  

- **Integration Tests:** Use a testing framework like [ForgeTest](https://minecraftforge.readthedocs.io/) or run-headless setup to spawn a minimal world:  
  - Programmatically place a monument block and use `BindingHandler.tryBind` to see if a player becomes bound.  
  - Spawn a boss via `SchematicLoader.init` and `GodWorldState.registerStructure`, then tick the entity and confirm state transitions (Idle→Combat→Enraged).  

- **CI Pipeline:** Configure GitHub Actions (or similar) to:  
  1. Check out the repo and run `./gradlew build` (compiles and runs all Forge annotation processing).  
  2. Run any unit tests (if added).  
  3. Optionally run static analyzers (SpotBugs, CheckStyle) to catch any new issues.  

- **Data Validation:** Include tests to load default JSON from `src/main/resources/data/runic_gods/...` and verify no malformed files.  

No existing tests are in the repo (as typical for mods), so adding these would greatly increase confidence when refactoring.  

# Documentation & Packaging Improvements  
- **README Update:** Overhaul the README to match *Runic Gods* branding, remove outdated pantheon (or move to an “Appendix”), and simplify the descriptions if needed. For example, ensure the Pantheon table matches the current JSON (with 9 gods). Include a basic setup example (e.g. “To bind to a god: craft a Rune via `/runic_gods setrune <god>` or right-click a monument. Use `/runic_gods getstatus` to check progress.”).  

- **Configuration Guide:** The readme’s config section is a bit scattered. Consolidate config info: list the paths under `config/runic_gods/` and explain key options (e.g. boss difficulty, structure spacing).  

- **CHANGELOG:** Maintain a `CHANGELOG.md` or GitHub releases page. Each fix/enhancement should be summarized so pack developers know what changed.  

- **Issue/PR Templates:** Encourage contributors by adding a GitHub issue template (e.g. “Please include mod version, Forge version, steps to reproduce, crash log”) and a PR template that prompts for testing notes.  

- **Versioning:** Adopt semantic versioning tags (if not already). The release in issues shows “1.5.3”. Ensure Maven artifact and JAR name (`spells_n_gods-<version>.jar`) are updated to `runic_gods-<version>.jar` if rebranding, to avoid confusion.  

- **Publishing:** If on CurseForge/Modrinth, double-check metadata (description should match features, icons/screenshots, dependencies listed).  

- **Interactive Docs:** Consider adding a simple Wiki or section in `docs/` explaining the code architecture for modders. (The `docs/library-research.md` is a start but is more dev-only notes.)  

# Changelog-Style Summary of Recommended Commits  
- **fix: unify mod ID/name to runic_gods** – Change README and code references from “Spells n’ Gods”/`sng` to “Runic Gods”/`runic_gods`【9†L0-L3】【3†L42-L45】.  
- **fix: rename worldstate key** – In `GodWorldState`, use `"runic_gods_world_state"` instead of `"sng_world_state"`【39†L12-L20】 to match MODID.  
- **fix: config path update** – Register and document configs under `config/runic_gods/` (adjust folder creation and README)【3†L74-L80】【9†L103-L110】.  
- **chore: remove legacy docs** – Archive or delete `Spells_N_Gods_Pantheon.md` (old lore) and any commented-out code in `library-research.md` if not applicable.  
- **feat: improve /runic_gods commands** – Add colored output and suggestion support to commands (e.g. `/runic_gods setrune`). Minor UI enhancement.  
- **test: add unit tests** – Introduce tests for JSON loading (`GodDefinition.fromJson`), rune binding logic, and worldstate serialization.  
- **ci: setup build workflow** – Add GitHub Actions to compile the mod and run static analysis/tests on each PR.  

Each of the above commits should be atomic and include relevant issue/PR references if tracked. With these fixes and improvements, Runic Gods will be more robust, maintainable, and user-friendly.  

**Sources:** We’ve cited the mod’s own code and docs (e.g. `RunicGodsMod.java`【3†L47-L55】, `GodWorldState.java`【39†L12-L20】) for facts above. All external design suggestions (Patchouli, Flywheel, etc.) come from the mod’s own `docs/library-research.md`【62†L18-L27】 and common best practices. This analysis combined code inspection with expected behavior from the mod descriptions【9†L54-L63】【28†L218-L226】.