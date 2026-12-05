package com.otectus.runic_gods.apostasy;

import com.otectus.runic_gods.data.ApostasyDefinition;
import com.otectus.runic_gods.data.ApostasyDefinition.CurseDefinition;
import com.otectus.runic_gods.data.ApostasyDefinition.CurseEffect;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * The Adventurer curse keeps a god's character and loses its teeth: nothing
 * in it can kill, sicken or stack past level II, and the extra damage and
 * hunger are capped. Classic is the authored curse, untouched.
 */
class CurseSofteningTest {

    private static Map<String, Integer> effects(CurseDefinition curse) {
        return curse.effects().stream().collect(Collectors.toMap(CurseEffect::effectId, CurseEffect::amplifier));
    }

    @Test
    void classicIsTheAuthoredCurse() {
        CurseDefinition authored = new CurseDefinition(List.of(new CurseEffect("minecraft:wither", 1)), 1.25f, 1.5f, 72,
                "runic_gods.curse.mortyss");

        assertSame(authored, LatentCurseManager.effectiveCurse(authored, true));
    }

    @Test
    void adventurerCannotKill() {
        CurseDefinition authored = new CurseDefinition(List.of(
                new CurseEffect("minecraft:wither", 1),
                new CurseEffect("minecraft:hunger", 1),
                new CurseEffect("minecraft:poison", 2),
                new CurseEffect("minecraft:instant_damage", 0),
                new CurseEffect("minecraft:nausea", 0),
                new CurseEffect("minecraft:mining_fatigue", 3)), 1.25f, 1.5f, 72, "runic_gods.curse.mortyss");

        CurseDefinition softened = LatentCurseManager.effectiveCurse(authored, false);

        Map<String, Integer> applied = effects(softened);
        assertEquals(Map.of(
                "minecraft:weakness", 0,
                "minecraft:hunger", 0,
                "minecraft:slowness", 0,
                "minecraft:mining_fatigue", 1), applied);
        assertEquals(LatentCurseManager.ADVENTURER_DAMAGE_CAP, softened.damageMultiplier(), 1e-6);
        assertEquals(LatentCurseManager.ADVENTURER_HUNGER_CAP, softened.hungerDrain(), 1e-6);
        assertEquals(72, softened.durationHours());
        assertEquals("runic_gods.curse.mortyss", softened.curseMessageKey());
    }

    @Test
    void aMildCurseIsLeftAsItIs() {
        CurseDefinition authored = new CurseDefinition(List.of(new CurseEffect("minecraft:weakness", 0)), 1.1f, 1.0f, 24,
                "runic_gods.curse.default.active");

        CurseDefinition softened = LatentCurseManager.effectiveCurse(authored, false);

        assertEquals(Map.of("minecraft:weakness", 0), effects(softened));
        assertEquals(1.1f, softened.damageMultiplier(), 1e-6);
        assertEquals(1.0f, softened.hungerDrain(), 1e-6);
    }

    @Test
    void mergedEffectsKeepTheStrongerLevel() {
        CurseDefinition authored = new CurseDefinition(List.of(
                new CurseEffect("minecraft:weakness", 1),
                new CurseEffect("minecraft:wither", 1)), 1.0f, 1.0f, 24, "k");

        assertEquals(Map.of("minecraft:weakness", 1), effects(LatentCurseManager.effectiveCurse(authored, false)));
    }

    @Test
    void everyBuiltInCurseSoftensToSomethingSurvivable() {
        ApostasyDefinition defaults = ApostasyDefinition.defaultDefinition();
        CurseDefinition softened = LatentCurseManager.effectiveCurse(defaults.latentCurse(), false);
        for (CurseEffect effect : softened.effects()) {
            assertEquals(false, effect.effectId().equals("minecraft:wither") || effect.effectId().equals("minecraft:poison")
                    || effect.effectId().equals("minecraft:instant_damage"), effect.effectId());
        }
    }
}
