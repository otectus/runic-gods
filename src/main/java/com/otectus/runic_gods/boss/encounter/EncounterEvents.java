package com.otectus.runic_gods.boss.encounter;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.boss.GodBossEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

/**
 * Feeds the world's own events back into the encounter profiles: what the boss
 * hit, and where its arrows landed. The rules that hang off these live in the
 * domain profiles; this class only routes.
 */
@Mod.EventBusSubscriber(modid = RunicGodsMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class EncounterEvents {

    private EncounterEvents() {
    }

    @SubscribeEvent
    public static void onLivingHurt(LivingHurtEvent event) {
        if (event.getEntity().level().isClientSide()) return;

        GodBossEntity boss = bossBehind(event.getSource().getEntity());
        if (boss == null || boss == event.getEntity()) return;
        boss.getEncounterController().onBossDealtDamage(event.getEntity(), event.getAmount());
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
