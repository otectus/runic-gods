package com.otectus.runic_gods.data.loader;

import com.google.gson.Gson;
import com.otectus.runic_gods.data.OfferingValidatorDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import net.minecraft.resources.ResourceLocation;
import java.util.Map;
import java.util.Optional;

public class OfferingValidatorsReloadListener extends RunicGodsJsonLoader<OfferingValidatorDefinition> {
    public OfferingValidatorsReloadListener(Gson gson) {
        super(gson, "runic_gods/offering_validators", "offering validator");
    }

    @Override
    protected Optional<OfferingValidatorDefinition> parse(ResourceLocation location, com.google.gson.JsonObject json) {
        return OfferingValidatorDefinition.fromJson(location, json);
    }

    @Override
    protected void onApply(Map<ResourceLocation, OfferingValidatorDefinition> data) {
        RunicGodsDataManager.setOfferingValidators(data);
    }
}
