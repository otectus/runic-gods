package com.otectus.runic_gods.boss.ai;

import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.boss.encounter.CombatTiming;
import com.otectus.runic_gods.boss.encounter.EncounterState;
import com.otectus.runic_gods.boss.encounter.GoalKind;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.vfx.EncounterVfx;
import com.otectus.runic_gods.vfx.VfxEvent;
import com.otectus.runic_gods.vfx.VfxShape;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/** Shared authoritative draw/contact/recovery contract for both ranged weapon archetypes. */
abstract class BossProjectileAttackGoal extends Goal {
    private final GodBossEntity boss;
    private final boolean crossbow;
    private LivingEntity target;
    private Vec3 aim = Vec3.ZERO;
    private int nextShotTick;
    private int drawTicks;
    private int drawDuration;
    private boolean drawing;

    BossProjectileAttackGoal(GodBossEntity boss, boolean crossbow) {
        this.boss = boss;
        this.crossbow = crossbow;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    private GodDefinition.BossDefinition definition() {
        var god = boss.getGodDefinition();
        return god == null ? GodDefinition.BossDefinition.defaultBoss() : god.boss();
    }

    @Override
    public boolean canUse() {
        if (boss.tickCount < nextShotTick || boss.getEncounterController().state() != EncounterState.ATTACK_SELECT
                || !boss.getEncounterController().permits(GoalKind.RANGED)) return false;
        target = boss.getTarget();
        if (target == null || !target.isAlive() || !boss.getSensing().hasLineOfSight(target)) return false;
        double distance = boss.distanceToSqr(target);
        return distance >= 9 && distance <= (crossbow ? 324 : 400);
    }

    @Override
    public void start() {
        drawing = boss.getEncounterController().tryBeginGoalAction(GoalKind.RANGED);
        if (!drawing) return;
        drawTicks = 0;
        drawDuration = CombatTiming.telegraph(boss.getEncounterController().scaleTicks(crossbow ? 20 : 15));
        aim = target.getEyePosition().add(0, -0.3, 0);
        boss.getNavigation().stop();
        boss.setAggressive(true);
        boss.startUsingItem(InteractionHand.MAIN_HAND);
        EncounterVfx.send(boss, VfxEvent.TELEGRAPH, VfxShape.LINE, crossbow ? "crossbow" : "bow",
                boss.getEyePosition(), aim, 0.15, drawDuration, false);
    }

    @Override
    public boolean canContinueToUse() {
        return drawing && boss.isAlive() && target != null && target.isAlive()
                && boss.getEncounterController().permits(GoalKind.RANGED);
    }

    @Override
    public boolean isInterruptable() { return !drawing; }

    @Override
    public boolean requiresUpdateEveryTick() { return true; }

    @Override
    public void tick() {
        boss.getLookControl().setLookAt(aim.x, aim.y, aim.z, 30, 30);
        if (++drawTicks < drawDuration) return;
        // Physical arrows hit cover. Stepping closer or breaking sight after
        // commitment never grants an instant replacement attack.
        if (boss.level() instanceof ServerLevel level) {
            Arrow arrow = new Arrow(level, boss, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW), null);
            Vec3 direction = aim.subtract(arrow.position());
            double horizontal = direction.horizontalDistance();
            arrow.shoot(direction.x, direction.y + horizontal * 0.04, direction.z, crossbow ? 3.15f : 2.5f, 1.5f);
            arrow.setBaseDamage((crossbow ? 11 : 9) + definition().rangedBonusDamage());
            arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
            if (crossbow) arrow.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 0));
            if (level.addFreshEntity(arrow)) boss.getEncounterController().memory().hazards().add(arrow.getUUID());
            level.playSound(null, boss.blockPosition(), crossbow ? SoundEvents.CROSSBOW_SHOOT : SoundEvents.ARROW_SHOOT,
                    SoundSource.HOSTILE, 1, 0.9f);
            EncounterVfx.send(boss, VfxEvent.ATTACK, VfxShape.LINE, crossbow ? "crossbow" : "bow",
                    boss.getEyePosition(), aim, 0.15, 8, false);
        }
        drawing = false;
        nextShotTick = boss.tickCount + (boss.getCurrentPhase().isEnraged()
                ? definition().rangedEnragedCooldown() : definition().rangedAttackCooldown());
        boss.getEncounterController().finishGoalAction(GoalKind.RANGED, 12);
    }

    @Override
    public void stop() {
        boss.getEncounterController().finishGoalAction(GoalKind.RANGED, CombatTiming.MIN_RECOVERY);
        drawing = false;
        target = null;
        nextShotTick = Math.max(nextShotTick, boss.tickCount + CombatTiming.MIN_RECOVERY);
        boss.stopUsingItem();
        boss.setAggressive(false);
    }
}
