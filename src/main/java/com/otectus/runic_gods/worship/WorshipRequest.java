package com.otectus.runic_gods.worship;

import com.otectus.runic_gods.capability.BlessingState;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

/**
 * One immutable mutation payload. Callers build these through the factories
 * rather than the canonical constructor so a new field cannot silently acquire
 * a meaning at an existing call site.
 */
public record WorshipRequest(
        @Nullable ServerPlayer actor,
        WorshipCause cause,
        @Nullable Float favorDelta,
        @Nullable Float favorAbsolute,
        @Nullable String targetGodId,
        @Nullable BlessingState targetState,
        boolean markOffering,
        boolean markPrayer,
        boolean resetProgress,
        boolean resetScars,
        boolean clearTrial,
        boolean clearCurse,
        boolean markMaintenance
) {

    /** The pre-0.3 shape, without the maintenance flag. */
    public WorshipRequest(ServerPlayer actor, WorshipCause cause, Float favorDelta, Float favorAbsolute,
                          String targetGodId, BlessingState targetState, boolean markOffering, boolean markPrayer,
                          boolean resetProgress, boolean resetScars, boolean clearTrial, boolean clearCurse) {
        this(actor, cause, favorDelta, favorAbsolute, targetGodId, targetState, markOffering, markPrayer,
                resetProgress, resetScars, clearTrial, clearCurse, false);
    }

    /**
     * A completed devotion objective or vow: favor plus a renewal of the grace
     * window, the "act" half of Adventurer maintenance.
     */
    public static WorshipRequest devotion(ServerPlayer actor, float favorGain) {
        return new WorshipRequest(actor, WorshipCause.DEVOTION, favorGain, null, null, null,
                false, false, false, false, false, false, true);
    }

    /** A wager stake taken (negative) or returned (positive), without touching any timestamp. */
    public static WorshipRequest wager(ServerPlayer actor, float favorDelta) {
        return new WorshipRequest(actor, WorshipCause.WAGER, favorDelta, null, null, null,
                false, false, false, false, false, false, false);
    }

    /** Favor a rival contest or a reconciliation earns, without touching any timestamp. */
    public static WorshipRequest rivalry(ServerPlayer actor, float favorGain) {
        return new WorshipRequest(actor, WorshipCause.RIVALRY, favorGain, null, null, null,
                false, false, false, false, false, false, false);
    }

    /** Favor granted or spent by a ritual, without touching any timestamp. */
    public static WorshipRequest ritual(ServerPlayer actor, float favorDelta) {
        return new WorshipRequest(actor, WorshipCause.RITUAL, favorDelta, null, null, null,
                false, false, false, false, false, false, false);
    }

    /** Settle elapsed time and re-derive, changing nothing else. */
    public static WorshipRequest settle(ServerPlayer actor, WorshipCause cause) {
        return new WorshipRequest(actor, cause, null, null, null, null, false, false, false, false, false, false);
    }

    public static WorshipRequest addFavor(ServerPlayer actor, WorshipCause cause, float amount) {
        return new WorshipRequest(actor, cause, amount, null, null, null, false, false, false, false, false, false);
    }

    public static WorshipRequest setFavor(ServerPlayer actor, WorshipCause cause, float amount) {
        return new WorshipRequest(actor, cause, null, amount, null, null, false, false, false, false, false, false);
    }

    /** A completed prayer: the favor gain and the prayer timestamp in one commit. */
    public static WorshipRequest prayer(ServerPlayer actor, float favorGain) {
        return new WorshipRequest(actor, WorshipCause.PRAYER, favorGain, null, null, null, false, true, false, false, false, false);
    }

    /** An accepted offering: the favor gain and the offering timestamp in one commit. */
    public static WorshipRequest offering(ServerPlayer actor, float favorGain) {
        return new WorshipRequest(actor, WorshipCause.OFFERING, favorGain, null, null, null, true, false, false, false, false, false);
    }

    /** Refreshes the offering timestamp without granting favor. */
    public static WorshipRequest refreshOffering(ServerPlayer actor, WorshipCause cause) {
        return new WorshipRequest(actor, cause, null, null, null, null, true, false, false, false, false, false);
    }

    public static WorshipRequest bind(ServerPlayer actor, WorshipCause cause, String godId) {
        return new WorshipRequest(actor, cause, null, null, godId, null, false, false, false, false, false, false);
    }

    /** Clears god, favor and progress; scars survive. */
    public static WorshipRequest unbind(ServerPlayer actor, WorshipCause cause) {
        return new WorshipRequest(actor, cause, null, null, null, null, false, false, true, false, false, false);
    }

    /** Unbind plus scars - the operator-only variant. */
    public static WorshipRequest fullReset(ServerPlayer actor, WorshipCause cause) {
        return new WorshipRequest(actor, cause, null, null, null, null, false, false, true, true, false, false);
    }

    /**
     * Clears the apostasy trial flags without touching the binding or the
     * favor: a trial nothing can finish is dropped, not punished.
     */
    public static WorshipRequest clearTrial(ServerPlayer actor, WorshipCause cause) {
        return new WorshipRequest(actor, cause, null, null, null, null,
                false, false, false, false, true, false);
    }

    /** Clears the latent curse metadata once its deadline has passed. */
    public static WorshipRequest clearCurse(ServerPlayer actor, WorshipCause cause) {
        return new WorshipRequest(actor, cause, null, null, null, null,
                false, false, false, false, false, true);
    }

    public static WorshipRequest setState(ServerPlayer actor, WorshipCause cause, BlessingState state) {
        return new WorshipRequest(actor, cause, null, null, null, state, false, false, false, false, false, false);
    }

    /** Carries no mutation - the service settles and re-derives only. */
    public boolean isSettleOnly() {
        return favorDelta == null && favorAbsolute == null && targetGodId == null && targetState == null
                && !markOffering && !markPrayer && !resetProgress && !resetScars
                && !clearTrial && !clearCurse && !markMaintenance;
    }
}
