package com.otectus.runic_gods.boss.ai;

import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.boss.encounter.GoalKind;
import com.otectus.runic_gods.boss.encounter.CombatTiming;
import com.otectus.runic_gods.boss.archetype.BossArchetypes;
import com.otectus.runic_gods.compat.ModCompatHandler;
import com.otectus.runic_gods.data.GodDefinition;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Custom melee attack goal with Better Combat-style combo chains:
 * - Cycles through weapon-specific attack animations (slash/chop/punch combos)
 * - Damage is timed to the strike keyframe, not animation start
 * - Speed ramps up gradually (like WASD acceleration)
 * - Adds lateral offset to avoid perfect beeline approaches
 * - Brief "sizing up" pause before first swing on entering melee range
 */
public class BossMeleeGoal extends Goal {
    private final GodBossEntity boss;
    private LivingEntity target;
    private int attackCooldown;
    private int decisionPauseTicks;
    private boolean hasEnteredRange;

    // Path recalculation control
    private Vec3 lastPathTarget;
    private int pathRecalcCooldown;
    private Vec3 lastProgressPos;
    private int stuckTicks;
    private static final double REPATH_THRESHOLD_SQ = 4.0; // repath if target moves >2 blocks
    private static final int REPATH_MIN_INTERVAL = 8;

    // Speed ramping
    private int moveTicksElapsed;
    private static final int RAMP_UP_TICKS = 5;
    private static final double BASE_SPEED_MULT = 1.4;

    // Attack parameters
    private static final double ATTACK_REACH_SQ = 4.5; // ~2.1 blocks
    private static final double GENEROUS_REACH_SQ = ATTACK_REACH_SQ * 1.5; // for mid-anim range check

    // Combo animation state
    private int comboAnimTick = -1;       // -1 = not mid-animation
    private int currentStrikeTick = 0;    // tick when damage should land
    private int currentAnimLength = 0;    // total ticks for current animation
    private boolean damageDealt = false;

    public BossMeleeGoal(GodBossEntity boss) {
        this.boss = boss;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    private GodDefinition.BossDefinition bossDef() {
        GodDefinition god = boss.getGodDefinition();
        return god != null ? god.boss() : GodDefinition.BossDefinition.defaultBoss();
    }

    @Override
    public boolean canUse() {
        if (!boss.getEncounterController().permits(GoalKind.MELEE)) return false;
        target = boss.getTarget();
        if (target == null || !target.isAlive()) return false;
        return boss.getCurrentPhase().isInCombat() && shouldPursue(target);
    }

    private boolean shouldPursue(LivingEntity target) {
        GodDefinition god = boss.getGodDefinition();
        boolean melee = god == null || BossArchetypes.MELEE.equals(god.boss().combatArchetype());
        // Casters and archers hand medium range to their spacing goal. They still
        // pursue beyond that window, close behind cover, and defend point blank.
        return melee || boss.distanceToSqr(target) <= 9 || boss.distanceToSqr(target) >= 256
                || Math.abs(target.getY() - boss.getY()) > 2 || !boss.getSensing().hasLineOfSight(target);
    }

    @Override
    public boolean isInterruptable() {
        return comboAnimTick < 0;
    }

    @Override
    public boolean requiresUpdateEveryTick() { return true; }

    @Override
    public void start() {
        moveTicksElapsed = 0;
        hasEnteredRange = false;
        decisionPauseTicks = 0;
        lastPathTarget = null;
        pathRecalcCooldown = 0;
        comboAnimTick = -1;
        lastProgressPos = boss.position();
        stuckTicks = 0;
        navigateToTargetWithOffset(0.7); // Start with momentum
    }

    @Override
    public boolean canContinueToUse() {
        return target != null && target.isAlive() && boss.getCurrentPhase().isInCombat()
                && boss.getEncounterController().permits(GoalKind.MELEE)
                && (comboAnimTick >= 0 || shouldPursue(target));
    }

    @Override
    public void tick() {
        if (comboAnimTick < 0) target = boss.getTarget();
        if (target == null) return;

        boss.getLookControl().setLookAt(target, 30.0F, 30.0F);
        double distSq = boss.distanceToSqr(target);

        if (pathRecalcCooldown > 0) pathRecalcCooldown--;
        if (attackCooldown > 0) attackCooldown--;
        moveTicksElapsed++;
        if (boss.position().distanceToSqr(lastProgressPos) > 0.25) {
            stuckTicks = 0;
            lastProgressPos = boss.position();
        } else {
            stuckTicks++;
        }

        // Speed ramp: 0.7 → BASE_SPEED_MULT over RAMP_UP_TICKS
        double speedFraction = Math.min(1.0, (double) moveTicksElapsed / RAMP_UP_TICKS);
        double currentSpeedMult = 0.7 + (BASE_SPEED_MULT - 0.7) * speedFraction;

        // If mid-animation, keep ticking the combo regardless of range
        if (comboAnimTick >= 0) {
            tickComboAnimation(distSq);
            return;
        }

        if (distSq > ATTACK_REACH_SQ || !boss.getSensing().hasLineOfSight(target)) {
            hasEnteredRange = false;

            boolean shouldRepath = CombatTiming.shouldRepath(pathRecalcCooldown,
                    boss.getNavigation().isDone(), lastPathTarget == null
                        || target.position().distanceToSqr(lastPathTarget) > REPATH_THRESHOLD_SQ,
                    stuckTicks >= 40);

            if (shouldRepath) {
                navigateToTargetWithOffset(currentSpeedMult);
            }
        } else {
            // In melee range
            if (!hasEnteredRange) {
                hasEnteredRange = true;
                // Brief sizing-up pause before first swing
                decisionPauseTicks = 2 + ThreadLocalRandom.current().nextInt(4); // 2-5 ticks
                boss.getNavigation().stop();
                moveTicksElapsed = 0;
            }

            if (decisionPauseTicks > 0) {
                decisionPauseTicks--;
                return;
            }

            if (attackCooldown <= 0 && boss.getEncounterController().tryBeginGoalAction(GoalKind.MELEE)) {
                startComboAttack();
            }
        }
    }

    private void startComboAttack() {
        CombatStyle style = boss.getCombatStyle();
        int step = boss.advanceCombo();

        double speedMul = bossDef().meleeAnimSpeedMultiplier();
        currentStrikeTick = style.getScaledStrikeTick(step, speedMul);
        currentAnimLength = style.getScaledTotalTicks(step, speedMul);

        // Better Combat pacing adjustment: slightly extend recovery
        if (ModCompatHandler.BETTER_COMBAT_LOADED) {
            currentAnimLength += 2;
        }

        comboAnimTick = 0;
        damageDealt = false;
    }

    private void tickComboAnimation(double distSq) {
        comboAnimTick++;

        // Deal damage at the strike keyframe, if still in generous reach
        if (comboAnimTick == currentStrikeTick && !damageDealt) {
            if (distSq <= ATTACK_REACH_SQ && target != null && target.isAlive()
                    && boss.getSensing().hasLineOfSight(target)) {
                boss.doHurtTarget(target);
            }
            damageDealt = true;
        }

        // Animation complete — clear display and set inter-attack cooldown
        if (comboAnimTick >= currentAnimLength) {
            comboAnimTick = -1;
            // Clear animation display but preserve combo step counter for chaining.
            // The entity's comboResetTimer (in customServerAiStep) handles full reset on timeout.
            boss.clearComboAnimation();

            int minInterval = bossDef().meleeAttackIntervalMin();
            int maxInterval = bossDef().meleeAttackIntervalMax();
            attackCooldown = minInterval
                    + ThreadLocalRandom.current().nextInt(Math.max(1, maxInterval - minInterval));
            // The final phase's single pressure axis: everything paces faster
            attackCooldown = boss.getEncounterController().scaleTicks(attackCooldown);
            // Better Combat pacing: tighter gaps between combo strikes
            if (ModCompatHandler.BETTER_COMBAT_LOADED) {
                attackCooldown = (int) (attackCooldown * 0.85);
            }
            boss.getEncounterController().finishGoalAction(GoalKind.MELEE, attackCooldown);
            attackCooldown = 0; // The controller now owns this recovery duration.
        }
    }

    private void navigateToTargetWithOffset(double speed) {
        if (target == null) return;
        // Add slight random lateral offset to avoid perfect beeline
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        double offsetX = (rng.nextDouble() - 0.5) * 2.0;
        double offsetZ = (rng.nextDouble() - 0.5) * 2.0;
        Vec3 targetPos = target.position().add(offsetX, 0, offsetZ);
        lastPathTarget = target.position();
        // Failed paths must also obey the budget; stationary/inaccessible targets
        // used to bypass the cooldown through navigation.isDone() every tick.
        if (stuckTicks >= 40) {
            Vec3 approach = target.position().subtract(boss.position());
            targetPos = boss.position().add(-Math.signum(approach.z) * 2, 0, Math.signum(approach.x) * 2);
            stuckTicks = 0;
        }
        boolean moved = boss.level().hasChunkAt(net.minecraft.core.BlockPos.containing(targetPos))
                && boss.getEncounterController().targeting().inside(targetPos)
                && boss.getNavigation().moveTo(targetPos.x, targetPos.y, targetPos.z, speed);
        boss.getEncounterController().metrics().path(moved);
        pathRecalcCooldown = moved ? CombatTiming.MIN_REPATH : CombatTiming.FAILED_REPATH;
    }

    @Override
    public void stop() {
        boss.getEncounterController().finishGoalAction(GoalKind.MELEE, CombatTiming.MIN_RECOVERY);
        target = null;
        comboAnimTick = -1;
        boss.clearComboAnimation(); // Preserve the chain cursor through its own recovery window.
        boss.getNavigation().stop();
    }
}
