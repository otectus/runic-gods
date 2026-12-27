package com.otectus.runic_gods.time;

import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * The production clock. Ticks come from the overworld so every dimension reads
 * the same tick value, and they read zero when no server is running rather than
 * throwing - a client-side or datagen caller must not crash on a time lookup.
 */
public final class ServerGameClock implements GameClock {

    private static final ServerGameClock INSTANCE = new ServerGameClock();

    private ServerGameClock() {
    }

    public static ServerGameClock get() {
        return INSTANCE;
    }

    @Override
    public long currentTick() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        return server != null ? server.overworld().getGameTime() : 0L;
    }

    @Override
    public long currentEpochMs() {
        return System.currentTimeMillis();
    }
}
