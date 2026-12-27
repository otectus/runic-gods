package com.otectus.runic_gods.util;

import com.otectus.runic_gods.registry.ModDataComponents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import org.jetbrains.annotations.Nullable;

/**
 * Helper for NeoForge 1.21.1 item data components with transparent fallback reads
 * from {@link DataComponents#CUSTOM_DATA} for migrated or datapack-authored stacks.
 */
public final class ItemDataUtil {

    private ItemDataUtil() {
    }

    @Nullable
    public static String getGodIdRaw(ItemStack stack) {
        String id = stack.get(ModDataComponents.GOD_ID.get());
        if (id != null) {
            return id;
        }
        CustomData custom = stack.get(DataComponents.CUSTOM_DATA);
        if (custom != null) {
            CompoundTag tag = custom.copyTag();
            if (tag.contains("GodId")) {
                return tag.getString("GodId");
            }
        }
        return null;
    }

    public static void setGodIdRaw(ItemStack stack, String godId) {
        stack.set(ModDataComponents.GOD_ID.get(), godId);
    }

    @Nullable
    public static String getSourceGod(ItemStack stack) {
        String id = stack.get(ModDataComponents.SOURCE_GOD.get());
        if (id != null) {
            return id;
        }
        CustomData custom = stack.get(DataComponents.CUSTOM_DATA);
        if (custom != null) {
            CompoundTag tag = custom.copyTag();
            if (tag.contains("SourceGod")) {
                return tag.getString("SourceGod");
            }
        }
        return null;
    }

    public static void setSourceGod(ItemStack stack, String godId) {
        stack.set(ModDataComponents.SOURCE_GOD.get(), godId);
    }

    public static CompoundTag getDivineFlagsCopy(ItemStack stack) {
        CustomData flags = stack.get(ModDataComponents.DIVINE_FLAGS.get());
        if (flags != null) {
            return flags.copyTag();
        }
        CustomData custom = stack.get(DataComponents.CUSTOM_DATA);
        if (custom != null) {
            CompoundTag tag = custom.copyTag();
            if (tag.contains("DivineFlags")) {
                return tag.getCompound("DivineFlags").copy();
            }
        }
        return new CompoundTag();
    }

    public static void setDivineFlags(ItemStack stack, CompoundTag flags) {
        stack.set(ModDataComponents.DIVINE_FLAGS.get(), CustomData.of(flags.copy()));
    }

    public static long getDivineFlagLong(ItemStack stack, String key) {
        CustomData flags = stack.get(ModDataComponents.DIVINE_FLAGS.get());
        if (flags != null) {
            return flags.copyTag().getLong(key);
        }
        CustomData custom = stack.get(DataComponents.CUSTOM_DATA);
        if (custom != null) {
            CompoundTag tag = custom.copyTag();
            if (tag.contains("DivineFlags")) {
                return tag.getCompound("DivineFlags").getLong(key);
            }
        }
        return 0L;
    }

    @Nullable
    public static CompoundTag getBlockEntityTagCopy(ItemStack stack) {
        CustomData beData = stack.get(DataComponents.BLOCK_ENTITY_DATA);
        if (beData != null && !beData.isEmpty()) {
            return beData.copyTag();
        }
        CustomData custom = stack.get(DataComponents.CUSTOM_DATA);
        if (custom != null && !custom.isEmpty()) {
            CompoundTag tag = custom.copyTag();
            if (tag.contains("BlockEntityTag")) {
                return tag.getCompound("BlockEntityTag").copy();
            }
        }
        return null;
    }

    @Nullable
    public static String getSiteKind(ItemStack stack) {
        String kind = stack.get(ModDataComponents.SITE_KIND.get());
        if (kind != null) return kind;
        CustomData custom = stack.get(DataComponents.CUSTOM_DATA);
        if (custom != null) {
            CompoundTag tag = custom.copyTag();
            if (tag.contains("SiteKind")) return tag.getString("SiteKind");
        }
        return null;
    }

    public static void setSiteKind(ItemStack stack, String kind) {
        stack.set(ModDataComponents.SITE_KIND.get(), kind);
    }

    @Nullable
    public static String getOrderId(ItemStack stack) {
        String id = stack.get(ModDataComponents.ORDER_ID.get());
        if (id != null) return id;
        CustomData custom = stack.get(DataComponents.CUSTOM_DATA);
        if (custom != null) {
            CompoundTag tag = custom.copyTag();
            if (tag.contains("OrderId")) return tag.getString("OrderId");
        }
        return null;
    }

    public static void setOrderId(ItemStack stack, String orderId) {
        stack.set(ModDataComponents.ORDER_ID.get(), orderId);
    }

    public static int getAttunedTier(ItemStack stack) {
        Integer tier = stack.get(ModDataComponents.ATTUNED_TIER.get());
        if (tier != null) return tier;
        CustomData custom = stack.get(DataComponents.CUSTOM_DATA);
        if (custom != null) {
            CompoundTag tag = custom.copyTag();
            if (tag.contains("AttunedTier")) return tag.getInt("AttunedTier");
        }
        return 0;
    }

    public static void setAttunedDisplay(ItemStack stack, int tier, @Nullable String godId) {
        if (tier <= 0) {
            stack.remove(ModDataComponents.ATTUNED_TIER.get());
            stack.remove(ModDataComponents.ATTUNED_GOD.get());
        } else {
            stack.set(ModDataComponents.ATTUNED_TIER.get(), tier);
            if (godId != null) {
                stack.set(ModDataComponents.ATTUNED_GOD.get(), godId);
            }
        }
    }

    @Nullable
    public static String getEntropyNext(ItemStack stack) {
        String next = stack.get(ModDataComponents.ENTROPY_NEXT.get());
        if (next != null) return next;
        CustomData custom = stack.get(DataComponents.CUSTOM_DATA);
        if (custom != null) {
            CompoundTag tag = custom.copyTag();
            if (tag.contains("EntropyNext")) return tag.getString("EntropyNext");
        }
        return null;
    }

    public static void setEntropyNext(ItemStack stack, String key) {
        stack.set(ModDataComponents.ENTROPY_NEXT.get(), key);
    }

    public static int getChronoHits(ItemStack stack) {
        Integer hits = stack.get(ModDataComponents.CHRONO_HITS.get());
        return hits != null ? hits : 0;
    }

    public static void setChronoHits(ItemStack stack, int hits) {
        if (hits <= 0) {
            stack.remove(ModDataComponents.CHRONO_HITS.get());
        } else {
            stack.set(ModDataComponents.CHRONO_HITS.get(), hits);
        }
    }
}
