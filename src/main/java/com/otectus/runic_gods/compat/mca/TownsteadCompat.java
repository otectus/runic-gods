package com.otectus.runic_gods.compat.mca;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.compat.IntegrationRegistry;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.order.SettlementFaithService;
import com.otectus.runic_gods.site.SacredSiteRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.fml.ModList;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Optional reflection bridge for Townstead ({@code TownsteadApiV1}, 0.8+) on Forge 1.20.1.
 * Older Townstead builds (0.7.x) without {@code TownsteadApiV1} report
 * {@link IntegrationRegistry.State#UNSUPPORTED_VERSION} cleanly with native fallback.
 */
public final class TownsteadCompat {

    private static volatile boolean initialized;
    private static volatile IntegrationRegistry.State state = IntegrationRegistry.State.NOT_INSTALLED;
    private static volatile String detail = "-";

    @Nullable private static Object apiInstance;
    @Nullable private static Method villagesMethod;
    @Nullable private static Method chroniclesMethod;
    private static final List<AutoCloseable> SUBSCRIPTIONS = new ArrayList<>();

    private TownsteadCompat() {
    }

    public static boolean enabled() {
        try {
            return RunicGodsConfig.COMMON.townsteadIntegrationEnabled.get();
        } catch (RuntimeException e) {
            return true;
        }
    }

    public static synchronized void init() {
        if (initialized) return;
        initialized = true;
        if (ModList.get() == null || !ModList.get().isLoaded("townstead")) {
            state = IntegrationRegistry.State.NOT_INSTALLED;
            detail = "-";
            return;
        }
        if (!enabled()) {
            state = IntegrationRegistry.State.DISABLED;
            detail = "townsteadIntegrationEnabled = false";
            return;
        }
        try {
            Class<?> apiCls = Class.forName("com.aetherianartificer.townstead.api.v1.TownsteadApiV1");
            apiInstance = apiCls.getMethod("get").invoke(null);
            if (apiInstance == null) {
                state = IntegrationRegistry.State.PARTIAL;
                detail = "TownsteadApiV1.get() returned null during setup";
                return;
            }
            villagesMethod = apiCls.getMethod("villages");
            chroniclesMethod = apiCls.getMethod("chronicles");
            state = IntegrationRegistry.State.ACTIVE;
            detail = "reads Townstead villages for settlement patronage and emits sacred chronicles";
        } catch (ClassNotFoundException e) {
            state = IntegrationRegistry.State.UNSUPPORTED_VERSION;
            detail = "TownsteadApiV1 requires Townstead 0.8+; using native settlement patronage";
        } catch (Throwable t) {
            state = IntegrationRegistry.State.FAILED;
            detail = t.getClass().getSimpleName() + ": " + t.getMessage();
            RunicGodsMod.LOGGER.warn("[RunicGods] Townstead adapter failed: {}", detail);
        }
    }

    public static Optional<SettlementFaithService.ExternalSettlement> findVillage(ServerLevel level, BlockPos pos) {
        if (state != IntegrationRegistry.State.ACTIVE || apiInstance == null || villagesMethod == null) {
            return Optional.empty();
        }
        try {
            Object villages = villagesMethod.invoke(apiInstance);
            if (villages == null) return Optional.empty();
            Object snapshot = invokeVillageLookup(villages, "within", level, pos);
            if (snapshot == null) {
                snapshot = invokeVillageLookup(villages, "nearest", level, pos);
            }
            if (snapshot == null) return Optional.empty();
            Object idObj = invokeFirst(snapshot, "id", "getId", "uuid");
            Object nameObj = invokeFirst(snapshot, "name", "getName");
            Object centerObj = invokeFirst(snapshot, "center");
            if (idObj == null) return Optional.empty();
            BlockPos center = centerObj instanceof BlockPos bp ? bp.immutable() : pos.immutable();
            // For nearest fallback, only claim the settlement if within 96 blocks
            if (center.distSqr(pos) > 96.0 * 96.0) return Optional.empty();
            String id = idObj.toString();
            String name = nameObj == null ? id : nameObj.toString();
            return Optional.of(new SettlementFaithService.ExternalSettlement("townstead:" + id, name, center));
        } catch (Throwable ignored) {
            return Optional.empty();
        }
    }

    @Nullable
    private static Object invokeVillageLookup(Object villages, String methodName, ServerLevel level, BlockPos pos) {
        try {
            Method m = villages.getClass().getMethod(methodName, ServerLevel.class, BlockPos.class);
            Object res = m.invoke(villages, level, pos);
            return res instanceof Optional<?> opt ? opt.orElse(null) : res;
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static boolean emitSacredDiscovery(ServerPlayer player, SacredSiteRegistry.Record site) {
        if (state != IntegrationRegistry.State.ACTIVE || apiInstance == null || chroniclesMethod == null) return false;
        try {
            Object chronicles = chroniclesMethod.invoke(apiInstance);
            if (chronicles == null) return false;
            Method emit = chronicles.getClass().getMethod("emit",
                    ServerLevel.class, LivingEntity.class, LivingEntity.class, String.class, float.class, Map.class);
            emit.invoke(chronicles, player.serverLevel(), player, null,
                    "runic_gods:sacred_site_discovered", 1.0f,
                    Map.of("god", site.godId(), "kind", site.kind().key(), "site", site.siteId().toString()));
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static synchronized void clearOnServerStop() {
        for (AutoCloseable handle : SUBSCRIPTIONS) {
            try {
                handle.close();
            } catch (Throwable ignored) {
            }
        }
        SUBSCRIPTIONS.clear();
    }

    @Nullable
    private static Object invokeFirst(Object target, String... names) {
        for (String n : names) {
            try {
                return target.getClass().getMethod(n).invoke(target);
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    public static IntegrationRegistry.State status() { if (!initialized) init(); return state; }
    public static String detail() { if (!initialized) init(); return detail; }
}
