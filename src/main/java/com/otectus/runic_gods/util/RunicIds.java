package com.otectus.runic_gods.util;

import net.minecraft.resources.ResourceLocation;

import java.util.Optional;

/**
 * Single place where a raw id string becomes a ResourceLocation.
 *
 * Ids reach us from NBT, datapack JSON and commands, so a bare {@code "umbriel"}
 * is common and {@code ResourceLocation.parse(...)} would throw on anything
 * malformed. {@code ResourceLocation.tryParse} alone is not enough either: it
 * silently defaults a bare string to the {@code minecraft} namespace, which is
 * never what this mod means.
 */
public final class RunicIds {

    private RunicIds() {
    }

    /**
     * Fully qualified ids pass through unchanged; a bare id takes
     * {@code ownerNamespace}. Throws only on genuinely malformed input.
     */
    public static ResourceLocation resolve(String raw, String ownerNamespace) {
        if (raw == null) {
            throw new IllegalArgumentException("Cannot resolve a null id");
        }
        if (raw.indexOf(':') >= 0) {
            ResourceLocation qualified = ResourceLocation.tryParse(raw);
            if (qualified == null) {
                throw new IllegalArgumentException("Malformed resource location: " + raw);
            }
            return qualified;
        }
        return ResourceLocation.fromNamespaceAndPath(ownerNamespace, raw);
    }

    /** Same resolution, but empty instead of throwing. Safe on a render thread. */
    public static Optional<ResourceLocation> tryResolve(String raw, String ownerNamespace) {
        if (raw == null || raw.isEmpty()) {
            return Optional.empty();
        }
        try {
            return Optional.of(resolve(raw, ownerNamespace));
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }

    /** The form written back to NBT and save data — always fully qualified. */
    public static String canonical(ResourceLocation id) {
        return id.toString();
    }
}
