package com.otectus.runic_gods.boss.ability;

import com.otectus.runic_gods.RunicGodsMod;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Retires boss summons when their lease runs out. A summoned mob carries its
 * expiry game time in persistent data, so the lifetime survives a save/load and
 * needs no bookkeeping on the boss itself.
 */
@Mod.EventBusSubscriber(modid = RunicGodsMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class SummonExpiryHandler {

    /** Persistent-data key holding the game time at which a summon is discarded. */
    public static final String EXPIRE_KEY = "runic_gods_summon_expire";
    /** Prefix of the entity tag that marks a summon as belonging to one boss. */
    public static final String SUMMON_TAG_PREFIX = "runic_gods_summon:";

    private SummonExpiryHandler() {
    }

    /** Marks a freshly summoned mob to be discarded after {@code lifetimeTicks}. */
    public static void markSummon(LivingEntity summon, java.util.UUID ownerId, int lifetimeTicks) {
        summon.addTag(SUMMON_TAG_PREFIX + ownerId);
        summon.getPersistentData().putLong(EXPIRE_KEY, summon.level().getGameTime() + lifetimeTicks);
    }

    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide()) return;

        if (!entity.getPersistentData().contains(EXPIRE_KEY)) return;
        if (entity.level().getGameTime() >= entity.getPersistentData().getLong(EXPIRE_KEY)) {
            entity.discard();
        }
    }
}
