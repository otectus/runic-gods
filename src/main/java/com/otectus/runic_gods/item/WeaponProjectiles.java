package com.otectus.runic_gods.item;

import net.neoforged.neoforge.event.tick.ServerTickEvent;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.util.PersistentData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** Straight-flight arrows have a saved lease; only already-loaded arrows are ticked. */
@EventBusSubscriber(modid = RunicGodsMod.MODID)
public final class WeaponProjectiles {
    private static final String EXPIRY = "runic_gods_arrow_expiry";
    private static final Map<UUID, AbstractArrow> ACTIVE = new LinkedHashMap<>();
    private WeaponProjectiles() {}

    public static void mark(AbstractArrow arrow) {
        arrow.getPersistentData().putLong(EXPIRY, arrow.level().getGameTime() + 600);
    }

    @SubscribeEvent
    public static void join(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof AbstractArrow arrow)
                || !PersistentData.contains(arrow, EXPIRY)) return;
        // Bound the index even on servers with many simultaneous bow users.
        if (ACTIVE.size() >= 2048) {
            var oldest = ACTIVE.values().iterator().next();
            ACTIVE.remove(oldest.getUUID());
            oldest.discard();
        }
        ACTIVE.put(arrow.getUUID(), arrow);
    }

    @SubscribeEvent
    public static void leave(EntityLeaveLevelEvent event) {
        if (!event.getLevel().isClientSide()) ACTIVE.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post event) {
        if (ACTIVE.isEmpty()) return;
        // Discard invokes EntityLeaveLevelEvent synchronously, so remove via a
        // compact pending list after iteration rather than mutating it reentrantly.
        var expired = new java.util.ArrayList<AbstractArrow>();
        for (AbstractArrow arrow : ACTIVE.values()) {
            if (arrow.isRemoved() || arrow.level().getGameTime() >= PersistentData.getLong(arrow, EXPIRY)) {
                expired.add(arrow);
            }
        }
        for (AbstractArrow arrow : expired) { ACTIVE.remove(arrow.getUUID()); arrow.discard(); }
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) { ACTIVE.clear(); }
}
