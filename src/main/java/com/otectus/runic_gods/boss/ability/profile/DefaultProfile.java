package com.otectus.runic_gods.boss.ability.profile;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.boss.ability.ActionContext;
import com.otectus.runic_gods.boss.ability.BossAbilityProfile;
import com.otectus.runic_gods.boss.ability.BossAction;


import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;


import java.util.List;

/**
 * Domain-agnostic fallback actions used whenever a god's own profile is missing
 * or Iron's Spellbooks is unavailable. Every god can fall back to these.
 */
public class DefaultProfile implements BossAbilityProfile {

    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "default");
    public static final ResourceLocation BOLT = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "default/bolt");
    public static final ResourceLocation NOVA = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "default/nova");

    /** Hit-scan reach of the bolt when the spell entry declares no range. */
    private static final double BOLT_RANGE = 16.0;
    private static final double BOLT_DAMAGE_FRACTION = 0.8;
    private static final double NOVA_RADIUS = 4.0;
    private static final float NOVA_DAMAGE = 4.0F;

    private final List<BossAction> actions = List.of(
            BossAction.of(BOLT, 15, 0, DefaultProfile::castBolt),
            new BossAction(NOVA, 15, 10, com.otectus.runic_gods.data.GodDefinition.SpellEntry.TRACKING_NONE, false, false, DefaultProfile::castNova)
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
        LivingEntity hit = ProfileSupport.hitScan(ctx, 1.4f);
        if (hit != null) {
            hit.hurt(ctx.boss().damageSources().magic(), ProfileSupport.damage(ctx, BOLT_DAMAGE_FRACTION));
            ProfileSupport.burst(ctx, hit.position(), ProfileSupport.dust(ctx.domain(), 1.4f), 18);
        }
        level.playSound(null, ctx.boss().blockPosition(),
                SoundEvents.EVOKER_CAST_SPELL, SoundSource.HOSTILE, 0.8F, 1.2F);
    }

    /** Short radial burst that shoves and hurts everyone standing near the boss. */
    private static void castNova(ActionContext ctx) {
        ServerLevel level = ctx.level();
        Vec3 center = ctx.boss().position();

        ProfileSupport.ring(ctx, center, NOVA_RADIUS, ProfileSupport.dust(ctx.domain(), 1.8f), 32);

        AABB area = ctx.boss().getBoundingBox().inflate(NOVA_RADIUS);
        for (Player player : level.getEntitiesOfClass(Player.class, area,
                p -> p.isAlive() && !p.isSpectator() && !p.isCreative() && p.position().distanceToSqr(center) <= NOVA_RADIUS * NOVA_RADIUS)) {
            player.hurt(ctx.boss().damageSources().magic(), NOVA_DAMAGE);
            Vec3 push = player.position().subtract(center);
            player.knockback(0.8, -push.x, -push.z);
        }

        level.playSound(null, ctx.boss().blockPosition(),
                SoundEvents.ILLUSIONER_CAST_SPELL, SoundSource.HOSTILE, 1.0F, 0.9F);
    }
}
