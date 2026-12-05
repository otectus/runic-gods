package com.otectus.runic_gods.codex;

import com.otectus.runic_gods.data.DisplaySnapshot;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/**
 * What a god accepts, in words a player reads: item names instead of ids, and
 * item tags under their {@code tag.item.<namespace>.<path>} name (the key EMI
 * and other viewers use), falling back to {@code #id} for a tag with no name.
 * Works on either side; on a client it needs only the item registry.
 */
public final class OfferingNames {

    private OfferingNames() {
    }

    /** "Bread, Cake, Common offerings, ..." for up to {@code limit} names, then "and N more". */
    public static Component accepted(DisplaySnapshot.OfferingSummary offerings, int limit) {
        List<Component> names = new ArrayList<>();
        for (String raw : offerings.acceptItems()) {
            names.add(item(raw));
        }
        for (String raw : offerings.acceptTags()) {
            names.add(tag(raw));
        }
        return join(names, limit);
    }

    public static Component tags(List<String> tags) {
        List<Component> names = new ArrayList<>();
        for (String raw : tags) {
            names.add(tag(raw));
        }
        return join(names, 12);
    }

    public static Component item(String raw) {
        ResourceLocation id = raw.indexOf(':') < 0 ? ResourceLocation.tryBuild("minecraft", raw) : ResourceLocation.tryParse(raw);
        Item item = id == null ? Items.AIR : BuiltInRegistries.ITEM.get(id);
        return item == Items.AIR ? Component.literal(raw) : item.getDescription();
    }

    public static Component tag(String raw) {
        String bare = raw.startsWith("#") ? raw.substring(1) : raw;
        ResourceLocation id = bare.indexOf(':') < 0 ? ResourceLocation.tryBuild("minecraft", bare) : ResourceLocation.tryParse(bare);
        if (id == null) {
            return Component.literal("#" + bare);
        }
        return Component.translatableWithFallback(tagKey(id), "#" + id);
    }

    /** The translation key a viewer looks up for an item tag's name. */
    public static String tagKey(ResourceLocation tag) {
        return "tag.item." + tag.getNamespace() + "." + tag.getPath().replace('/', '.');
    }

    private static Component join(List<Component> names, int limit) {
        MutableComponent out = Component.empty();
        int shown = Math.min(limit, names.size());
        for (int i = 0; i < shown; i++) {
            if (i > 0) out.append(", ");
            out.append(names.get(i));
        }
        if (names.size() > shown) {
            out.append(Component.translatable("runic_gods.codex.gen.and_more", names.size() - shown));
        }
        return out;
    }
}
