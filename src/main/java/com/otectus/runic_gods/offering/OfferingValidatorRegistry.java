package com.otectus.runic_gods.offering;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.data.OfferingValidatorDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.data.validation.Diagnostic;
import com.otectus.runic_gods.offering.validators.AlwaysValidValidator;
import com.otectus.runic_gods.offering.validators.DenyAllValidator;
import com.otectus.runic_gods.offering.validators.ItemRuleValidator;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Offering validators, compiled once per reload and published inside the data
 * snapshot, so a god and the rules it names always come from the same
 * generation.
 *
 * Nothing here falls back to a permissive rule. An unknown id, an unknown type,
 * an unknown rule key or a malformed value is a diagnostic at load time, and an
 * unresolved validator at run time denies every offering: a broken datapack
 * stalls worship, it never hands out free favor. {@code always_valid} exists
 * only when a pack names it explicitly.
 */
public class OfferingValidatorRegistry {

    // Fails closed: an unresolvable validator must not become a free favor faucet.
    private static final OfferingValidator FALLBACK = new DenyAllValidator();

    private static final Set<String> TOP_LEVEL_KEYS = Set.of("schema", "id", "type", "rules", "value_scoring",
            "comment", "_comment");

    /**
     * The validator a god names. A bare id resolves against the god's own
     * namespace first and only then against {@code runic_gods}, so a custom
     * god's {@code "validator": "sun_offering"} means {@code mypack:sun_offering}.
     */
    public static OfferingValidator getValidator(String validatorId, ResourceLocation declaringGod) {
        if (validatorId == null || validatorId.isEmpty()) {
            return FALLBACK;
        }
        ResourceLocation resolved = resolveId(validatorId, declaringGod.getNamespace());
        return resolved == null ? FALLBACK : getValidator(resolved.toString());
    }

    /**
     * The documented relative-namespace rule for Runic Gods content references:
     * an explicit namespace is kept, a bare id takes the declaring namespace when
     * that validator exists there, and otherwise falls back to the built-in one.
     */
    public static ResourceLocation resolveId(String rawId, String declaringNamespace) {
        return resolveIdIn(rawId, declaringNamespace, RunicGodsDataManager.getOfferingValidators().keySet());
    }

    /** The same rule against an explicit candidate set, as a reload compiles it. */
    public static ResourceLocation resolveIdIn(String rawId, String declaringNamespace,
                                               Set<ResourceLocation> known) {
        if (rawId == null || rawId.isEmpty()) {
            return null;
        }
        if (rawId.indexOf(':') >= 0) {
            return ResourceLocation.tryParse(rawId);
        }
        ResourceLocation own = ResourceLocation.tryBuild(declaringNamespace, rawId);
        if (own != null && known.contains(own)) {
            return own;
        }
        return ResourceLocation.tryBuild(RunicGodsMod.MODID, rawId);
    }

    /** The compiled validator with this id in the live snapshot, or the denying fallback. */
    public static OfferingValidator getValidator(String validatorId) {
        if (validatorId == null || validatorId.isEmpty()) {
            return FALLBACK;
        }
        ResourceLocation id = validatorId.indexOf(':') >= 0
                ? ResourceLocation.tryParse(validatorId)
                : ResourceLocation.tryBuild(RunicGodsMod.MODID, validatorId);
        if (id == null) {
            return FALLBACK;
        }
        OfferingValidator compiled = RunicGodsDataManager.getSnapshot().compiledValidators().get(id);
        return compiled != null ? compiled : FALLBACK;
    }

    /**
     * Compiles one definition, reporting every problem into {@code out}. Returns
     * null when the definition cannot become a validator at all.
     */
    @Nullable
    public static OfferingValidator compile(ResourceLocation id, OfferingValidatorDefinition def, List<Diagnostic> out) {
        JsonObject json = def.raw();
        for (String key : json.keySet()) {
            if (!TOP_LEVEL_KEYS.contains(key)) {
                out.add(Diagnostic.error(id, key, "unknown offering validator key"));
            }
        }
        String type = json.has("type") && json.get("type").isJsonPrimitive() ? json.get("type").getAsString() : "item_rule";
        return switch (type) {
            case "item_rule" -> {
                ItemRuleValidator.validateDefinition(id, json, out);
                if (out.stream().anyMatch(Diagnostic::isError)) {
                    yield null;
                }
                yield new ItemRuleValidator(id.toString(), json);
            }
            case "always_valid" -> new AlwaysValidValidator();
            default -> {
                out.add(Diagnostic.error(id, "type", "unknown offering validator type '" + type
                        + "'; implemented types are item_rule and always_valid"));
                yield null;
            }
        };
    }

    /**
     * Builds the validator, or throws for a type this build does not implement.
     * Kept for callers that construct one outside a reload.
     */
    public static OfferingValidator createValidator(String id, OfferingValidatorDefinition def) {
        JsonObject json = def.raw();
        String type = json.has("type") ? json.get("type").getAsString() : "item_rule";
        return switch (type) {
            case "item_rule" -> new ItemRuleValidator(id, json);
            case "always_valid" -> new AlwaysValidValidator();
            default -> throw new IllegalArgumentException(
                    "Unknown offering validator type '" + type + "' in validator '" + id + "'");
        };
    }

    /** True when the definition names a validator type this build implements. */
    public static boolean isSupportedType(OfferingValidatorDefinition def) {
        JsonObject json = def.raw();
        JsonElement type = json.get("type");
        String name = type != null && type.isJsonPrimitive() ? type.getAsString() : "item_rule";
        return "item_rule".equals(name) || "always_valid".equals(name);
    }

    /** Nothing is cached outside the snapshot any more; kept so older callers still link. */
    public static void clearCache() {
    }

    /** Every compiled validator of the live snapshot, for diagnostics and display. */
    public static Map<ResourceLocation, OfferingValidator> compiled() {
        return RunicGodsDataManager.getSnapshot().compiledValidators();
    }
}
