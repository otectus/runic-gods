package com.otectus.runic_gods.data.loader;

import com.google.gson.Gson;
import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.data.validation.Diagnostic;
import com.otectus.runic_gods.data.validation.GodDefinitionValidator;
import com.otectus.runic_gods.network.ModNetwork;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class GodsReloadListener extends RunicGodsJsonLoader<GodDefinition> {
    public GodsReloadListener(Gson gson) {
        super(gson, "runic_gods/gods", "god");
    }

    @Override
    protected Optional<GodDefinition> parse(ResourceLocation location, com.google.gson.JsonObject json) {
        return GodDefinition.fromJson(location, json);
    }

    @Override
    protected void onApply(Map<ResourceLocation, GodDefinition> data) {
        GodDefinitionValidator validator = GodDefinitionValidator.production();

        List<Diagnostic> diagnostics = new ArrayList<>();
        Map<ResourceLocation, GodDefinition> accepted = new HashMap<>();
        boolean strict = strictValidation();
        int rejected = 0;
        int warnings = 0;

        for (Map.Entry<ResourceLocation, GodDefinition> entry : data.entrySet()) {
            List<Diagnostic> found = validator.validate(entry.getKey(), entry.getValue());
            boolean hasError = false;
            for (Diagnostic diagnostic : found) {
                if (diagnostic.isError()) {
                    hasError = true;
                    RunicGodsMod.LOGGER.error(diagnostic.format());
                } else {
                    warnings++;
                    RunicGodsMod.LOGGER.warn(diagnostic.format());
                }
            }
            diagnostics.addAll(found);

            if (hasError && strict) {
                rejected++;
            } else {
                accepted.put(entry.getKey(), entry.getValue());
            }
        }

        RunicGodsDataManager.setLastDiagnostics(diagnostics);
        RunicGodsMod.LOGGER.info("runic_gods data: loaded {} gods, rejected {}, {} warnings",
                accepted.size(), rejected, warnings);

        RunicGodsDataManager.setGods(accepted);
        // Broadcast updated render data to all connected clients
        try {
            ModNetwork.broadcastGodRenderData();
        } catch (Exception ignored) {
            // Network may not be ready during initial load
        }
    }

    /** Defaults to strict when the config has not been loaded yet (e.g. during data generation). */
    private static boolean strictValidation() {
        try {
            return RunicGodsConfig.COMMON.strictDataValidation.get();
        } catch (Exception ex) {
            return true;
        }
    }
}
