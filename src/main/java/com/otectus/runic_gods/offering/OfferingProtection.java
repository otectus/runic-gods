package com.otectus.runic_gods.offering;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.item.DivineBowItem;
import com.otectus.runic_gods.item.DivineCrossbowItem;
import com.otectus.runic_gods.item.DivineWeaponItem;
import com.otectus.runic_gods.util.ItemDataUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BundleItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.WritableBookContent;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.neoforged.neoforge.capabilities.Capabilities;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

public final class OfferingProtection {

    public static final TagKey<Item> NEVER_OFFER =
            ItemTags.create(ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "never_offer"));
    public static final TagKey<Item> PROTECTED =
            ItemTags.create(ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "offering_protected"));

    public enum Reason {
        TAGGED,
        NAMED,
        ENCHANTED,
        BOOK,
        CONTAINER,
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

    @Nullable
    public static Reason protectedReason(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        if (stack.is(PROTECTED) || stack.has(DataComponents.JUKEBOX_PLAYABLE)) {
            return Reason.TAGGED;
        }
        Item item = stack.getItem();
        if (item instanceof DivineWeaponItem || item instanceof DivineBowItem || item instanceof DivineCrossbowItem) {
            return Reason.ARTIFACT;
        }
        if (stack.has(DataComponents.CUSTOM_NAME)) {
            return Reason.NAMED;
        }
        if (stack.isEnchanted() || !stack.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY).isEmpty()) {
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
        if (stack.is(Items.WRITABLE_BOOK)) {
            WritableBookContent content = stack.get(DataComponents.WRITABLE_BOOK_CONTENT);
            return content != null && !content.pages().isEmpty();
        }
        return false;
    }

    private static boolean isContainer(ItemStack stack) {
        ItemContainerContents container = stack.get(DataComponents.CONTAINER);
        if (container != null && container.nonEmptyStream().findAny().isPresent()) {
            return true;
        }
        CompoundTag blockEntity = ItemDataUtil.getBlockEntityTagCopy(stack);
        if (blockEntity != null && !blockEntity.getList("Items", Tag.TAG_COMPOUND).isEmpty()) {
            return true;
        }
        if (stack.getItem() instanceof BundleItem) {
            BundleContents bundle = stack.getOrDefault(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY);
            if (!bundle.isEmpty()) {
                return true;
            }
        }
        return stack.getCapability(Capabilities.ItemHandler.ITEM) != null;
    }
}
