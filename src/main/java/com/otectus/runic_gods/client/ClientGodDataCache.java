package com.otectus.runic_gods.client;

import com.otectus.runic_gods.data.GodRenderData;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * Client-side cache of god render data received from the server.
 * Populated via SyncGodRenderDataPacket on login and data reload.
 */
public final class ClientGodDataCache {

    private static volatile Map<ResourceLocation, GodRenderData> cache = Map.of();

    private ClientGodDataCache() {
    }

    public static void update(Map<ResourceLocation, GodRenderData> data) {
        cache = Map.copyOf(data);
    }

    @Nullable
    public static GodRenderData get(ResourceLocation godId) {
        return cache.get(godId);
    }

    public static void clear() {
        cache = Map.of();
    }
}
