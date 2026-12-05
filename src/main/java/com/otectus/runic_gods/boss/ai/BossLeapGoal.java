package com.otectus.runic_gods.boss.ai;

import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.boss.encounter.GoalKind;

import com.otectus.runic_gods.boss.encounter.EncounterState;
import com.otectus.runic_gods.vfx.EncounterVfx;
import com.otectus.runic_gods.vfx.VfxEvent;
import com.otectus.runic_gods.vfx.VfxShape;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.network.BossVisualEffectPacket;
import com.otectus.runic_gods.network.ModNetwork;



import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.List;


/**
 * Boss dramatically leaps toward the target player, dealing AoE damage on landing.
 * Cooldown-based: won't leap again for a while after use.
 * More frequent when enraged.
 */
public class BossLeapGoal extends Goal {
    private final GodBossEntity boss;
    private LivingEntity target;
    private int nextLeapTick;
    private int anticipation;
    private Vec3 destination = Vec3.ZERO;
    private boolean inAir = false;
    private int airTicks = 0;

    private static final double MIN_RANGE_SQ = 16.0; // 4 blocks — don't leap if too close
    private static final double MAX_RANGE_SQ = 225.0; // 15 blocks
    private static final double LEAP_STRENGTH = 1.2;
    private static final double LEAP_HEIGHT = 0.65;

    public BossLeapGoal(GodBossEntity boss) {
        this.boss = boss;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.JUMP));
    }

    private GodDefinition.BossDefinition bossDef() {
        GodDefinition god = boss.getGodDefinition();
        return god != null ? god.boss() : GodDefinition.BossDefinition.defaultBoss();
    }

    @Override
    public boolean canUse() {
        if (boss.tickCount < nextLeapTick || !boss.onGround()
                || boss.getEncounterController().state() != EncounterState.ATTACK_SELECT) return false;
        if (!boss.getEncounterController().permits(GoalKind.LEAP)) return false;

        target = boss.getTarget();
        if (target == null || !target.isAlive() || !boss.getSensing().hasLineOfSight(target)
                || Math.abs(target.getY() - boss.getY()) > 4) return false;

        double distSq = boss.distanceToSqr(target);
        if (distSq < MIN_RANGE_SQ || distSq > MAX_RANGE_SQ) return false;

        // 50% chance each eligible tick to add variability
        return boss.getRandom().nextFloat() < 0.12f;
    }

    @Override
    public void start() {
        if (target == null || !boss.getEncounterController().tryBeginGoalAction(GoalKind.LEAP)) return;
        destination = target.position();
        anticipation = 12;
        airTicks = 0;
        inAir = false;
        boss.getNavigation().stop();
        // The leap pose is the telegraph: it holds through the windup, before the jump.
        boss.setLeaping(true);
        EncounterVfx.send(boss, VfxEvent.TELEGRAPH, VfxShape.LINE, "leap",
                boss.position(), destination, bossDef().leapLandingRadius(), anticipation, false);
        nextLeapTick = boss.tickCount + (boss.getCurrentPhase().isEnraged()
                ? bossDef().leapEnragedCooldown() : bossDef().leapBaseCooldown());
    }

    private void launch() {
        Vec3 direction = destination.subtract(boss.position()).multiply(1, 0, 1).normalize();
        double dist = boss.position().distanceTo(destination);
        double horizStrength = Math.min(LEAP_STRENGTH, dist * 0.1);

        boss.setDeltaMovement(
                direction.x * horizStrength,
                LEAP_HEIGHT,
                direction.z * horizStrength
        );
        boss.hasImpulse = true;
        boss.setLeaping(true);
        inAir = true;
        airTicks = 0;

        // Launch sound
        boss.level().playSound(null, boss.blockPosition(),
                SoundEvents.RAVAGER_STEP, SoundSource.HOSTILE, 1.2F, 0.7F);
    }

    @Override
    public boolean canContinueToUse() {
        return (anticipation > 0 || inAir) && airTicks < 40 && boss.isAlive()
                && boss.getEncounterController().permits(GoalKind.LEAP);
    }

    @Override
    public void tick() {
        if (anticipation > 0) {
            boss.getLookControl().setLookAt(destination.x, destination.y + 1, destination.z, 30, 30);
            if (--anticipation == 0) launch();
            return;
        }
        airTicks++;

        // Keep looking at target while leaping
        if (target != null && target.isAlive()) {
            boss.getLookControl().setLookAt(target, 360.0F, 90.0F);
        }

        // Check if landed (on ground after being in air)
        if (airTicks > 3 && boss.onGround()) {
            onLand();
            inAir = false;
        }
    }

    private void onLand() {
        GodDefinition.BossDefinition def = bossDef();
        double landingRadius = def.leapLandingRadius();

        // AoE damage and knockback on landing
        AABB aoe = boss.getBoundingBox().inflate(landingRadius, 1.0, landingRadius);
        List<LivingEntity> nearby = boss.level().getEntitiesOfClass(
                LivingEntity.class, aoe,
                e -> e != boss && e.isAlive() && e.isAttackable()
                        && e.distanceToSqr(boss) <= landingRadius * landingRadius
                        && boss.getSensing().hasLineOfSight(e)
                        && !e.getTags().contains(com.otectus.runic_gods.boss.ability.SummonExpiryHandler.SUMMON_TAG_PREFIX + boss.getUUID())
        );

        float damage = (float) def.leapLandingDamage();

        for (LivingEntity entity : nearby) {
            entity.hurt(boss.damageSources().mobAttack(boss), damage);

            // Knockback away from boss
            Vec3 knockback = entity.position().subtract(boss.position()).normalize().scale(1.2);
            entity.setDeltaMovement(entity.getDeltaMovement().add(knockback.x, 0.4, knockback.z));
            entity.hurtMarked = true;
        }

        // Landing sound
        boss.level().playSound(null, boss.blockPosition(),
                SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 1.0F, 0.6F);

        // Visual: ground slam particles with domain-colored dust
        if (boss.level() instanceof ServerLevel serverLevel) {
            EncounterVfx.send(boss, VfxEvent.IMPACT, VfxShape.RING, "leap_landing",
                    boss.position(), boss.position(), landingRadius, 16, false);
            // Camera shake for nearby players
            BossVisualEffectPacket packet = new BossVisualEffectPacket(
                    BossVisualEffectPacket.EffectType.CAMERA_SHAKE_HEAVY,
                    boss.getX(), boss.getY(), boss.getZ());
            for (ServerPlayer sp : serverLevel.players()) {
                if (sp.distanceToSqr(boss) < 2500) {
                    ModNetwork.sendToPlayer(sp, packet);
                }
            }
        }

        boss.getEncounterController().finishGoalAction(GoalKind.LEAP, 18);
    }

    @Override
    public void stop() {
        boss.getEncounterController().finishGoalAction(GoalKind.LEAP, 18);
        anticipation = 0;
        inAir = false;
        airTicks = 0;
        target = null;
        boss.setLeaping(false);
        // Trigger tactical reposition after landing
        if (boss.getRepositionGoal() != null) {
            boss.getRepositionGoal().triggerReposition();
        }
    }

    @Override
    public boolean requiresUpdateEveryTick() { return true; }

    @Override
    public boolean isInterruptable() { return false; }
}
