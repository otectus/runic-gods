package com.otectus.runic_gods.offering.validators;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.otectus.runic_gods.capability.EvidenceLedger;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.validation.Diagnostic;
import com.otectus.runic_gods.offering.OfferingValidator;
import com.otectus.runic_gods.offering.ValidationResult;
import com.otectus.runic_gods.util.RunicIds;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * The data-driven offering rule: which items a god accepts, which evidence each
 * unit needs, and what one unit is worth.
 *
 * A unit is worth {@code base_value x rarity multiplier x the largest matching
 * tag multiplier}, plus {@code enchant_weight x base_value} per enchantment.
 * Diminishing returns are applied per unit by the offering ledger, never here,
 * so this class prices a single unit and the ledger decides what the next one
 * is worth after the last.
 */
public class ItemRuleValidator implements OfferingValidator {

    private static final java.util.Set<String> RULE_KEYS = java.util.Set.of("must_be_crafted", "must_be_unused",
            "min_rarity", "accept_tags", "accept_items", "deny_tags", "requires_kill_credit", "requires_deathbound");
    private static final java.util.Set<String> SCORING_KEYS = java.util.Set.of("base_value", "rarity_multiplier",
            "enchant_weight", "diminishing_factor", "minimum_unit_value", "tag_multipliers");
    private static final java.util.Set<String> RARITIES = java.util.Set.of("common", "uncommon", "rare", "epic");

    private final String id;
    private final boolean mustBeCrafted;
    private final boolean requiresKillCredit;
    private final boolean requiresDeathbound;
    private final boolean mustBeUnused;
    private final Rarity minRarity;
    private final List<TagKey<Item>> acceptTags;
    private final List<ResourceLocation> acceptItems;
    private final List<TagKey<Item>> denyTags;
    private final float baseValue;
    private final float rarityMultiplierCommon;
    private final float rarityMultiplierUncommon;
    private final float rarityMultiplierRare;
    private final float rarityMultiplierEpic;
    private final float enchantWeight;
    private final Map<TagKey<Item>, Float> tagMultipliers;
    private final double diminishingFactor;
    private final double minimumUnitValue;
    private final Set<EvidenceLedger.Kind> evidence;

    public ItemRuleValidator(String id, JsonObject definition) {
        this.id = id;

        JsonObject rules = definition.has("rules") ? definition.getAsJsonObject("rules") : new JsonObject();

        this.mustBeCrafted = rules.has("must_be_crafted") && rules.get("must_be_crafted").getAsBoolean();
        this.requiresKillCredit = rules.has("requires_kill_credit") && rules.get("requires_kill_credit").getAsBoolean();
        this.requiresDeathbound = rules.has("requires_deathbound") && rules.get("requires_deathbound").getAsBoolean();
        this.mustBeUnused = rules.has("must_be_unused") && rules.get("must_be_unused").getAsBoolean();

        String minRarityStr = rules.has("min_rarity") ? rules.get("min_rarity").getAsString() : null;
        this.minRarity = parseRarity(minRarityStr);

        // accept_tags and accept_items were declared by every built-in validator
        // and read by none, so a validator accepted any non-empty stack.
        this.acceptTags = new ArrayList<>();
        this.acceptItems = new ArrayList<>();
        readTags(rules, "accept_tags", acceptTags);
        if (rules.has("accept_items")) {
            for (JsonElement elem : rules.getAsJsonArray("accept_items")) {
                String raw = elem.getAsString();
                // A leading '#' is the vanilla ingredient spelling for a tag.
                if (raw.startsWith("#")) {
                    RunicIds.tryResolve(raw.substring(1), "minecraft")
                            .ifPresent(tagId -> acceptTags.add(TagKey.create(Registries.ITEM, tagId)));
                } else {
                    RunicIds.tryResolve(raw, "minecraft").ifPresent(acceptItems::add);
                }
            }
        }

        this.denyTags = new ArrayList<>();
        if (rules.has("deny_tags")) {
            JsonArray tagsArray = rules.getAsJsonArray("deny_tags");
            for (JsonElement elem : tagsArray) {
                // A bad tag id in a datapack must not abort the whole validator.
                RunicIds.tryResolve(elem.getAsString(), "minecraft")
                        .ifPresent(tagId -> denyTags.add(TagKey.create(Registries.ITEM, tagId)));
            }
        }

        JsonObject valueScoring = definition.has("value_scoring") ? definition.getAsJsonObject("value_scoring") : new JsonObject();
        this.baseValue = valueScoring.has("base_value") ? valueScoring.get("base_value").getAsFloat() : 10.0f;

        JsonObject rarityMult = valueScoring.has("rarity_multiplier") ? valueScoring.getAsJsonObject("rarity_multiplier") : new JsonObject();
        this.rarityMultiplierCommon = rarityMult.has("common") ? rarityMult.get("common").getAsFloat() : 1.0f;
        this.rarityMultiplierUncommon = rarityMult.has("uncommon") ? rarityMult.get("uncommon").getAsFloat() : 1.2f;
        this.rarityMultiplierRare = rarityMult.has("rare") ? rarityMult.get("rare").getAsFloat() : 1.6f;
        this.rarityMultiplierEpic = rarityMult.has("epic") ? rarityMult.get("epic").getAsFloat() : 2.5f;

        this.enchantWeight = valueScoring.has("enchant_weight") ? valueScoring.get("enchant_weight").getAsFloat() : 0.3f;

        this.tagMultipliers = new LinkedHashMap<>();
        if (valueScoring.has("tag_multipliers") && valueScoring.get("tag_multipliers").isJsonObject()) {
            for (var entry : valueScoring.getAsJsonObject("tag_multipliers").entrySet()) {
                String raw = entry.getKey().startsWith("#") ? entry.getKey().substring(1) : entry.getKey();
                RunicIds.tryResolve(raw, "minecraft").ifPresent(tagId -> tagMultipliers.put(
                        TagKey.create(Registries.ITEM, tagId), entry.getValue().getAsFloat()));
            }
        }
        this.diminishingFactor = valueScoring.has("diminishing_factor")
                ? valueScoring.get("diminishing_factor").getAsDouble() : DEFAULT_DIMINISHING_FACTOR;
        this.minimumUnitValue = valueScoring.has("minimum_unit_value")
                ? valueScoring.get("minimum_unit_value").getAsDouble() : DEFAULT_MINIMUM_UNIT_VALUE;

        EnumSet<EvidenceLedger.Kind> kinds = EnumSet.noneOf(EvidenceLedger.Kind.class);
        if (mustBeCrafted) kinds.add(EvidenceLedger.Kind.CRAFTED);
        if (requiresKillCredit) kinds.add(EvidenceLedger.Kind.KILL);
        if (requiresDeathbound) kinds.add(EvidenceLedger.Kind.DEATHBOUND);
        this.evidence = Set.copyOf(kinds);
    }

    /**
     * The schema of an {@code item_rule} definition. Every key is known, every
     * id parses, every number is finite and in range; anything else is a
     * diagnostic rather than a rule that silently does nothing.
     */
    public static void validateDefinition(ResourceLocation id, JsonObject definition, List<Diagnostic> out) {
        JsonElement rulesElement = definition.get("rules");
        if (rulesElement != null && !rulesElement.isJsonObject()) {
            out.add(Diagnostic.error(id, "rules", "must be an object"));
            return;
        }
        JsonObject rules = rulesElement == null ? new JsonObject() : rulesElement.getAsJsonObject();
        for (String key : rules.keySet()) {
            if (!RULE_KEYS.contains(key)) {
                out.add(Diagnostic.error(id, "rules." + key, "unknown rule; known rules are " + new java.util.TreeSet<>(RULE_KEYS)));
            }
        }
        for (String flag : List.of("must_be_crafted", "must_be_unused", "requires_kill_credit", "requires_deathbound")) {
            JsonElement value = rules.get(flag);
            if (value != null && (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean())) {
                out.add(Diagnostic.error(id, "rules." + flag, "must be true or false"));
            }
        }
        if (rules.has("min_rarity")) {
            JsonElement rarity = rules.get("min_rarity");
            if (!rarity.isJsonPrimitive() || !RARITIES.contains(rarity.getAsString().toLowerCase(java.util.Locale.ROOT))) {
                out.add(Diagnostic.error(id, "rules.min_rarity", "expected common, uncommon, rare or epic"));
            }
        }
        for (String list : List.of("accept_tags", "accept_items", "deny_tags")) {
            JsonElement value = rules.get(list);
            if (value == null) continue;
            if (!value.isJsonArray()) {
                out.add(Diagnostic.error(id, "rules." + list, "must be an array"));
                continue;
            }
            JsonArray array = value.getAsJsonArray();
            if (array.size() > 256) {
                out.add(Diagnostic.error(id, "rules." + list, "at most 256 entries"));
            }
            for (int i = 0; i < array.size(); i++) {
                JsonElement element = array.get(i);
                String raw = element.isJsonPrimitive() ? element.getAsString() : null;
                String bare = raw != null && raw.startsWith("#") ? raw.substring(1) : raw;
                if (bare == null || ResourceLocation.tryParse(bare) == null) {
                    out.add(Diagnostic.error(id, "rules." + list + "[" + i + "]", "is not a valid id: " + element));
                }
            }
        }
        JsonElement scoringElement = definition.get("value_scoring");
        if (scoringElement != null) {
            if (!scoringElement.isJsonObject()) {
                out.add(Diagnostic.error(id, "value_scoring", "must be an object"));
                return;
            }
            JsonObject scoring = scoringElement.getAsJsonObject();
            for (String key : scoring.keySet()) {
                if (!SCORING_KEYS.contains(key)) {
                    out.add(Diagnostic.error(id, "value_scoring." + key, "unknown scoring key"));
                }
            }
            number(id, scoring, "base_value", 0.0, 100.0, out);
            number(id, scoring, "enchant_weight", 0.0, 10.0, out);
            number(id, scoring, "diminishing_factor", 0.05, 1.0, out);
            number(id, scoring, "minimum_unit_value", 0.0, 100.0, out);
            JsonElement tagMultipliers = scoring.get("tag_multipliers");
            if (tagMultipliers != null) {
                if (!tagMultipliers.isJsonObject()) {
                    out.add(Diagnostic.error(id, "value_scoring.tag_multipliers", "must be an object of tag id to multiplier"));
                } else {
                    for (var entry : tagMultipliers.getAsJsonObject().entrySet()) {
                        String raw = entry.getKey().startsWith("#") ? entry.getKey().substring(1) : entry.getKey();
                        if (ResourceLocation.tryParse(raw) == null) {
                            out.add(Diagnostic.error(id, "value_scoring.tag_multipliers." + entry.getKey(), "is not a valid tag id"));
                        }
                    }
                    for (String key : tagMultipliers.getAsJsonObject().keySet()) {
                        number(id, tagMultipliers.getAsJsonObject(), key, 0.0, 100.0, out);
                    }
                }
            }
            JsonElement rarity = scoring.get("rarity_multiplier");
            if (rarity != null) {
                if (!rarity.isJsonObject()) {
                    out.add(Diagnostic.error(id, "value_scoring.rarity_multiplier", "must be an object"));
                } else {
                    for (String key : rarity.getAsJsonObject().keySet()) {
                        if (!RARITIES.contains(key)) {
                            out.add(Diagnostic.error(id, "value_scoring.rarity_multiplier." + key, "unknown rarity"));
                        }
                    }
                    for (String key : RARITIES) {
                        number(id, rarity.getAsJsonObject(), key, 0.0, 100.0, out);
                    }
                }
            }
        }
    }

    private static void number(ResourceLocation id, JsonObject object, String key, double min, double max,
                               List<Diagnostic> out) {
        JsonElement value = object.get(key);
        if (value == null) return;
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()
                || !Double.isFinite(value.getAsDouble()) || value.getAsDouble() < min || value.getAsDouble() > max) {
            out.add(Diagnostic.error(id, "value_scoring." + key, "must be a number between " + min + " and " + max));
        }
    }

    public boolean requiresCraftCredit() {
        return mustBeCrafted;
    }

    public boolean requiresKillCredit() {
        return requiresKillCredit;
    }

    public boolean requiresDeathbound() {
        return requiresDeathbound;
    }

    private static void readTags(JsonObject rules, String key, List<TagKey<Item>> into) {
        if (!rules.has(key)) {
            return;
        }
        JsonArray tagsArray = rules.getAsJsonArray(key);
        for (JsonElement elem : tagsArray) {
            String raw = elem.getAsString();
            // A bad tag id in a datapack must not abort the whole validator.
            RunicIds.tryResolve(raw.startsWith("#") ? raw.substring(1) : raw, "minecraft")
                    .ifPresent(tagId -> into.add(TagKey.create(Registries.ITEM, tagId)));
        }
    }

    /**
     * Whether an accept list admits this stack. A validator that declares neither
     * accept key restricts nothing; one that declares either must match it.
     */
    public static boolean isAccepted(List<TagKey<Item>> acceptTags,
                              List<ResourceLocation> acceptItems,
                              ResourceLocation itemId,
                              Predicate<TagKey<Item>> carriesTag) {
        if (acceptTags.isEmpty() && acceptItems.isEmpty()) {
            return true;
        }
        if (itemId != null && acceptItems.contains(itemId)) {
            return true;
        }
        for (TagKey<Item> tag : acceptTags) {
            if (carriesTag.test(tag)) {
                return true;
            }
        }
        return false;
    }

    private Rarity parseRarity(String rarityStr) {
        if (rarityStr == null) {
            return null;
        }
        return switch (rarityStr.toLowerCase()) {
            case "common" -> Rarity.COMMON;
            case "uncommon" -> Rarity.UNCOMMON;
            case "rare" -> Rarity.RARE;
            case "epic" -> Rarity.EPIC;
            default -> null;
        };
    }

    @Override
    public ValidationResult validate(ItemStack stack, Player player, GodDefinition god) {
        if (stack.isEmpty()) {
            return ValidationResult.fail("runic_gods.offering.empty");
        }

        if (mustBeUnused && stack.isDamaged()) {
            return ValidationResult.fail("runic_gods.offering.must_be_unused");
        }

        if (minRarity != null && !meetsRarity(stack, minRarity)) {
            return ValidationResult.fail("runic_gods.offering.rarity_too_low");
        }

        // Deny wins over accept: an excluded item is excluded however it matched.
        for (TagKey<Item> tag : denyTags) {
            if (stack.is(tag)) {
                return ValidationResult.fail("runic_gods.offering.denied_item");
            }
        }

        if (!isAccepted(acceptTags, acceptItems, ForgeRegistries.ITEMS.getKey(stack.getItem()), stack::is)) {
            return ValidationResult.fail("runic_gods.offering.not_accepted");
        }

        // Evidence last: the item is right, so the refusal names what is missing.
        if (!evidence.isEmpty()) {
            EvidenceLedger ledger = PlayerDivinityCapability.get(player)
                    .map(data -> data.getEvidence()).orElse(null);
            String itemId = String.valueOf(ForgeRegistries.ITEMS.getKey(stack.getItem()));
            for (EvidenceLedger.Kind kind : evidence) {
                if (ledger == null || ledger.credits(kind, itemId) <= 0) {
                    return ValidationResult.fail("runic_gods.offering.needs_evidence." + kind.key(),
                            stack.getHoverName());
                }
            }
        }

        return ValidationResult.ok();
    }

    @Override
    public boolean matchesItem(ItemStack stack) {
        if (stack.isEmpty() || (mustBeUnused && stack.isDamaged())
                || (minRarity != null && !meetsRarity(stack, minRarity))) {
            return false;
        }
        for (TagKey<Item> tag : denyTags) {
            if (stack.is(tag)) {
                return false;
            }
        }
        return isAccepted(acceptTags, acceptItems, ForgeRegistries.ITEMS.getKey(stack.getItem()), stack::is);
    }

    /** The undiminished value of the whole stack: its unit value times its count. */
    @Override
    public float computeValue(ItemStack stack, Player player, GodDefinition god) {
        return unitValue(stack, player, god) * Math.max(0, stack.getCount());
    }

    @Override
    public float unitValue(ItemStack stack, Player player, GodDefinition god) {
        if (stack.isEmpty()) {
            return 0.0f;
        }
        float rarityMult = switch (stack.getRarity()) {
            case COMMON -> rarityMultiplierCommon;
            case UNCOMMON -> rarityMultiplierUncommon;
            case RARE -> rarityMultiplierRare;
            case EPIC -> rarityMultiplierEpic;
        };
        float tagMult = 1.0f;
        boolean matchedTag = false;
        for (var entry : tagMultipliers.entrySet()) {
            if (stack.is(entry.getKey())) {
                tagMult = matchedTag ? Math.max(tagMult, entry.getValue()) : entry.getValue();
                matchedTag = true;
            }
        }
        float value = baseValue * rarityMult * tagMult;
        // Enchanted books carry their enchantments as stored, not applied, ones.
        int enchantments = stack.isEnchanted() ? stack.getEnchantmentTags().size()
                : net.minecraft.world.item.EnchantedBookItem.getEnchantments(stack).size();
        value += enchantments * enchantWeight * baseValue;
        return Float.isFinite(value) ? Math.max(0.0f, value) : 0.0f;
    }

    /**
     * An item named in {@code accept_items} is its own category; one admitted
     * through a tag shares the tag's category, so the members of one tag cannot
     * reset each other's diminishing returns.
     */
    @Override
    public String categoryOf(ItemStack stack) {
        ResourceLocation itemId = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (itemId != null && acceptItems.contains(itemId)) {
            return "item:" + itemId;
        }
        for (TagKey<Item> tag : acceptTags) {
            if (stack.is(tag)) {
                return "tag:" + tag.location();
            }
        }
        return "item:" + itemId;
    }

    @Override
    public Set<EvidenceLedger.Kind> evidenceKinds() {
        return evidence;
    }

    @Override
    public double diminishingFactor() {
        return diminishingFactor;
    }

    @Override
    public double minimumUnitValue() {
        return minimumUnitValue;
    }

    @Override
    public String getValidatorId() {
        return id;
    }

    private boolean meetsRarity(ItemStack stack, Rarity minRarity) {
        Rarity itemRarity = stack.getRarity();
        return itemRarity.ordinal() >= minRarity.ordinal();
    }
}
