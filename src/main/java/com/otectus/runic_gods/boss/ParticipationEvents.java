package com.otectus.runic_gods.boss;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.devotion.DevotionEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * The parts of participation a boss cannot see from its own damage hook:
 * damage the avatar deals to a player (for flawless records), and support -
 * healing a fighter's missing health or giving them a beneficial effect - which
 * lets a healer qualify without landing a blow. Self-healing never counts.
 */
@EventBusSubscriber(modid = RunicGodsMod.MODID)
public final class ParticipationEvents {

    /** One beneficial effect on a fighter is worth this much support. */
    private static final float EFFECT_SUPPORT = 2.0f;

    private ParticipationEvents() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onHurt(LivingDamageEvent.Pre event) {
        if (event.getEntity() instanceof ServerPlayer victim && event.getSource().getEntity() instanceof GodBossEntity boss
                && event.getNewDamage() > 0f) {
            boss.participation().recordTaken(victim.getUUID(), event.getNewDamage());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onHeal(LivingHealEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer target) || event.getAmount() <= 0f) {
            return;
        }
        UUID healer = DevotionEvents.healerOf(target.getUUID(), target.serverLevel().getServer().overworld().getGameTime());
        if (healer == null || healer.equals(target.getUUID())) {
            return;
        }
        float credited = Math.min(event.getAmount(), target.getMaxHealth() - target.getHealth());
        if (credited > 0f) {
            for (GodBossEntity boss : fightsInvolving(target)) {
                boss.participation().recordSupport(healer, credited);
            }
        }
    }

    @SubscribeEvent
    public static void onEffect(MobEffectEvent.Added event) {
        if (!(event.getEntity() instanceof ServerPlayer target) || event.getEffectInstance() == null
                || event.getEffectInstance().getEffect().value().getCategory() != MobEffectCategory.BENEFICIAL) {
            return;
        }
        ServerPlayer source = sourcePlayer(event.getEffectSource());
        if (source == null || source == target) {
            return;
        }
        for (GodBossEntity boss : fightsInvolving(target)) {
            boss.participation().recordSupport(source.getUUID(), EFFECT_SUPPORT);
        }
    }

    /** Live encounters near a player that already count them as a participant. */
    private static List<GodBossEntity> fightsInvolving(ServerPlayer target) {
        ServerLevel level = target.serverLevel();
        return level.getEntitiesOfClass(GodBossEntity.class, target.getBoundingBox().inflate(64),
                boss -> boss.isAlive() && boss.getEncounterController().state().isCombat()
                        && boss.participation().involves(target.getUUID()));
    }

    @Nullable
    private static ServerPlayer sourcePlayer(@Nullable Entity source) {
        Entity resolved = source;
        if (source instanceof Projectile projectile) {
            resolved = projectile.getOwner();
        } else if (source instanceof AreaEffectCloud cloud) {
            resolved = cloud.getOwner();
        }
        return resolved instanceof ServerPlayer player && !(player instanceof FakePlayer) ? player : null;
    }
}
