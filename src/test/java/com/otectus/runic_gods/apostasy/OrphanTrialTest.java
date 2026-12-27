package com.otectus.runic_gods.apostasy;

import com.google.gson.JsonParser;
import com.otectus.runic_gods.capability.BlessingState;
import com.otectus.runic_gods.capability.DivineTier;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.worship.WorshipService;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * The trial flag that outlived its trial. {@code activeTrials} is in memory, so
 * a restart or a logout leaves the capability claiming a trial that nothing can
 * advance, complete or fail - a 0.2.0 player stuck there stayed stuck.
 *
 * The rule is that an unreconstructable flag is dropped, not punished: the god,
 * the favor and the tier are exactly what they were.
 */
class OrphanTrialTest {

    private static final long NOW = 1_700_000_000_000L;

    private static GodDefinition god() {
        return GodDefinition.fromJson(ResourceLocation.fromNamespaceAndPath("runic_gods", "trial_god"),
                JsonParser.parseString("""
                        {
                          "schema": 2,
                          "id": "trial_god",
                          "display_name": "Trial God",
                          "favor": {"thresholds": {"initiate": 10, "devout": 35, "exalted": 70, "ascendant": 95},
                                    "decay_per_day": 2.0}
                        }
                        """).getAsJsonObject()).orElseThrow();
    }

    private static PlayerDivinityData inTrial(int phase, long startMs) {
        PlayerDivinityData data = new PlayerDivinityData();
        data.setChosenGodId("runic_gods:trial_god");
        data.setBlessingState(BlessingState.ACTIVE);
        data.setFavor(62.0f);
        data.setCurrentTier(DivineTier.EXALTED);
        data.setLastAbandonedGodId("runic_gods:trial_god");
        data.setInApostasyTrial(true);
        data.setCurrentTrialPhase(phase);
        data.setTrialPhaseStartMs(startMs);
        data.setApostasyMonumentPos("minecraft:overworld", 1, 2, 3);
        return data;
    }

    @Test
    void aPlayerWithNoTrialFlagIsLeftAlone() {
        PlayerDivinityData data = new PlayerDivinityData();

        assertEquals(ApostasyTrialManager.TrialRestore.NONE,
                ApostasyTrialManager.classify(data, god(), NOW));
    }

    @Test
    void aCompleteRecordIsRebuiltRatherThanCleared() {
        PlayerDivinityData data = inTrial(2, NOW - 5_000L);

        assertEquals(ApostasyTrialManager.TrialRestore.RESTORED,
                ApostasyTrialManager.classify(data, god(), NOW));
    }

    @Test
    void aFlagWithNothingBehindItIsAnOrphan() {
        assertEquals(ApostasyTrialManager.TrialRestore.ORPHANED,
                ApostasyTrialManager.classify(inTrial(2, NOW - 5_000L), null, NOW),
                "the god the trial belongs to is gone");
        assertEquals(ApostasyTrialManager.TrialRestore.ORPHANED,
                ApostasyTrialManager.classify(inTrial(0, NOW - 5_000L), god(), NOW),
                "phase 0 is no phase at all");
        assertEquals(ApostasyTrialManager.TrialRestore.ORPHANED,
                ApostasyTrialManager.classify(inTrial(4, NOW - 5_000L), god(), NOW),
                "there is no fourth phase");
        assertEquals(ApostasyTrialManager.TrialRestore.ORPHANED,
                ApostasyTrialManager.classify(inTrial(2, 0L), god(), NOW),
                "a phase that never started cannot be resumed");
    }

    @Test
    void clearingAnOrphanKeepsTheGodAndTheFavor() {
        PlayerDivinityData data = inTrial(2, NOW - 5_000L);

        WorshipService.clearTrialState(data);

        assertFalse(data.isInApostasyTrial());
        assertEquals(0, data.getCurrentTrialPhase());
        assertEquals(0L, data.getTrialPhaseStartMs());
        assertNull(data.getApostasyMonumentDimension());

        assertEquals("runic_gods:trial_god", data.getChosenGodId(), "clearing an orphan unbound the player");
        assertEquals(62.0f, data.getFavor(), 0.001f, "clearing an orphan cost the player favor");
        assertEquals(DivineTier.EXALTED, data.getCurrentTier());
        assertEquals(BlessingState.ACTIVE, data.getBlessingState());
    }

    @Test
    void aDeathCloneCarriesTheBindingButNotTheTrial() {
        PlayerDivinityData original = inTrial(3, NOW - 5_000L);
        PlayerDivinityData respawned = new PlayerDivinityData();

        WorshipService.copyForDeathClone(respawned, original);

        assertFalse(respawned.isInApostasyTrial(),
                "the respawned player holds a trial flag with no live record behind it");
        assertEquals("runic_gods:trial_god", respawned.getChosenGodId());
        assertEquals(62.0f, respawned.getFavor(), 0.001f);
        assertEquals(ApostasyTrialManager.TrialRestore.NONE,
                ApostasyTrialManager.classify(respawned, god(), NOW));
    }
}
