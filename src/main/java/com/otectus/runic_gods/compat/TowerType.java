package com.otectus.runic_gods.compat;

import net.minecraft.resources.ResourceLocation;

import java.util.Locale;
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
        return fromSuffixedId(entityId, "_golem");
    }

    /**
     * The tower an obelisk entity belongs to. Every BABT tower has one obelisk
     * entity, which keeps the tower's state: it unlocks the golem chest and
     * starts the collapse once it hears that the tower's guardian is dead.
     */
    public static Optional<TowerType> fromObeliskEntityId(ResourceLocation entityId) {
        return fromSuffixedId(entityId, "_obelisk");
    }

    /** {@code land}, {@code ocean}, ...: the prefix of this tower's BABT ids. */
    public String babtName() {
        return name().toLowerCase(Locale.ROOT);
    }

    /**
     * The loot table of this tower's own golem. It drops the guardian eye that
     * the next tower's monolith asks for, so an avatar holding the tower rolls it
     * in the golem's place.
     */
    public ResourceLocation golemLootTable() {
        return ResourceLocation.fromNamespaceAndPath(BABT_MODID, "entities/" + babtName() + "_golem");
    }

    /** The guardian eye this tower's golem drops (its loot table, unmodified). */
    public ResourceLocation guardianEyeItem() {
        return ResourceLocation.fromNamespaceAndPath(BABT_MODID, babtName() + "_golem_eye");
    }

    private static Optional<TowerType> fromSuffixedId(ResourceLocation entityId, String suffix) {
        if (entityId == null) return Optional.empty();
        if (!BABT_MODID.equals(entityId.getNamespace())) return Optional.empty();
        String path = entityId.getPath();
        if (!path.endsWith(suffix)) return Optional.empty();
        String prefix = path.substring(0, path.length() - suffix.length());
        for (TowerType type : values()) {
            if (type.babtName().equals(prefix)) return Optional.of(type);
        }
        return Optional.empty();
    }
}
