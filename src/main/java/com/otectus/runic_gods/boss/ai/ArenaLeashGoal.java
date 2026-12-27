package com.otectus.runic_gods.boss.ai;

import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.boss.encounter.EncounterTargeting;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/** Bounded return attempts; only a sustained failed return may use a checked rescue spot. */
public class ArenaLeashGoal extends Goal {
    private final GodBossEntity boss;
    private int activeTicks;
    private int nextAttempt;
    private Vec3 center = Vec3.ZERO;

    public ArenaLeashGoal(GodBossEntity boss) {
        this.boss = boss;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        if (boss.tickCount < nextAttempt || boss.isEmerging() || !boss.isAlive()) return false;
        EncounterTargeting targeting = boss.getEncounterController().targeting();
        center = targeting.anchor();
        return !targeting.inside(boss.position());
    }

    @Override
    public void start() {
        activeTicks = 0;
        boss.setReturningToArena(true);
        boss.setTarget(null);
        navigate();
    }

    private void navigate() {
        if (boss.level().hasChunkAt(BlockPos.containing(center))) {
            boss.getNavigation().moveTo(center.x, center.y, center.z, 1.25);
        }
    }

    @Override
    public boolean canContinueToUse() {
        return boss.isAlive() && boss.position().distanceToSqr(center) > 9 && activeTicks < 160;
    }

    @Override
    public void tick() {
        activeTicks++;
        if (activeTicks % 20 == 0) navigate();
        if (activeTicks == 100 && boss.position().distanceToSqr(center) > 16) rescue();
    }

    private void rescue() {
        // At most 75 candidate positions, all in already loaded chunks. Account
        // for the actual boss box, solid floor, lava/liquids, and the world border.
        // Ocean Battletower arenas lie underwater, so aquatic-breathing bosses allow water (never lava).
        boolean allowWater = boss.canBreatheUnderwater();
        for (int pass = 0; pass < (allowWater ? 2 : 1); pass++) {
            boolean waterOk = pass == 1;
            for (int y = -1; y <= 1; y++) {
                for (int x = -2; x <= 2; x++) {
                    for (int z = -2; z <= 2; z++) {
                        Vec3 at = center.add(x, y, z);
                        BlockPos pos = BlockPos.containing(at);
                        if (!boss.level().hasChunkAt(pos) || !boss.level().getWorldBorder().isWithinBounds(pos)
                                || !boss.level().getBlockState(pos.below()).blocksMotion()) continue;
                        var box = boss.getBoundingBox().move(at.subtract(boss.position()));
                        if (!boss.level().noCollision(boss, box)) continue;
                        if (waterOk) {
                            if (boss.level().getFluidState(pos).is(net.minecraft.tags.FluidTags.LAVA)
                                    || boss.level().getFluidState(pos.above()).is(net.minecraft.tags.FluidTags.LAVA)) continue;
                        } else if (boss.level().containsAnyLiquid(box)) {
                            continue;
                        }
                        boss.teleportTo(at.x, at.y, at.z);
                        boss.setDeltaMovement(Vec3.ZERO);
                        return;
                    }
                }
            }
        }
    }

    @Override
    public void stop() {
        boss.setReturningToArena(false);
        boss.getNavigation().stop();
        nextAttempt = boss.tickCount + 40;
    }

    @Override
    public boolean requiresUpdateEveryTick() { return true; }
}
