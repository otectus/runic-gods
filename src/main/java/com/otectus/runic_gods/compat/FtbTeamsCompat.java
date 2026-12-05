package com.otectus.runic_gods.compat;

import com.otectus.runic_gods.RunicGodsMod;
import net.minecraftforge.fml.ModList;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.UUID;

/**
 * Optional reflection bridge for FTB Teams ({@code ftbteams}).
 * Used so monument {@code PARTY} access, beneficial rituals, and friendly-fire
 * checks respect FTB Teams parties without a compile-time dependency.
 */
public final class FtbTeamsCompat {

    private static volatile boolean initialized;
    private static volatile IntegrationRegistry.State probeState = IntegrationRegistry.State.NOT_INSTALLED;
    private static volatile String probeDetail = "-";

    @Nullable
    private static Method apiMethod;
    @Nullable
    private static Method isManagerLoadedMethod;
    @Nullable
    private static Method getManagerMethod;
    @Nullable
    private static Method arePlayersInSameTeamMethod;

    private FtbTeamsCompat() {
    }

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        if (ModList.get() == null || !ModList.get().isLoaded("ftbteams")) {
            probeState = IntegrationRegistry.State.NOT_INSTALLED;
            probeDetail = "-";
            return;
        }
        try {
            Class<?> apiCls = Class.forName("dev.ftb.mods.ftbteams.api.FTBTeamsAPI");
            Class<?> innerApiCls = Class.forName("dev.ftb.mods.ftbteams.api.FTBTeamsAPI$API");
            Class<?> managerCls = Class.forName("dev.ftb.mods.ftbteams.api.TeamManager");

            Method api = apiCls.getMethod("api");
            Method isLoaded = innerApiCls.getMethod("isManagerLoaded");
            Method getManager = innerApiCls.getMethod("getManager");
            Method sameTeam = managerCls.getMethod("arePlayersInSameTeam", UUID.class, UUID.class);

            apiMethod = api;
            isManagerLoadedMethod = isLoaded;
            getManagerMethod = getManager;
            arePlayersInSameTeamMethod = sameTeam;
            probeState = IntegrationRegistry.State.ACTIVE;
            probeDetail = "FTB Teams parties share monument access, friendly-fire protection and rituals";
        } catch (Throwable t) {
            probeState = IntegrationRegistry.State.FAILED;
            probeDetail = t.getClass().getSimpleName() + ": " + t.getMessage();
            RunicGodsMod.LOGGER.warn("[RunicGods] FTB Teams adapter failed to initialize: {}", probeDetail);
        }
    }

    public static IntegrationRegistry.State status() {
        if (!initialized) {
            init();
        }
        return probeState;
    }

    public static String detail() {
        if (!initialized) {
            init();
        }
        return probeDetail;
    }

    public static boolean areSameTeam(@Nullable UUID first, @Nullable UUID second) {
        if (first == null || second == null) {
            return false;
        }
        if (first.equals(second)) {
            return true;
        }
        if (!initialized) {
            init();
        }
        if (probeState != IntegrationRegistry.State.ACTIVE
                || apiMethod == null || isManagerLoadedMethod == null
                || getManagerMethod == null || arePlayersInSameTeamMethod == null) {
            return false;
        }
        try {
            Object api = apiMethod.invoke(null);
            if (api == null || !Boolean.TRUE.equals(isManagerLoadedMethod.invoke(api))) {
                return false;
            }
            Object manager = getManagerMethod.invoke(api);
            return manager != null && Boolean.TRUE.equals(arePlayersInSameTeamMethod.invoke(manager, first, second));
        } catch (Throwable t) {
            probeState = IntegrationRegistry.State.FAILED;
            probeDetail = t.getClass().getSimpleName() + ": " + t.getMessage();
            RunicGodsMod.LOGGER.warn("[RunicGods] FTB Teams lookup failed, disabling adapter: {}", probeDetail);
            return false;
        }
    }
}
