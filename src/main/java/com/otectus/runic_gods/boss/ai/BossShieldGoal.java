package com.otectus.runic_gods.boss.ai;

import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.boss.encounter.GoalKind;
import com.otectus.runic_gods.data.GodDefinition;



import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;

import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.List;


/**
 * Periodically, the boss raises a shield/barrier, becoming temporarily damage resistant
 * and pushing nearby players away. Visual particles indicate the shield.
 * Only activates in COMBAT or ENRAGED phase.
 */
public class BossShieldGoal extends Goal {
    private final GodBossEntity boss;
    private int shieldDuration;
    private int nextShieldTick;
    private float absorptionBefore;

    private static final double PUSH_STRENGTH = 1.5;

    public BossShieldGoal(GodBossEntity boss) {
        this.boss = boss;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE));
    }

    private GodDefinition.BossDefinition bossDef() {
        GodDefinition god = boss.getGodDefinition();
        return god != null ? god.boss() : GodDefinition.BossDefinition.defaultBoss();
    }

    @Override
    public boolean canUse() {
        if (boss.tickCount < nextShieldTick) return false;
        if (!boss.getEncounterController().permits(GoalKind.SHIELD)) return false;
        if (!isReady()) return false;

        return true;
    }

    /**
     * Whether a barrier is worth raising right now, with no side effects. The
     * controller asks this before it opens a DEFENSIVE window.
     */
    public boolean isReady() {
        if (boss.tickCount < nextShieldTick) return false;
        if (!boss.getCurrentPhase().isInCombat()) return false;
        if (boss.getTarget() == null) return false;

        // Activate when health is under the configured threshold
        float healthPct = boss.getHealth() / boss.getMaxHealth();
        return healthPct <= (float) bossDef().shieldActivationHealthPercent();
    }

    @Override
    public void start() {
        shieldDuration = bossDef().shieldDurationTicks();
        boss.getNavigation().stop();
        boss.setShielding(true);

        // Apply temporary invulnerability frames via damage absorption
        absorptionBefore = boss.getAbsorptionAmount();
        boss.setAbsorptionAmount(absorptionBefore + 20.0f);
        com.otectus.runic_gods.vfx.EncounterVfx.send(boss,
                com.otectus.runic_gods.vfx.VfxEvent.SHIELD, com.otectus.runic_gods.vfx.VfxShape.RING,
                "shield", boss.position(), boss.position(), 2, shieldDuration, false);

        // Shield activation sound
        boss.level().playSound(null, boss.blockPosition(),
                SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 1.0F, 1.5F);

        // Push all nearby players away
        pushNearbyEntities();
    }

    @Override
    public boolean canContinueToUse() {
        return shieldDuration > 0 && boss.isAlive()
                && boss.getEncounterController().permits(GoalKind.SHIELD);
    }

    @Override
    public void tick() {
        shieldDuration--;
    }

    private void pushNearbyEntities() {
        AABB aoe = boss.getBoundingBox().inflate(bossDef().shieldPushRadius());
        List<LivingEntity> nearby = boss.level().getEntitiesOfClass(
                LivingEntity.class, aoe,
                e -> e != boss && e.isAlive() && e.isAttackable()
                        && boss.getSensing().hasLineOfSight(e)
                        && (!(e instanceof net.minecraft.world.entity.player.Player p) || (!p.isCreative() && !p.isSpectator()))
        );

        for (LivingEntity entity : nearby) {
            Vec3 push = entity.position().subtract(boss.position()).normalize().scale(PUSH_STRENGTH);
            entity.setDeltaMovement(entity.getDeltaMovement().add(push.x, 0.3, push.z));
            entity.hurtMarked = true;
        }

        // Shockwave particles and sound
        if (boss.level() instanceof ServerLevel serverLevel) {
            com.otectus.runic_gods.vfx.EncounterVfx.send(boss,
                    com.otectus.runic_gods.vfx.VfxEvent.IMPACT, com.otectus.runic_gods.vfx.VfxShape.RING,
                    "shield_push", boss.position(), boss.position(), bossDef().shieldPushRadius(), 12, false);
            boss.level().playSound(null, boss.blockPosition(),
                    SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, 0.5F, 1.5F);
        }
    }

    @Override
    public void stop() {
        GodDefinition.BossDefinition def = bossDef();
        nextShieldTick = boss.tickCount + (boss.getCurrentPhase().isEnraged()
                ? def.shieldEnragedCooldown() : def.shieldBaseCooldown());
        shieldDuration = 0;
        boss.setShielding(false);
        boss.setAbsorptionAmount(Math.min(absorptionBefore, boss.getAbsorptionAmount()));
        // Trigger tactical reposition after shield expires
        if (boss.getRepositionGoal() != null) {
            boss.getRepositionGoal().triggerReposition();
        }
    }

    @Override
    public boolean requiresUpdateEveryTick() { return true; }
}
