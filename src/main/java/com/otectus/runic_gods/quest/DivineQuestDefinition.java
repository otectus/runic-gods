package com.otectus.runic_gods.quest;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.util.RunicIds;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Datapack definition of a multi-stage Divine Quest or Pilgrimage under
 * {@code data/<ns>/runic_gods/quests/<path>.json}.
 */
public record DivineQuestDefinition(
        ResourceLocation id,
        @Nullable ResourceLocation godId,
        String titleKey,
        String descriptionKey,
        int minTier,
        boolean repeatable,
        long cooldownTicks,
        List<Stage> stages,
        Rewards rewards
) {
    public enum StageType {
        VISIT_SITE,
        READ_STELE,
        PRAY,
        OFFER,
        PERFORM_RITUAL,
        DEFEAT_WORTHY,
        DEFEAT_AVATAR,
        ATONE,
        RECONCILE;

        @Nullable
        public static StageType parse(String raw) {
            if (raw == null) return null;
            for (StageType t : values()) {
                if (t.name().equalsIgnoreCase(raw)) return t;
            }
            return null;
        }

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public record Stage(StageType type, String target, int count, String descriptionKey) {
    }

    public record RewardItem(ResourceLocation itemId, int count, @Nullable String godTag) {
    }

    public record Rewards(float favor, int orderStanding, List<RewardItem> items) {
    }

    public static Optional<DivineQuestDefinition> fromJson(ResourceLocation id, JsonElement raw) {
        if (raw == null || !raw.isJsonObject()) {
            RunicGodsMod.LOGGER.error("runic_gods quest {}: expected JSON object", id);
            return Optional.empty();
        }
        JsonObject obj = raw.getAsJsonObject();
        ResourceLocation godId = null;
        if (obj.has("god_id") && obj.get("god_id").isJsonPrimitive() && !obj.get("god_id").getAsString().isBlank()) {
            godId = RunicIds.tryResolve(obj.get("god_id").getAsString(), id.getNamespace()).orElse(null);
            if (godId == null) {
                RunicGodsMod.LOGGER.error("runic_gods quest {}: invalid god_id '{}'", id, obj.get("god_id").getAsString());
                return Optional.empty();
            }
        }
        String titleKey = str(obj, "title_key", "runic_gods.quest." + id.getPath() + ".title");
        String descKey = str(obj, "description_key", "runic_gods.quest." + id.getPath() + ".desc");
        int minTier = Math.max(0, Math.min(4, intVal(obj, "min_tier", 0)));
        boolean repeatable = boolVal(obj, "repeatable", false);
        long cooldown = Math.max(0L, longVal(obj, "cooldown_ticks", 24_000L));

        if (!obj.has("stages") || !obj.get("stages").isJsonArray()) {
            RunicGodsMod.LOGGER.error("runic_gods quest {}: missing stages array", id);
            return Optional.empty();
        }
        List<Stage> stages = new ArrayList<>();
        JsonArray arr = obj.getAsJsonArray("stages");
        for (int i = 0; i < arr.size(); i++) {
            if (!arr.get(i).isJsonObject()) {
                RunicGodsMod.LOGGER.error("runic_gods quest {}: stage {} is not an object", id, i);
                return Optional.empty();
            }
            JsonObject st = arr.get(i).getAsJsonObject();
            StageType type = StageType.parse(str(st, "type", ""));
            if (type == null) {
                RunicGodsMod.LOGGER.error("runic_gods quest {}: unknown stage type '{}'", id, str(st, "type", ""));
                return Optional.empty();
            }
            String target = str(st, "target", "");
            int count = Math.max(1, Math.min(1000, intVal(st, "count", 1)));
            String stDesc = str(st, "description_key", "runic_gods.quest." + id.getPath() + ".stage." + (i + 1));
            stages.add(new Stage(type, target, count, stDesc));
        }
        if (stages.isEmpty()) {
            RunicGodsMod.LOGGER.error("runic_gods quest {}: stages array must not be empty", id);
            return Optional.empty();
        }

        float favor = 0.0f;
        int standing = 0;
        List<RewardItem> items = new ArrayList<>();
        if (obj.has("rewards") && obj.get("rewards").isJsonObject()) {
            JsonObject rew = obj.getAsJsonObject("rewards");
            favor = Math.max(0.0f, Math.min(50.0f, floatVal(rew, "favor", 0.0f)));
            standing = Math.max(0, Math.min(200, intVal(rew, "order_standing", 15)));
            if (rew.has("items") && rew.get("items").isJsonArray()) {
                for (JsonElement el : rew.getAsJsonArray("items")) {
                    if (!el.isJsonObject()) continue;
                    JsonObject itemObj = el.getAsJsonObject();
                    ResourceLocation itemId = ResourceLocation.tryParse(str(itemObj, "item", ""));
                    if (itemId == null) {
                        RunicGodsMod.LOGGER.error("runic_gods quest {}: invalid reward item id", id);
                        return Optional.empty();
                    }
                    int count = Math.max(1, Math.min(64, intVal(itemObj, "count", 1)));
                    String godTag = str(itemObj, "god_id", "");
                    items.add(new RewardItem(itemId, count, godTag.isBlank() ? null : godTag));
                }
            }
        }
        return Optional.of(new DivineQuestDefinition(id, godId, titleKey, descKey, minTier, repeatable, cooldown,
                List.copyOf(stages), new Rewards(favor, standing, List.copyOf(items))));
    }

    private static String str(JsonObject o, String k, String def) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : def;
    }

    private static int intVal(JsonObject o, String k, int def) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsInt() : def;
    }

    private static long longVal(JsonObject o, String k, long def) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsLong() : def;
    }

    private static float floatVal(JsonObject o, String k, float def) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsFloat() : def;
    }

    private static boolean boolVal(JsonObject o, String k, boolean def) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsBoolean() : def;
    }
}
