package com.otectus.runic_gods;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

/**
 * Vanilla registry keys refuse to initialise until the game has bootstrapped,
 * so any test that names a tag or a dimension key has to ask for it once.
 * Idempotent - {@link Bootstrap#bootStrap()} is a no-op after the first call.
 */
public final class TestBootstrap {

    private TestBootstrap() {
    }

    public static void ensure() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }
}
