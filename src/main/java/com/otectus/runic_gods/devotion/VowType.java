package com.otectus.runic_gods.devotion;

import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * Every vow restriction this build enforces. A vow is chosen, never inferred:
 * it states its restriction, duration, reward, stake and exit before the
 * player swears it, and only the listed act breaks it.
 */
public enum VowType {
    /** No equipment of yours may break. */
    NO_ITEM_BREAK,
    /** No teleporting: ender pearls, chorus fruit or commands. */
    NO_TELEPORT,
    /** Keep the ally you designated alive. */
    KEEP_WARD,
    /** Harm no villager, wandering trader or iron golem. */
    HARM_NO_CITIZEN,
    /** Do not die. */
    NO_DEATH,
    /** Drink no potion and eat no golden apple. */
    NO_POTIONS,
    /** Carry a seeded mark and do not cure it. */
    CARRY_MARK,
    /** Harm no passive animal. */
    HARM_NO_WILDLIFE;

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    @Nullable
    public static VowType byKey(@Nullable String key) {
        if (key == null) {
            return null;
        }
        for (VowType type : values()) {
            if (type.key().equals(key)) {
                return type;
            }
        }
        return null;
    }
}
