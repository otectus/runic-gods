package com.otectus.runic_gods.stabilization;

import com.google.gson.JsonParser;
import com.otectus.runic_gods.apostasy.LatentCurseManager;
import com.otectus.runic_gods.data.ApostasyDefinition;
import com.otectus.runic_gods.offering.validators.ItemRuleValidator;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Regression tests for Step 1 stabilization fixes. */
class Step1StabilizationTest {

    @Test
    void adventurerCurseSoftensBadOmenIntoUnluck() {
        ApostasyDefinition.CurseDefinition meridian = new ApostasyDefinition.CurseDefinition(
                List.of(
                        new ApostasyDefinition.CurseEffect("minecraft:weakness", 1),
                        new ApostasyDefinition.CurseEffect("minecraft:bad_omen", 1)
                ),
                1.15f, 1.2f, 72, "runic_gods.curse.meridian");

        ApostasyDefinition.CurseDefinition softened = LatentCurseManager.effectiveCurse(meridian, false);
        assertFalse(softened.effects().stream().anyMatch(e -> "minecraft:bad_omen".equals(e.effectId())),
                "Adventurer curse must never inflict Bad Omen");
        assertTrue(softened.effects().stream().anyMatch(e -> "minecraft:unluck".equals(e.effectId())),
                "Bad Omen should soften into Unluck");
    }

    @Test
    void itemRuleValidatorStripsHashPrefixFromDenyTags() throws Exception {
        var json = JsonParser.parseString("""
                {
                  "schema": 2,
                  "id": "test_rule",
                  "type": "item_rule",
                  "rules": {
                    "accept_tags": ["#runic_gods:offerings/common"],
                    "deny_tags": ["#runic_gods:mass_produced"]
                  }
                }
                """).getAsJsonObject();
        ItemRuleValidator validator = new ItemRuleValidator("runic_gods:test_rule", json);
        Field denyField = ItemRuleValidator.class.getDeclaredField("denyTags");
        denyField.setAccessible(true);
        List<?> denyTags = (List<?>) denyField.get(validator);
        assertEquals(1, denyTags.size(), "#-prefixed deny_tags must parse instead of being silently dropped");
    }
}
