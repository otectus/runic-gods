package com.otectus.runic_gods.boss.encounter;

import com.otectus.runic_gods.boss.GodBossEntity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Bounded threat selection using visible players and damage already received, never player input. */
public final class EncounterTargeting {
    private final GodBossEntity boss;
    private final Map<UUID, Double> threat = new HashMap<>();
    private Vec3 anchor;
    private int nextScan;
    private int lastSwitch;
    private int unseenTicks;

    public EncounterTargeting(GodBossEntity boss) {
        this.boss = boss;
    }

    public Vec3 anchor() {
        if (anchor == null) {
            anchor = boss.position();
            if (boss.getServer() != null && !boss.getGodId().isEmpty()) {
                var assignment = boss.arena();
                assignment.filter(t -> t.dimension().equals(boss.level().dimension().location().toString())
                        && boss.getUUID().equals(t.bossEntityUUID())).ifPresent(t ->
                        anchor = Vec3.atBottomCenterOf(t.center()).add(0, GodBossEntity.ALTAR_STANDING_Y_OFFSET, 0));
            }
        }
        return anchor;
    }

    public double radius() {
        var god = boss.getGodDefinition();
        return god == null ? 32 : Math.min(128, Math.max(8, god.boss().leashRadius()));
    }

    public boolean inside(Vec3 pos) {
        return pos.distanceToSqr(anchor()) <= radius() * radius();
    }

    public boolean valid(LivingEntity entity) {
        return entity != null && entity.isAlive() && !entity.isRemoved() && entity.level() == boss.level()
                && entity.isAttackable() && inside(entity.position())
                && (!(entity instanceof Player player) || (!player.isSpectator() && !player.isCreative()));
    }

    public void recordDamage(Player player, float amount) {
        if (!valid(player) || !Float.isFinite(amount) || amount <= 0) return;
        if (threat.size() < 32 || threat.containsKey(player.getUUID())) {
            threat.merge(player.getUUID(), Math.min(40.0, amount), (a, b) -> Math.min(100, a + b));
        }
    }

    public void tick(boolean committed) {
        LivingEntity current = boss.getTarget();
        if (current != null && !valid(current)) {
            boss.setTarget(null);
            current = null;
        }
        if (boss.tickCount < nextScan || !(boss.level() instanceof ServerLevel level)) return;
        nextScan = boss.tickCount + CombatTiming.TARGET_RECHECK;
        if (committed) return;

        threat.replaceAll((id, value) -> value * 0.9);
        threat.entrySet().removeIf(e -> e.getValue() < 0.5 || level.getPlayerByUUID(e.getKey()) == null);
        if (current != null) boss.getEncounterController().metrics().visibilityCheck();
        if (current != null && !boss.getSensing().hasLineOfSight(current)) {
            unseenTicks += CombatTiming.TARGET_RECHECK;
        } else {
            unseenTicks = 0;
        }
        LivingEntity candidate = current;
        double currentScore = current == null ? 0 : score(current);
        double best = currentScore;
        for (Player player : level.players()) {
            if (player != current && valid(player)) boss.getEncounterController().metrics().visibilityCheck();
            if (player == current || !valid(player) || !boss.getSensing().hasLineOfSight(player)) continue;
            double score = score(player);
            if (candidate == null || score > best) {
                candidate = player;
                best = score;
            }
        }
        if (unseenTicks >= 100) {
            if (candidate == current) candidate = null;
            current = null;
        }
        if (current == null || (candidate != current
                && CombatTiming.shouldSwitchTarget(currentScore, best, boss.tickCount - lastSwitch))) {
            boss.setTarget(candidate);
            lastSwitch = boss.tickCount;
            unseenTicks = 0;
        }
    }

    private double score(LivingEntity entity) {
        return 16 / (1 + boss.distanceTo(entity) * 0.2) + threat.getOrDefault(entity.getUUID(), 0.0);
    }

    public void clear() {
        threat.clear();
        unseenTicks = 0;
        boss.setTarget(null);
    }

    public void save(CompoundTag tag) {
        Vec3 at = anchor();
        tag.putDouble("ArenaAnchorX", at.x);
        tag.putDouble("ArenaAnchorY", at.y);
        tag.putDouble("ArenaAnchorZ", at.z);
    }

    public void load(CompoundTag tag) {
        if (!tag.contains("ArenaAnchorX")) return;
        Vec3 at = new Vec3(tag.getDouble("ArenaAnchorX"), tag.getDouble("ArenaAnchorY"), tag.getDouble("ArenaAnchorZ"));
        if (Double.isFinite(at.x) && Double.isFinite(at.y) && Double.isFinite(at.z)
                && Math.abs(at.x) <= 30_000_000 && Math.abs(at.z) <= 30_000_000
                && at.y >= boss.level().getMinBuildHeight() && at.y <= boss.level().getMaxBuildHeight()) anchor = at;
    }
}
