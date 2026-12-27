package com.otectus.runic_gods.effect;

import net.minecraft.core.registries.BuiltInRegistries;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.otectus.runic_gods.capability.DivineTier;
import com.otectus.runic_gods.data.validation.Diagnostic;
import com.otectus.runic_gods.effect.effects.AttributeTierEffect;
import com.otectus.runic_gods.effect.effects.ConditionalCombatEffect;
import com.otectus.runic_gods.effect.effects.CooldownReductionEffect;
import com.otectus.runic_gods.effect.effects.DeathPenaltyReductionEffect;
import com.otectus.runic_gods.effect.effects.DurabilityMultiplierEffect;
import com.otectus.runic_gods.effect.effects.HarvestBonusEffect;
import com.otectus.runic_gods.effect.effects.LuckManipulationEffect;
import com.otectus.runic_gods.effect.effects.NourishmentEffect;
import com.otectus.runic_gods.effect.effects.PassiveRegenEffect;
import com.otectus.runic_gods.effect.effects.PotionTierEffect;
import com.otectus.runic_gods.effect.effects.TradeEfficiencyEffect;
import com.otectus.runic_gods.effect.effects.TransgressionEffect;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Turns a god's {@code blessings} block into typed, immutable effects once per
 * reload, so nothing parses JSON when a player's tier changes.
 *
 * Every entry is held to a schema: a known type, known keys, finite numbers in
 * range, an existing attribute or mob effect, a real condition. Anything else
 * is a diagnostic. A value that used to be silently ignored - Nyxara's
 * {@code percent}, Meridian's {@code discount}, a condition with no enum
 * constant - is either migrated by a documented alias or refused, never
 * substituted with a different effect.
 *
 * Each effect has a stable identity ({@code <god>/<type>[/<target>]} unless the
 * entry names its own {@code id}). A higher tier replaces an entry with the same
 * identity; an {@code always_on} lower-tier entry is carried upward; attribute
 * modifier UUIDs derive from the identity, never from a mutable amount.
 */
public final class BlessingCompiler {

    /** Registry lookups, injectable so the rules run in a unit test. */
    public interface Registries {
        @Nullable Attribute attribute(ResourceLocation id);

        @Nullable MobEffect effect(ResourceLocation id);

        static Registries production() {
            return new Registries() {
                @Override
                public Attribute attribute(ResourceLocation id) {
                    return BuiltInRegistries.ATTRIBUTE.get(id);
                }

                @Override
                public MobEffect effect(ResourceLocation id) {
                    return BuiltInRegistries.MOB_EFFECT.containsKey(id) ? BuiltInRegistries.MOB_EFFECT.get(id) : null;
                }
            };
        }
    }

    /**
     * One compiled blessing effect.
     *
     * @param summaryKey translation key of a one-line description
     * @param summaryArgs the numbers that description shows, already formatted
     */
    public record CompiledEffect(ResourceLocation id, String type, boolean alwaysOn, boolean additive,
                                 TierEffect effect, String summaryKey, List<String> summaryArgs) {
        public CompiledEffect {
            summaryArgs = List.copyOf(summaryArgs);
        }
    }

    /** Every tier's declared effects, and the composition rule that turns them into a snapshot. */
    public record CompiledBlessings(Map<DivineTier, List<CompiledEffect>> declared) {
        public static final CompiledBlessings EMPTY = new CompiledBlessings(Map.of());

        public CompiledBlessings {
            Map<DivineTier, List<CompiledEffect>> copy = new EnumMap<>(DivineTier.class);
            declared.forEach((tier, effects) -> copy.put(tier, List.copyOf(effects)));
            declared = java.util.Collections.unmodifiableMap(copy);
        }

        /**
         * The effects in force at {@code tier}: that tier's own entries, then any
         * lower-tier {@code always_on} entry whose identity the tier did not
         * replace. An {@code additive} pair keeps both.
         */
        public List<CompiledEffect> effectiveFor(DivineTier tier) {
            if (tier.getLevel() <= 0) {
                return List.of();
            }
            Map<String, CompiledEffect> composed = new LinkedHashMap<>();
            for (CompiledEffect own : declared.getOrDefault(tier, List.of())) {
                composed.put(own.id().toString(), own);
            }
            for (DivineTier lower : DivineTier.values()) {
                if (lower.getLevel() <= 0 || lower.getLevel() >= tier.getLevel()) {
                    continue;
                }
                for (CompiledEffect carried : declared.getOrDefault(lower, List.of())) {
                    if (!carried.alwaysOn()) {
                        continue;
                    }
                    String key = carried.id().toString();
                    CompiledEffect present = composed.get(key);
                    if (present == null) {
                        composed.put(key, carried);
                    } else if (present.additive() && carried.additive()) {
                        composed.put(key + "#" + lower.getTierKey(), carried);
                    }
                }
            }
            return List.copyOf(composed.values());
        }

        public List<TierEffect> effectsFor(DivineTier tier) {
            List<TierEffect> effects = new ArrayList<>();
            for (CompiledEffect compiled : effectiveFor(tier)) {
                effects.add(compiled.effect());
            }
            return effects;
        }
    }

    public record Result(CompiledBlessings blessings, List<Diagnostic> diagnostics) {
    }

    private static final Set<String> COMMON_KEYS = Set.of("type", "id", "always_on", "stacking", "comment", "_comment");

    private static final Map<String, Set<String>> TYPE_KEYS = Map.ofEntries(
            Map.entry("potion_effect", Set.of("effect_id", "effect", "amplifier", "ambient")),
            Map.entry("attribute_modifier", Set.of("attribute", "amount", "value", "operation", "name")),
            Map.entry("durability_multiplier", Set.of("multiplier")),
            Map.entry("conditional_combat", Set.of("condition", "damage_bonus", "damage_resistance", "speed_bonus")),
            Map.entry("passive_regen", Set.of("heal_per_second", "base_rate", "scales_with_environment", "requires_satiation")),
            Map.entry("death_penalty_reduction", Set.of("xp_retention", "item_retention", "keep_hotbar", "keep_armor")),
            Map.entry("death_penalty", Set.of("xp_retention", "item_retention", "keep_hotbar", "keep_armor")),
            Map.entry("cooldown_reduction", Set.of("multiplier", "percent", "speed_bonus", "stacks_on_action", "max_stacks")),
            Map.entry("trade_efficiency", Set.of("trade_discount", "discount", "experience_bonus", "suppress_negative", "efficiency")),
            Map.entry("luck_manipulation", Set.of("luck_amplifier", "critical_proc_chance", "bonus_drop_chance", "volatility")),
            Map.entry("transgression", Set.of("transgression_type", "amplifier", "side_effect_intensity")),
            Map.entry("nourishment", Set.of("interval_seconds", "max_food", "amount")),
            Map.entry("harvest_bonus", Set.of("chance")),
            Map.entry("reactive_effects", Set.of("trigger", "cooldown_seconds", "effects")),
            Map.entry("experience_bonus", Set.of("fraction")));

    private BlessingCompiler() {
    }

    public static Set<String> knownTypes() {
        return TYPE_KEYS.keySet();
    }

    public static Result compile(ResourceLocation godId, @Nullable JsonObject blessings, Registries registries) {
        List<Diagnostic> diagnostics = new ArrayList<>();
        Map<DivineTier, List<CompiledEffect>> declared = new EnumMap<>(DivineTier.class);
        if (blessings == null) {
            return new Result(CompiledBlessings.EMPTY, diagnostics);
        }
        for (String key : blessings.keySet()) {
            boolean known = false;
            for (DivineTier tier : DivineTier.values()) {
                if (tier.getLevel() > 0 && tier.getTierKey().equals(key)) known = true;
            }
            if (!known) {
                diagnostics.add(Diagnostic.error(godId, "blessings." + key, "is not a tier (initiate, devout, exalted, ascendant)"));
            }
        }
        for (DivineTier tier : DivineTier.values()) {
            if (tier.getLevel() <= 0) continue;
            String tierKey = tier.getTierKey();
            JsonElement tierElement = blessings.get(tierKey);
            if (tierElement == null) continue;
            String where = "blessings." + tierKey;
            if (!tierElement.isJsonObject()) {
                diagnostics.add(Diagnostic.error(godId, where, "must be an object"));
                continue;
            }
            JsonObject tierData = tierElement.getAsJsonObject();
            for (String key : tierData.keySet()) {
                if (!Set.of("effects", "monument_ability", "comment", "_comment").contains(key)) {
                    diagnostics.add(Diagnostic.error(godId, where + "." + key, "unknown key"));
                }
            }
            JsonElement effectsElement = tierData.get("effects");
            if (effectsElement == null) continue;
            if (!effectsElement.isJsonArray()) {
                diagnostics.add(Diagnostic.error(godId, where + ".effects", "must be an array"));
                continue;
            }
            JsonArray array = effectsElement.getAsJsonArray();
            if (array.size() > 32) {
                diagnostics.add(Diagnostic.error(godId, where + ".effects", "at most 32 effects per tier"));
            }
            List<CompiledEffect> effects = new ArrayList<>();
            Set<String> ids = new java.util.HashSet<>();
            for (int i = 0; i < array.size(); i++) {
                String entryWhere = where + ".effects[" + i + "]";
                JsonElement element = array.get(i);
                if (!element.isJsonObject()) {
                    diagnostics.add(Diagnostic.error(godId, entryWhere, "must be an object"));
                    continue;
                }
                CompiledEffect compiled = compileEntry(godId, element.getAsJsonObject(), entryWhere, registries, diagnostics);
                if (compiled == null) continue;
                if (!ids.add(compiled.id().toString())) {
                    diagnostics.add(Diagnostic.error(godId, entryWhere + ".id",
                            "duplicate effect identity " + compiled.id() + " in one tier; give one entry an explicit \"id\""));
                    continue;
                }
                effects.add(compiled);
            }
            declared.put(tier, effects);
        }
        CompiledBlessings compiled = new CompiledBlessings(declared);
        // Two entries in force at once must not fight over one vanilla mob effect:
        // the later application would overwrite the earlier, and removing either
        // would strip both.
        for (DivineTier tier : DivineTier.values()) {
            if (tier.getLevel() <= 0) continue;
            Map<String, ResourceLocation> claimed = new java.util.HashMap<>();
            for (CompiledEffect effect : compiled.effectiveFor(tier)) {
                String mobEffect = appliedMobEffect(effect.effect());
                if (mobEffect == null) continue;
                ResourceLocation other = claimed.putIfAbsent(mobEffect, effect.id());
                if (other != null) {
                    diagnostics.add(Diagnostic.error(godId, "blessings." + tier.getTierKey(),
                            other + " and " + effect.id() + " both apply " + mobEffect + "; keep one"));
                }
            }
        }
        return new Result(compiled, diagnostics);
    }

    @Nullable
    static CompiledEffect compileEntry(ResourceLocation godId, JsonObject obj, String where, Registries registries,
                                       List<Diagnostic> diagnostics) {
        String type = string(obj, "type");
        if (type == null) {
            diagnostics.add(Diagnostic.error(godId, where + ".type", "is missing"));
            return null;
        }
        Set<String> allowed = TYPE_KEYS.get(type);
        if (allowed == null) {
            diagnostics.add(Diagnostic.error(godId, where + ".type", "unknown effect type '" + type + "', known: "
                    + new java.util.TreeSet<>(TYPE_KEYS.keySet())));
            return null;
        }
        for (String key : obj.keySet()) {
            if (!COMMON_KEYS.contains(key) && !allowed.contains(key)) {
                diagnostics.add(Diagnostic.error(godId, where + "." + key, "unknown key for " + type));
            }
        }
        boolean alwaysOn = bool(obj, "always_on", false, godId, where, diagnostics);
        String stacking = string(obj, "stacking");
        boolean additive = false;
        if (stacking != null) {
            if (stacking.equals("additive")) {
                additive = true;
                if (!type.equals("attribute_modifier") && !type.equals("passive_regen")) {
                    diagnostics.add(Diagnostic.error(godId, where + ".stacking",
                            "additive stacking is only defined for attribute_modifier and passive_regen"));
                    return null;
                }
            } else if (!stacking.equals("replace")) {
                diagnostics.add(Diagnostic.error(godId, where + ".stacking", "expected replace or additive"));
                return null;
            }
        }
        int errorsBefore = errorCount(diagnostics);
        CompiledEffect compiled = switch (type) {
            case "potion_effect" -> potion(godId, obj, where, registries, diagnostics, alwaysOn, additive);
            case "attribute_modifier" -> attribute(godId, obj, where, registries, diagnostics, alwaysOn, additive);
            case "durability_multiplier" -> {
                double m = number(obj, "multiplier", 1.0, 0.0, 4.0, godId, where, diagnostics);
                yield effect(godId, obj, type, null, alwaysOn, additive, new DurabilityMultiplierEffect((float) m),
                        "runic_gods.effect.summary.durability", percentChange(m));
            }
            case "conditional_combat" -> conditional(godId, obj, where, diagnostics, alwaysOn, additive);
            case "passive_regen" -> regen(godId, obj, where, diagnostics, alwaysOn, additive);
            case "death_penalty_reduction", "death_penalty" -> {
                double xp = number(obj, "xp_retention", 0.0, 0.0, 1.0, godId, where, diagnostics);
                double items = number(obj, "item_retention", 0.0, 0.0, 1.0, godId, where, diagnostics);
                boolean hotbar = bool(obj, "keep_hotbar", false, godId, where, diagnostics);
                boolean armor = bool(obj, "keep_armor", false, godId, where, diagnostics);
                yield effect(godId, obj, "death_penalty_reduction", null, alwaysOn, additive,
                        new DeathPenaltyReductionEffect((float) xp, (float) items, hotbar, armor),
                        "runic_gods.effect.summary.death_retention", List.of(pct(xp), pct(items)));
            }
            case "cooldown_reduction" -> cooldown(godId, obj, where, diagnostics, alwaysOn, additive);
            case "trade_efficiency" -> trade(godId, obj, where, diagnostics, alwaysOn, additive);
            case "luck_manipulation" -> luck(godId, obj, where, diagnostics, alwaysOn, additive);
            case "transgression" -> {
                String raw = string(obj, "transgression_type");
                TransgressionEffect.TransgressionType t = enumValue(TransgressionEffect.TransgressionType.class,
                        raw == null ? "shadow_sight" : raw);
                if (t == null) {
                    diagnostics.add(Diagnostic.error(godId, where + ".transgression_type", "unknown transgression '" + raw + "'"));
                    yield null;
                }
                int amp = (int) number(obj, "amplifier", 0, 0, 4, godId, where, diagnostics);
                double side = number(obj, "side_effect_intensity", 0.5, 0.0, 20.0, godId, where, diagnostics);
                yield effect(godId, obj, type, t.name().toLowerCase(Locale.ROOT), alwaysOn, additive,
                        new TransgressionEffect(t, amp, (float) side),
                        "runic_gods.effect.summary.transgression." + t.name().toLowerCase(Locale.ROOT), List.of(String.valueOf(amp + 1)));
            }
            case "nourishment" -> {
                int interval = (int) number(obj, "interval_seconds", 30, 5, 600, godId, where, diagnostics);
                int max = (int) number(obj, "max_food", 14, 1, 20, godId, where, diagnostics);
                int amount = (int) number(obj, "amount", 1, 1, 4, godId, where, diagnostics);
                yield effect(godId, obj, type, null, alwaysOn, additive, new NourishmentEffect(interval, max, amount),
                        "runic_gods.effect.summary.nourishment", List.of(String.valueOf(amount), String.valueOf(interval),
                                String.valueOf(max)));
            }
            case "reactive_effects" -> reactive(godId, obj, where, registries, diagnostics, alwaysOn, additive);
            case "experience_bonus" -> {
                double fraction = number(obj, "fraction", 0.1, 0.0, 1.0, godId, where, diagnostics);
                yield effect(godId, obj, type, null, alwaysOn, additive,
                        new com.otectus.runic_gods.effect.effects.ExperienceBonusEffect((float) fraction),
                        "runic_gods.effect.summary.experience_bonus", List.of(pct(fraction)));
            }
            case "harvest_bonus" -> {
                double chance = number(obj, "chance", 0.1, 0.0, 1.0, godId, where, diagnostics);
                yield effect(godId, obj, type, null, alwaysOn, additive, new HarvestBonusEffect((float) chance),
                        "runic_gods.effect.summary.harvest_bonus", List.of(pct(chance)));
            }
            default -> null;
        };
        return errorCount(diagnostics) > errorsBefore ? null : compiled;
    }

    // --- Per-type compilation ----------------------------------------------

    @Nullable
    private static CompiledEffect potion(ResourceLocation godId, JsonObject obj, String where, Registries registries,
                                         List<Diagnostic> diagnostics, boolean alwaysOn, boolean additive) {
        String raw = obj.has("effect_id") ? string(obj, "effect_id") : string(obj, "effect");
        if (obj.has("effect_id") && obj.has("effect")) {
            diagnostics.add(Diagnostic.error(godId, where, "declare either effect_id or effect, not both"));
            return null;
        }
        ResourceLocation effectId = raw == null ? null : ResourceLocation.tryParse(raw);
        MobEffect effect = effectId == null ? null : registries.effect(effectId);
        if (effect == null) {
            diagnostics.add(Diagnostic.error(godId, where + ".effect_id", "unknown mob effect '" + raw + "'"));
            return null;
        }
        int amplifier = (int) number(obj, "amplifier", 0, 0, 9, godId, where, diagnostics);
        bool(obj, "ambient", true, godId, where, diagnostics);
        return effect(godId, obj, "potion_effect", effectId.toString(), alwaysOn, additive,
                new PotionTierEffect(effect, amplifier),
                "runic_gods.effect.summary.potion", List.of(effect.getDescriptionId(), String.valueOf(amplifier + 1)));
    }

    @Nullable
    private static CompiledEffect attribute(ResourceLocation godId, JsonObject obj, String where, Registries registries,
                                            List<Diagnostic> diagnostics, boolean alwaysOn, boolean additive) {
        String raw = string(obj, "attribute");
        ResourceLocation attributeId = raw == null ? null : ResourceLocation.tryParse(raw);
        Attribute attribute = attributeId == null ? null : registries.attribute(attributeId);
        if (attribute == null) {
            diagnostics.add(Diagnostic.error(godId, where + ".attribute", "unknown attribute '" + raw + "'"));
            return null;
        }
        if (obj.has("amount") && obj.has("value")) {
            diagnostics.add(Diagnostic.error(godId, where, "declare either amount or value, not both"));
            return null;
        }
        String amountKey = obj.has("amount") ? "amount" : "value";
        double amount = number(obj, amountKey, 0.0, -1024.0, 1024.0, godId, where, diagnostics);
        String opRaw = string(obj, "operation");
        AttributeModifier.Operation operation = switch (opRaw == null ? "addition" : opRaw.toLowerCase(Locale.ROOT)) {
            case "addition", "add" -> AttributeModifier.Operation.ADD_VALUE;
            case "multiply_base" -> AttributeModifier.Operation.ADD_MULTIPLIED_BASE;
            case "multiply_total" -> AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL;
            default -> null;
        };
        if (operation == null) {
            diagnostics.add(Diagnostic.error(godId, where + ".operation", "expected addition, multiply_base or multiply_total"));
            return null;
        }
        ResourceLocation id = identity(godId, obj, "attribute_modifier", attributeId.toString());
        UUID uuid = UUID.nameUUIDFromBytes(("runic_gods:effect:" + id).getBytes(StandardCharsets.UTF_8));
        String name = string(obj, "name");
        AttributeTierEffect effect = new AttributeTierEffect(attribute, uuid,
                name != null ? name : "runic_gods:" + id.getPath(), amount, operation);
        String shown = operation == AttributeModifier.Operation.ADD_VALUE ? signed(amount) : signed(amount * 100) + "%";
        return new CompiledEffect(id, "attribute_modifier", alwaysOn, additive, effect,
                "runic_gods.effect.summary.attribute", List.of(attribute.getDescriptionId(), shown));
    }

    @Nullable
    private static CompiledEffect conditional(ResourceLocation godId, JsonObject obj, String where,
                                              List<Diagnostic> diagnostics, boolean alwaysOn, boolean additive) {
        String raw = string(obj, "condition");
        ConditionalCombatEffect.Condition condition = raw == null ? null
                : enumValue(ConditionalCombatEffect.Condition.class, raw);
        if (condition == null) {
            diagnostics.add(Diagnostic.error(godId, where + ".condition", "unknown condition '" + raw + "', known: "
                    + java.util.Arrays.stream(ConditionalCombatEffect.Condition.values())
                    .map(c -> c.name().toLowerCase(Locale.ROOT)).toList()));
            return null;
        }
        double bonus = number(obj, "damage_bonus", 0.0, 0.0, 10.0, godId, where, diagnostics);
        double resistance = number(obj, "damage_resistance", 0.0, 0.0, 0.95, godId, where, diagnostics);
        if (unsupportedNonZero(obj, "speed_bonus", godId, where, diagnostics)) {
            return null;
        }
        double speed = 0.0;
        if (bonus == 0 && resistance == 0) {
            diagnostics.add(Diagnostic.error(godId, where, "conditional_combat grants nothing: set damage_bonus or damage_resistance"));
            return null;
        }
        String key = condition.name().toLowerCase(Locale.ROOT);
        return effect(godId, obj, "conditional_combat", key, alwaysOn, additive,
                new ConditionalCombatEffect(condition, (float) bonus, (float) resistance, (float) speed),
                "runic_gods.effect.summary.conditional", List.of("runic_gods.condition." + key, pct(bonus), pct(resistance)));
    }

    @Nullable
    private static CompiledEffect regen(ResourceLocation godId, JsonObject obj, String where,
                                        List<Diagnostic> diagnostics, boolean alwaysOn, boolean additive) {
        if (obj.has("heal_per_second") && obj.has("base_rate")) {
            diagnostics.add(Diagnostic.error(godId, where, "declare either heal_per_second or base_rate, not both"));
            return null;
        }
        String key = obj.has("heal_per_second") ? "heal_per_second" : "base_rate";
        double rate = number(obj, key, 1.0, 0.0, PassiveRegenEffect.MAX_HEAL_PER_SECOND, godId, where, diagnostics);
        boolean env = bool(obj, "scales_with_environment", false, godId, where, diagnostics);
        boolean satiation = bool(obj, "requires_satiation", false, godId, where, diagnostics);
        return effect(godId, obj, "passive_regen", null, alwaysOn, additive,
                new PassiveRegenEffect((float) rate, env, satiation),
                "runic_gods.effect.summary.regen", List.of(trim(rate)));
    }

    @Nullable
    private static CompiledEffect cooldown(ResourceLocation godId, JsonObject obj, String where,
                                           List<Diagnostic> diagnostics, boolean alwaysOn, boolean additive) {
        if (obj.has("multiplier") && obj.has("percent")) {
            diagnostics.add(Diagnostic.error(godId, where, "declare either multiplier or percent, not both"));
            return null;
        }
        double multiplier;
        if (obj.has("percent")) {
            // The 0.2 schema's Nyxara wrote a reduction share; it means a duration of 1 - percent.
            double percent = number(obj, "percent", 0.0, 0.0, 0.8, godId, where, diagnostics);
            multiplier = 1.0 - percent;
        } else {
            multiplier = number(obj, "multiplier", 1.0, 0.2, 1.0, godId, where, diagnostics);
        }
        if (unsupportedNonZero(obj, "speed_bonus", godId, where, diagnostics)) {
            return null;
        }
        if (bool(obj, "stacks_on_action", false, godId, where, diagnostics)) {
            diagnostics.add(Diagnostic.error(godId, where + ".stacks_on_action", "is not implemented; remove it"));
            return null;
        }
        if (obj.has("max_stacks")) {
            diagnostics.add(Diagnostic.error(godId, where + ".max_stacks", "is not implemented; remove it"));
            return null;
        }
        return effect(godId, obj, "cooldown_reduction", null, alwaysOn, additive,
                new CooldownReductionEffect((float) multiplier, 0f, false, 1),
                "runic_gods.effect.summary.cooldown", List.of(pct(1.0 - multiplier)));
    }

    @Nullable
    private static CompiledEffect trade(ResourceLocation godId, JsonObject obj, String where,
                                        List<Diagnostic> diagnostics, boolean alwaysOn, boolean additive) {
        if (obj.has("trade_discount") && obj.has("discount")) {
            diagnostics.add(Diagnostic.error(godId, where, "declare either trade_discount or discount, not both"));
            return null;
        }
        String key = obj.has("trade_discount") ? "trade_discount" : "discount";
        double discount = number(obj, key, 0.0, 0.0, 0.6, godId, where, diagnostics);
        for (String unsupported : List.of("experience_bonus", "suppress_negative", "efficiency")) {
            if (obj.has(unsupported)) {
                diagnostics.add(Diagnostic.error(godId, where + "." + unsupported, "is not implemented; remove it"));
                return null;
            }
        }
        if (discount <= 0) {
            diagnostics.add(Diagnostic.error(godId, where + "." + key, "trade_efficiency grants nothing at 0"));
            return null;
        }
        return effect(godId, obj, "trade_efficiency", null, alwaysOn, additive,
                new TradeEfficiencyEffect((float) discount, 0f, false, 1f),
                "runic_gods.effect.summary.trade", List.of(pct(discount)));
    }

    @Nullable
    private static CompiledEffect luck(ResourceLocation godId, JsonObject obj, String where,
                                       List<Diagnostic> diagnostics, boolean alwaysOn, boolean additive) {
        int amplifier = (int) number(obj, "luck_amplifier", 0, 0, 9, godId, where, diagnostics);
        double drops = number(obj, "bonus_drop_chance", 0.0, 0.0, 1.0, godId, where, diagnostics);
        for (String unsupported : List.of("critical_proc_chance", "volatility")) {
            if (obj.has(unsupported)) {
                diagnostics.add(Diagnostic.error(godId, where + "." + unsupported, "is not implemented; remove it"));
                return null;
            }
        }
        return effect(godId, obj, "luck_manipulation", null, alwaysOn, additive,
                new LuckManipulationEffect(amplifier, 0f, (float) drops, 1f),
                drops > 0 ? "runic_gods.effect.summary.luck_drops" : "runic_gods.effect.summary.luck",
                List.of(String.valueOf(amplifier + 1), pct(drops)));
    }

    /** The vanilla mob effect a compiled effect holds on the player, if any. */
    @Nullable
    private static String appliedMobEffect(TierEffect effect) {
        if (effect instanceof PotionTierEffect potion) {
            var key = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getKey(potion.getEffect());
            return key != null ? key.toString() : potion.getEffect().getDescriptionId();
        }
        if (effect instanceof LuckManipulationEffect) {
            return "minecraft:luck";
        }
        if (effect instanceof TransgressionEffect transgression) {
            return switch (transgression.getTransgressionType()) {
                case SHADOW_SIGHT -> "minecraft:night_vision";
                case PHASE_WALK -> "minecraft:slow_falling";
                case ETHEREAL_FORM -> "minecraft:invisibility";
                default -> null;
            };
        }
        return null;
    }

    @Nullable
    private static CompiledEffect reactive(ResourceLocation godId, JsonObject obj, String where, Registries registries,
                                           List<Diagnostic> diagnostics, boolean alwaysOn, boolean additive) {
        String rawTrigger = string(obj, "trigger");
        com.otectus.runic_gods.effect.effects.ReactiveEffectsEffect.Trigger trigger = rawTrigger == null ? null
                : enumValue(com.otectus.runic_gods.effect.effects.ReactiveEffectsEffect.Trigger.class, rawTrigger);
        if (trigger == null) {
            diagnostics.add(Diagnostic.error(godId, where + ".trigger", "expected hurt or respawn"));
            return null;
        }
        int cooldown = (int) number(obj, "cooldown_seconds", 10, 0, 3600, godId, where, diagnostics);
        JsonElement list = obj.get("effects");
        if (list == null || !list.isJsonArray() || list.getAsJsonArray().isEmpty() || list.getAsJsonArray().size() > 8) {
            diagnostics.add(Diagnostic.error(godId, where + ".effects", "must list one to eight effects"));
            return null;
        }
        List<com.otectus.runic_gods.effect.effects.ReactiveEffectsEffect.Grant> grants = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (int i = 0; i < list.getAsJsonArray().size(); i++) {
            JsonElement element = list.getAsJsonArray().get(i);
            String entryWhere = where + ".effects[" + i + "]";
            if (!element.isJsonObject()) {
                diagnostics.add(Diagnostic.error(godId, entryWhere, "must be an object"));
                return null;
            }
            JsonObject grant = element.getAsJsonObject();
            for (String key : grant.keySet()) {
                if (!Set.of("effect_id", "amplifier", "duration_seconds").contains(key)) {
                    diagnostics.add(Diagnostic.error(godId, entryWhere + "." + key, "unknown key"));
                }
            }
            String raw = string(grant, "effect_id");
            ResourceLocation effectId = raw == null ? null : ResourceLocation.tryParse(raw);
            MobEffect effect = effectId == null ? null : registries.effect(effectId);
            if (effect == null) {
                diagnostics.add(Diagnostic.error(godId, entryWhere + ".effect_id", "unknown mob effect '" + raw + "'"));
                return null;
            }
            int amplifier = (int) number(grant, "amplifier", 0, 0, 4, godId, entryWhere, diagnostics);
            int seconds = (int) number(grant, "duration_seconds", 5, 1, 60, godId, entryWhere, diagnostics);
            grants.add(new com.otectus.runic_gods.effect.effects.ReactiveEffectsEffect.Grant(effect, amplifier, seconds * 20));
            names.add(effect.getDescriptionId());
        }
        ResourceLocation id = identity(godId, obj, "reactive_effects", trigger.name().toLowerCase(Locale.ROOT));
        return new CompiledEffect(id, "reactive_effects", alwaysOn, additive,
                new com.otectus.runic_gods.effect.effects.ReactiveEffectsEffect(trigger, cooldown * 20, grants, id.toString()),
                "runic_gods.effect.summary.reactive." + trigger.name().toLowerCase(Locale.ROOT),
                List.of(String.valueOf(cooldown)));
    }

    // --- Shared helpers ------------------------------------------------------

    private static CompiledEffect effect(ResourceLocation godId, JsonObject obj, String type, @Nullable String target,
                                         boolean alwaysOn, boolean additive, TierEffect effect,
                                         String summaryKey, List<String> args) {
        return new CompiledEffect(identity(godId, obj, type, target), type, alwaysOn, additive, effect, summaryKey, args);
    }

    /** {@code <god ns>:<god path>/<type>[/<target>]}, or the entry's own {@code id}. */
    static ResourceLocation identity(ResourceLocation godId, JsonObject obj, String type, @Nullable String target) {
        String explicit = obj.has("id") && obj.get("id").isJsonPrimitive() ? obj.get("id").getAsString() : null;
        if (explicit != null) {
            ResourceLocation parsed = explicit.indexOf(':') >= 0 ? ResourceLocation.tryParse(explicit)
                    : ResourceLocation.tryBuild(godId.getNamespace(), explicit);
            if (parsed != null) return parsed;
        }
        String path = godId.getPath() + "/" + type
                + (target == null ? "" : "/" + target.replace(':', '/'));
        ResourceLocation built = ResourceLocation.tryBuild(godId.getNamespace(), path.toLowerCase(Locale.ROOT));
        return built != null ? built : ResourceLocation.fromNamespaceAndPath(godId.getNamespace(), godId.getPath() + "/" + type);
    }

    @Nullable
    private static String string(JsonObject obj, String key) {
        JsonElement value = obj.get(key);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString() ? value.getAsString() : null;
    }

    private static double number(JsonObject obj, String key, double fallback, double min, double max,
                                 ResourceLocation godId, String where, List<Diagnostic> diagnostics) {
        JsonElement value = obj.get(key);
        if (value == null) return fallback;
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            diagnostics.add(Diagnostic.error(godId, where + "." + key, "must be a number"));
            return fallback;
        }
        double number = value.getAsDouble();
        if (!Double.isFinite(number) || number < min || number > max) {
            diagnostics.add(Diagnostic.error(godId, where + "." + key,
                    "must be finite and between " + trim(min) + " and " + trim(max) + ", got " + number));
            return fallback;
        }
        return number;
    }

    private static boolean bool(JsonObject obj, String key, boolean fallback, ResourceLocation godId, String where,
                                List<Diagnostic> diagnostics) {
        JsonElement value = obj.get(key);
        if (value == null) return fallback;
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean()) {
            diagnostics.add(Diagnostic.error(godId, where + "." + key, "must be true or false"));
            return fallback;
        }
        return value.getAsBoolean();
    }

    @Nullable
    private static <E extends Enum<E>> E enumValue(Class<E> type, String raw) {
        for (E constant : type.getEnumConstants()) {
            if (constant.name().equalsIgnoreCase(raw.trim())) return constant;
        }
        return null;
    }

    /** A key the schema still recognises but no consumer implements: zero is allowed, anything else is refused. */
    private static boolean unsupportedNonZero(JsonObject obj, String key, ResourceLocation godId, String where,
                                              List<Diagnostic> diagnostics) {
        JsonElement value = obj.get(key);
        if (value == null) return false;
        if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber() && value.getAsDouble() == 0.0) {
            return false;
        }
        diagnostics.add(Diagnostic.error(godId, where + "." + key, "is not implemented; remove it"));
        return true;
    }

    private static int errorCount(List<Diagnostic> diagnostics) {
        int count = 0;
        for (Diagnostic diagnostic : diagnostics) {
            if (diagnostic.isError()) count++;
        }
        return count;
    }

    static String pct(double fraction) {
        return trim(Math.round(fraction * 1000.0) / 10.0) + "%";
    }

    private static List<String> percentChange(double multiplier) {
        return List.of(pct(1.0 - multiplier));
    }

    private static String signed(double value) {
        return (value >= 0 ? "+" : "") + trim(value);
    }

    static String trim(double value) {
        if (value == Math.rint(value)) return String.valueOf((long) value);
        return String.valueOf(Math.round(value * 1000.0) / 1000.0);
    }
}
