package com.otectus.runic_gods.offering;

import com.google.gson.JsonObject;
import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.data.OfferingValidatorDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.offering.validators.AlwaysValidValidator;
import com.otectus.runic_gods.offering.validators.ItemRuleValidator;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class OfferingValidatorRegistry {
    private static final Map<String, OfferingValidator> validatorCache = new ConcurrentHashMap<>();
    private static final OfferingValidator FALLBACK = new AlwaysValidValidator();

    public static OfferingValidator getValidator(String validatorId) {
        if (validatorId == null || validatorId.isEmpty()) {
            return FALLBACK;
        }

        return validatorCache.computeIfAbsent(validatorId, id -> {
            ResourceLocation resourceId = ResourceLocation.tryParse(id);
            if (resourceId == null) {
                resourceId = new ResourceLocation(RunicGodsMod.MODID, id);
            }

            OfferingValidatorDefinition def = RunicGodsDataManager.getOfferingValidators().get(resourceId);
            if (def == null) {
                RunicGodsMod.LOGGER.warn("Unknown offering validator: {}, using fallback", id);
                return FALLBACK;
            }

            return createValidator(id, def);
        });
    }

    private static OfferingValidator createValidator(String id, OfferingValidatorDefinition def) {
        JsonObject json = def.raw();
        String type = json.has("type") ? json.get("type").getAsString() : "item_rule";

        return switch (type) {
            case "item_rule" -> new ItemRuleValidator(id, json);
            case "always_valid" -> new AlwaysValidValidator();
            default -> {
                RunicGodsMod.LOGGER.warn("Unknown validator type: {}, using fallback", type);
                yield FALLBACK;
            }
        };
    }

    public static void clearCache() {
        validatorCache.clear();
    }
}
