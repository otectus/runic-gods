package com.otectus.runic_gods.devotion;

import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * One compiled vow.
 *
 * @param durationTicks online ticks the vow must be kept
 * @param reward        favor for keeping it
 * @param stake         favor lost if it is broken; renouncing costs nothing
 * @param cooldownTicks online ticks after it ends before another vow may be sworn
 */
public record VowSpec(
        ResourceLocation god,
        String id,
        VowType type,
        long durationTicks,
        float reward,
        float stake,
        long cooldownTicks,
        JsonObject params,
        @Nullable String name,
        @Nullable String description
) {
    public String key() {
        return god + "/" + id;
    }

    public String translationKey() {
        return "runic_gods.vow." + god.getNamespace() + "." + god.getPath() + "." + id;
    }
}
