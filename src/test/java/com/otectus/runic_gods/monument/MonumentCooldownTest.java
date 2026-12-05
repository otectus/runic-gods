package com.otectus.runic_gods.monument;

import com.otectus.runic_gods.capability.PlayerDivinityData;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The monument ability cooldown belongs to the player, not to the block: 0.2.0
 * kept it on the block entity, so breaking the monument and placing a new one
 * handed the ability straight back.
 */
class MonumentCooldownTest {

    private static final String GOD = "runic_gods:aurex";
    private static final String ABILITY = "temper_item";

    @Test
    void aCooldownOutlivesTheMonumentItWasStartedOn() {
        PlayerDivinityData data = new PlayerDivinityData();
        MonumentCooldowns.start(data, GOD, ABILITY, 3600L, 1_000L);

        // Breaking and replacing the monument touches nothing the cooldown lives in.
        assertTrue(MonumentCooldowns.isOnCooldown(data, GOD, ABILITY, 1_000L));
        assertTrue(MonumentCooldowns.isOnCooldown(data, GOD, ABILITY, 1_000L + 3599L * 20L));
        assertFalse(MonumentCooldowns.isOnCooldown(data, GOD, ABILITY, 1_000L + 3600L * 20L),
                "the cooldown outlived its own duration");
    }

    @Test
    void cooldownsAreScopedToTheGodAndTheAbility() {
        PlayerDivinityData data = new PlayerDivinityData();
        MonumentCooldowns.start(data, GOD, ABILITY, 3600L, 0L);

        assertFalse(MonumentCooldowns.isOnCooldown(data, GOD, "seal_item", 0L));
        assertFalse(MonumentCooldowns.isOnCooldown(data, "runic_gods:viren", ABILITY, 0L));
    }

    @Test
    void remainingSecondsRoundsUpSoAReadyReportIsTrue() {
        PlayerDivinityData data = new PlayerDivinityData();
        MonumentCooldowns.start(data, GOD, ABILITY, 60L, 0L);

        assertEquals(60L, MonumentCooldowns.remainingSeconds(data, GOD, ABILITY, 0L));
        assertEquals(1L, MonumentCooldowns.remainingSeconds(data, GOD, ABILITY, 1199L));
        assertEquals(0L, MonumentCooldowns.remainingSeconds(data, GOD, ABILITY, 1200L));
    }

    @Test
    void theCooldownSurvivesASaveAndLoad() {
        PlayerDivinityData data = new PlayerDivinityData();
        MonumentCooldowns.start(data, GOD, ABILITY, 3600L, 1_000L);

        PlayerDivinityData reloaded = new PlayerDivinityData();
        reloaded.load(data.save());

        assertTrue(MonumentCooldowns.isOnCooldown(reloaded, GOD, ABILITY, 1_000L),
                "the cooldown was lost writing the capability out and reading it back");
        assertEquals(data.getMonumentCooldownEndTick(MonumentCooldowns.key(GOD, ABILITY)),
                reloaded.getMonumentCooldownEndTick(MonumentCooldowns.key(GOD, ABILITY)));
    }

    /** A 0.2.0 save has no key here at all; that reads as ready, not as corrupt. */
    @Test
    void aSaveWithoutTheKeyLoadsAsNoCooldown() {
        CompoundTag legacy = new PlayerDivinityData().save();
        legacy.remove("MonumentCooldowns");

        PlayerDivinityData data = new PlayerDivinityData();
        data.load(legacy);

        assertTrue(data.getMonumentCooldownEndTicks().isEmpty());
        assertFalse(MonumentCooldowns.isOnCooldown(data, GOD, ABILITY, 0L));
    }

    @Test
    void expiredEntriesArePrunedRatherThanAccumulated() {
        PlayerDivinityData data = new PlayerDivinityData();
        MonumentCooldowns.start(data, GOD, ABILITY, 60L, 0L);
        MonumentCooldowns.start(data, GOD, "seal_item", 3600L, 0L);

        MonumentCooldowns.pruneExpired(data, 2_000L);

        assertEquals(1, data.getMonumentCooldownEndTicks().size(),
                "the elapsed cooldown was kept on the save forever");
        assertTrue(MonumentCooldowns.isOnCooldown(data, GOD, "seal_item", 2_000L));
    }

    /** Unbinding must not hand back an ability the player already spent. */
    @Test
    void unbindingKeepsTheCooldownAndAFullResetDropsIt() {
        PlayerDivinityData data = new PlayerDivinityData();
        MonumentCooldowns.start(data, GOD, ABILITY, 3600L, 0L);

        data.reset();
        assertTrue(MonumentCooldowns.isOnCooldown(data, GOD, ABILITY, 0L));

        data.fullReset();
        assertFalse(MonumentCooldowns.isOnCooldown(data, GOD, ABILITY, 0L));
    }
}
