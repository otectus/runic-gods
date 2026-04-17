package com.otectus.runic_gods.data.loader;

import com.google.gson.Gson;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.network.ModNetwork;
import net.minecraft.resources.ResourceLocation;
import java.util.Map;
import java.util.Optional;

public class GodsReloadListener extends RunicGodsJsonLoader<GodDefinition> {
    public GodsReloadListener(Gson gson) {
        super(gson, "runic_gods/gods", "god");
    }

    @Override
    protected Optional<GodDefinition> parse(ResourceLocation location, com.google.gson.JsonObject json) {
        return GodDefinition.fromJson(location, json);
    }

    @Override
    protected void onApply(Map<ResourceLocation, GodDefinition> data) {
        RunicGodsDataManager.setGods(data);
        // Broadcast updated render data to all connected clients
        try {
            ModNetwork.broadcastGodRenderData();
        } catch (Exception ignored) {
            // Network may not be ready during initial load
        }
    }
}
