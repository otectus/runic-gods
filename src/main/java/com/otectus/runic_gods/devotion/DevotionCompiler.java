package com.otectus.runic_gods.devotion;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.data.validation.Diagnostic;
import com.otectus.runic_gods.util.Durations;
import com.otectus.runic_gods.util.RunicIds;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Compiles {@code data/<ns>/runic_gods/devotion/*.json} into
 * {@link DevotionDefinition}s, reporting every problem as a diagnostic with a
 * JSON path. Every key is known, every parameter is in range and every id
 * resolves; an objective the compiler cannot vouch for is never published.
 */
public final class DevotionCompiler {

    private static final long MAX_TICKS = 20L * 86400L * 30L;
    private static final Set<String> FILE_KEYS = Set.of("schema", "god", "objectives", "vow", "ascendant_feat",
            "comment", "_comment");
    private static final Set<String> OBJECTIVE_KEYS = Set.of("id", "type", "category", "favor", "goal", "cooldown",
            "window", "repeat_limit", "duration", "params", "name", "description", "requires", "fallback", "comment");
    private static final Set<String> VOW_KEYS = Set.of("id", "type", "duration", "reward", "stake", "cooldown",
            "params", "name", "description", "comment");
    private static final Set<String> FEAT_KEYS = Set.of("any_of", "comment");
    private static final Set<String> ALTERNATIVE_KEYS = Set.of("objectives", "vows_kept", "avatar", "contracts");
    private static final Set<String> REQUIREMENTS = Set.of("inventory_drops");

    /** What the compiler may look up; injectable so the rules run in unit tests. */
    public interface Lookups {
        boolean item(ResourceLocation id);

        boolean effect(ResourceLocation id);

        static Lookups permissive() {
            return new Lookups() {
                @Override
                public boolean item(ResourceLocation id) {
                    return true;
                }

                @Override
                public boolean effect(ResourceLocation id) {
                    return true;
                }
            };
        }
    }

    private sealed interface Rule permits IntRule, NumberRule, BoolRule, ChoiceRule, TagListRule, TagRule,
            PoolRule, EffectListRule, DurationRule, ChoiceListRule {
    }

    private record IntRule(int min, int max) implements Rule {
    }

    private record NumberRule(double min, double max) implements Rule {
    }

    private record BoolRule() implements Rule {
    }

    private record ChoiceRule(Set<String> choices) implements Rule {
    }

    private record ChoiceListRule(Set<String> choices) implements Rule {
    }

    private record TagListRule(boolean required) implements Rule {
    }

    private record TagRule() implements Rule {
    }

    private record PoolRule(boolean required) implements Rule {
    }

    private record EffectListRule(boolean required) implements Rule {
    }

    private record DurationRule() implements Rule {
    }

    private static final Map<ObjectiveType, Map<String, Rule>> PARAMS = new LinkedHashMap<>();

    static {
        PARAMS.put(ObjectiveType.CRAFT_CATEGORY, Map.of("categories", new TagListRule(true)));
        PARAMS.put(ObjectiveType.REPAIR, Map.of("distinct", new BoolRule()));
        PARAMS.put(ObjectiveType.COMMISSION, Map.of("pool", new PoolRule(true)));
        PARAMS.put(ObjectiveType.TIMED_ROUTE, Map.of("min_distance", new IntRule(16, 512),
                "max_distance", new IntRule(16, 1024), "radius", new IntRule(2, 16),
                "seconds_per_block", new NumberRule(0.2, 10.0), "bonus_seconds", new IntRule(0, 600)));
        PARAMS.put(ObjectiveType.RHYTHM, Map.of("min_gap_ticks", new IntRule(5, 200),
                "max_gap_ticks", new IntRule(10, 400)));
        PARAMS.put(ObjectiveType.RESERVED_TIME, Map.of("min_remaining", new NumberRule(0.05, 0.95)));
        PARAMS.put(ObjectiveType.DISTINCT_KILLS, Map.of("tag", new TagRule(),
                "mob_type", new ChoiceRule(Set.of("undead", "arthropod", "illager", "water")),
                "distinct", new BoolRule(), "per_type_cap", new IntRule(1, 100),
                "condition", new ChoiceRule(Set.of("night", "day"))));
        PARAMS.put(ObjectiveType.PROTECT_WARD, Map.of("ally_radius", new IntRule(2, 32),
                "attacker_memory_ticks", new IntRule(20, 1200)));
        PARAMS.put(ObjectiveType.HOLD_GROUND, Map.of("radius", new IntRule(4, 64),
                "leave_grace_ticks", new IntRule(0, 1200)));
        PARAMS.put(ObjectiveType.VARIED_TRADES, Map.of());
        PARAMS.put(ObjectiveType.DELIVERY, Map.of("pool", new PoolRule(true)));
        PARAMS.put(ObjectiveType.SETTLEMENT_DEFENSE, Map.of("radius", new IntRule(8, 128)));
        PARAMS.put(ObjectiveType.MEMORIAL, Map.of("radius", new IntRule(1, 16), "blocks", new TagListRule(false)));
        PARAMS.put(ObjectiveType.RECOVER_BELONGINGS, Map.of("fraction", new NumberRule(0.1, 1.0),
                "within", new DurationRule()));
        PARAMS.put(ObjectiveType.ENCHANT_CATEGORY, Map.of("categories", new TagListRule(true)));
        PARAMS.put(ObjectiveType.BREW_DISTINCT, Map.of());
        PARAMS.put(ObjectiveType.AFFLICT_DISTINCT, Map.of());
        PARAMS.put(ObjectiveType.WAGER, Map.of("stake", new NumberRule(0.0, 20.0), "payout", new NumberRule(0.0, 40.0),
                "kills", new IntRule(1, 20)));
        PARAMS.put(ObjectiveType.RISK_KILLS, Map.of("risks",
                new ChoiceListRule(Set.of("low_health", "unarmored", "darkness", "burning", "airborne"))));
        PARAMS.put(ObjectiveType.MARKED_HUNT, Map.of("marks", new EffectListRule(true), "kills", new IntRule(1, 20),
                "amplifier", new IntRule(0, 1)));
        PARAMS.put(ObjectiveType.HARVEST_REPLANT, Map.of("replant_ticks", new IntRule(20, 2400)));
        PARAMS.put(ObjectiveType.HEAL_ALLIES, Map.of("per_target_cap", new IntRule(1, 100)));
        PARAMS.put(ObjectiveType.PLANT_HABITAT, Map.of("blocks", new TagListRule(false), "ground", new TagRule(),
                "kinds", new IntRule(1, 16)));
    }

    private static final Map<VowType, Map<String, Rule>> VOW_PARAMS = new LinkedHashMap<>();

    static {
        for (VowType type : VowType.values()) {
            VOW_PARAMS.put(type, Map.of());
        }
        VOW_PARAMS.put(VowType.KEEP_WARD, Map.of("ally_radius", new IntRule(2, 32)));
        VOW_PARAMS.put(VowType.CARRY_MARK, Map.of("marks", new EffectListRule(true), "amplifier", new IntRule(0, 1)));
    }

    private final Lookups lookups;

    public DevotionCompiler(Lookups lookups) {
        this.lookups = lookups;
    }

    /**
     * Compiles every devotion file. A file names its god with {@code "god"};
     * without one it belongs to the god with the file's own id. Two files for
     * one god are an error, not a silent merge.
     */
    public Map<ResourceLocation, DevotionDefinition> compileAll(Map<ResourceLocation, JsonElement> files,
                                                               Set<ResourceLocation> gods, List<Diagnostic> out) {
        Map<ResourceLocation, DevotionDefinition> compiled = new LinkedHashMap<>();
        for (var entry : files.entrySet()) {
            List<Diagnostic> found = new ArrayList<>();
            DevotionDefinition definition = compile(entry.getKey(), entry.getValue(), gods, found);
            out.addAll(found);
            if (definition == null || found.stream().anyMatch(Diagnostic::isError)) {
                continue;
            }
            if (compiled.containsKey(definition.god())) {
                out.add(Diagnostic.error(entry.getKey(), "god", "a second devotion file for " + definition.god()));
                continue;
            }
            compiled.put(definition.god(), definition);
        }
        for (ResourceLocation god : gods) {
            if (RunicGodsMod.MODID.equals(god.getNamespace()) && !compiled.containsKey(god)) {
                out.add(Diagnostic.warn(god, "devotion", "built-in god has no devotion definition"));
            }
        }
        return compiled;
    }

    @Nullable
    public DevotionDefinition compile(ResourceLocation fileId, JsonElement element, Set<ResourceLocation> gods,
                                      List<Diagnostic> out) {
        if (element == null || !element.isJsonObject()) {
            out.add(Diagnostic.error(fileId, "", "a devotion file must be a JSON object"));
            return null;
        }
        JsonObject json = element.getAsJsonObject();
        unknownKeys(fileId, "", json, FILE_KEYS, out);
        String rawGod = json.has("god") && json.get("god").isJsonPrimitive() ? json.get("god").getAsString() : fileId.toString();
        ResourceLocation god = RunicIds.tryResolve(rawGod, fileId.getNamespace()).orElse(null);
        if (god == null || !gods.contains(god)) {
            out.add(Diagnostic.error(fileId, "god", "names no loaded god: " + rawGod));
            return null;
        }

        List<ObjectiveSpec> objectives = new ArrayList<>();
        JsonElement objectivesElement = json.get("objectives");
        if (objectivesElement == null || !objectivesElement.isJsonArray()) {
            out.add(Diagnostic.error(fileId, "objectives", "must be an array of objectives"));
        } else {
            JsonArray array = objectivesElement.getAsJsonArray();
            if (array.size() > 16) {
                out.add(Diagnostic.error(fileId, "objectives", "at most 16 objectives per god"));
            }
            Set<String> ids = new HashSet<>();
            for (int i = 0; i < array.size(); i++) {
                ObjectiveSpec spec = objective(fileId, god, "objectives[" + i + "]", array.get(i), true, out);
                if (spec == null) continue;
                if (!ids.add(spec.id())) {
                    out.add(Diagnostic.error(fileId, "objectives[" + i + "].id", "duplicate objective id " + spec.id()));
                    continue;
                }
                objectives.add(spec);
            }
            if (RunicGodsMod.MODID.equals(god.getNamespace()) && objectives.size() < 3) {
                out.add(Diagnostic.warn(fileId, "objectives", "a built-in god needs at least three objectives"));
            }
        }

        VowSpec vow = json.has("vow") ? vow(fileId, god, json.get("vow"), out) : null;
        if (vow == null && RunicGodsMod.MODID.equals(god.getNamespace())) {
            out.add(Diagnostic.warn(fileId, "vow", "a built-in god needs a vow"));
        }
        FeatSpec feat = json.has("ascendant_feat") ? feat(fileId, json.get("ascendant_feat"), objectives, out) : null;
        return new DevotionDefinition(god, objectives, vow, feat);
    }

    @Nullable
    private ObjectiveSpec objective(ResourceLocation fileId, ResourceLocation god, String where, JsonElement element,
                                    boolean allowFallback, List<Diagnostic> out) {
        if (element == null || !element.isJsonObject()) {
            out.add(Diagnostic.error(fileId, where, "must be an object"));
            return null;
        }
        JsonObject json = element.getAsJsonObject();
        int errors = errorCount(out);
        unknownKeys(fileId, where, json, OBJECTIVE_KEYS, out);
        String id = string(json, "id");
        if (id == null || !id.matches("[a-z0-9_]{1,48}")) {
            out.add(Diagnostic.error(fileId, where + ".id", "must be 1-48 characters of a-z, 0-9 and _"));
            return null;
        }
        ObjectiveType type = ObjectiveType.byKey(string(json, "type"));
        if (type == null) {
            out.add(Diagnostic.error(fileId, where + ".type", "unknown objective type '" + string(json, "type")
                    + "'; known types are " + java.util.Arrays.stream(ObjectiveType.values()).map(ObjectiveType::key).toList()));
            return null;
        }
        String category = json.has("category") ? string(json, "category") : type.key();
        if (category == null || !category.matches("[a-z0-9_./-]{1,48}")) {
            out.add(Diagnostic.error(fileId, where + ".category", "must be a short lowercase category name"));
        }
        float favor = (float) number(fileId, where + ".favor", json, "favor", 1.5, 0.0, 20.0, out);
        int goal = (int) number(fileId, where + ".goal", json, "goal", 1, 1, 10_000, out);
        long cooldown = duration(fileId, where + ".cooldown", json, "cooldown", 20L * 600L, out);
        long window = duration(fileId, where + ".window", json, "window", 20L * 7200L, out);
        int repeatLimit = (int) number(fileId, where + ".repeat_limit", json, "repeat_limit", 6, 1, 100, out);
        long duration = duration(fileId, where + ".duration", json, "duration", 0L, out);
        if (type.contract() && type != ObjectiveType.TIMED_ROUTE && duration <= 0L) {
            out.add(Diagnostic.error(fileId, where + ".duration", "a contract objective needs a duration such as \"5m\""));
        }
        if (duration > 20L * 7200L) {
            out.add(Diagnostic.error(fileId, where + ".duration", "a contract may last at most 2h"));
        }
        JsonObject params = json.has("params") && json.get("params").isJsonObject()
                ? json.getAsJsonObject("params").deepCopy() : new JsonObject();
        if (json.has("params") && !json.get("params").isJsonObject()) {
            out.add(Diagnostic.error(fileId, where + ".params", "must be an object"));
        }
        params(fileId, where + ".params", params, PARAMS.getOrDefault(type, Map.of()), out);
        if (type == ObjectiveType.TIMED_ROUTE && params.has("min_distance") && params.has("max_distance")
                && params.get("max_distance").getAsInt() < params.get("min_distance").getAsInt()) {
            out.add(Diagnostic.error(fileId, where + ".params.max_distance", "must not be below min_distance"));
        }
        if (type == ObjectiveType.RHYTHM && params.has("min_gap_ticks") && params.has("max_gap_ticks")
                && params.get("max_gap_ticks").getAsInt() <= params.get("min_gap_ticks").getAsInt()) {
            out.add(Diagnostic.error(fileId, where + ".params.max_gap_ticks", "must be above min_gap_ticks"));
        }

        String requires = string(json, "requires");
        if (json.has("requires") && (requires == null || !REQUIREMENTS.contains(requires))) {
            out.add(Diagnostic.error(fileId, where + ".requires", "unknown requirement; known: " + REQUIREMENTS));
        }
        ObjectiveSpec fallback = null;
        if (json.has("fallback")) {
            if (!allowFallback) {
                out.add(Diagnostic.error(fileId, where + ".fallback", "a fallback cannot have its own fallback"));
            } else {
                fallback = objective(fileId, god, where + ".fallback", json.get("fallback"), false, out);
            }
        }
        if (requires != null && fallback == null) {
            out.add(Diagnostic.warn(fileId, where + ".fallback",
                    "an objective with a requirement should name a fallback for worlds that lack it"));
        }
        if (errorCount(out) > errors) {
            return null;
        }
        return new ObjectiveSpec(god, id, type, category, favor, goal, cooldown, window, repeatLimit, duration,
                params, string(json, "name"), string(json, "description"), requires, fallback);
    }

    @Nullable
    private VowSpec vow(ResourceLocation fileId, ResourceLocation god, JsonElement element, List<Diagnostic> out) {
        if (element == null || !element.isJsonObject()) {
            out.add(Diagnostic.error(fileId, "vow", "must be an object"));
            return null;
        }
        JsonObject json = element.getAsJsonObject();
        int errors = errorCount(out);
        unknownKeys(fileId, "vow", json, VOW_KEYS, out);
        String id = string(json, "id");
        if (id == null || !id.matches("[a-z0-9_]{1,48}")) {
            out.add(Diagnostic.error(fileId, "vow.id", "must be 1-48 characters of a-z, 0-9 and _"));
        }
        VowType type = VowType.byKey(string(json, "type"));
        if (type == null) {
            out.add(Diagnostic.error(fileId, "vow.type", "unknown vow type '" + string(json, "type") + "'"));
            return null;
        }
        long duration = duration(fileId, "vow.duration", json, "duration", 20L * 3600L, out);
        if (duration < 20L * 60L || duration > 20L * 86400L) {
            out.add(Diagnostic.error(fileId, "vow.duration", "must be between 1m and 24h"));
        }
        float reward = (float) number(fileId, "vow.reward", json, "reward", 4.0, 0.0, 20.0, out);
        float stake = (float) number(fileId, "vow.stake", json, "stake", 1.0, 0.0, 20.0, out);
        long cooldown = duration(fileId, "vow.cooldown", json, "cooldown", 20L * 1800L, out);
        JsonObject params = json.has("params") && json.get("params").isJsonObject()
                ? json.getAsJsonObject("params").deepCopy() : new JsonObject();
        params(fileId, "vow.params", params, VOW_PARAMS.getOrDefault(type, Map.of()), out);
        if (errorCount(out) > errors) {
            return null;
        }
        return new VowSpec(god, id, type, duration, reward, stake, cooldown, params,
                string(json, "name"), string(json, "description"));
    }

    @Nullable
    private FeatSpec feat(ResourceLocation fileId, JsonElement element, List<ObjectiveSpec> objectives,
                          List<Diagnostic> out) {
        if (element == null || !element.isJsonObject()) {
            out.add(Diagnostic.error(fileId, "ascendant_feat", "must be an object"));
            return null;
        }
        JsonObject json = element.getAsJsonObject();
        unknownKeys(fileId, "ascendant_feat", json, FEAT_KEYS, out);
        JsonElement anyOf = json.get("any_of");
        if (anyOf == null || !anyOf.isJsonArray() || anyOf.getAsJsonArray().size() == 0) {
            out.add(Diagnostic.error(fileId, "ascendant_feat.any_of", "must list at least one alternative"));
            return null;
        }
        Set<String> known = new HashSet<>();
        objectives.forEach(spec -> known.add(spec.id()));
        List<FeatSpec.Alternative> alternatives = new ArrayList<>();
        for (int i = 0; i < anyOf.getAsJsonArray().size(); i++) {
            String where = "ascendant_feat.any_of[" + i + "]";
            JsonElement alt = anyOf.getAsJsonArray().get(i);
            if (!alt.isJsonObject() || alt.getAsJsonObject().size() == 0) {
                out.add(Diagnostic.error(fileId, where, "must be a non-empty object"));
                continue;
            }
            JsonObject a = alt.getAsJsonObject();
            unknownKeys(fileId, where, a, ALTERNATIVE_KEYS, out);
            boolean all = false;
            Set<String> ids = new HashSet<>();
            if (a.has("objectives")) {
                JsonElement o = a.get("objectives");
                if (o.isJsonPrimitive() && "all".equals(o.getAsString())) {
                    all = true;
                } else if (o.isJsonArray()) {
                    for (JsonElement e : o.getAsJsonArray()) {
                        String objective = e.isJsonPrimitive() ? e.getAsString() : null;
                        if (objective == null || !known.contains(objective)) {
                            out.add(Diagnostic.error(fileId, where + ".objectives", "names no objective of this god: " + e));
                        } else {
                            ids.add(objective);
                        }
                    }
                } else {
                    out.add(Diagnostic.error(fileId, where + ".objectives", "must be \"all\" or an array of objective ids"));
                }
            }
            int vows = (int) number(fileId, where + ".vows_kept", a, "vows_kept", 0, 0, 100, out);
            int contracts = (int) number(fileId, where + ".contracts", a, "contracts", 0, 0, 1000, out);
            boolean avatar = a.has("avatar") && a.get("avatar").isJsonPrimitive() && a.get("avatar").getAsBoolean();
            alternatives.add(new FeatSpec.Alternative(all, Set.copyOf(ids), vows, avatar, contracts));
        }
        return alternatives.isEmpty() ? null : new FeatSpec(List.copyOf(alternatives));
    }

    // --- Parameter rules ---------------------------------------------------------

    private void params(ResourceLocation fileId, String where, JsonObject params, Map<String, Rule> rules,
                        List<Diagnostic> out) {
        for (String key : params.keySet()) {
            Rule rule = rules.get(key);
            if (rule == null) {
                out.add(Diagnostic.error(fileId, where + "." + key, "unknown parameter; known: " + rules.keySet()));
                continue;
            }
            check(fileId, where + "." + key, params.get(key), rule, out);
        }
        for (var entry : rules.entrySet()) {
            if (entry.getValue() instanceof TagListRule list && list.required() && !params.has(entry.getKey())) {
                out.add(Diagnostic.error(fileId, where + "." + entry.getKey(), "is required"));
            }
            boolean required = (entry.getValue() instanceof PoolRule pool && pool.required())
                    || (entry.getValue() instanceof EffectListRule effects && effects.required());
            if (required && !params.has(entry.getKey())) {
                out.add(Diagnostic.error(fileId, where + "." + entry.getKey(), "is required"));
            }
        }
    }

    private void check(ResourceLocation fileId, String where, JsonElement value, Rule rule, List<Diagnostic> out) {
        if (rule instanceof IntRule r) {
            if (!isNumber(value) || value.getAsDouble() != Math.rint(value.getAsDouble())
                    || value.getAsDouble() < r.min() || value.getAsDouble() > r.max()) {
                out.add(Diagnostic.error(fileId, where, "must be a whole number from " + r.min() + " to " + r.max()));
            }
        } else if (rule instanceof NumberRule r) {
            if (!isNumber(value) || !Double.isFinite(value.getAsDouble())
                    || value.getAsDouble() < r.min() || value.getAsDouble() > r.max()) {
                out.add(Diagnostic.error(fileId, where, "must be a number from " + r.min() + " to " + r.max()));
            }
        } else if (rule instanceof BoolRule) {
            if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean()) {
                out.add(Diagnostic.error(fileId, where, "must be true or false"));
            }
        } else if (rule instanceof ChoiceRule r) {
            if (!value.isJsonPrimitive() || !r.choices().contains(value.getAsString())) {
                out.add(Diagnostic.error(fileId, where, "must be one of " + r.choices()));
            }
        } else if (rule instanceof ChoiceListRule r) {
            eachString(fileId, where, value, out, s -> r.choices().contains(s), "must be one of " + r.choices());
        } else if (rule instanceof TagListRule) {
            eachString(fileId, where, value, out, DevotionCompiler::isTagId,
                    "must be a tag id such as \"#minecraft:swords\"");
        } else if (rule instanceof TagRule) {
            if (!value.isJsonPrimitive() || !isTagId(value.getAsString())) {
                out.add(Diagnostic.error(fileId, where, "must be a tag id such as \"#minecraft:skeletons\""));
            }
        } else if (rule instanceof EffectListRule) {
            eachString(fileId, where, value, out, s -> {
                ResourceLocation id = ResourceLocation.tryParse(s);
                return id != null && lookups.effect(id);
            }, "must name a registered mob effect");
        } else if (rule instanceof PoolRule) {
            pool(fileId, where, value, out);
        } else if (rule instanceof DurationRule) {
            Durations.Parsed parsed = Durations.parse(value, MAX_TICKS);
            if (parsed == null || parsed.legacyNumber()) {
                out.add(Diagnostic.error(fileId, where, "must be a duration such as \"10m\""));
            }
        }
    }

    private void pool(ResourceLocation fileId, String where, JsonElement value, List<Diagnostic> out) {
        if (!value.isJsonArray() || value.getAsJsonArray().size() == 0 || value.getAsJsonArray().size() > 32) {
            out.add(Diagnostic.error(fileId, where, "must be an array of 1 to 32 {item, count} entries"));
            return;
        }
        JsonArray array = value.getAsJsonArray();
        for (int i = 0; i < array.size(); i++) {
            JsonElement entry = array.get(i);
            if (!entry.isJsonObject()) {
                out.add(Diagnostic.error(fileId, where + "[" + i + "]", "must be an object"));
                continue;
            }
            JsonObject o = entry.getAsJsonObject();
            ResourceLocation item = o.has("item") ? ResourceLocation.tryParse(o.get("item").getAsString()) : null;
            if (item == null || !lookups.item(item)) {
                out.add(Diagnostic.error(fileId, where + "[" + i + "].item", "names no registered item: " + o.get("item")));
            }
            if (!o.has("count") || !isNumber(o.get("count")) || o.get("count").getAsInt() < 1 || o.get("count").getAsInt() > 64) {
                out.add(Diagnostic.error(fileId, where + "[" + i + "].count", "must be from 1 to 64"));
            }
        }
    }

    private static void eachString(ResourceLocation fileId, String where, JsonElement value, List<Diagnostic> out,
                                   Predicate<String> valid, String message) {
        if (!value.isJsonArray() || value.getAsJsonArray().size() == 0 || value.getAsJsonArray().size() > 32) {
            out.add(Diagnostic.error(fileId, where, "must be an array of 1 to 32 entries"));
            return;
        }
        JsonArray array = value.getAsJsonArray();
        for (int i = 0; i < array.size(); i++) {
            JsonElement e = array.get(i);
            if (!e.isJsonPrimitive() || !valid.test(e.getAsString())) {
                out.add(Diagnostic.error(fileId, where + "[" + i + "]", message + ", got " + e));
            }
        }
    }

    private static boolean isTagId(String raw) {
        return raw != null && raw.startsWith("#") && ResourceLocation.tryParse(raw.substring(1)) != null;
    }

    private static boolean isNumber(JsonElement value) {
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber();
    }

    // --- Scalars --------------------------------------------------------------------

    private static double number(ResourceLocation fileId, String where, JsonObject json, String key, double fallback,
                                 double min, double max, List<Diagnostic> out) {
        JsonElement value = json.get(key);
        if (value == null) {
            return fallback;
        }
        if (!isNumber(value) || !Double.isFinite(value.getAsDouble()) || value.getAsDouble() < min || value.getAsDouble() > max) {
            out.add(Diagnostic.error(fileId, where, "must be a number from " + min + " to " + max));
            return fallback;
        }
        return value.getAsDouble();
    }

    private static long duration(ResourceLocation fileId, String where, JsonObject json, String key, long fallback,
                                 List<Diagnostic> out) {
        JsonElement value = json.get(key);
        if (value == null) {
            return fallback;
        }
        Durations.Parsed parsed = Durations.parse(value, MAX_TICKS);
        if (parsed == null || parsed.legacyNumber()) {
            out.add(Diagnostic.error(fileId, where, "must be a duration such as \"20m\" or \"2h\""));
            return fallback;
        }
        return parsed.ticks();
    }

    @Nullable
    private static String string(JsonObject json, String key) {
        JsonElement value = json.get(key);
        return value != null && value.isJsonPrimitive() ? value.getAsString() : null;
    }

    private static void unknownKeys(ResourceLocation fileId, String where, JsonObject json, Set<String> known,
                                    List<Diagnostic> out) {
        for (String key : json.keySet()) {
            if (!known.contains(key)) {
                out.add(Diagnostic.error(fileId, where.isEmpty() ? key : where + "." + key, "unknown key"));
            }
        }
    }

    private static int errorCount(List<Diagnostic> out) {
        return (int) out.stream().filter(Diagnostic::isError).count();
    }
}
