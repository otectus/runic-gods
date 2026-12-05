package com.otectus.runic_gods.effect;

import com.google.gson.JsonParser;
import com.otectus.runic_gods.effect.effects.PassiveRegenEffect;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PassiveRegenEffectTest {
    @Test void fractionalRatesRetainTheirAuthoredHealthPerSecond() {
        for (float rate : new float[]{0, .3f, .5f, .8f, 1, 1.5f, 2}) {
            var effect = new PassiveRegenEffect(rate, false, false);
            float healed = 0;
            for (int ticks = 0; ticks < 20; ticks += PassiveRegenEffect.INTERVAL_TICKS)
                healed += effect.healingForTicks(PassiveRegenEffect.INTERVAL_TICKS, 0, false);
            assertEquals(rate, healed, .00001f);
        }
    }

    @Test void conditionsAndMalformedApiRatesStayBounded() {
        var effect = new PassiveRegenEffect(.8f, true, true);
        assertEquals(0, effect.healingForTicks(5, 17, true));
        assertEquals(.2f, effect.healingForTicks(5, 18, false), .00001f);
        assertEquals(.4f, effect.healingForTicks(5, 18, true), .00001f);
        assertEquals(0, effect.healingForTicks(-5, 20, true));
        assertEquals(1.6f, effect.healingForTicks(2000, 20, true), .00001f, "No offline catch-up healing");
        for (float invalid : new float[]{Float.NaN, Float.POSITIVE_INFINITY, -1})
            assertEquals(0, new PassiveRegenEffect(invalid, true, false).healingForTicks(20, 20, true));
        assertEquals(20, new PassiveRegenEffect(1000, true, false).healingForTicks(20, 20, true));
    }

    @Test void rateAliasesAndInvalidDefinitionTypesAreHandledSafely() {
        for (String key : new String[]{"heal_per_second", "base_rate"}) {
            var parsed = EffectParser.parseEffect(JsonParser.parseString(
                    "{\"type\":\"passive_regen\",\"" + key + "\":0.3}").getAsJsonObject());
            assertInstanceOf(PassiveRegenEffect.class, parsed);
            assertEquals(.3f, ((PassiveRegenEffect) parsed).getBaseRegenRate(), .00001f);
        }
        for (String fields : new String[]{"\"heal_per_second\":{}", "\"base_rate\":-1",
                "\"heal_per_second\":21", "\"heal_per_second\":1e100", "\"requires_satiation\":\"true\"",
                "\"scales_with_environment\":[]"}) {
            assertNull(EffectParser.parseEffect(JsonParser.parseString(
                    "{\"type\":\"passive_regen\"," + fields + "}").getAsJsonObject()));
        }
    }
}
