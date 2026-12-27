package com.otectus.runic_gods.boss.ability;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.util.PersistentData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;

import java.util.UUID;

/**
 * Retires boss summons when their lease runs out. A summoned mob carries its
 * expiry game time in persistent data, so the lifetime survives a save/load and
 * needs no bookkeeping on the boss itself.
 */
@EventBusSubscriber(modid = RunicGodsMod.MODID, bus = EventBusSubscriber.Bus.GAME)
public final class SummonExpiryHandler {

    /** Entity tag marking boss summons so tick handlers skip ordinary mobs in O(1). */
    public static final String TAG = "runic_gods_boss_summon";
    /** Persistent-data key holding the game time at which a summon is discarded. */
    public static final String EXPIRE_KEY = "runic_gods_summon_expire";
    /** Prefix of the entity tag that marks a summon as belonging to one boss. */
    public static final String SUMMON_TAG_PREFIX = "runic_gods_summon:";
    /** Persistent-data key naming the boss that called a summon. */
    public static final String OWNER_KEY = "runic_gods_summon_owner";

    private SummonExpiryHandler() {
    }

    /**
     * Marks a summon and files it with the fight that called it, so the
     * encounter can discard whatever is still standing when it ends.
     */
    public static void markSummon(LivingEntity summon, GodBossEntity owner, int lifetimeTicks) {
        markSummon(summon, owner.getUUID(), lifetimeTicks);
        summon.getPersistentData().putUUID(OWNER_KEY, owner.getUUID());
        var summons = owner.getEncounterController().memory().summons();
        if (summons.size() < 16) summons.add(summon.getUUID());
        else summon.discard();
    }

    /** Marks a freshly summoned mob to be discarded after {@code lifetimeTicks}. */
    public static void markSummon(LivingEntity summon, UUID ownerId, int lifetimeTicks) {
        summon.addTag(TAG);
        summon.addTag(SUMMON_TAG_PREFIX + ownerId);
        summon.getPersistentData().putLong(EXPIRE_KEY, summon.level().getGameTime() + Math.max(1, Math.min(1200, lifetimeTicks)));
    }

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof LivingEntity living)) return;
        if (!living.getTags().contains(TAG) && PersistentData.contains(living, EXPIRE_KEY)) {
            living.addTag(TAG);
        }
    }

    @SubscribeEvent
    public static void onLivingTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof LivingEntity entity)) return;
        if (entity.level().isClientSide()) return;
        if (entity.getTags().isEmpty() || !entity.getTags().contains(TAG)) return;

        CompoundTag data = PersistentData.peek(entity);
        if (data == null || !data.contains(EXPIRE_KEY)) return;
        if (entity.level().getGameTime() >= data.getLong(EXPIRE_KEY)) {
            entity.discard();
            return;
        }
        if (entity.tickCount > 40 && entity.tickCount % 20 == 0
                && entity.level() instanceof net.minecraft.server.level.ServerLevel level
                && data.hasUUID(OWNER_KEY)) {
            var owner = level.getEntity(data.getUUID(OWNER_KEY));
            if (!(owner instanceof GodBossEntity boss) || !boss.isAlive()) entity.discard();
        }
    }
}
