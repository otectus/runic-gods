package com.otectus.runic_gods.compat;

import com.otectus.runic_gods.capability.BlessingState;
import com.otectus.runic_gods.capability.DivineTier;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import org.jetbrains.annotations.Nullable;

/**
 * A read-only snapshot of a player's worship state for third-party callers.
 *
 * The public API used to hand out the live capability object, which let a
 * script write favor straight past the transaction. A value copy cannot.
 */
public record PlayerWorshipView(
        @Nullable String godId,
        float favor,
        DivineTier tier,
        BlessingState state,
        long lastPrayerEpochMs,
        long lastOfferingEpochMs,
        int scarCount,
        boolean inApostasyTrial,
        boolean hasLatentCurse
) {
    static PlayerWorshipView of(PlayerDivinityData data) {
        return new PlayerWorshipView(
                data.getChosenGodId(),
                data.getFavor(),
                data.getCurrentTier(),
                data.getBlessingState(),
                data.getLastPrayerEpochMs(),
                data.getLastOfferingEpochMs(),
                data.getScarData().getScarCount(),
                data.isInApostasyTrial(),
                data.hasLatentCurse());
    }
}
