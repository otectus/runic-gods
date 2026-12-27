package com.otectus.runic_gods.site;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.util.RunicIds;
import net.minecraft.resources.ResourceLocation;

import java.util.Optional;

/**
 * Datapack definition of a Sacred Site archetype under
 * {@code data/<ns>/runic_gods/sacred_sites/<path>.json}.
 */
public record SacredSiteDefinition(
        ResourceLocation id,
        ResourceLocation godId,
        SacredSiteRegistry.SiteKind kind,
        ResourceLocation structureId,
        int radius,
        float pilgrimageFavor,
        int orderStanding,
        String loreKey,
        boolean allowAvatarSummon
) {
    public static Optional<SacredSiteDefinition> fromJson(ResourceLocation id, JsonElement raw) {
        if (raw == null || !raw.isJsonObject()) {
            RunicGodsMod.LOGGER.error("runic_gods sacred_site {}: expected JSON object", id);
            return Optional.empty();
        }
        JsonObject obj = raw.getAsJsonObject();
        String godRaw = str(obj, "god_id", "");
        Optional<ResourceLocation> godLoc = RunicIds.tryResolve(godRaw, id.getNamespace());
        if (godLoc.isEmpty()) {
            RunicGodsMod.LOGGER.error("runic_gods sacred_site {}: missing or invalid god_id '{}'", id, godRaw);
            return Optional.empty();
        }
        SacredSiteRegistry.SiteKind kind = SacredSiteRegistry.SiteKind.parse(str(obj, "kind", "shrine"));
        String structureRaw = str(obj, "structure_id", id.toString());
        ResourceLocation structureId = ResourceLocation.tryParse(structureRaw);
        if (structureId == null) {
            RunicGodsMod.LOGGER.error("runic_gods sacred_site {}: invalid structure_id '{}'", id, structureRaw);
            return Optional.empty();
        }
        int radius = clampInt(intVal(obj, "radius", kind == SacredSiteRegistry.SiteKind.TEMPLE ? 18 : 10), 6, 64);
        float favor = clampFloat(floatVal(obj, "pilgrimage_favor", kind == SacredSiteRegistry.SiteKind.TEMPLE ? 6.0f : 3.0f), 0.0f, 50.0f);
        int standing = clampInt(intVal(obj, "order_standing", kind == SacredSiteRegistry.SiteKind.TEMPLE ? 10 : 5), 0, 100);
        String loreKey = str(obj, "lore_key", "runic_gods.stele." + godLoc.get().getPath() + "." + kind.key());
        boolean summon = boolVal(obj, "allow_avatar_summon", kind == SacredSiteRegistry.SiteKind.TEMPLE);
        return Optional.of(new SacredSiteDefinition(id, godLoc.get(), kind, structureId, radius, favor, standing, loreKey, summon));
    }

    private static String str(JsonObject o, String k, String def) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : def;
    }

    private static int intVal(JsonObject o, String k, int def) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsInt() : def;
    }

    private static float floatVal(JsonObject o, String k, float def) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsFloat() : def;
    }

    private static boolean boolVal(JsonObject o, String k, boolean def) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsBoolean() : def;
    }

    private static int clampInt(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    private static float clampFloat(float v, float min, float max) {
        return Float.isFinite(v) ? Math.max(min, Math.min(max, v)) : min;
    }
}
