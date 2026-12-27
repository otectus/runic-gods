package com.otectus.runic_gods.devotion;

import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** A god's compiled devotion: its objectives, its optional vow and its Ascendant feat. */
public record DevotionDefinition(
        ResourceLocation god,
        List<ObjectiveSpec> objectives,
        @Nullable VowSpec vow,
        @Nullable FeatSpec feat
) {
    public static final DevotionDefinition NONE = new DevotionDefinition(
            ResourceLocation.fromNamespaceAndPath("runic_gods", "none"), List.of(), null, null);

    public DevotionDefinition {
        objectives = List.copyOf(objectives);
    }

    @Nullable
    public ObjectiveSpec objective(String id) {
        for (ObjectiveSpec spec : objectives) {
            if (spec.id().equals(id) || spec.key().equals(id)) {
                return spec;
            }
        }
        return null;
    }
}
