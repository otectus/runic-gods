package com.otectus.runic_gods.offering;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.item.DivineBowItem;
import com.otectus.runic_gods.item.DivineCrossbowItem;
import com.otectus.runic_gods.item.DivineWeaponItem;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BundleItem;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * Which stacks a plain-use quick offering must refuse, and which no offering
 * may ever take.
 *
 * Protection is a guard against accidents, not a ban: a protected stack can
 * still be offered with the deliberate sneak-use preview and confirmation.
 * {@code #runic_gods:never_offer} is a ban - the mod's own runes, sigils,
 * tokens and locators are tools, and offering one would only lose it.
 */
public final class OfferingProtection {

    public static final TagKey<Item> NEVER_OFFER =
            ItemTags.create(new ResourceLocation(RunicGodsMod.MODID, "never_offer"));
    public static final TagKey<Item> PROTECTED =
            ItemTags.create(new ResourceLocation(RunicGodsMod.MODID, "offering_protected"));

    public enum Reason {
        /** In {@code #runic_gods:offering_protected}. */
        TAGGED,
        /** Renamed on an anvil. */
        NAMED,
        /** Carries enchantments, applied or stored. */
        ENCHANTED,
        /** A written, writable-with-pages or knowledge book. */
        BOOK,
        /** Holds other items: a shulker box, a bundle, a backpack. */
        CONTAINER,
        /** A divine weapon. */
        ARTIFACT;

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    private OfferingProtection() {
    }

    public static boolean neverOffer(ItemStack stack) {
        return stack.is(NEVER_OFFER);
    }

    /** Why a quick offering must not take this stack, or null when it may. */
    @Nullable
    public static Reason protectedReason(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        if (stack.is(PROTECTED)) {
            return Reason.TAGGED;
        }
        Item item = stack.getItem();
        if (item instanceof DivineWeaponItem || item instanceof DivineBowItem || item instanceof DivineCrossbowItem) {
            return Reason.ARTIFACT;
        }
        if (stack.hasCustomHoverName()) {
            return Reason.NAMED;
        }
        if (stack.isEnchanted() || !EnchantedBookItem.getEnchantments(stack).isEmpty()) {
            return Reason.ENCHANTED;
        }
        if (isFunctionalBook(stack)) {
            return Reason.BOOK;
        }
        if (isContainer(stack)) {
            return Reason.CONTAINER;
        }
        return null;
    }

    private static boolean isFunctionalBook(ItemStack stack) {
        if (stack.is(Items.WRITTEN_BOOK) || stack.is(Items.KNOWLEDGE_BOOK)) {
            return true;
        }
        CompoundTag tag = stack.getTag();
        return stack.is(Items.WRITABLE_BOOK) && tag != null && !tag.getList("pages", Tag.TAG_STRING).isEmpty();
    }

    /**
     * A stack that holds items. Anything exposing an item handler counts even
     * when empty - that is how backpacks present themselves - while block items
     * and bundles count only when they actually carry contents.
     */
    private static boolean isContainer(ItemStack stack) {
        CompoundTag blockEntity = BlockItem.getBlockEntityData(stack);
        if (blockEntity != null && !blockEntity.getList("Items", Tag.TAG_COMPOUND).isEmpty()) {
            return true;
        }
        if (stack.getItem() instanceof BundleItem && BundleItem.getFullnessDisplay(stack) > 0.0f) {
            return true;
        }
        return stack.getCapability(ForgeCapabilities.ITEM_HANDLER).isPresent();
    }
}
