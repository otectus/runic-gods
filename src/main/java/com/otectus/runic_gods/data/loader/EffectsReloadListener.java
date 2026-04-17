package com.otectus.runic_gods.data.loader;

import com.google.gson.Gson;
import com.otectus.runic_gods.data.EffectDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import net.minecraft.resources.ResourceLocation;
import java.util.Map;
import java.util.Optional;

public class EffectsReloadListener extends RunicGodsJsonLoader<EffectDefinition> {
    public EffectsReloadListener(Gson gson) {
        super(gson, "runic_gods/effects", "effect");
    }

    @Override
    protected Optional<EffectDefinition> parse(ResourceLocation location, com.google.gson.JsonObject json) {
        return EffectDefinition.fromJson(location, json);
    }

    @Override
    protected void onApply(Map<ResourceLocation, EffectDefinition> data) {
        RunicGodsDataManager.setEffects(data);
    }
}
