package com.otectus.runic_gods.effect;

import net.minecraft.server.level.ServerPlayer;

public interface TierEffect {
    EffectType getType();

    void apply(ServerPlayer player);

    void remove(ServerPlayer player);

    default String getEffectId() {
        return getType().name().toLowerCase();
    }

    /**
     * An effect that holds a vanilla mob effect on a lease. The active profile
     * re-applies these on a fixed cadence; {@link #apply} renews the lease.
     */
    interface Leased {
    }
}
