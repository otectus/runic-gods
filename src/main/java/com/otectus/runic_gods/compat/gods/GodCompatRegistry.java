package com.otectus.runic_gods.compat.gods;

import com.otectus.runic_gods.RunicGodsMod;

import java.util.ArrayList;
import java.util.List;

/**
 * Registers all per-god compatibility handlers.
 * Called during mod initialization after ModCompatHandler.init().
 */
public final class GodCompatRegistry {

    private static final List<GodCompatHandler> HANDLERS = new ArrayList<>();

    private GodCompatRegistry() {}

    public static void registerAll() {
        register(new AurexCompatHandler());
        register(new NyxaraCompatHandler());
        register(new KhelrCompatHandler());
        register(new VirenCompatHandler());
        register(new MortyssCompatHandler());
        register(new ChronyxCompatHandler());
        register(new MeridianCompatHandler());
        register(new UmbrielCompatHandler());

        RunicGodsMod.LOGGER.info("[RunicGods] Registered {} god-specific compat handlers", HANDLERS.size());
    }

    private static void register(GodCompatHandler handler) {
        handler.register();
        HANDLERS.add(handler);
    }

    public static List<GodCompatHandler> getHandlers() {
        return List.copyOf(HANDLERS);
    }
}
