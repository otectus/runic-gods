package com.otectus.runic_gods.data.loader;

import com.google.gson.Gson;
import com.otectus.runic_gods.data.MonumentDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import net.minecraft.resources.ResourceLocation;
import java.util.Map;
import java.util.Optional;

public class MonumentsReloadListener extends RunicGodsJsonLoader<MonumentDefinition> {
    public MonumentsReloadListener(Gson gson) {
        super(gson, "runic_gods/monuments", "monument");
    }

    @Override
    protected Optional<MonumentDefinition> parse(ResourceLocation location, com.google.gson.JsonObject json) {
        return MonumentDefinition.fromJson(location, json);
    }

    @Override
    protected void onApply(Map<ResourceLocation, MonumentDefinition> data) {
        RunicGodsDataManager.setMonuments(data);
    }
}
