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
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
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
        boss.getEncounterController().metrics().spatialQuery();
        Set<Player> players = new LinkedHashSet<>(boss.level().getEntitiesOfClass(Player.class,
                boss.getBoundingBox().inflate(bossDef(ctx).leashRadius()),
                p -> boss.getEncounterController().targeting().valid(p)));
        if (ctx.target() instanceof Player target && boss.getEncounterController().targeting().valid(target)) {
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
            if (!level.hasChunkAt(pos) || !level.isInWorldBounds(pos)) continue;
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

    /** The point an action centres on: always the position locked when its telegraph began, never the live target. */
    static Vec3 center(ActionContext ctx) {
        return ctx.lockedPos();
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

        Vec3 to = from.add(direction.scale(BOLT_RANGE));
        if (!level.hasChunkAt(BlockPos.containing(from)) || !level.hasChunkAt(BlockPos.containing(to))) return null;
        var blockHit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, ctx.boss()));
        if (blockHit.getType() != HitResult.Type.MISS) to = blockHit.getLocation();
        LivingEntity nearest = null;
        ctx.boss().getEncounterController().metrics().spatialQuery();
        double nearestDistance = from.distanceToSqr(to);
        for (LivingEntity candidate : level.getEntitiesOfClass(LivingEntity.class,
                new AABB(from, to).inflate(0.3), e -> eligible(ctx, e))) {
            var intersection = candidate.getBoundingBox().inflate(0.2).clip(from, to);
            if (intersection.isPresent()) {
                double distance = from.distanceToSqr(intersection.get());
                if (distance < nearestDistance) {
                    nearest = candidate;
                    nearestDistance = distance;
                }
            }
        }
        com.otectus.runic_gods.vfx.EncounterVfx.send(ctx.boss(),
                com.otectus.runic_gods.vfx.VfxEvent.ATTACK, com.otectus.runic_gods.vfx.VfxShape.LINE,
                "bolt", from, nearest == null ? to
                        : from.add(to.subtract(from).normalize().scale(Math.sqrt(nearestDistance))), 0.2, 8, false);
        return nearest;
    }

    private static boolean eligible(ActionContext ctx, LivingEntity entity) {
        return entity != ctx.boss() && entity.isAlive() && entity.isAttackable()
                && !entity.getTags().contains(com.otectus.runic_gods.boss.ability.SummonExpiryHandler.SUMMON_TAG_PREFIX + ctx.boss().getUUID())
                && (!(entity instanceof Player p) || (!p.isCreative() && !p.isSpectator()));
    }

    /** Every living entity except the boss inside a sphere. */
    static List<LivingEntity> livingAround(ActionContext ctx, Vec3 center, double radius) {
        ctx.boss().getEncounterController().metrics().spatialQuery();
        AABB area = new AABB(center, center).inflate(radius);
        return ctx.level().getEntitiesOfClass(LivingEntity.class, area,
                e -> eligible(ctx, e) && e.position().distanceToSqr(center) <= radius * radius
                        && ctx.boss().getSensing().hasLineOfSight(e));
    }

    static void ring(ActionContext ctx, Vec3 center, double radius, ParticleOptions particle, int points) {
        semanticRing(ctx.boss(), center, radius);
    }

    static void ring(EncounterContext ctx, Vec3 center, double radius, ParticleOptions particle, int points) {
        semanticRing(ctx.boss(), center, radius);
    }

    private static void semanticRing(GodBossEntity boss, Vec3 center, double radius) {
        com.otectus.runic_gods.vfx.EncounterVfx.send(boss, com.otectus.runic_gods.vfx.VfxEvent.HAZARD,
                com.otectus.runic_gods.vfx.VfxShape.RING, "arena_ring", center, center, radius, 10, false);
    }

    /** Impact burst at a body-height point. */
    static void burst(ActionContext ctx, Vec3 at, ParticleOptions particle, int count) {
        semanticBurst(ctx.boss(), at);
    }

    static void burst(EncounterContext ctx, Vec3 at, ParticleOptions particle, int count) {
        semanticBurst(ctx.boss(), at);
    }

    private static void semanticBurst(GodBossEntity boss, Vec3 at) {
        com.otectus.runic_gods.vfx.EncounterVfx.send(boss, com.otectus.runic_gods.vfx.VfxEvent.IMPACT,
                com.otectus.runic_gods.vfx.VfxShape.POINT, "impact", at, at, 1, 10, false);
    }

    /**
     * Drops a lingering effect cloud owned by the boss, tinted with the domain's
     * colour, at the given point.
     */
    static AreaEffectCloud spawnZone(ActionContext ctx, Vec3 center, float radius, int duration,
                                     MobEffectInstance... effects) {
        AreaEffectCloud cloud = new AreaEffectCloud(ctx.level(), center.x, center.y, center.z);
        cloud.setOwner(ctx.boss());
        cloud.setRadius(Math.max(0.5f, Math.min(16, radius)));
        cloud.setDuration(Math.max(1, Math.min(1200, duration)));
        cloud.setWaitTime(0);
        // The motes carry the domain's VFX shade themselves; vanilla gives a cloud's colour only to potion swirls.
        cloud.setParticle(new com.otectus.runic_gods.particle.DomainMoteOptions(DomainColors.getVfxShadeRGB(ctx.domain())));
        cloud.setFixedColor(DomainColors.getDomainColorARGB(ctx.domain()));
        for (MobEffectInstance effect : effects) {
            cloud.addEffect(effect);
        }
        var hazards = ctx.boss().getEncounterController().memory().hazards();
        if (hazards.size() < 64 && ctx.level().hasChunkAt(BlockPos.containing(center))
                && ctx.level().addFreshEntity(cloud)) {
            hazards.add(cloud.getUUID());
            com.otectus.runic_gods.vfx.EncounterVfx.send(ctx.boss(),
                    com.otectus.runic_gods.vfx.VfxEvent.HAZARD, com.otectus.runic_gods.vfx.VfxShape.RING,
                    "effect_zone", center, center, cloud.getRadius(), Math.min(1200, duration), false);
        }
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
                if (!level.hasChunkAt(pos) || !level.isInWorldBounds(pos)) continue;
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
