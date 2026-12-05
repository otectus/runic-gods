package com.otectus.runic_gods.compat;

import com.otectus.runic_gods.RunicGodsMod;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.fml.ModList;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Optional reflection bridge for {@code corpse} ({@code CorpseEntity}).
 * Allows Mortyss's Rite of Passing to locate and summon a player's own loaded,
 * non-empty corpse entity to their monument without copying any items.
 */
public final class CorpseCompat {

    private static volatile boolean initialized;
    private static volatile IntegrationRegistry.State probeState = IntegrationRegistry.State.NOT_INSTALLED;
    private static volatile String probeDetail = "-";

    @Nullable
    private static Class<?> corpseClass;
    @Nullable
    private static Method isEmptyMethod;
    @Nullable
    private static Method getDeathMethod;
    @Nullable
    private static Method getPlayerUuidMethod;

    private CorpseCompat() {
    }

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        if (ModList.get() == null || !ModList.get().isLoaded("corpse")) {
            probeState = IntegrationRegistry.State.NOT_INSTALLED;
            probeDetail = "-";
            return;
        }
        try {
            Class<?> entityCls = Class.forName("de.maxhenkel.corpse.entities.CorpseEntity");
            Class<?> deathCls = Class.forName("de.maxhenkel.corpse.corelib.death.Death");
            if (!Entity.class.isAssignableFrom(entityCls)) {
                probeState = IntegrationRegistry.State.FAILED;
                probeDetail = "CorpseEntity is not a Minecraft Entity";
                return;
            }
            Method isEmpty = entityCls.getMethod("isEmpty");
            Method getDeath = entityCls.getMethod("getDeath");
            Method getPlayerUuid = deathCls.getMethod("getPlayerUUID");

            corpseClass = entityCls;
            isEmptyMethod = isEmpty;
            getDeathMethod = getDeath;
            getPlayerUuidMethod = getPlayerUuid;
            probeState = IntegrationRegistry.State.ACTIVE;
            probeDetail = "retained items leave drops before corpse creation; Rite of Passing can summon loaded corpses";
        } catch (Throwable t) {
            probeState = IntegrationRegistry.State.FAILED;
            probeDetail = t.getClass().getSimpleName() + ": " + t.getMessage();
            RunicGodsMod.LOGGER.warn("[RunicGods] Corpse adapter failed to initialize: {}", probeDetail);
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

    /** Returns every alive, non-empty CorpseEntity in {@code level} belonging to {@code playerId}. */
    public static List<Entity> findPlayerCorpses(@Nullable ServerLevel level, @Nullable UUID playerId) {
        if (!initialized) {
            init();
        }
        if (level == null || playerId == null || probeState != IntegrationRegistry.State.ACTIVE
                || corpseClass == null || isEmptyMethod == null || getDeathMethod == null || getPlayerUuidMethod == null) {
            return List.of();
        }
        List<Entity> matches = new ArrayList<>();
        for (Entity entity : level.getAllEntities()) {
            if (!entity.isAlive() || !corpseClass.isInstance(entity)) {
                continue;
            }
            try {
                if (Boolean.TRUE.equals(isEmptyMethod.invoke(entity))) {
                    continue;
                }
                Object death = getDeathMethod.invoke(entity);
                if (death != null && playerId.equals(getPlayerUuidMethod.invoke(death))) {
                    matches.add(entity);
                }
            } catch (Throwable t) {
                probeState = IntegrationRegistry.State.FAILED;
                probeDetail = t.getClass().getSimpleName() + ": " + t.getMessage();
                RunicGodsMod.LOGGER.warn("[RunicGods] Corpse lookup failed, disabling adapter: {}", probeDetail);
                return List.of();
            }
        }
        return matches;
    }
}
