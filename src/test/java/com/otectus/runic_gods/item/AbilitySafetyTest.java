package com.otectus.runic_gods.item;

import com.google.gson.JsonParser;
import com.google.gson.JsonParseException;
import com.otectus.runic_gods.item.ability.AbilitySupport;
import com.otectus.runic_gods.item.ability.DefaultWeaponAbilities;
import com.otectus.runic_gods.item.ability.DivineAbilityDefinition;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AbilitySafetyTest {
    @Test
    void cooldownDeadlineSurvivesBoundariesAndMalformedLongs() {
        assertEquals(0, DivineCooldowns.remaining(100, 100, 480));
        assertEquals(25, DivineCooldowns.remaining(125, 100, 480));
        assertEquals(480, DivineCooldowns.remaining(Long.MAX_VALUE, 100, 480));
        assertEquals(0, DivineCooldowns.remaining(Long.MIN_VALUE, 100, 480));
    }

    @Test
    void oversizedAndNonfiniteWeaponDefinitionsAreRejected() {
        for (String parameters : new String[]{"{\"radius\":1000000}", "{\"count\":999}", "{\"distance\":1e999}"}) {
            var json = JsonParser.parseString("{\"type\":\"aoe_burst\",\"parameters\":" + parameters + "}").getAsJsonObject();
            assertThrows(JsonParseException.class, () -> DivineAbilityDefinition.fromJson(json));
        }
        assertThrows(JsonParseException.class, () -> DivineAbilityDefinition.fromJson(
                JsonParser.parseString("{\"type\":\"aoe_burst\",\"cooldown_ticks\":0}").getAsJsonObject()));
    }

    @Test
    void runtimeBoundsAlsoProtectApiCallersThatBypassTheLoader() {
        var json = JsonParser.parseString("{\"radius\":1e999,\"count\":100000,\"bad\":{}}").getAsJsonObject();
        assertEquals(5, AbilitySupport.number(json, "radius", 5, 0, 32));
        assertEquals(8, AbilitySupport.number(json, "count", 3, 1, 8));
        assertEquals(3, AbilitySupport.number(json, "bad", 3, 1, 8));
    }

    @Test
    void everyLegacyMeleeWeaponHasABoundedDefault() {
        for (String god : new String[]{"aurex", "chronyx", "khelr", "meridian", "mortyss", "nyxara", "umbriel"}) {
            var definition = DefaultWeaponAbilities.get(god);
            assertNotNull(definition, god);
            assertTrue(definition.cooldownTicks() > 0 && definition.cooldownTicks() <= 72000);
        }
    }

    @Test
    void structuredValuesCannotThrowAfterAnAbilityAppliesDamage() {
        for (String parameters : new String[]{"{\"sound\":{}}", "{\"entity_type\":[]}",
                "{\"effects\":[{\"id\":{}}]}", "{\"requires_hostile\":{}}",
                "{\"nbt_flags\":[{\"key\":{}}]}", "{\"nbt_flags\":[{\"key\":\"pact\",\"value\":{}}]}",
                "{\"self_effects\":{}}", "{\"damage\":{}}", "{\"hit_count\":1.5}"}) {
            var json = JsonParser.parseString("{\"type\":\"aoe_burst\",\"parameters\":" + parameters + "}").getAsJsonObject();
            assertThrows(JsonParseException.class, () -> DivineAbilityDefinition.fromJson(json), parameters);
        }
        var bypass = JsonParser.parseString("{\"sound\":{},\"requires_hostile\":[]}").getAsJsonObject();
        assertEquals("", AbilitySupport.text(bypass, "sound", ""));
        assertTrue(AbilitySupport.flag(bypass, "requires_hostile", true));
    }
}
