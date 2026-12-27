package com.otectus.runic_gods.boss.ability.profile;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.boss.ability.ActionContext;
import com.otectus.runic_gods.boss.ability.BossAbilityProfile;
import com.otectus.runic_gods.boss.ability.BossAction;
import com.otectus.runic_gods.boss.encounter.EncounterContext;
import com.otectus.runic_gods.boss.encounter.EncounterMemory;
import com.otectus.runic_gods.boss.encounter.EncounterState;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.particle.DivineGlyphs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Khelr's domain: no tricks, just a warband's answer - hit harder, or hit
 * everyone at once.
 */
public class WarProfile implements BossAbilityProfile {

    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "war");
    public static final ResourceLocation STRENGTH_BURST =
            ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "war/strength_burst");
    public static final ResourceLocation SHOCKWAVE = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "war/shockwave");
    public static final ResourceLocation FINISHER = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "war/finisher");
    public static final ResourceLocation SHOUT = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "war/shout");

    private static final int STRENGTH_TICKS = 200;
    private static final int SPEED_TICKS = 100;
    private static final double SHOCKWAVE_RADIUS = 5.0;
    private static final double SHOCKWAVE_DAMAGE_FRACTION = 1.0;

    /** Reach of the finisher's cone, in blocks. */
    private static final double FINISHER_RANGE = 3.0;
    /** How wide the cone opens: the dot product a victim's bearing has to clear. */
    private static final double FINISHER_CONE_DOT = 0.5;
    /** Reach of the war shout. */
    private static final double SHOUT_RADIUS = 5.0;
    /** How long the shout's own strength lasts. */
    private static final int SHOUT_STRENGTH_TICKS = 200;

    private final List<BossAction> actions = List.of(
            new BossAction(STRENGTH_BURST, 10, 5, GodDefinition.SpellEntry.TRACKING_NONE,
                    false, false, WarProfile::castStrengthBurst),
            new BossAction(SHOCKWAVE, 18, 0, GodDefinition.SpellEntry.TRACKING_NONE,
                    false, false, WarProfile::castShockwave)
    );

    /**
     * The war shout. Rule-driven rather than part of the fallback table, so a
     * spell fallback never rolls it by accident.
     */
    private final BossAction shout = new BossAction(SHOUT, 20, 0,
            GodDefinition.SpellEntry.TRACKING_NONE, false, false,
            WarProfile::castShout, "khelr_war_shout");

    @Override
    public ResourceLocation id() {
        return ID;
    }

    @Override
    public List<BossAction> actions() {
        return actions;
    }

    // --- Encounter rules ---

    /** Khelr counts its own hits; every third one earns the finisher. */
    @Override
    public void onBossDealtDamage(EncounterContext ctx, LivingEntity target, float amount) {
        ctx.boss().getEncounterController().memory().addInt(EncounterMemory.HIT_COUNTER, 1);
    }

    /** The recovery window after a finisher is the fight's opening, so it hurts. */
    @Override
    public float modifyIncomingDamage(EncounterContext ctx, DamageSource source, float amount) {
        if (ctx.state() != EncounterState.RECOVERY) return amount;
        EncounterMemory memory = ctx.boss().getEncounterController().memory();
        long until = memory.getLong("war_finisher_vuln_until");
        if (until > 0L && ctx.boss().level().getGameTime() > until) return amount;
        return (float) (amount * ProfileSupport.encounterDouble(ctx, "recovery_vulnerability", 1.5));
    }

    @Override
    @Nullable
    public BossAction selectAction(EncounterContext ctx) {
        ServerLevel level = ctx.level();
        if (level == null || ctx.target() == null) return null;
        EncounterMemory memory = ctx.boss().getEncounterController().memory();

        if (memory.getInt(EncounterMemory.HIT_COUNTER) >= hitsPerFinisher(ctx)
                && ctx.boss().distanceToSqr(ctx.target()) <= 5.5 * 5.5) {
            return new BossAction(FINISHER, 10, finisherRecoveryTicks(ctx),
                    GodDefinition.SpellEntry.TRACKING_TARGET, false, false,
                    WarProfile::castFinisher, "khelr_finisher");
        }
        if (memory.getInt(EncounterMemory.PENDING_ACTION) == 1) {
            memory.putInt(EncounterMemory.PENDING_ACTION, 0);
            // The stomp ring is the tell: everyone gets one beat to back out of it
            ProfileSupport.ring(ctx, ctx.boss().position(), SHOUT_RADIUS,
                    ProfileSupport.dust(domain(ctx), 1.8f), 40);
            DivineGlyphs.spawn(level, ctx.boss().position(), godId(ctx.boss()), 8, 1.0);
            return shout;
        }
        return null;
    }

    @Override
    public void tickArena(EncounterContext ctx) {
        ServerLevel level = ctx.level();
        if (level == null) return;

        EncounterMemory memory = ctx.boss().getEncounterController().memory();
        long now = level.getGameTime();
        int interval = ProfileSupport.encounterInt(ctx, "shout_interval_ticks", 300);
        long last = memory.getLong(EncounterMemory.LAST_SHOUT_TICK);
        if (last == 0L) {
            memory.putLong(EncounterMemory.LAST_SHOUT_TICK, now);
            return;
        }
        if (now - last >= interval) {
            memory.putLong(EncounterMemory.LAST_SHOUT_TICK, now);
            memory.putInt(EncounterMemory.PENDING_ACTION, 1);
        }
    }

    /** Hits Khelr needs before the finisher opens, tightened in the final phase. */
    private static int hitsPerFinisher(EncounterContext ctx) {
        return ctx.phaseIndex() == 1
                ? ProfileSupport.encounterInt(ctx, "phase2_finisher_after_hits", 4)
                : ProfileSupport.encounterInt(ctx, "finisher_after_hits", 3);
    }

    /** How long the finisher leaves Khelr open, lengthened in the final phase. */
    private static int finisherRecoveryTicks(EncounterContext ctx) {
        return ctx.phaseIndex() == 1
                ? ProfileSupport.encounterInt(ctx, "phase2_finisher_recovery_ticks", 36)
                : ProfileSupport.encounterInt(ctx, "finisher_recovery_ticks", 24);
    }

    /** The payoff swing: everything in the cone in front of Khelr, then a reset. */
    private static void castFinisher(ActionContext ctx) {
        ServerLevel level = ctx.level();
        GodDefinition.BossDefinition def = ctx.god() != null
                ? ctx.god().boss() : GodDefinition.BossDefinition.defaultBoss();

        float damage = ProfileSupport.damage(ctx, def.getEncounterDouble("finisher_damage_mult", 1.5));
        Vec3 facing = ctx.boss().getLookAngle();
        Vec3 flat = new Vec3(facing.x, 0.0, facing.z);
        if (flat.lengthSqr() > 1.0E-4) {
            flat = flat.normalize();
        }

        for (LivingEntity victim : ProfileSupport.livingAround(ctx, ctx.boss().position(), FINISHER_RANGE)) {
            Vec3 bearing = victim.position().subtract(ctx.boss().position());
            Vec3 flatBearing = new Vec3(bearing.x, 0.0, bearing.z);
            if (flatBearing.lengthSqr() < 1.0E-4
                    || flatBearing.normalize().dot(flat) >= FINISHER_CONE_DOT) {
                victim.hurt(ctx.boss().damageSources().mobAttack(ctx.boss()), damage);
                ProfileSupport.burst(ctx, victim.position(),
                        ProfileSupport.dust(ctx.domain(), 1.6f), 14);
            }
        }

        EncounterMemory memory = ctx.boss().getEncounterController().memory();
        memory.putInt(EncounterMemory.HIT_COUNTER, 0);
        int recovery = ctx.boss().getEncounterController().phaseIndex() == 1
                ? def.getEncounterInt("phase2_finisher_recovery_ticks", 36)
                : def.getEncounterInt("finisher_recovery_ticks", 24);
        memory.putLong("war_finisher_vuln_until", level.getGameTime() + Math.max(20, recovery + 10));
        level.playSound(null, ctx.boss().blockPosition(),
                SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.HOSTILE, 1.0F, 0.7F);
    }

    /** The war shout: clears the space around Khelr and works it up at the same time. */
    private static void castShout(ActionContext ctx) {
        ServerLevel level = ctx.level();
        Vec3 center = ctx.boss().position();
        double knockback = ctx.god() != null
                ? ctx.god().boss().getEncounterDouble("shout_knockback", 1.6) : 1.6;

        for (LivingEntity victim : ProfileSupport.livingAround(ctx, center, SHOUT_RADIUS)) {
            Vec3 push = victim.position().subtract(center);
            victim.knockback(knockback, -push.x, -push.z);
        }
        ctx.boss().addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, SHOUT_STRENGTH_TICKS, 0));

        ProfileSupport.ring(ctx, center, SHOUT_RADIUS, ProfileSupport.dust(ctx.domain(), 2.0f), 48);
        level.playSound(null, ctx.boss().blockPosition(),
                SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1.0F, 0.8F);
    }

    /** This boss's domain, for the telegraph dust. */
    private static String domain(EncounterContext ctx) {
        return ctx.boss().getGodDefinition() != null
                ? ctx.boss().getGodDefinition().divineDomain() : "";
    }

    /** This boss's god id, or null when it is unbound. */
    @Nullable
    private static ResourceLocation godId(GodBossEntity boss) {
        String id = boss.getGodId();
        return id.isEmpty() ? null : ResourceLocation.parse(id);
    }

    /** Self-buff: the boss works itself up before wading back in. */
    private static void castStrengthBurst(ActionContext ctx) {
        ServerLevel level = ctx.level();
        ctx.boss().addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, STRENGTH_TICKS, 0));
        ctx.boss().addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, SPEED_TICKS, 0));

        ProfileSupport.burst(ctx, ctx.boss().position(), ProfileSupport.dust(ctx.domain(), 1.8f), 24);
        level.playSound(null, ctx.boss().blockPosition(),
                SoundEvents.PLAYER_LEVELUP, SoundSource.HOSTILE, 0.8F, 0.6F);
    }

    /** A ground slam centred on the boss that clears the space around it. */
    private static void castShockwave(ActionContext ctx) {
        ServerLevel level = ctx.level();
        Vec3 center = ctx.boss().position();

        float damage = ProfileSupport.damage(ctx, SHOCKWAVE_DAMAGE_FRACTION);
        for (LivingEntity victim : ProfileSupport.livingAround(ctx, center, SHOCKWAVE_RADIUS)) {
            victim.hurt(ctx.boss().damageSources().mobAttack(ctx.boss()), damage);
            Vec3 push = victim.position().subtract(center);
            victim.knockback(1.4, -push.x, -push.z);
        }

        ProfileSupport.ring(ctx, center, SHOCKWAVE_RADIUS, ProfileSupport.dust(ctx.domain(), 1.8f), 48);
        level.playSound(null, ctx.boss().blockPosition(),
                SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 0.6F, 1.2F);
    }
}
