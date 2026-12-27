package com.otectus.runic_gods.order;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.util.RunicIds;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Datapack definition of a Religious Order under
 * {@code data/<ns>/runic_gods/orders/<path>.json}.
 */
public record ReligiousOrderDefinition(
        ResourceLocation id,
        ResourceLocation godId,
        String nameKey,
        String mottoKey,
        List<ResourceLocation> rivalOrderIds,
        String representativeTitleId
) {
    public static Optional<ReligiousOrderDefinition> fromJson(ResourceLocation id, JsonElement raw) {
        if (raw == null || !raw.isJsonObject()) {
            RunicGodsMod.LOGGER.error("runic_gods order {}: expected JSON object", id);
            return Optional.empty();
        }
        JsonObject obj = raw.getAsJsonObject();
        String godRaw = str(obj, "god_id", "");
        Optional<ResourceLocation> godLoc = RunicIds.tryResolve(godRaw, id.getNamespace());
        if (godLoc.isEmpty()) {
            RunicGodsMod.LOGGER.error("runic_gods order {}: missing or invalid god_id '{}'", id, godRaw);
            return Optional.empty();
        }
        String nameKey = str(obj, "name_key", "runic_gods.order." + id.getPath() + ".name");
        String mottoKey = str(obj, "motto_key", "runic_gods.order." + id.getPath() + ".motto");
        List<ResourceLocation> rivals = new ArrayList<>();
        if (obj.has("rival_orders") && obj.get("rival_orders").isJsonArray()) {
            for (JsonElement el : obj.getAsJsonArray("rival_orders")) {
                if (el.isJsonPrimitive()) {
                    RunicIds.tryResolve(el.getAsString(), id.getNamespace()).ifPresent(rivals::add);
                }
            }
        }
        String repTitle = str(obj, "representative_title", "order_" + godLoc.get().getPath());
        return Optional.of(new ReligiousOrderDefinition(id, godLoc.get(), nameKey, mottoKey, List.copyOf(rivals), repTitle));
    }

    private static String str(JsonObject o, String k, String def) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : def;
    }
}
