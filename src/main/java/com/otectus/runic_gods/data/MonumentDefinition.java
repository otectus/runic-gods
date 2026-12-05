package com.otectus.runic_gods.data;

import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import java.util.Optional;

public record MonumentDefinition(int schema, ResourceLocation id, JsonObject raw) {
    public static Optional<MonumentDefinition> fromJson(ResourceLocation location, JsonObject json) {
        int schema = RunicGodsJsonUtil.getInt(json, "schema", 1);
        String idRaw = RunicGodsJsonUtil.getString(json, "variant", location.getPath());
        ResourceLocation id = RunicGodsJsonUtil.parseId(idRaw, location);
        return Optional.of(new MonumentDefinition(schema, id, json.deepCopy()));
    }
}
