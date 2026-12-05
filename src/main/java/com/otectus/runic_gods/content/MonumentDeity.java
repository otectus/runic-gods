package com.otectus.runic_gods.content;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * The deity carving a monument shows. A block-state property can only hold a
 * fixed set of values, so the eight built-in patrons each get their own and
 * every datapack god shares {@link #OTHER}; the block entity still records the
 * exact god id.
 */
public enum MonumentDeity implements StringRepresentable {
    NONE,
    AUREX,
    CHRONYX,
    KHELR,
    MERIDIAN,
    MORTYSS,
    NYXARA,
    UMBRIEL,
    VIREN,
    OTHER;

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static MonumentDeity of(@Nullable ResourceLocation godId) {
        if (godId == null) {
            return NONE;
        }
        if (!"runic_gods".equals(godId.getNamespace())) {
            return OTHER;
        }
        for (MonumentDeity deity : values()) {
            if (deity != NONE && deity != OTHER && deity.getSerializedName().equals(godId.getPath())) {
                return deity;
            }
        }
        return OTHER;
    }

    public static MonumentDeity of(@Nullable String godId) {
        return godId == null || godId.isEmpty() ? NONE : of(ResourceLocation.tryParse(godId));
    }
}
