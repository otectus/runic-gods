package com.otectus.runic_gods.effect;

import com.otectus.runic_gods.util.SafeEnums;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.capability.DivineTier;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.effect.effects.*;
import com.otectus.runic_gods.effect.effects.ConditionalCombatEffect.Condition;
import com.otectus.runic_gods.effect.effects.TransgressionEffect.TransgressionType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;

public class EffectParser {

    public static List<TierEffect> parseEffectsForTier(GodDefinition god, DivineTier tier) {
        List<TierEffect> effects = new ArrayList<>();

        for (JsonObject entry : effectEntriesForTier(god, tier)) {
            TierEffect effect = parseEffect(entry);
            if (effect != null) {
                effects.add(effect);
            }
        }

        return effects;
    }

    /**
     * The authored entries that are in force at one tier. A tier is a full
     * replacement snapshot, not a layer: only the entries the player's own tier
     * declares apply, plus any lower-tier entry explicitly marked
     * {@code always_on}. Stacking the tiers instead multiplied every authored
     * multiplier by the ones below it, so Aurex's authored 0.5 arrived as 0.234.
     */
    public static List<JsonObject> effectEntriesForTier(GodDefinition god, DivineTier tier) {
        List<JsonObject> entries = new ArrayList<>();
        if (tier.getLevel() <= 0) {
            return entries;
        }

        entries.addAll(authoredEntries(god, tier));

        for (DivineTier lower : DivineTier.values()) {
            if (lower.getLevel() <= 0 || lower.getLevel() >= tier.getLevel()) {
                continue;
            }
            for (JsonObject entry : authoredEntries(god, lower)) {
                if (isAlwaysOn(entry)) {
                    entries.add(entry);
                }
            }
        }

        return entries;
    }

    private static boolean isAlwaysOn(JsonObject entry) {
        JsonElement flag = entry.get("always_on");
        return flag != null && flag.isJsonPrimitive() && flag.getAsJsonPrimitive().isBoolean()
                && flag.getAsBoolean();
    }

    /** The raw entries one tier declares, in authored order. */
    private static List<JsonObject> authoredEntries(GodDefinition god, DivineTier tier) {
        List<JsonObject> entries = new ArrayList<>();

        JsonObject blessings = god.blessings();
        if (blessings == null) {
            return entries;
        }

        String tierKey = tier.getTierKey();
        if (!blessings.has(tierKey) || !blessings.get(tierKey).isJsonObject()) {
            return entries;
        }

        JsonObject tierData = blessings.getAsJsonObject(tierKey);
        if (!tierData.has("effects")) {
            return entries;
        }

        JsonElement effectsElement = tierData.get("effects");
        if (!effectsElement.isJsonArray()) {
            return entries;
        }

        JsonArray effectsArray = effectsElement.getAsJsonArray();
        for (JsonElement elem : effectsArray) {
            if (elem.isJsonObject()) {
                entries.add(elem.getAsJsonObject());
            }
        }

        return entries;
    }

    public static TierEffect parseEffect(JsonObject obj) {
        if (!obj.has("type")) {
            RunicGodsMod.LOGGER.warn("Effect missing 'type' field");
            return null;
        }

        String type = obj.get("type").getAsString();

        return switch (type) {
            case "potion_effect" -> parsePotionEffect(obj);
            case "attribute_modifier" -> parseAttributeModifier(obj);
            case "durability_multiplier" -> parseDurabilityMultiplier(obj);
            case "conditional_combat" -> parseConditionalCombat(obj);
            case "passive_regen" -> parsePassiveRegen(obj);
            case "death_penalty", "death_penalty_reduction" -> parseDeathPenalty(obj);
            case "cooldown_reduction" -> parseCooldownReduction(obj);
            case "trade_efficiency" -> parseTradeEfficiency(obj);
            case "luck_manipulation" -> parseLuckManipulation(obj);
            case "transgression" -> parseTransgression(obj);
            default -> {
                RunicGodsMod.LOGGER.warn("Unknown effect type: {}", type);
                yield null;
            }
        };
    }

    private static TierEffect parsePotionEffect(JsonObject obj) {
        String effectId;
        if (obj.has("effect_id")) {
            effectId = obj.get("effect_id").getAsString();
        } else if (obj.has("effect")) {
            effectId = obj.get("effect").getAsString();
        } else {
            RunicGodsMod.LOGGER.warn("potion_effect missing 'effect' or 'effect_id' field");
            return null;
        }
        int amplifier = obj.has("amplifier") ? obj.get("amplifier").getAsInt() : 0;

        ResourceLocation effectLoc = ResourceLocation.tryParse(effectId);
        if (effectLoc == null) {
            RunicGodsMod.LOGGER.warn("Invalid effect ID: {}", effectId);
            return null;
        }

        MobEffect effect = ForgeRegistries.MOB_EFFECTS.getValue(effectLoc);
        if (effect == null) {
            RunicGodsMod.LOGGER.warn("Unknown mob effect: {}", effectId);
            return null;
        }

        return new PotionTierEffect(effect, amplifier);
    }

    private static TierEffect parseAttributeModifier(JsonObject obj) {
        if (!obj.has("attribute")) {
            RunicGodsMod.LOGGER.warn("attribute_modifier missing 'attribute' field");
            return null;
        }

        String attributeId = obj.get("attribute").getAsString();
        double value;
        if (obj.has("amount")) {
            value = obj.get("amount").getAsDouble();
        } else {
            value = obj.has("value") ? obj.get("value").getAsDouble() : 0.0;
        }
        String opStr = obj.has("operation") ? obj.get("operation").getAsString() : "add";
        String name = obj.has("name") ? obj.get("name").getAsString() : "runic_gods_tier_" + attributeId;

        ResourceLocation attributeLoc = ResourceLocation.tryParse(attributeId);
        if (attributeLoc == null) {
            RunicGodsMod.LOGGER.warn("Invalid attribute ID: {}", attributeId);
            return null;
        }

        Attribute attribute = ForgeRegistries.ATTRIBUTES.getValue(attributeLoc);
        if (attribute == null) {
            RunicGodsMod.LOGGER.warn("Unknown attribute: {}", attributeId);
            return null;
        }

        AttributeModifier.Operation operation = switch (opStr.toLowerCase()) {
            case "multiply_base" -> AttributeModifier.Operation.MULTIPLY_BASE;
            case "multiply_total" -> AttributeModifier.Operation.MULTIPLY_TOTAL;
            default -> AttributeModifier.Operation.ADDITION;
        };

        return new AttributeTierEffect(attribute, name, value, operation);
    }

    private static TierEffect parseDurabilityMultiplier(JsonObject obj) {
        float multiplier = obj.has("multiplier") ? obj.get("multiplier").getAsFloat() : 0.5f;
        return new DurabilityMultiplierEffect(multiplier);
    }

    private static TierEffect parseConditionalCombat(JsonObject obj) {
        String conditionStr = obj.has("condition") ? obj.get("condition").getAsString() : "LOW_HEALTH";
        Condition condition = SafeEnums.parse(Condition.class, conditionStr, Condition.LOW_HEALTH);
        float damageBonus = obj.has("damage_bonus") ? obj.get("damage_bonus").getAsFloat() : 0f;
        float damageResistance = obj.has("damage_resistance") ? obj.get("damage_resistance").getAsFloat() : 0f;
        float speedBonus = obj.has("speed_bonus") ? obj.get("speed_bonus").getAsFloat() : 0f;
        return new ConditionalCombatEffect(condition, damageBonus, damageResistance, speedBonus);
    }

    private static TierEffect parsePassiveRegen(JsonObject obj) {
        String rateKey = obj.has("heal_per_second") ? "heal_per_second" : "base_rate";
        JsonElement rate = obj.get(rateKey);
        if (rate != null && (!rate.isJsonPrimitive() || !rate.getAsJsonPrimitive().isNumber())) {
            RunicGodsMod.LOGGER.warn("Ignoring passive_regen with nonnumeric {}", rateKey);
            return null;
        }
        float baseRate = rate == null ? 1f : rate.getAsFloat();
        if (!Float.isFinite(baseRate) || baseRate < 0 || baseRate > PassiveRegenEffect.MAX_HEAL_PER_SECOND) {
            RunicGodsMod.LOGGER.warn("Ignoring passive_regen: {} must be finite and within 0..20", rateKey);
            return null;
        }
        for (String flag : new String[]{"scales_with_environment", "requires_satiation"}) {
            if (obj.has(flag) && (!obj.get(flag).isJsonPrimitive() || !obj.getAsJsonPrimitive(flag).isBoolean())) {
                RunicGodsMod.LOGGER.warn("Ignoring passive_regen with nonboolean {}", flag);
                return null;
            }
        }
        boolean scalesWithEnv = obj.has("scales_with_environment") && obj.get("scales_with_environment").getAsBoolean();
        boolean requiresSatiation = obj.has("requires_satiation") && obj.get("requires_satiation").getAsBoolean();
        return new PassiveRegenEffect(baseRate, scalesWithEnv, requiresSatiation);
    }

    private static TierEffect parseDeathPenalty(JsonObject obj) {
        float xpRetention = obj.has("xp_retention") ? obj.get("xp_retention").getAsFloat() : 0f;
        float itemRetention = obj.has("item_retention") ? obj.get("item_retention").getAsFloat() : 0f;
        boolean keepHotbar = obj.has("keep_hotbar") && obj.get("keep_hotbar").getAsBoolean();
        boolean keepArmor = obj.has("keep_armor") && obj.get("keep_armor").getAsBoolean();
        return new DeathPenaltyReductionEffect(xpRetention, itemRetention, keepHotbar, keepArmor);
    }

    private static TierEffect parseCooldownReduction(JsonObject obj) {
        float multiplier = obj.has("multiplier") ? obj.get("multiplier").getAsFloat() : 1f;
        float speedBonus = obj.has("speed_bonus") ? obj.get("speed_bonus").getAsFloat() : 0f;
        boolean stacks = obj.has("stacks_on_action") && obj.get("stacks_on_action").getAsBoolean();
        int maxStacks = obj.has("max_stacks") ? obj.get("max_stacks").getAsInt() : 1;
        return new CooldownReductionEffect(multiplier, speedBonus, stacks, maxStacks);
    }

    private static TierEffect parseTradeEfficiency(JsonObject obj) {
        float discount = obj.has("trade_discount") ? obj.get("trade_discount").getAsFloat() : 0f;
        float xpBonus = obj.has("experience_bonus") ? obj.get("experience_bonus").getAsFloat() : 0f;
        boolean suppressNegative = obj.has("suppress_negative") && obj.get("suppress_negative").getAsBoolean();
        float efficiency = obj.has("efficiency") ? obj.get("efficiency").getAsFloat() : 1f;
        return new TradeEfficiencyEffect(discount, xpBonus, suppressNegative, efficiency);
    }

    private static TierEffect parseLuckManipulation(JsonObject obj) {
        int luckAmp = obj.has("luck_amplifier") ? obj.get("luck_amplifier").getAsInt() : 0;
        float critChance = obj.has("critical_proc_chance") ? obj.get("critical_proc_chance").getAsFloat() : 0f;
        float dropChance = obj.has("bonus_drop_chance") ? obj.get("bonus_drop_chance").getAsFloat() : 0f;
        float volatility = obj.has("volatility") ? obj.get("volatility").getAsFloat() : 1f;
        return new LuckManipulationEffect(luckAmp, critChance, dropChance, volatility);
    }

    private static TierEffect parseTransgression(JsonObject obj) {
        String typeStr = obj.has("transgression_type") ? obj.get("transgression_type").getAsString() : "SHADOW_SIGHT";
        TransgressionType type = SafeEnums.parse(TransgressionType.class, typeStr, TransgressionType.SHADOW_SIGHT);
        int amplifier = obj.has("amplifier") ? obj.get("amplifier").getAsInt() : 0;
        float sideEffect = obj.has("side_effect_intensity") ? obj.get("side_effect_intensity").getAsFloat() : 0.5f;
        return new TransgressionEffect(type, amplifier, sideEffect);
    }

    public static List<TierEffect> parseEffectsArray(JsonArray effectsArray) {
        List<TierEffect> effects = new ArrayList<>();

        for (JsonElement elem : effectsArray) {
            if (!elem.isJsonObject()) {
                continue;
            }

            TierEffect effect = parseEffect(elem.getAsJsonObject());
            if (effect != null) {
                effects.add(effect);
            }
        }

        return effects;
    }
}
