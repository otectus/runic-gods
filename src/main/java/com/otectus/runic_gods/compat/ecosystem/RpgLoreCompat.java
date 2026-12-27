package com.otectus.runic_gods.compat.ecosystem;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.compat.IntegrationRegistry;
import com.otectus.runic_gods.site.SacredSiteRegistry;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;

/**
 * Optional reflection bridge for RPGLore ({@code rpg_lore}, 2.2.x) on NeoForge 1.21.1.
 * Unlocks deity lore codices when players discover Sacred Sites, read Inscribed
 * Steles, or study Sanctuary Scrolls.
 */
public final class RpgLoreCompat {

    private static volatile boolean initialized;
    private static volatile IntegrationRegistry.State state = IntegrationRegistry.State.NOT_INSTALLED;
    private static volatile String detail = "-";

    @Nullable
    private static Method collectMethod;
    @Nullable
    private static Object apiSourceEnum;

    private RpgLoreCompat() {
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static synchronized void init() {
        if (initialized) return;
        initialized = true;
        if (ModList.get() == null || !ModList.get().isLoaded("rpg_lore")) {
            state = IntegrationRegistry.State.NOT_INSTALLED;
            detail = "-";
            return;
        }
        if (!RunicSuiteCompat.enabled()) {
            state = IntegrationRegistry.State.DISABLED;
            detail = "ecosystemIntegrationEnabled = false";
            return;
        }
        try {
            Class<?> svc = Class.forName("com.rpglore.acquisition.LoreAcquisitionService");
            Class<?> srcEnum = Class.forName("com.rpglore.acquisition.LoreAcquisitionService$LoreAcquisitionSource");
            Object apiSrc = Enum.valueOf((Class<Enum>) srcEnum, "API");
            apiSourceEnum = apiSrc;
            collectMethod = svc.getMethod("collect", ServerPlayer.class, String.class, srcEnum);
            state = IntegrationRegistry.State.ACTIVE;
            detail = "sacred sites, steles, and sanctuary scrolls unlock RPGLore deity texts";
        } catch (ClassNotFoundException e) {
            state = IntegrationRegistry.State.UNSUPPORTED_VERSION;
            detail = "RPGLore 2.2+ LoreAcquisitionService not found; native stele lore remains active";
        } catch (Throwable t) {
            state = IntegrationRegistry.State.FAILED;
            detail = t.getClass().getSimpleName() + ": " + t.getMessage();
            RunicGodsMod.LOGGER.warn("[RunicGods] RPGLore adapter failed: {}", detail);
        }
    }

    public static void unlockSiteLore(ServerPlayer player, String godId, SacredSiteRegistry.SiteKind kind) {
        String bare = godId != null && godId.contains(":") ? godId.substring(godId.indexOf(':') + 1) : String.valueOf(godId);
        unlock(player, "runic_gods:" + bare + "_myth");
    }

    public static void unlockSteleLore(ServerPlayer player, String godId, String variant) {
        String bare = godId != null && godId.contains(":") ? godId.substring(godId.indexOf(':') + 1) : String.valueOf(godId);
        unlock(player, "runic_gods:" + bare + "_myth");
    }

    public static boolean unlock(ServerPlayer player, String bookId) {
        if (!initialized) init();
        if (state != IntegrationRegistry.State.ACTIVE || collectMethod == null || apiSourceEnum == null) return false;
        try {
            Object result = collectMethod.invoke(null, player, bookId, apiSourceEnum);
            return result != null;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static IntegrationRegistry.State status() { if (!initialized) init(); return state; }
    public static String detail() { if (!initialized) init(); return detail; }
}
