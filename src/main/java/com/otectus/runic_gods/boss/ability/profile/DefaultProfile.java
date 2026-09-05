package com.otectus.runic_gods.boss.ability.profile;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.boss.ability.ActionContext;
import com.otectus.runic_gods.boss.ability.BossAbilityProfile;
import com.otectus.runic_gods.boss.ability.BossAction;
import com.otectus.runic_gods.util.DomainColors;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.List;

/**
 * Domain-agnostic fallback actions used whenever a god's own profile is missing
 * or Iron's Spellbooks is unavailable. Every god can fall back to these.
 */
public class DefaultProfile implements BossAbilityProfile {

    public static final ResourceLocation ID = new ResourceLocation(RunicGodsMod.MODID, "default");
    public static final ResourceLocation BOLT = new ResourceLocation(RunicGodsMod.MODID, "default/bolt");
    public static final ResourceLocation NOVA = new ResourceLocation(RunicGodsMod.MODID, "default/nova");

    /** Hit-scan reach of the bolt when the spell entry declares no range. */
    private static final double BOLT_RANGE = 16.0;
    private static final double BOLT_DAMAGE_FRACTION = 0.8;
    private static final double NOVA_RADIUS = 4.0;
    private static final float NOVA_DAMAGE = 4.0F;

    private final List<BossAction> actions = List.of(
            BossAction.of(BOLT, 15, 0, DefaultProfile::castBolt),
            BossAction.of(NOVA, 15, 0, DefaultProfile::castNova)
    );

    @Override
    public ResourceLocation id() {
        return ID;
    }

    @Override
    public List<BossAction> actions() {
        return actions;
    }

    /** Straight-line hit-scan that damages the first living entity along the ray. */
    private static void castBolt(ActionContext ctx) {
        ServerLevel level = ctx.level();
        Vec3 from = ctx.boss().getEyePosition();
        Vec3 aim = ctx.lockedPos().add(0.0, 1.0, 0.0);
        Vec3 direction = aim.subtract(from);
        if (direction.lengthSqr() < 1.0E-4) return;
        direction = direction.normalize();

        Vector3f color = DomainColors.getDomainColor(ctx.domain());
        DustParticleOptions dust = new DustParticleOptions(color, 1.4f);

        float damage = (float) (ctx.boss().getAttributeValue(Attributes.ATTACK_DAMAGE) * BOLT_DAMAGE_FRACTION);
        LivingEntity hit = null;

        for (double travelled = 0.5; travelled <= BOLT_RANGE && hit == null; travelled += 0.5) {
            Vec3 point = from.add(direction.scale(travelled));
            level.sendParticles(dust, point.x, point.y, point.z, 1, 0.02, 0.02, 0.02, 0.0);

            AABB probe = new AABB(point, point).inflate(0.9);
            for (LivingEntity candidate : level.getEntitiesOfClass(LivingEntity.class, probe,
                    e -> e != ctx.boss() && e.isAlive() && e.isAttackable())) {
                hit = candidate;
                break;
            }
        }

        if (hit != null) {
            hit.hurt(ctx.boss().damageSources().magic(), damage);
            level.sendParticles(dust, hit.getX(), hit.getY() + 1.0, hit.getZ(),
                    18, 0.4, 0.5, 0.4, 0.05);
            level.sendParticles(DomainColors.getDomainParticle(ctx.domain()),
                    hit.getX(), hit.getY() + 1.0, hit.getZ(), 10, 0.3, 0.4, 0.3, 0.02);
        }

        level.playSound(null, ctx.boss().blockPosition(),
                SoundEvents.EVOKER_CAST_SPELL, SoundSource.HOSTILE, 0.8F, 1.2F);
    }

    /** Short radial burst that shoves and hurts everyone standing near the boss. */
    private static void castNova(ActionContext ctx) {
        ServerLevel level = ctx.level();
        Vec3 center = ctx.boss().position();

        Vector3f color = DomainColors.getDomainColor(ctx.domain());
        DustParticleOptions dust = new DustParticleOptions(color, 1.8f);

        for (int i = 0; i < 48; i++) {
            double angle = (i / 48.0) * Math.PI * 2;
            level.sendParticles(dust,
                    center.x + Math.cos(angle) * NOVA_RADIUS, center.y + 0.6,
                    center.z + Math.sin(angle) * NOVA_RADIUS,
                    1, 0.05, 0.05, 0.05, 0.0);
        }

        AABB area = ctx.boss().getBoundingBox().inflate(NOVA_RADIUS);
        for (Player player : level.getEntitiesOfClass(Player.class, area,
                p -> p.isAlive() && !p.isSpectator())) {
            player.hurt(ctx.boss().damageSources().magic(), NOVA_DAMAGE);
            Vec3 push = player.position().subtract(center);
            player.knockback(0.8, -push.x, -push.z);
        }

        level.playSound(null, ctx.boss().blockPosition(),
                SoundEvents.ILLUSIONER_CAST_SPELL, SoundSource.HOSTILE, 1.0F, 0.9F);
    }
}
