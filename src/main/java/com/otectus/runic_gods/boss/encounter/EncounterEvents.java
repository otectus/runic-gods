package com.otectus.runic_gods.boss.encounter;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.boss.GodBossEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

/**
 * Feeds the world's own events back into the encounter profiles: what the boss
 * hit, and where its arrows landed. The rules that hang off these live in the
 * domain profiles; this class only routes.
 */
@EventBusSubscriber(modid = RunicGodsMod.MODID, bus = EventBusSubscriber.Bus.GAME)
public final class EncounterEvents {

    private EncounterEvents() {
    }

    @SubscribeEvent
    public static void onLivingHurt(LivingDamageEvent.Pre event) {
        if (event.getEntity().level().isClientSide()) return;

        GodBossEntity boss = bossBehind(event.getSource().getEntity());
        if (boss == null || boss == event.getEntity()) return;
        boss.getEncounterController().onBossDealtDamage(event.getEntity(), event.getNewDamage());
    }

    @SubscribeEvent
    public static void onProjectileImpact(ProjectileImpactEvent event) {
        Projectile projectile = event.getProjectile();
        if (projectile.level().isClientSide()) return;

        GodBossEntity boss = bossBehind(projectile.getOwner());
        if (boss == null) return;
        boss.getEncounterController().onProjectileImpact(projectile, event.getRayTraceResult());
    }

    /** The boss behind a damage source or a projectile: the entity itself, or its shooter. */
    @Nullable
    private static GodBossEntity bossBehind(@Nullable Entity source) {
        if (source instanceof GodBossEntity boss) return boss;
        if (source instanceof Projectile projectile && projectile.getOwner() instanceof GodBossEntity owner) {
            return owner;
        }
        return null;
    }
}
