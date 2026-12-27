package com.otectus.runic_gods.offering;

import com.otectus.runic_gods.TestBootstrap;
import com.otectus.runic_gods.offering.validators.ItemRuleValidator;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * accept_tags and accept_items were declared by all seventeen built-in
 * validators and read by none, so every validator accepted any non-empty stack.
 *
 * The accept decision is tested directly rather than through an ItemStack: a
 * stack needs a bootstrapped item registry, and the bug is in the rule, not in
 * the lookup.
 */
class ItemRuleValidatorTest {

    static {
        TestBootstrap.ensure();
    }

    private static final TagKey<Item> FIRE_THEMED = tag("runic_gods:fire_themed");
    private static final TagKey<Item> SMELTED = tag("runic_gods:smelted_goods");
    private static final ResourceLocation EMERALD = ResourceLocation.parse("minecraft:emerald");
    private static final ResourceLocation DIRT = ResourceLocation.parse("minecraft:dirt");

    private static TagKey<Item> tag(String id) {
        return TagKey.create(Registries.ITEM, ResourceLocation.parse(id));
    }

    /** Stands in for {@code stack::is}. */
    @SafeVarargs
    private static java.util.function.Predicate<TagKey<Item>> carrying(TagKey<Item>... tags) {
        Set<TagKey<Item>> carried = Set.of(tags);
        return carried::contains;
    }

    @Test
    void aValidatorDeclaringNeitherAcceptKeyRestrictsNothing() {
        assertTrue(ItemRuleValidator.isAccepted(List.of(), List.of(), DIRT, carrying()));
    }

    @Test
    void acceptTagsAdmitOnlyAStackCarryingOneOfThem() {
        List<TagKey<Item>> accept = List.of(FIRE_THEMED, SMELTED);

        assertTrue(ItemRuleValidator.isAccepted(accept, List.of(), DIRT, carrying(SMELTED)));
        assertFalse(ItemRuleValidator.isAccepted(accept, List.of(), DIRT, carrying()));
    }

    @Test
    void acceptItemsAdmitOnlyTheListedItems() {
        List<ResourceLocation> accept = List.of(EMERALD);

        assertTrue(ItemRuleValidator.isAccepted(List.of(), accept, EMERALD, carrying()));
        assertFalse(ItemRuleValidator.isAccepted(List.of(), accept, DIRT, carrying()));
    }

    @Test
    void eitherAcceptKeyIsEnoughWhenBothAreDeclared() {
        List<TagKey<Item>> tags = List.of(FIRE_THEMED);
        List<ResourceLocation> items = List.of(EMERALD);

        assertTrue(ItemRuleValidator.isAccepted(tags, items, DIRT, carrying(FIRE_THEMED)));
        assertTrue(ItemRuleValidator.isAccepted(tags, items, EMERALD, carrying()));
        assertFalse(ItemRuleValidator.isAccepted(tags, items, DIRT, carrying(SMELTED)));
    }

    @Test
    void anUnknownItemIdIsNotAccepted() {
        assertFalse(ItemRuleValidator.isAccepted(List.of(), List.of(EMERALD), null, carrying()));
    }

    @Test
    void everyBuiltInValidatorUsesOnlySupportedAcceptKeys() throws Exception {
        java.nio.file.Path dir = java.nio.file.Path.of(
                "src/main/resources/data/runic_gods/runic_gods/offering_validators");
        org.junit.jupiter.api.Assumptions.assumeTrue(java.nio.file.Files.isDirectory(dir),
                "validator definitions not on the working dir");

        try (var paths = java.nio.file.Files.list(dir)) {
            for (java.nio.file.Path path : paths.toList()) {
                String source = java.nio.file.Files.readString(path);
                assertFalse(source.contains("\"allow_items\""),
                        path.getFileName() + " uses allow_items, which nothing reads");
            }
        }
    }
}
