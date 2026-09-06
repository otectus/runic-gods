package com.otectus.runic_gods.data;

import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Lightweight subset of GodDefinition containing only the fields needed
 * for client-side rendering. Synced to clients via SyncGodRenderDataPacket.
 */
public record GodRenderData(
        ResourceLocation skinTexture,
        @Nullable ResourceLocation enragedSkinTexture,
        List<String> accessories,
        String divineDomain,
        String displayName,
        String gender,
        ResourceLocation modelResource,
        ResourceLocation animationResource
) {
    public static GodRenderData from(GodDefinition god) {
        return new GodRenderData(
                god.boss().skinTexture(),
                god.boss().enragedSkinTexture(),
                god.boss().accessories(),
                god.divineDomain(),
                god.displayName(),
                god.gender(),
                god.modelResource(),
                god.animationResource()
        );
    }
}
