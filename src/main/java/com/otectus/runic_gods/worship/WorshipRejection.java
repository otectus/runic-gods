package com.otectus.runic_gods.worship;

import net.minecraft.network.chat.Component;

import java.util.Locale;

/**
 * Why a transaction was refused. A rejection is produced before anything is
 * consumed or mutated, so the message is the only trace it leaves.
 */
public record WorshipRejection(Reason reason, Component message) {

    public enum Reason {
        NO_ACTOR,
        WRONG_SIDE,
        NON_FINITE_FAVOR,
        ILLEGAL_TRANSITION,
        NOT_BOUND,
        UNKNOWN_GOD,
        FUTURE_SCHEMA
    }

    public static WorshipRejection of(Reason reason) {
        return new WorshipRejection(reason, Component.translatable(translationKey(reason)));
    }

    public static WorshipRejection of(Reason reason, Object... args) {
        return new WorshipRejection(reason, Component.translatable(translationKey(reason), args));
    }

    public static String translationKey(Reason reason) {
        return "runic_gods.worship.reject." + reason.name().toLowerCase(Locale.ROOT);
    }
}
