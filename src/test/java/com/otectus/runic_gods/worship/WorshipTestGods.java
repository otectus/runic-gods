package com.otectus.runic_gods.worship;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.otectus.runic_gods.data.GodDefinition;
import net.minecraft.resources.ResourceLocation;

/**
 * Minimal god definitions for the settlement and transaction tests. Built from
 * JSON through the real loader so the tests exercise the same parse path a
 * datapack does.
 */
final class WorshipTestGods {

    private WorshipTestGods() {
    }

    static GodDefinition god(double decayPerDay, int graceHours) {
        return god(decayPerDay, graceHours, 10, 35, 70, 95);
    }

    static GodDefinition god(double decayPerDay, int graceHours,
                             int initiate, int devout, int exalted, int ascendant) {
        String json = """
                {
                  "schema": 1,
                  "id": "runic_gods:test_god",
                  "display_name": "Test God",
                  "favor": {
                    "decay_per_day": %s,
                    "thresholds": {"initiate": %d, "devout": %d, "exalted": %d, "ascendant": %d}
                  },
                  "worship": {
                    "prayer": {"min_seconds": 10, "cooldown_seconds": 300},
                    "offering": {"grace_hours": %d}
                  }
                }
                """.formatted(decayPerDay, initiate, devout, exalted, ascendant, graceHours);
        JsonObject object = JsonParser.parseString(json).getAsJsonObject();
        return GodDefinition.fromJson(ResourceLocation.fromNamespaceAndPath("runic_gods", "test_god"), object)
                .orElseThrow(() -> new IllegalStateException("test god failed to parse"));
    }
}
