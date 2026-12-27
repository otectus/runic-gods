package com.otectus.runic_gods.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.otectus.runic_gods.item.ability.DivineAbilityDefinition;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

public record GodDefinition(
        int schema,
        ResourceLocation id,
        String displayName,
        String gender,
        List<String> domains,
        String philosophy,
        String divineDomain,
        RivalDefinition rivals,
        BindingDefinition binding,
        FavorDefinition favor,
        WorshipDefinition worship,
        JsonObject blessings,
        JsonObject rivalPressure,
        ApostasyDefinition apostasy,
        BossDefinition boss,
        StructureDefinition structure,
        JsonObject localization,
        DivineAbilityDefinition weaponAbility,
        @Nullable ResourceLocation vfxProfile
) {
    public static Optional<GodDefinition> fromJson(ResourceLocation location, JsonObject json) {
        int schema = RunicGodsJsonUtil.getInt(json, "schema", 1);
        String idRaw = RunicGodsJsonUtil.getString(json, "id", location.toString());
        ResourceLocation id = RunicGodsJsonUtil.parseId(idRaw, location);

        String displayName = RunicGodsJsonUtil.getString(json, "display_name", id.getPath());
        String gender = RunicGodsJsonUtil.getString(json, "gender", "unknown");
        List<String> domains = RunicGodsJsonUtil.getStringList(json, "domains");
        String philosophy = RunicGodsJsonUtil.getString(json, "philosophy", "");
        String divineDomain = RunicGodsJsonUtil.getString(json, "divine_domain", "");

        JsonObject rivalsObj = RunicGodsJsonUtil.getObject(json, "rivals");
        RivalDefinition rivals = RivalDefinition.fromJson(rivalsObj);

        JsonObject bindingObj = RunicGodsJsonUtil.getObject(json, "binding");
        BindingDefinition binding = BindingDefinition.fromJson(bindingObj);

        JsonObject favorObj = RunicGodsJsonUtil.getObject(json, "favor");
        FavorDefinition favor = FavorDefinition.fromJson(favorObj);

        JsonObject worshipObj = RunicGodsJsonUtil.getObject(json, "worship");
        WorshipDefinition worship = WorshipDefinition.fromJson(worshipObj);

        JsonObject blessings = RunicGodsJsonUtil.getObject(json, "blessings");
        JsonObject rivalPressure = RunicGodsJsonUtil.getObject(json, "rival_pressure");

        JsonObject apostasyObj = RunicGodsJsonUtil.getObject(json, "apostasy");
        ApostasyDefinition apostasy = ApostasyDefinition.fromJson(apostasyObj);

        JsonObject bossObj = RunicGodsJsonUtil.getObject(json, "boss");
        BossDefinition boss = bossObj != null
                ? BossDefinition.fromJson(bossObj, id, divineDomain)
                : BossDefinition.defaultBoss();

        JsonObject structureObj = RunicGodsJsonUtil.getObject(json, "structure");
        StructureDefinition structure = structureObj != null
                ? StructureDefinition.fromJson(structureObj) : StructureDefinition.defaultStructure();

        JsonObject localization = RunicGodsJsonUtil.getObject(json, "localization");

        JsonObject weaponAbilityObj = RunicGodsJsonUtil.getObject(json, "weapon_ability");
        DivineAbilityDefinition weaponAbility = DivineAbilityDefinition.fromJson(weaponAbilityObj);
        String vfxRaw = RunicGodsJsonUtil.getString(json, "vfx_profile", "");
        ResourceLocation vfxProfile = vfxRaw.isBlank() ? null : ResourceLocation.tryParse(vfxRaw);
        if (!vfxRaw.isBlank() && (vfxProfile == null || vfxRaw.length() > 256)) {
            throw new JsonParseException("Invalid key 'vfx_profile': expected a resource id of at most 256 characters");
        }

        return Optional.of(new GodDefinition(
                schema,
                id,
                displayName,
                gender,
                domains,
                philosophy,
                divineDomain,
                rivals,
                binding,
                favor,
                worship,
                blessings != null ? blessings.deepCopy() : new JsonObject(),
                rivalPressure != null ? rivalPressure.deepCopy() : new JsonObject(),
                apostasy,
                boss,
                structure,
                localization != null ? localization.deepCopy() : new JsonObject(),
                weaponAbility,
                vfxProfile
        ));
    }

    /**
     * The GeckoLib geometry file for this god's boss rig, in the god's own namespace.
     * Gods that name no {@code boss.rig} land on the shared {@code god_boss} rig,
     * which ships in this mod's namespace, so a datapack god without a resource
     * pack resolves a rig that exists rather than one the client must fall back from.
     */
    public ResourceLocation modelResource() {
        return ResourceLocation.fromNamespaceAndPath(rigNamespace(), "geo/" + boss.rig() + ".geo.json");
    }

    /** The GeckoLib animation file paired with {@link #modelResource()}. */
    public ResourceLocation animationResource() {
        return ResourceLocation.fromNamespaceAndPath(rigNamespace(), "animations/" + boss.rig() + ".animation.json");
    }

    private String rigNamespace() {
        return BossDefinition.DEFAULT_RIG.equals(boss.rig()) ? "runic_gods" : id.getNamespace();
    }

    // --- Existing sub-records (unchanged) ---

    public record RivalDefinition(String primary, String secondary) {
        public static RivalDefinition fromJson(JsonObject json) {
            if (json == null) {
                return new RivalDefinition("", "");
            }
            return new RivalDefinition(
                    RunicGodsJsonUtil.getString(json, "primary", ""),
                    RunicGodsJsonUtil.getString(json, "secondary", "")
            );
        }
    }

    public record BindingDefinition(String runeItem, MonumentBinding monument) {
        public static BindingDefinition fromJson(JsonObject json) {
            if (json == null) {
                return new BindingDefinition("", new MonumentBinding("", "", "", ""));
            }
            String runeItem = RunicGodsJsonUtil.getString(json, "rune_item", "runic_gods:rune");
            JsonObject monumentObj = RunicGodsJsonUtil.getObject(json, "monument");
            return new BindingDefinition(runeItem, MonumentBinding.fromJson(monumentObj));
        }
    }

    public record MonumentBinding(String block, String variant, String statueProfile, String fallbackProfile) {
        public static MonumentBinding fromJson(JsonObject json) {
            if (json == null) {
                return new MonumentBinding("runic_gods:monument", "default", "skin_owner", "MHF_Steve");
            }
            return new MonumentBinding(
                    RunicGodsJsonUtil.getString(json, "block", "runic_gods:monument"),
                    RunicGodsJsonUtil.getString(json, "variant", "default"),
                    RunicGodsJsonUtil.getString(json, "statue_profile", "skin_owner"),
                    RunicGodsJsonUtil.getString(json, "fallback_profile", "MHF_Steve")
            );
        }
    }

    /**
     * @param cap the most favor a player can hold; validated to be at least the
     *            ascendant threshold. Absent means {@link #DEFAULT_CAP}, or the
     *            ascendant threshold when a pack authored a higher one.
     */
    public record FavorDefinition(Thresholds thresholds, double decayPerDay, double cap) {
        public static final double DEFAULT_CAP = 100.0;

        public FavorDefinition(Thresholds thresholds, double decayPerDay) {
            this(thresholds, decayPerDay, Math.max(DEFAULT_CAP, thresholds.ascendant()));
        }

        public static FavorDefinition fromJson(JsonObject json) {
            if (json == null) {
                return new FavorDefinition(new Thresholds(10, 35, 70, 95), 2.0);
            }
            JsonObject thresholdsObj = RunicGodsJsonUtil.getObject(json, "thresholds");
            Thresholds thresholds = Thresholds.fromJson(thresholdsObj);
            double decay = RunicGodsJsonUtil.getDouble(json, "decay_per_day", 2.0);
            double cap = RunicGodsJsonUtil.getDouble(json, "cap",
                    Math.max(DEFAULT_CAP, thresholds.ascendant()));
            return new FavorDefinition(thresholds, decay, cap);
        }
    }

    public record Thresholds(int initiate, int devout, int exalted, int ascendant) {
        public static Thresholds fromJson(JsonObject json) {
            if (json == null) {
                return new Thresholds(10, 35, 70, 95);
            }
            return new Thresholds(
                    RunicGodsJsonUtil.getInt(json, "initiate", 10),
                    RunicGodsJsonUtil.getInt(json, "devout", 35),
                    RunicGodsJsonUtil.getInt(json, "exalted", 70),
                    RunicGodsJsonUtil.getInt(json, "ascendant", 95)
            );
        }
    }

    public record WorshipDefinition(PrayerDefinition prayer, OfferingDefinition offering) {
        public static WorshipDefinition fromJson(JsonObject json) {
            if (json == null) {
                return new WorshipDefinition(new PrayerDefinition(10, 300), new OfferingDefinition(72, true, ""));
            }
            JsonObject prayerObj = RunicGodsJsonUtil.getObject(json, "prayer");
            JsonObject offeringObj = RunicGodsJsonUtil.getObject(json, "offering");
            return new WorshipDefinition(PrayerDefinition.fromJson(prayerObj), OfferingDefinition.fromJson(offeringObj));
        }
    }

    /** @param favor favor granted by one completed prayer (schema 3; 1.0 before) */
    public record PrayerDefinition(int minSeconds, int cooldownSeconds, float favor) {
        public PrayerDefinition(int minSeconds, int cooldownSeconds) {
            this(minSeconds, cooldownSeconds, 1.0f);
        }

        public static PrayerDefinition fromJson(JsonObject json) {
            if (json == null) {
                return new PrayerDefinition(10, 300);
            }
            return new PrayerDefinition(
                    RunicGodsJsonUtil.getInt(json, "min_seconds", 10),
                    RunicGodsJsonUtil.getInt(json, "cooldown_seconds", 300),
                    (float) RunicGodsJsonUtil.getDouble(json, "favor", 1.0)
            );
        }
    }

    /**
     * @param graceHours       Classic: real hours an offering keeps blessings active
     * @param adventurerGrace  Adventurer: online play time the same, e.g. {@code "8h"}; null for the default
     */
    public record OfferingDefinition(int graceHours, boolean diminishingReturns, String validator,
                                     @Nullable JsonElement adventurerGrace) {
        public OfferingDefinition(int graceHours, boolean diminishingReturns, String validator) {
            this(graceHours, diminishingReturns, validator, null);
        }

        public static OfferingDefinition fromJson(JsonObject json) {
            if (json == null) {
                return new OfferingDefinition(72, true, "");
            }
            return new OfferingDefinition(
                    Math.max(0, RunicGodsJsonUtil.getInt(json, "grace_hours", 72)),
                    json.has("diminishing_returns") && json.get("diminishing_returns").getAsBoolean(),
                    RunicGodsJsonUtil.getString(json, "validator", ""),
                    json.has("adventurer_grace") ? json.get("adventurer_grace").deepCopy() : null
            );
        }
    }

    // --- New sub-records for boss encounter system ---

    public record BossDefinition(
            double maxHealth,
            double armor,
            double attackDamage,
            double movementSpeed,
            double knockbackResistance,
            ResourceLocation weaponId,
            ResourceLocation fallbackWeaponId,
            String bossBarColor,
            String bossBarOverlay,
            ResourceLocation skinTexture,
            @Nullable ResourceLocation enragedSkinTexture,
            String rig,
            ResourceLocation combatArchetype,
            ResourceLocation abilityProfile,
            ResourceLocation lootTable,
            double signatureWeaponRepeatChance,
            int signatureWeaponPity,
            List<SpellEntry> spellPool,
            int spellCooldownTicks,
            double leashRadius,
            int respawnDelayTicks,
            List<String> accessories,
            JsonObject phaseConfig,
            JsonObject encounterConfig,
            List<String> spawnTags
    ) {
        /** Applied when a boss definition omits {@code spawn_tags} entirely. */
        public static final List<String> DEFAULT_SPAWN_TAGS = List.of("tower:any");

        /** GeckoLib rig shared by every god that does not name one of its own. */
        public static final String DEFAULT_RIG = "god_boss";

        /** Archetype applied when {@code combat_archetype} is absent. */
        public static final ResourceLocation DEFAULT_ARCHETYPE = ResourceLocation.fromNamespaceAndPath("runic_gods", "melee");
        /** Ability profile applied when {@code ability_profile} is absent and the god has no domain. */
        public static final ResourceLocation DEFAULT_ABILITY_PROFILE = ResourceLocation.fromNamespaceAndPath("runic_gods", "default");

        /** Odds the signature weapon drops on a kill after the first. */
        public static final double DEFAULT_SIGNATURE_WEAPON_REPEAT_CHANCE = 0.25;
        /** Missed rolls after which the signature weapon is handed over regardless. */
        public static final int DEFAULT_SIGNATURE_WEAPON_PITY = 3;

        public static BossDefinition defaultBoss() {
            return new BossDefinition(
                    300.0, 8.0, 10.0, 0.3, 0.5,
                    ResourceLocation.fromNamespaceAndPath("minecraft", "iron_sword"),
                    ResourceLocation.fromNamespaceAndPath("minecraft", "iron_sword"),
                    "purple", "progress",
                    ResourceLocation.fromNamespaceAndPath("runic_gods", "textures/entity/boss_default.png"),
                    null, DEFAULT_RIG,
                    DEFAULT_ARCHETYPE, DEFAULT_ABILITY_PROFILE,
                    ResourceLocation.fromNamespaceAndPath("runic_gods", "entities/god_boss_default"),
                    DEFAULT_SIGNATURE_WEAPON_REPEAT_CHANCE, DEFAULT_SIGNATURE_WEAPON_PITY,
                    List.of(), 35, 32.0, 72000,
                    List.of(), new JsonObject(), new JsonObject(), DEFAULT_SPAWN_TAGS
            );
        }

        /**
         * @param godId        the parent god's id, used to derive the default loot table
         * @param divineDomain the parent god's {@code divine_domain}, used to derive the
         *                     default ability profile
         */
        public static BossDefinition fromJson(JsonObject json, ResourceLocation godId, String divineDomain) {
            if (json == null) return defaultBoss();

            double maxHealth = RunicGodsJsonUtil.getDouble(json, "max_health", 300.0);
            double armor = RunicGodsJsonUtil.getDouble(json, "armor", 8.0);
            double attackDamage = RunicGodsJsonUtil.getDouble(json, "attack_damage", 10.0);
            double movementSpeed = RunicGodsJsonUtil.getDouble(json, "movement_speed", 0.3);
            double knockbackResistance = RunicGodsJsonUtil.getDouble(json, "knockback_resistance", 0.5);
            ResourceLocation weaponId = requiredId(json, "weapon_id", "minecraft:iron_sword");
            ResourceLocation fallbackWeaponId = requiredId(json, "fallback_weapon_id", "minecraft:iron_sword");
            String bossBarColor = RunicGodsJsonUtil.getString(json, "boss_bar_color", "purple");
            String bossBarOverlay = RunicGodsJsonUtil.getString(json, "boss_bar_overlay", "progress");
            ResourceLocation skinTexture = requiredId(json, "skin_texture",
                    "runic_gods:textures/entity/boss_default.png");
            ResourceLocation enragedSkinTexture = optionalId(json, "enraged_skin_texture");
            String rig = RunicGodsJsonUtil.getString(json, "rig", DEFAULT_RIG);

            String domainKey = divineDomain == null ? "" : divineDomain.trim().toLowerCase(Locale.ROOT);
            ResourceLocation combatArchetype = requiredId(json, "combat_archetype",
                    DEFAULT_ARCHETYPE.toString());
            ResourceLocation abilityProfile = requiredId(json, "ability_profile",
                    domainKey.isEmpty() ? DEFAULT_ABILITY_PROFILE.toString() : "runic_gods:" + domainKey);
            String godPath = godId != null ? godId.getPath() : "default";
            ResourceLocation lootTable = requiredId(json, "loot_table",
                    "runic_gods:entities/god_boss_" + godPath);
            double signatureWeaponRepeatChance = RunicGodsJsonUtil.getDouble(json,
                    "signature_weapon_repeat_chance", DEFAULT_SIGNATURE_WEAPON_REPEAT_CHANCE);
            int signatureWeaponPity = RunicGodsJsonUtil.getInt(json,
                    "signature_weapon_pity", DEFAULT_SIGNATURE_WEAPON_PITY);

            List<SpellEntry> spells = new ArrayList<>();
            if (json.has("spell_pool") && json.get("spell_pool").isJsonArray()) {
                JsonArray arr = json.getAsJsonArray("spell_pool");
                for (JsonElement elem : arr) {
                    if (elem.isJsonObject()) {
                        spells.add(SpellEntry.fromJson(elem.getAsJsonObject()));
                    }
                }
            }

            int spellCooldownTicks = RunicGodsJsonUtil.getInt(json, "spell_cooldown_ticks", 35);
            double leashRadius = RunicGodsJsonUtil.getDouble(json, "leash_radius", 32.0);
            int respawnDelayTicks = RunicGodsJsonUtil.getInt(json, "respawn_delay_ticks", 72000);
            List<String> accessories = RunicGodsJsonUtil.getStringList(json, "accessories");
            JsonObject phaseConfig = RunicGodsJsonUtil.getObject(json, "phases");
            JsonObject encounterConfig = RunicGodsJsonUtil.getObject(json, "encounter");
            List<String> spawnTags = json.has("spawn_tags")
                    ? RunicGodsJsonUtil.getStringList(json, "spawn_tags")
                    : DEFAULT_SPAWN_TAGS;

            return new BossDefinition(
                    maxHealth, armor, attackDamage, movementSpeed, knockbackResistance,
                    weaponId, fallbackWeaponId, bossBarColor, bossBarOverlay, skinTexture,
                    enragedSkinTexture, rig, combatArchetype, abilityProfile, lootTable,
                    signatureWeaponRepeatChance, signatureWeaponPity,
                    Collections.unmodifiableList(spells), spellCooldownTicks, leashRadius,
                    respawnDelayTicks,
                    Collections.unmodifiableList(accessories),
                    phaseConfig != null ? phaseConfig.deepCopy() : new JsonObject(),
                    encounterConfig != null ? encounterConfig.deepCopy() : new JsonObject(),
                    Collections.unmodifiableList(spawnTags)
            );
        }

        /** Reads a resource location key, falling back to {@code fallback} when absent. */
        private static ResourceLocation requiredId(JsonObject json, String key, String fallback) {
            String raw = RunicGodsJsonUtil.getString(json, key, fallback);
            ResourceLocation parsed = ResourceLocation.tryParse(raw);
            if (parsed == null) {
                throw new JsonParseException("Invalid resource location for boss key '" + key + "': " + raw);
            }
            return parsed;
        }

        /** Reads an optional resource location key; absent or blank yields {@code null}. */
        @Nullable
        private static ResourceLocation optionalId(JsonObject json, String key) {
            String raw = RunicGodsJsonUtil.getString(json, key, "");
            if (raw.isBlank()) return null;
            ResourceLocation parsed = ResourceLocation.tryParse(raw);
            if (parsed == null) {
                throw new JsonParseException("Invalid resource location for boss key '" + key + "': " + raw);
            }
            return parsed;
        }

        /**
         * Parses {@code spawn_tags} entries of the form {@code "<key>"} or
         * {@code "<key>=<weight>"} into a key to weight map. Malformed or
         * non-positive weights fall back to 1; duplicate keys sum.
         */
        public Map<String, Integer> spawnTagWeights() {
            Map<String, Integer> weights = new HashMap<>();
            for (String raw : spawnTags) {
                if (raw == null) continue;
                String entry = raw.trim();
                if (entry.isEmpty()) continue;
                String key = entry;
                int weight = 1;
                int eq = entry.indexOf('=');
                if (eq >= 0) {
                    key = entry.substring(0, eq).trim();
                    try {
                        weight = Integer.parseInt(entry.substring(eq + 1).trim());
                    } catch (NumberFormatException ex) {
                        weight = 1;
                    }
                    if (weight <= 0) weight = 1;
                }
                if (key.isEmpty()) continue;
                weights.merge(key.toLowerCase(Locale.ROOT), weight, Integer::sum);
            }
            return weights;
        }

        public double enrageHealthPercent() {
            if (phaseConfig.has("enrage_health_percent")) {
                return phaseConfig.get("enrage_health_percent").getAsDouble();
            }
            return 0.25;
        }

        public double enrageDamageMultiplier() {
            if (phaseConfig.has("enrage_damage_multiplier")) {
                return phaseConfig.get("enrage_damage_multiplier").getAsDouble();
            }
            // 1.0 means the final phase adds no second axis; only a datapack that
            // asks for more than 1.0 gets the old stat boost.
            return 1.0;
        }

        public double enrageSpeedMultiplier() {
            if (phaseConfig.has("enrage_speed_multiplier")) {
                return phaseConfig.get("enrage_speed_multiplier").getAsDouble();
            }
            return 1.0;
        }

        // --- Phase config helpers for per-god combat tuning ---

        private int getPhaseInt(String key, int defaultValue) {
            return (int) CombatParameters.read(phaseConfig, key, defaultValue);
        }

        private double getPhaseDouble(String key, double defaultValue) {
            return CombatParameters.read(phaseConfig, key, defaultValue);
        }

        private String getPhaseString(String key, String defaultValue) {
            if (phaseConfig != null && phaseConfig.has(key)) {
                try { return phaseConfig.get(key).getAsString(); }
                catch (Exception e) { return defaultValue; }
            }
            return defaultValue;
        }

        // Leap goal tuning
        public int leapBaseCooldown() { return getPhaseInt("leap_base_cooldown", 80); }
        public int leapEnragedCooldown() { return getPhaseInt("leap_enraged_cooldown", 40); }
        public double leapLandingDamage() { return getPhaseDouble("leap_landing_damage", 8.0); }
        public double leapLandingRadius() { return getPhaseDouble("leap_landing_radius", 4.0); }

        // Shield goal tuning
        public int shieldBaseCooldown() { return getPhaseInt("shield_base_cooldown", 160); }
        public int shieldEnragedCooldown() { return getPhaseInt("shield_enraged_cooldown", 80); }
        public int shieldDurationTicks() { return getPhaseInt("shield_duration", 30); }
        public double shieldPushRadius() { return getPhaseDouble("shield_push_radius", 5.0); }
        public double shieldActivationHealthPercent() { return getPhaseDouble("shield_activation_health_percent", 0.85); }

        // Melee goal tuning
        public int meleeAttackIntervalMin() { return getPhaseInt("melee_attack_interval_min", 8); }
        public int meleeAttackIntervalMax() { return getPhaseInt("melee_attack_interval_max", 16); }

        // Combo animation tuning
        public String combatStyleOverride() { return getPhaseString("combat_style_override", ""); }
        public int comboResetTicks() { return getPhaseInt("combo_reset_ticks", 40); }
        public double meleeAnimSpeedMultiplier() { return getPhaseDouble("melee_anim_speed_multiplier", 1.0); }

        // Spellcasting goal tuning
        public double spellMaxRange() { return getPhaseDouble("spell_max_range", 16.0); }

        // Ranged attack goal tuning (bow/crossbow bosses)
        public int rangedAttackCooldown() { return getPhaseInt("ranged_attack_cooldown", 40); }
        public int rangedEnragedCooldown() { return getPhaseInt("ranged_enraged_cooldown", 25); }
        public double rangedBonusDamage() { return getPhaseDouble("ranged_bonus_damage", 4.0); }

        // Final phase pacing
        public int phaseTransitionTicks() { return getPhaseInt("phase_transition_ticks", 30); }
        public double finalPhaseActionRateMultiplier() {
            return getPhaseDouble("final_phase_action_rate_multiplier", 1.2);
        }

        // --- Encounter config helpers for the controller's own pacing ---

        /** An integer from the boss's {@code encounter} block, or the rule's own default. */
        public int getEncounterInt(String key, int defaultValue) {
            return (int) CombatParameters.read(encounterConfig, key, defaultValue);
        }

        /** A double from the boss's {@code encounter} block, or the rule's own default. */
        public double getEncounterDouble(String key, double defaultValue) {
            return CombatParameters.read(encounterConfig, key, defaultValue);
        }

        /** A string from the boss's {@code encounter} block, or the rule's own default. */
        public String getEncounterString(String key, String defaultValue) {
            if (encounterConfig != null && encounterConfig.has(key)) {
                try { return encounterConfig.get(key).getAsString(); }
                catch (Exception e) { return defaultValue; }
            }
            return defaultValue;
        }

        /** How long the goal layer gets when the profile declines to pick an action. */
        public int goalWindowTicks() { return getEncounterInt("goal_window_ticks", 40); }
        /** Ticks without a target before the boss goes dormant again. */
        public int disengageTicks() { return getEncounterInt("disengage_ticks", 100); }
    }

    /**
     * One entry of a boss spell pool. The timing fields drive the
     * telegraph/execute/recovery pipeline in {@code SpellcastingGoal}.
     */
    public record SpellEntry(
            String spellId,
            int minLevel,
            int maxLevel,
            int weight,
            double range,
            int telegraphTicks,
            boolean requiresLosAtRelease,
            String tracking,
            boolean interruptible,
            int recoveryTicks,
            @Nullable ResourceLocation fallbackAbility
    ) {
        /** Aim mode: follow the live target position. */
        public static final String TRACKING_TARGET = "target";
        /** Aim mode: fire at the position the target held when the cast started. */
        public static final String TRACKING_LOCKED_POSITION = "locked_position";
        /** Aim mode: fire at the boss itself (self-centred actions). */
        public static final String TRACKING_NONE = "none";

        public static SpellEntry fromJson(JsonObject json) {
            if (json == null) {
                return new SpellEntry("", 1, 1, 1, 16.0, 15, false, TRACKING_TARGET, false, 0, null);
            }
            String fallbackRaw = RunicGodsJsonUtil.getString(json, "fallback_ability", "");
            ResourceLocation fallbackAbility = null;
            if (!fallbackRaw.isBlank()) {
                fallbackAbility = ResourceLocation.tryParse(fallbackRaw);
                if (fallbackAbility == null) {
                    throw new JsonParseException(
                            "Invalid resource location for spell key 'fallback_ability': " + fallbackRaw);
                }
            }
            return new SpellEntry(
                    RunicGodsJsonUtil.getString(json, "spell_id", ""),
                    RunicGodsJsonUtil.getInt(json, "min_level", 1),
                    RunicGodsJsonUtil.getInt(json, "max_level", 1),
                    RunicGodsJsonUtil.getInt(json, "weight", 1),
                    RunicGodsJsonUtil.getDouble(json, "range", 16.0),
                    RunicGodsJsonUtil.getInt(json, "telegraph_ticks", 15),
                    json.has("requires_los_at_release")
                            && json.get("requires_los_at_release").getAsBoolean(),
                    RunicGodsJsonUtil.getString(json, "tracking", TRACKING_TARGET),
                    json.has("interruptible") && json.get("interruptible").getAsBoolean(),
                    RunicGodsJsonUtil.getInt(json, "recovery_ticks", 0),
                    fallbackAbility
            );
        }
    }

    public record StructureDefinition(
            String templateId,
            String biomeTag,
            int searchRadius,
            int minDistFromSpawn,
            int size
    ) {
        public static StructureDefinition defaultStructure() {
            return new StructureDefinition("", "", 10000, 1000, 16);
        }

        public static StructureDefinition fromJson(JsonObject json) {
            if (json == null) return defaultStructure();
            return new StructureDefinition(
                    RunicGodsJsonUtil.getString(json, "template_id", ""),
                    RunicGodsJsonUtil.getString(json, "biome_tag", ""),
                    RunicGodsJsonUtil.getInt(json, "search_radius", 10000),
                    RunicGodsJsonUtil.getInt(json, "min_dist_from_spawn", 1000),
                    RunicGodsJsonUtil.getInt(json, "size", 16)
            );
        }
    }
}
