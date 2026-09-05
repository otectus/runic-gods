package com.otectus.runic_gods.client;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.boss.GodBossEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Collections;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Keeps the set of god bosses currently loaded on the client, so cosmetic
 * handlers do not have to walk every rendered entity each tick.
 */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = RunicGodsMod.MODID, value = Dist.CLIENT)
public final class ClientBossTracker {

    private static final Set<GodBossEntity> TRACKED =
            Collections.newSetFromMap(new ConcurrentHashMap<>());

    private ClientBossTracker() {
    }

    /** Live view of the tracked bosses. Callers must still check {@code isRemoved()}. */
    public static Set<GodBossEntity> bosses() {
        return TRACKED;
    }

    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide()) return;
        if (event.getEntity() instanceof GodBossEntity boss) {
            TRACKED.add(boss);
        }
    }

    @SubscribeEvent
    public static void onEntityLeave(EntityLeaveLevelEvent event) {
        if (!event.getLevel().isClientSide()) return;
        if (event.getEntity() instanceof GodBossEntity boss) {
            TRACKED.remove(boss);
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        TRACKED.clear();
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (!event.getLevel().isClientSide()) return;
        TRACKED.clear();
    }
}
