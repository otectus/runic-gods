package com.otectus.runic_gods.compat;

import net.minecraft.resources.ResourceLocation;

import java.util.Optional;

/**
 * The six BrassAmber Battletower variants whose golem bosses we intercept.
 * Mapping from entity ResourceLocation to TowerType is done here so we don't
 * need BABT as a compile dependency.
 */
public enum TowerType {
    LAND,
    OCEAN,
    CORE,
    NETHER,
    END,
    SKY;

    public static final String BABT_MODID = "ba_bt";

    public static Optional<TowerType> fromGolemEntityId(ResourceLocation entityId) {
        if (entityId == null) return Optional.empty();
        if (!BABT_MODID.equals(entityId.getNamespace())) return Optional.empty();
        return switch (entityId.getPath()) {
            case "land_golem" -> Optional.of(LAND);
            case "ocean_golem" -> Optional.of(OCEAN);
            case "core_golem" -> Optional.of(CORE);
            case "nether_golem" -> Optional.of(NETHER);
            case "end_golem" -> Optional.of(END);
            case "sky_golem" -> Optional.of(SKY);
            default -> Optional.empty();
        };
    }
}
