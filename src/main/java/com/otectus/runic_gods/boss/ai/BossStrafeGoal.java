package com.otectus.runic_gods.boss.ai;

import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.boss.encounter.GoalKind;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;


import java.util.EnumSet;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Makes the boss circle-strafe around the player between melee attacks.
 * Enhanced with sprint bursts, damage-reactive dodging, and speed variation
 * for a more dynamic, player-like combat feel.
 */
public class BossStrafeGoal extends Goal {
    private final GodBossEntity boss;
    private LivingEntity target;
    private int strafeDirection; // 1 = clockwise, -1 = counter-clockwise
    private int directionChangeTimer;
    private boolean strafingBackwards;

    private static final double STRAFE_SPEED = 1.0;
    private static final double DEFAULT_PREFERRED_DISTANCE = 5.0;
    private static final double DEFAULT_TOO_CLOSE_DISTANCE = 2.0;
    private static final double DEFAULT_TOO_FAR_DISTANCE = 10.0;

    private double preferredDistanceSq;
    private final double tooCloseSq;
    private final double tooFarSq;

    // Sprint burst
    private int sprintBurstCooldown = 0;
    private boolean sprinting = false;
    private int sprintBurstTimer = 0;
    private static final int SPRINT_BURST_COOLDOWN = 50; // 2.5 seconds
    private static final int SPRINT_BURST_DURATION = 20;

    // Reactive dodge
    private boolean dodgeRequested = false;
    private int navigationCooldown;

    public BossStrafeGoal(GodBossEntity boss) {
        this(boss, DEFAULT_PREFERRED_DISTANCE, DEFAULT_TOO_CLOSE_DISTANCE, DEFAULT_TOO_FAR_DISTANCE);
    }

    /**
     * @param preferredDistance the range the boss tries to hold, in blocks
     * @param tooCloseDistance  below this the boss backs off
     * @param tooFarDistance    beyond this the goal stops applying
     */
    public BossStrafeGoal(GodBossEntity boss, double preferredDistance,
                          double tooCloseDistance, double tooFarDistance) {
        this.boss = boss;
        this.preferredDistanceSq = preferredDistance * preferredDistance;
        this.tooCloseSq = tooCloseDistance * tooCloseDistance;
        this.tooFarSq = tooFarDistance * tooFarDistance;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE));
    }

    /** Retunes the range the boss holds, used when the final phase changes its spacing. */
    public void setPreferredDistance(double preferredDistance) {
        this.preferredDistanceSq = preferredDistance * preferredDistance;
    }

    /** Called from GodBossEntity.hurt() when hit by a player. */
    public void requestDodge() {
        dodgeRequested = true;
    }

    @Override
    public boolean canUse() {
        if (!boss.getEncounterController().permits(GoalKind.STRAFE)) return false;
        target = boss.getTarget();
        if (target == null || !target.isAlive()) return false;

        double distSq = boss.distanceToSqr(target);
        return distSq < tooFarSq && boss.getCurrentPhase().isInCombat();
    }

    @Override
    public void start() {
        strafeDirection = boss.getRandom().nextBoolean() ? 1 : -1;
        directionChangeTimer = 30 + boss.getRandom().nextInt(20);
        strafingBackwards = false;
    }

    @Override
    public boolean canContinueToUse() {
        return target != null && target.isAlive() && boss.getCurrentPhase().isInCombat()
                && boss.distanceToSqr(target) < tooFarSq
                && boss.getEncounterController().permits(GoalKind.STRAFE);
    }

    @Override
    public void tick() {
        if (target == null) return;
        target = boss.getTarget();
        if (target == null) return;
        if (navigationCooldown > 0) navigationCooldown--;

        // --- Sprint burst cooldown ---
        if (sprintBurstCooldown > 0) sprintBurstCooldown--;

        // --- Reactive dodge on being hit ---
        if (dodgeRequested && boss.onGround() && sprintBurstCooldown <= 0) {
            dodgeRequested = false;
            strafeDirection = -strafeDirection;
            sprintBurstCooldown = SPRINT_BURST_COOLDOWN;
        }

        // --- Sprint burst: occasionally rush the target ---
        if (sprinting) {
            sprintBurstTimer--;
            if (sprintBurstTimer <= 0) {
                sprinting = false;
            } else {
                if (navigationCooldown <= 0) {
                    boss.getNavigation().moveTo(target, 1.15);
                    navigationCooldown = 15;
                }
                boss.getLookControl().setLookAt(target, 30.0F, 30.0F);
                return;
            }
        }
        if (sprintBurstCooldown <= 0 && preferredDistanceSq <= 25
                && boss.getRandom().nextFloat() < 0.03f) {
            sprinting = true;
            sprintBurstTimer = SPRINT_BURST_DURATION;
            sprintBurstCooldown = SPRINT_BURST_COOLDOWN;
            return;
        }

        // --- Normal strafe behavior ---
        double distSq = boss.distanceToSqr(target);
        if (!boss.getSensing().hasLineOfSight(target) || Math.abs(target.getY() - boss.getY()) > 2) {
            if (navigationCooldown <= 0) {
                boss.getNavigation().moveTo(target, 1.1);
                navigationCooldown = 20;
            }
            return;
        }
        boss.getNavigation().stop();

        if (distSq > preferredDistanceSq) {
            strafingBackwards = false;
        } else if (distSq < tooCloseSq) {
            strafingBackwards = true;
        }

        directionChangeTimer--;
        if (directionChangeTimer <= 0) {
            strafeDirection = -strafeDirection;
            directionChangeTimer = 15 + ThreadLocalRandom.current().nextInt(30);

            // Occasional feint pause
            if (ThreadLocalRandom.current().nextFloat() < 0.2f) {
                directionChangeTimer = 10;
                return;
            }
        }

        boss.getLookControl().setLookAt(target, 30.0F, 30.0F);

        // Speed variation per tick (not constant)
        float currentStrafeSpeed = 0.5f;
        float forward = distSq < preferredDistanceSq * 0.6 ? -0.4f
                : distSq > preferredDistanceSq * 1.2 ? 0.5f : 0;
        float strafe = strafeDirection * currentStrafeSpeed;

        boss.getMoveControl().strafe(forward, strafe);
    }

    @Override
    public void stop() {
        target = null;
        sprinting = false;
        dodgeRequested = false;
        boss.getMoveControl().strafe(0, 0);
        boss.getNavigation().stop();
    }

    @Override
    public boolean requiresUpdateEveryTick() { return true; }
}
