package com.otectus.runic_gods.data.validation;

import net.minecraft.core.registries.BuiltInRegistries;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.otectus.runic_gods.capability.DivineTier;
import com.otectus.runic_gods.data.ApostasyDefinition;
import com.otectus.runic_gods.data.CompiledGod;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.OfferingValidatorDefinition;
import com.otectus.runic_gods.devotion.DevotionCompiler;
import com.otectus.runic_gods.devotion.DevotionDefinition;
import com.otectus.runic_gods.effect.BlessingCompiler;
import com.otectus.runic_gods.item.ability.DivineAbilityRegistry;
import com.otectus.runic_gods.monument.MonumentAbilityExecutor;
import com.otectus.runic_gods.monument.RitualDeclaration;
import com.otectus.runic_gods.offering.OfferingValidator;
import com.otectus.runic_gods.offering.OfferingValidatorRegistry;
import com.otectus.runic_gods.util.Durations;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.ai.attributes.Attribute;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The worship half of semantic validation, run on a reload's candidate content
 * before anything is published.
 *
 * {@link GodDefinitionValidator} checks the boss; this checks everything a
 * player touches - favor thresholds and cap, prayer and grace numbers, the
 * offering validator a god names and the rules inside it, every blessing
 * effect of every tier, every monument ritual, the weapon ability, and the
 * apostasy curse, scars and trial. It compiles what passes into the immutable
 * {@link CompiledGod} records gameplay reads, and reports the rest as
 * diagnostics with a JSON path, so strict mode can refuse the whole reload.
 */
public final class ContentCompiler {

    /** Registry and handler lookups, injectable so the rules run in unit tests. */
    public interface Lookups {
        BlessingCompiler.Registries registries();

        boolean entityType(ResourceLocation id);

        boolean ritualType(String type);

        boolean weaponAbilityType(String type);

        /** False for test lookups that do not model the mob effect registry. */
        default boolean checksEffects() {
            return true;
        }

        /** Whether an item id is registered; tests that do not model items accept everything. */
        default boolean item(ResourceLocation id) {
            return true;
        }

        static Lookups production() {
            BlessingCompiler.Registries registries = BlessingCompiler.Registries.production();
            return new Lookups() {
                @Override
                public BlessingCompiler.Registries registries() {
                    return registries;
                }

                @Override
                public boolean entityType(ResourceLocation id) {
                    return BuiltInRegistries.ENTITY_TYPE.containsKey(id);
                }

                @Override
                public boolean ritualType(String type) {
                    return MonumentAbilityExecutor.knownTypes().contains(type);
                }

                @Override
                public boolean weaponAbilityType(String type) {
                    return DivineAbilityRegistry.has(type);
                }

                @Override
                public boolean item(ResourceLocation id) {
                    return BuiltInRegistries.ITEM.containsKey(id);
                }
            };
        }

        /** Accepts every reference; for tests that exercise the reload mechanics, not the registries. */
        static Lookups permissive() {
            return new Lookups() {
                @Override
                public BlessingCompiler.Registries registries() {
                    return new BlessingCompiler.Registries() {
                        @Override
                        public Attribute attribute(ResourceLocation id) {
                            return null;
                        }

                        @Override
                        public MobEffect effect(ResourceLocation id) {
                            return null;
                        }
                    };
                }

                @Override
                public boolean entityType(ResourceLocation id) {
                    return true;
                }

                @Override
                public boolean ritualType(String type) {
                    return true;
                }

                @Override
                public boolean weaponAbilityType(String type) {
                    return true;
                }

                @Override
                public boolean checksEffects() {
                    return false;
                }
            };
        }
    }

    /** What one compile produced. Only error-free gods and validators are present. */
    public record Result(Map<ResourceLocation, CompiledGod> gods,
                         Map<ResourceLocation, OfferingValidator> validators,
                         List<Diagnostic> diagnostics) {
        public boolean hasErrors() {
            return diagnostics.stream().anyMatch(Diagnostic::isError);
        }
    }

    private static final long MAX_COOLDOWN_TICKS = 20L * 86400L * 365L;

    private final Lookups lookups;

    public ContentCompiler(Lookups lookups) {
        this.lookups = lookups;
    }

    public Result compile(Map<ResourceLocation, GodDefinition> gods,
                          Map<ResourceLocation, OfferingValidatorDefinition> validatorDefinitions) {
        return compile(gods, validatorDefinitions, Map.of());
    }

    /**
     * Compiles gods, their offering validators and their devotion files. A god
     * whose devotion file fails keeps compiling without devotion only in
     * permissive (non-strict) mode; the diagnostics carry the file's id.
     */
    public Result compile(Map<ResourceLocation, GodDefinition> gods,
                          Map<ResourceLocation, OfferingValidatorDefinition> validatorDefinitions,
                          Map<ResourceLocation, JsonElement> devotionFiles) {
        List<Diagnostic> diagnostics = new ArrayList<>();
        DevotionCompiler devotionCompiler = new DevotionCompiler(new DevotionCompiler.Lookups() {
            @Override
            public boolean item(ResourceLocation id) {
                return lookups.item(id);
            }

            @Override
            public boolean effect(ResourceLocation id) {
                return !lookups.checksEffects() || lookups.registries().effect(id) != null;
            }
        });
        Map<ResourceLocation, DevotionDefinition> devotion =
                devotionCompiler.compileAll(devotionFiles, gods.keySet(), diagnostics);
        Map<ResourceLocation, OfferingValidator> validators = new HashMap<>();
        for (var entry : validatorDefinitions.entrySet()) {
            List<Diagnostic> found = new ArrayList<>();
            OfferingValidator compiled = OfferingValidatorRegistry.compile(entry.getKey(), entry.getValue(), found);
            diagnostics.addAll(found);
            if (compiled != null && found.stream().noneMatch(Diagnostic::isError)) {
                validators.put(entry.getKey(), compiled);
            }
        }

        Map<ResourceLocation, CompiledGod> compiledGods = new HashMap<>();
        for (var entry : gods.entrySet()) {
            List<Diagnostic> found = new ArrayList<>();
            CompiledGod compiled = compileGod(entry.getValue(), gods.keySet(), validatorDefinitions.keySet(),
                    validators.keySet(), devotion.get(entry.getKey()), found);
            diagnostics.addAll(found);
            if (compiled != null && found.stream().noneMatch(Diagnostic::isError)) {
                compiledGods.put(entry.getKey(), compiled);
            }
        }
        return new Result(Map.copyOf(compiledGods), Map.copyOf(validators), List.copyOf(diagnostics));
    }

    CompiledGod compileGod(GodDefinition def, Set<ResourceLocation> godIds, Set<ResourceLocation> declaredValidators,
                           Set<ResourceLocation> usableValidators, List<Diagnostic> out) {
        return compileGod(def, godIds, declaredValidators, usableValidators, null, out);
    }

    CompiledGod compileGod(GodDefinition def, Set<ResourceLocation> godIds, Set<ResourceLocation> declaredValidators,
                           Set<ResourceLocation> usableValidators, DevotionDefinition devotion, List<Diagnostic> out) {
        ResourceLocation id = def.id();

        // --- Favor ---
        GodDefinition.Thresholds t = def.favor().thresholds();
        if (!(t.initiate() > 0 && t.initiate() < t.devout() && t.devout() < t.exalted() && t.exalted() < t.ascendant())) {
            out.add(Diagnostic.error(id, "favor.thresholds",
                    "must be positive and strictly increasing, got " + t.initiate() + "/" + t.devout() + "/"
                            + t.exalted() + "/" + t.ascendant()));
        }
        double cap = def.favor().cap();
        if (!Double.isFinite(cap) || cap < t.ascendant() || cap > 100000) {
            out.add(Diagnostic.error(id, "favor.cap", "must be at least the ascendant threshold and at most 100000, got " + cap));
        }
        double decay = def.favor().decayPerDay();
        if (!Double.isFinite(decay) || decay < 0 || decay > 1000) {
            out.add(Diagnostic.error(id, "favor.decay_per_day", "must be finite and between 0 and 1000, got " + decay));
        }

        // --- Worship ---
        GodDefinition.PrayerDefinition prayer = def.worship().prayer();
        if (prayer.minSeconds() < 1 || prayer.minSeconds() > 600) {
            out.add(Diagnostic.error(id, "worship.prayer.min_seconds", "must be between 1 and 600, got " + prayer.minSeconds()));
        }
        if (prayer.cooldownSeconds() < 0 || prayer.cooldownSeconds() > 86400) {
            out.add(Diagnostic.error(id, "worship.prayer.cooldown_seconds", "must be between 0 and 86400"));
        }
        if (!Float.isFinite(prayer.favor()) || prayer.favor() < 0 || prayer.favor() > 100) {
            out.add(Diagnostic.error(id, "worship.prayer.favor", "must be between 0 and 100, got " + prayer.favor()));
        }
        GodDefinition.OfferingDefinition offering = def.worship().offering();
        if (offering.graceHours() > 8760) {
            out.add(Diagnostic.error(id, "worship.offering.grace_hours", "must be at most 8760"));
        }
        long adventurerGrace = CompiledGod.DEFAULT_ADVENTURER_GRACE_TICKS;
        if (offering.adventurerGrace() != null) {
            Durations.Parsed parsed = Durations.parse(offering.adventurerGrace(), MAX_COOLDOWN_TICKS);
            if (parsed == null || parsed.ticks() <= 0) {
                out.add(Diagnostic.error(id, "worship.offering.adventurer_grace",
                        "must be a positive duration such as \"8h\" or \"90m\""));
            } else {
                adventurerGrace = parsed.ticks();
            }
        }
        ResourceLocation validatorId = OfferingValidatorRegistry.resolveIdIn(offering.validator(), id.getNamespace(),
                declaredValidators);
        if (offering.validator() == null || offering.validator().isEmpty()) {
            out.add(Diagnostic.error(id, "worship.offering.validator", "is missing; every god needs an offering route"));
        } else if (validatorId == null || !declaredValidators.contains(validatorId)) {
            out.add(Diagnostic.error(id, "worship.offering.validator", "names no loaded offering validator: "
                    + offering.validator()));
        } else if (!usableValidators.contains(validatorId)) {
            out.add(Diagnostic.error(id, "worship.offering.validator", "names validator " + validatorId
                    + ", which failed its own validation"));
        } else if (offering.validator().indexOf(':') < 0 && !validatorId.getNamespace().equals(id.getNamespace())) {
            out.add(Diagnostic.warn(id, "worship.offering.validator", "bare id '" + offering.validator()
                    + "' resolved to " + validatorId + "; write the namespace explicitly"));
        }

        // --- Rivals ---
        for (String rival : List.of(def.rivals().primary(), def.rivals().secondary())) {
            if (rival == null || rival.isEmpty()) continue;
            ResourceLocation rivalId = com.otectus.runic_gods.util.RunicIds.tryResolve(rival, id.getNamespace()).orElse(null);
            if (rivalId == null || !godIds.contains(rivalId)) {
                out.add(Diagnostic.warn(id, "rivals", "rival '" + rival + "' is not a loaded god"));
            }
        }

        // --- Blessings and rituals ---
        BlessingCompiler.Result blessings = BlessingCompiler.compile(id, def.blessings(), lookups.registries());
        out.addAll(blessings.diagnostics());
        Map<DivineTier, RitualDeclaration> rituals = compileRituals(id, def.blessings(), out);

        // --- Weapon ability ---
        if (def.weaponAbility() != null && !lookups.weaponAbilityType(def.weaponAbility().type())) {
            out.add(Diagnostic.error(id, "weapon_ability.type", "no registered weapon ability '"
                    + def.weaponAbility().type() + "'"));
        }

        // --- Apostasy ---
        validateApostasy(id, def.apostasy(), out);

        return new CompiledGod(id, blessings.blessings(), rituals, validatorId, prayer.favor(),
                Math.max(0, offering.graceHours()) * 3_600_000L, adventurerGrace, devotion);
    }

    private Map<DivineTier, RitualDeclaration> compileRituals(ResourceLocation id, JsonObject blessings,
                                                             List<Diagnostic> out) {
        Map<DivineTier, RitualDeclaration> rituals = new EnumMap<>(DivineTier.class);
        if (blessings == null) return rituals;
        for (DivineTier tier : DivineTier.values()) {
            if (tier.getLevel() <= 0) continue;
            JsonElement tierElement = blessings.get(tier.getTierKey());
            if (tierElement == null || !tierElement.isJsonObject()) continue;
            JsonElement abilityElement = tierElement.getAsJsonObject().get("monument_ability");
            if (abilityElement == null) continue;
            String where = "blessings." + tier.getTierKey() + ".monument_ability";
            if (!abilityElement.isJsonObject()) {
                out.add(Diagnostic.error(id, where, "must be an object"));
                continue;
            }
            JsonObject ability = abilityElement.getAsJsonObject();
            String type = ability.has("type") && ability.get("type").isJsonPrimitive()
                    ? ability.get("type").getAsString() : null;
            if (type == null || !lookups.ritualType(type)) {
                out.add(Diagnostic.error(id, where + ".type", "no registered ritual '" + type + "'"));
                continue;
            }
            Durations.Parsed classic = Durations.parse(ability.get("cooldown"), MAX_COOLDOWN_TICKS);
            if (ability.has("cooldown") && classic == null) {
                out.add(Diagnostic.error(id, where + ".cooldown", "must be a duration such as \"24h\" (or legacy seconds)"));
                continue;
            }
            long classicTicks = classic == null ? 20L * 86400L : classic.ticks();
            if (classic != null && classic.legacyNumber()) {
                out.add(Diagnostic.warn(id, where + ".cooldown", "numeric cooldown read as seconds; write \""
                        + Durations.format(classicTicks) + "\" instead"));
            }
            long adventurerTicks = RitualDeclaration.defaultAdventurerTicks(classicTicks);
            if (ability.has("adventurer_cooldown")) {
                Durations.Parsed adventurer = Durations.parse(ability.get("adventurer_cooldown"), MAX_COOLDOWN_TICKS);
                if (adventurer == null) {
                    out.add(Diagnostic.error(id, where + ".adventurer_cooldown", "must be a duration such as \"20m\""));
                    continue;
                }
                adventurerTicks = adventurer.ticks();
            }
            rituals.put(tier, new RitualDeclaration(tier, type, classicTicks, adventurerTicks, ability.deepCopy()));
        }
        return rituals;
    }

    private void validateApostasy(ResourceLocation id, ApostasyDefinition apostasy, List<Diagnostic> out) {
        ApostasyDefinition.CurseDefinition curse = apostasy.latentCurse();
        for (int i = 0; i < curse.effects().size(); i++) {
            ResourceLocation effectId = ResourceLocation.tryParse(curse.effects().get(i).effectId());
            if (lookups.checksEffects() && (effectId == null || lookups.registries().effect(effectId) == null)) {
                out.add(Diagnostic.error(id, "apostasy.latent_curse.effects[" + i + "]",
                        "unknown mob effect '" + curse.effects().get(i).effectId() + "'"));
            }
            int amplifier = curse.effects().get(i).amplifier();
            if (amplifier < 0 || amplifier > 9) {
                out.add(Diagnostic.error(id, "apostasy.latent_curse.effects[" + i + "].amplifier", "must be 0..9"));
            }
        }
        range(out, id, "apostasy.latent_curse.damage_multiplier", curse.damageMultiplier(), 1, 10);
        range(out, id, "apostasy.latent_curse.hunger_drain", curse.hungerDrain(), 1, 10);
        range(out, id, "apostasy.latent_curse.duration_hours", curse.durationHours(), 0, 8760);
        ApostasyDefinition.ScarModifiers scars = apostasy.scarModifiers();
        range(out, id, "apostasy.scar_modifiers.health_reduction", scars.healthReduction(), 0, 0.5);
        range(out, id, "apostasy.scar_modifiers.xp_penalty", scars.xpPenaltyBase(), 0, 0.9);
        range(out, id, "apostasy.scar_modifiers.death_penalty_increase", scars.deathPenaltyIncrease(), 0, 1);
        range(out, id, "apostasy.scar_modifiers.luck_reduction", scars.luckReduction(), 0, 10);
        range(out, id, "apostasy.scar_modifiers.durability_penalty", scars.durabilityPenalty(), 0, 1);
        for (int phase = 1; phase <= 3; phase++) {
            ApostasyDefinition.PhaseConfig config = apostasy.trials().getPhase(phase);
            if (config == null) continue;
            String where = "apostasy.trials.phase_" + phase;
            range(out, id, where + ".duration_seconds", config.durationSeconds(), 1, 3600);
            range(out, id, where + ".pursuer_count", config.pursuerCount(), 0, 16);
            if (config.pursuerType() != null) {
                ResourceLocation type = ResourceLocation.tryParse(config.pursuerType());
                if (type == null || !lookups.entityType(type)) {
                    out.add(Diagnostic.error(id, where + ".pursuer_type", "unknown entity type '" + config.pursuerType() + "'"));
                }
            }
        }
    }

    public static ContentCompiler permissive() {
        return new ContentCompiler(Lookups.permissive());
    }

    private static void range(List<Diagnostic> out, ResourceLocation id, String key, double value, double min, double max) {
        if (!Double.isFinite(value) || value < min || value > max) {
            out.add(Diagnostic.error(id, key, "must be finite and between " + min + " and " + max + ", got " + value));
        }
    }
}
