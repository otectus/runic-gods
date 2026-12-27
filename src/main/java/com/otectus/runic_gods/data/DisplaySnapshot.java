package com.otectus.runic_gods.data;

import net.minecraft.core.registries.BuiltInRegistries;

import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;

/**
 * The sanitized, server-authored subset of god content that HUDs, tooltips,
 * screens and the codex may read.
 *
 * On a server the snapshot is derived from the live data manager; on a remote
 * client it is whatever the server last synchronized. {@link #current()} picks
 * the right one, so display code never has to know which side it runs on and
 * never reads the server's registries on a client that has none.
 */
public record DisplaySnapshot(long revision, Map<ResourceLocation, GodDisplay> gods) {

    /** One god as players see it. Every list is bounded when synchronized. */
    public record GodDisplay(
            ResourceLocation id,
            String displayName,
            String divineDomain,
            List<String> domains,
            String philosophy,
            String primaryRival,
            String secondaryRival,
            int[] thresholds,
            float favorCap,
            OfferingSummary offerings
    ) {
    }

    /** What a god accepts, at the level of item kinds; evidence rules stay server-side. */
    public record OfferingSummary(List<String> acceptItems, List<String> acceptTags, List<String> denyTags,
                                  String minRarity, boolean mustBeUnused, List<String> evidence) {
        public static final OfferingSummary NONE = new OfferingSummary(List.of(), List.of(), List.of(), "", false, List.of());

        public OfferingSummary {
            acceptItems = List.copyOf(acceptItems);
            acceptTags = List.copyOf(acceptTags);
            denyTags = List.copyOf(denyTags);
            evidence = List.copyOf(evidence);
        }

        /** Reads the item-level half of an {@code item_rule} validator. */
        public static OfferingSummary fromJson(com.google.gson.JsonObject json) {
            var rules = json.has("rules") && json.get("rules").isJsonObject()
                    ? json.getAsJsonObject("rules") : new com.google.gson.JsonObject();
            List<String> items = new java.util.ArrayList<>();
            List<String> tags = new java.util.ArrayList<>();
            if (rules.has("accept_items") && rules.get("accept_items").isJsonArray()) {
                for (var element : rules.getAsJsonArray("accept_items")) {
                    String raw = element.getAsString();
                    if (raw.startsWith("#")) tags.add(raw.substring(1)); else items.add(raw);
                }
            }
            if (rules.has("accept_tags") && rules.get("accept_tags").isJsonArray()) {
                for (var element : rules.getAsJsonArray("accept_tags")) {
                    String raw = element.getAsString();
                    tags.add(raw.startsWith("#") ? raw.substring(1) : raw);
                }
            }
            List<String> deny = new java.util.ArrayList<>();
            if (rules.has("deny_tags") && rules.get("deny_tags").isJsonArray()) {
                for (var element : rules.getAsJsonArray("deny_tags")) {
                    String raw = element.getAsString();
                    deny.add(raw.startsWith("#") ? raw.substring(1) : raw);
                }
            }
            List<String> evidence = new java.util.ArrayList<>();
            for (String key : List.of("must_be_crafted", "requires_kill_credit", "requires_deathbound")) {
                if (rules.has(key) && rules.get(key).isJsonPrimitive() && rules.get(key).getAsBoolean()) {
                    evidence.add(key);
                }
            }
            String minRarity = rules.has("min_rarity") ? rules.get("min_rarity").getAsString() : "";
            boolean unused = rules.has("must_be_unused") && rules.get("must_be_unused").getAsBoolean();
            return new OfferingSummary(items, tags, deny, minRarity, unused, evidence);
        }

        /** The same item-level rule {@code ItemRuleValidator.matchesItem} applies. */
        public boolean matches(net.minecraft.world.item.ItemStack stack) {
            if (stack.isEmpty() || (mustBeUnused && stack.isDamaged())) return false;
            if (!minRarity.isEmpty() && stack.getRarity().ordinal()
                    < rarityOrdinal(minRarity)) return false;
            for (String tag : denyTags) {
                ResourceLocation id = ResourceLocation.tryParse(tag);
                if (id != null && stack.is(net.minecraft.tags.TagKey.create(
                        net.minecraft.core.registries.Registries.ITEM, id))) return false;
            }
            if (acceptItems.isEmpty() && acceptTags.isEmpty()) return true;
            ResourceLocation itemId = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
            for (String item : acceptItems) {
                ResourceLocation id = item.indexOf(':') < 0 ? ResourceLocation.tryBuild("minecraft", item)
                        : ResourceLocation.tryParse(item);
                if (id != null && id.equals(itemId)) return true;
            }
            for (String tag : acceptTags) {
                ResourceLocation id = tag.indexOf(':') < 0 ? ResourceLocation.tryBuild("minecraft", tag)
                        : ResourceLocation.tryParse(tag);
                if (id != null && stack.is(net.minecraft.tags.TagKey.create(
                        net.minecraft.core.registries.Registries.ITEM, id))) return true;
            }
            return false;
        }

        private static int rarityOrdinal(String raw) {
            return switch (raw.toLowerCase(java.util.Locale.ROOT)) {
                case "uncommon" -> 1;
                case "rare" -> 2;
                case "epic" -> 3;
                default -> 0;
            };
        }
    }

    public static final DisplaySnapshot EMPTY = new DisplaySnapshot(0L, Map.of());

    /** Set by the client when the server's snapshot arrives; cleared on disconnect. */
    private static volatile DisplaySnapshot client = EMPTY;

    public DisplaySnapshot {
        gods = Map.copyOf(gods);
    }

    public static DisplaySnapshot current() {
        DataSnapshot server = RunicGodsDataManager.getSnapshot();
        if (!server.gods().isEmpty()) {
            return server.display();
        }
        return client;
    }

    private static volatile DisplaySnapshot derived = EMPTY;
    private static volatile long derivedGeneration = -1L;

    /** Builds (or reuses) the display view of a server snapshot. */
    static DisplaySnapshot derive(DataSnapshot snapshot) {
        if (derivedGeneration == snapshot.generation() && derived != EMPTY) {
            return derived;
        }
        Map<ResourceLocation, GodDisplay> gods = new java.util.HashMap<>();
        snapshot.gods().forEach((id, god) -> gods.put(id, fromDefinition(god, snapshot)));
        DisplaySnapshot built = new DisplaySnapshot(snapshot.generation(), gods);
        derived = built;
        derivedGeneration = snapshot.generation();
        return built;
    }

    static GodDisplay fromDefinition(GodDefinition god, DataSnapshot snapshot) {
        var thresholds = god.favor().thresholds();
        return new GodDisplay(god.id(), god.displayName(), god.divineDomain(), god.domains(), god.philosophy(),
                god.rivals().primary(), god.rivals().secondary(),
                new int[]{thresholds.initiate(), thresholds.devout(), thresholds.exalted(), thresholds.ascendant()},
                (float) god.favor().cap(), offeringSummary(god, snapshot));
    }

    private static OfferingSummary offeringSummary(GodDefinition god, DataSnapshot snapshot) {
        ResourceLocation validatorId = com.otectus.runic_gods.offering.OfferingValidatorRegistry.resolveIdIn(
                god.worship().offering().validator(), god.id().getNamespace(), snapshot.offeringValidators().keySet());
        OfferingValidatorDefinition definition = validatorId == null ? null : snapshot.offeringValidators().get(validatorId);
        return definition == null ? OfferingSummary.NONE : OfferingSummary.fromJson(definition.raw());
    }

    public static void setClient(DisplaySnapshot snapshot) {
        client = snapshot == null ? EMPTY : snapshot;
    }

    public static DisplaySnapshot client() {
        return client;
    }

    @Nullable
    public GodDisplay god(ResourceLocation id) {
        return gods.get(id);
    }

    @Nullable
    public String displayName(ResourceLocation id) {
        GodDisplay god = gods.get(id);
        return god == null ? null : god.displayName();
    }
}
