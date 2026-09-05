package com.otectus.runic_gods.boss.ability.profile;

import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.boss.ability.ActionContext;
import com.otectus.runic_gods.boss.encounter.EncounterContext;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.util.DomainColors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Shared primitives for the domain profiles: hit-scan, rings, damage scaling and
 * safe-spot scans. Stateless - every method takes everything it needs.
 */
final class ProfileSupport {

    /** Hit-scan reach when a profile declares no range of its own. */
    static final double BOLT_RANGE = 16.0;

    private ProfileSupport() {
    }

    /** Attack damage scaled by a fraction, so difficulty multipliers carry through. */
    static float damage(ActionContext ctx, double fraction) {
        return (float) (ctx.boss().getAttributeValue(Attributes.ATTACK_DAMAGE) * fraction);
    }

    /** Attack damage scaled by a fraction, for the rules that run outside an action. */
    static float damage(EncounterContext ctx, double fraction) {
        return (float) (ctx.boss().getAttributeValue(Attributes.ATTACK_DAMAGE) * fraction);
    }

    /** The boss definition behind an encounter snapshot, never null. */
    static GodDefinition.BossDefinition bossDef(EncounterContext ctx) {
        GodDefinition god = ctx.boss().getGodDefinition();
        return god != null ? god.boss() : GodDefinition.BossDefinition.defaultBoss();
    }

    static int encounterInt(EncounterContext ctx, String key, int defaultValue) {
        return bossDef(ctx).getEncounterInt(key, defaultValue);
    }

    static double encounterDouble(EncounterContext ctx, String key, double defaultValue) {
        return bossDef(ctx).getEncounterDouble(key, defaultValue);
    }

    /**
     * Everyone the fight is being fought against: the players inside the leash
     * radius plus the boss's own target, which a headless test target never
     * shows up in a world scan as.
     */
    static List<Player> arenaPlayers(EncounterContext ctx) {
        GodBossEntity boss = ctx.boss();
        Set<Player> players = new LinkedHashSet<>(boss.level().getEntitiesOfClass(Player.class,
                boss.getBoundingBox().inflate(bossDef(ctx).leashRadius()),
                p -> p.isAlive() && !p.isSpectator()));
        if (ctx.target() instanceof Player target && target.isAlive() && !target.isSpectator()) {
            players.add(target);
        }
        return new ArrayList<>(players);
    }

    /**
     * The first free block above the floor in a column, scanning three blocks up
     * and down from {@code baseY}. Null when the column has nowhere to build.
     */
    @Nullable
    static BlockPos floorSpot(ServerLevel level, double x, double baseY, double z) {
        int blockX = (int) Math.floor(x);
        int blockZ = (int) Math.floor(z);
        int base = (int) Math.floor(baseY);
        for (int dy = 3; dy >= -3; dy--) {
            BlockPos pos = new BlockPos(blockX, base + dy, blockZ);
            if (level.getBlockState(pos).canBeReplaced() && !level.getBlockState(pos.below()).isAir()) {
                return pos;
            }
        }
        return null;
    }

    /** Shortest distance from a point to the segment a-b, used by the anchor beams. */
    static double distanceToSegment(Vec3 point, Vec3 a, Vec3 b) {
        Vec3 ab = b.subtract(a);
        double lengthSq = ab.lengthSqr();
        if (lengthSq < 1.0E-6) return point.distanceTo(a);
        double t = Math.max(0.0, Math.min(1.0, point.subtract(a).dot(ab) / lengthSq));
        return point.distanceTo(a.add(ab.scale(t)));
    }

    /** The domain's dust particle, used for every bolt trail and ring. */
    static DustParticleOptions dust(String domain, float scale) {
        Vector3f color = DomainColors.getDomainColor(domain);
        return new DustParticleOptions(color, scale);
    }

    /** The point an action should centre on: the target, else the locked position. */
    static Vec3 center(ActionContext ctx) {
        return ctx.target() != null ? ctx.target().position() : ctx.lockedPos();
    }

    /**
     * Traces a particle beam from the boss's eyes towards the locked position and
     * returns the first living entity along it, or null if nothing was struck.
     */
    @Nullable
    static LivingEntity hitScan(ActionContext ctx, float dustScale) {
        ServerLevel level = ctx.level();
        Vec3 from = ctx.boss().getEyePosition();
        Vec3 aim = center(ctx).add(0.0, 1.0, 0.0);
        Vec3 direction = aim.subtract(from);
        if (direction.lengthSqr() < 1.0E-4) return null;
        direction = direction.normalize();

        DustParticleOptions dust = dust(ctx.domain(), dustScale);
        for (double travelled = 0.5; travelled <= BOLT_RANGE; travelled += 0.5) {
            Vec3 point = from.add(direction.scale(travelled));
            level.sendParticles(dust, point.x, point.y, point.z, 1, 0.02, 0.02, 0.02, 0.0);

            AABB probe = new AABB(point, point).inflate(0.9);
            for (LivingEntity candidate : level.getEntitiesOfClass(LivingEntity.class, probe,
                    e -> e != ctx.boss() && e.isAlive() && e.isAttackable())) {
                return candidate;
            }
        }
        return null;
    }

    /** Every living entity except the boss inside a sphere. */
    static List<LivingEntity> livingAround(ActionContext ctx, Vec3 center, double radius) {
        AABB area = new AABB(center, center).inflate(radius);
        return ctx.level().getEntitiesOfClass(LivingEntity.class, area,
                e -> e != ctx.boss() && e.isAlive() && e.isAttackable()
                        && e.position().distanceToSqr(center) <= radius * radius);
    }

    /** Draws a flat ring of particles on the ground at the given radius. */
    static void ring(ServerLevel level, Vec3 center, double radius, ParticleOptions particle, int points) {
        for (int i = 0; i < points; i++) {
            double angle = (i / (double) points) * Math.PI * 2;
            level.sendParticles(particle,
                    center.x + Math.cos(angle) * radius, center.y + 0.3,
                    center.z + Math.sin(angle) * radius,
                    1, 0.05, 0.05, 0.05, 0.0);
        }
    }

    /** Impact burst at a body-height point. */
    static void burst(ServerLevel level, Vec3 at, ParticleOptions particle, int count) {
        level.sendParticles(particle, at.x, at.y + 1.0, at.z, count, 0.4, 0.5, 0.4, 0.05);
    }

    /**
     * Drops a lingering effect cloud owned by the boss, tinted with the domain's
     * colour, at the given point.
     */
    static AreaEffectCloud spawnZone(ActionContext ctx, Vec3 center, float radius, int duration,
                                     MobEffectInstance... effects) {
        AreaEffectCloud cloud = new AreaEffectCloud(ctx.level(), center.x, center.y, center.z);
        cloud.setOwner(ctx.boss());
        cloud.setRadius(radius);
        cloud.setDuration(duration);
        cloud.setWaitTime(0);
        cloud.setParticle(DomainColors.getDomainParticle(ctx.domain()));
        cloud.setFixedColor(DomainColors.getDomainColorARGB(ctx.domain()));
        for (MobEffectInstance effect : effects) {
            cloud.addEffect(effect);
        }
        ctx.level().addFreshEntity(cloud);
        return cloud;
    }

    /**
     * Finds a standable spot at the given column by scanning three blocks up and
     * down: two free blocks above solid ground. Returns null when there is none.
     */
    @Nullable
    static Vec3 findSafeSpot(ServerLevel level, double x, double baseY, double z) {
        int blockX = (int) Math.floor(x);
        int blockZ = (int) Math.floor(z);
        for (int dy = 0; dy <= 3; dy++) {
            for (int sign : new int[]{1, -1}) {
                int y = (int) Math.floor(baseY) + dy * sign;
                BlockPos pos = new BlockPos(blockX, y, blockZ);
                if (level.isEmptyBlock(pos) && level.isEmptyBlock(pos.above())
                        && level.getBlockState(pos.below()).blocksMotion()) {
                    return new Vec3(blockX + 0.5, y, blockZ + 0.5);
                }
                if (dy == 0) break;
            }
        }
        return null;
    }
}
