package com.otectus.runic_gods.devotion;

import com.google.gson.JsonObject;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Ascendant feat: either road suffices, favor alone does not, and a player
 * who was Ascendant before feats existed keeps the status on upgrade.
 */
class FeatTest {

    private static final ResourceLocation GOD = ResourceLocation.fromNamespaceAndPath("runic_gods", "viren");

    private static ObjectiveSpec objective(String id) {
        return new ObjectiveSpec(GOD, id, ObjectiveType.REPAIR, id, 1.5f, 1, 0L, 0L, 6, 0L, new JsonObject(),
                null, null, null, null);
    }

    private static final DevotionDefinition DEFINITION = new DevotionDefinition(GOD,
            List.of(objective("a"), objective("b"), objective("c")), null,
            new FeatSpec(List.of(new FeatSpec.Alternative(true, Set.of(), 1, false, 0),
                    new FeatSpec.Alternative(false, Set.of(), 0, true, 0))));

    @Test
    void thePeacefulRoadNeedsEveryObjectiveAndAKeptVow() {
        Mastery mastery = new Mastery();
        mastery.objectiveCompleted("a");
        mastery.objectiveCompleted("b");
        mastery.vowKept();
        assertFalse(DevotionService.featSatisfied(DEFINITION, mastery), "two of three objectives unlocked the feat");
        mastery.objectiveCompleted("c");
        assertTrue(DevotionService.featSatisfied(DEFINITION, mastery));
    }

    @Test
    void theCombatRoadNeedsTheAvatar() {
        Mastery mastery = new Mastery();
        assertFalse(DevotionService.featSatisfied(DEFINITION, mastery));
        mastery.avatarVictory(false);
        assertTrue(DevotionService.featSatisfied(DEFINITION, mastery));
    }

    @Test
    void aLegacyAscendantIsGrandfathered() {
        CompoundTag legacy = new CompoundTag();
        legacy.putInt("SchemaVersion", 2);
        legacy.putString("ChosenGodId", "runic_gods:viren");
        legacy.putFloat("Favor", 96.0f);
        legacy.putString("BlessingState", "ACTIVE");
        legacy.putString("CurrentTier", "ASCENDANT");
        PlayerDivinityData data = new PlayerDivinityData();
        data.load(legacy);
        Mastery mastery = data.getDevotion().peekMastery("runic_gods:viren");
        assertTrue(mastery != null && mastery.feat() && mastery.grandfathered(), "an earned Ascendant was not grandfathered");

        // Unbinding ends progress, never the mastery record.
        data.getDevotion().endBinding();
        assertTrue(data.getDevotion().peekMastery("runic_gods:viren").feat());
    }

    @Test
    void aBareLegacyGodIdIsGrandfatheredUnderItsCanonicalId() {
        CompoundTag legacy = new CompoundTag();
        legacy.putString("ChosenGodId", "viren");
        legacy.putString("BlessingState", "ACTIVE");
        legacy.putString("CurrentTier", "ASCENDANT");
        PlayerDivinityData data = new PlayerDivinityData();
        data.load(legacy);
        assertTrue(data.getDevotion().peekMastery("runic_gods:viren") != null);
    }
}
