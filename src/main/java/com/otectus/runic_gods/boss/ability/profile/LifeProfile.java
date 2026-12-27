package com.otectus.runic_gods.boss.ability.profile;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.boss.ability.ActionContext;
import com.otectus.runic_gods.boss.ability.BossAbilityProfile;
import com.otectus.runic_gods.boss.ability.BossAction;
import com.otectus.runic_gods.boss.ability.SummonExpiryHandler;
import com.otectus.runic_gods.boss.ai.BossStrafeGoal;
import com.otectus.runic_gods.boss.encounter.EncounterContext;
import com.otectus.runic_gods.boss.encounter.EncounterMemory;
import com.otectus.runic_gods.content.TemporaryBossBlock;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;

import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Viren's domain: the fight is a war of attrition. Roots hold players in place,
 * the heal undoes their progress, and the pack keeps the pressure on.
 */
public class LifeProfile implements BossAbilityProfile {

    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "life");
    public static final ResourceLocation ROOTS = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "life/roots");
    public static final ResourceLocation HEAL = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "life/heal");
    public static final ResourceLocation SUMMON = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "life/summon");
    public static final ResourceLocation PLANT_BLOOM = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "life/plant_bloom");

    private static final double ROOTS_RADIUS = 3.0;
    private static final double ROOTS_DAMAGE_FRACTION = 0.3;
    private static final int ROOTS_SLOW_TICKS = 100;
    private static final float HEAL_FRACTION = 0.12F;
    /** How many pack summons this boss may keep alive at once. */
    private static final int MAX_SUMMONS = 2;
    private static final int SUMMON_LIFETIME_TICKS = 600;
    private static final double SUMMON_SEARCH_RADIUS = 24.0;

    /** How long a player caught in the roots stays slowed, refreshed while they stand in them. */
    private static final int ROOTS_SLOW_REFRESH_TICKS = 40;
    /** Slowness III: heavy, but only while the player stays in the patch. */
    private static final int ROOTS_SLOW_AMPLIFIER = 2;
    /** Nearest and furthest a bloom is planted from the boss. */
    private static final double BLOOM_MIN_DISTANCE = 3.0;
    private static final double BLOOM_MAX_DISTANCE = 8.0;

    /**
     * The bloom action. Rule-driven rather than part of the fallback table, so a
     * spell fallback never rolls it by accident.
     */
    private final BossAction plantBloom = new BossAction(PLANT_BLOOM, 18, 0,
            GodDefinition.SpellEntry.TRACKING_NONE, false, false,
            LifeProfile::castPlantBloom, "viren_plant_bloom");

    private final List<BossAction> actions = List.of(
            new BossAction(ROOTS, 18, 0, GodDefinition.SpellEntry.TRACKING_LOCKED_POSITION,
                    false, false, LifeProfile::castRoots),
            new BossAction(HEAL, 20, 10, GodDefinition.SpellEntry.TRACKING_NONE,
                    false, true, LifeProfile::castHeal),
            new BossAction(SUMMON, 20, 0, GodDefinition.SpellEntry.TRACKING_NONE,
                    false, false, LifeProfile::castSummon)
    );

    @Override
    public ResourceLocation id() {
        return ID;
    }

    @Override
    public List<BossAction> actions() {
        return actions;
    }

    // --- Encounter rules ---

    /** Every arrow that lands seeds the ground it hit. */
    @Override
    public void onProjectileImpact(EncounterContext ctx, Projectile projectile, HitResult hit) {
        ServerLevel level = ctx.level();
        if (level == null) return;

        int ttl = ProfileSupport.encounterInt(ctx, "roots_ttl_ticks", 200);
        if (ctx.phaseIndex() == 1) ttl *= 2;
        double radius = ProfileSupport.encounterDouble(ctx, "roots_radius", 1.5);

        Vec3 at = hit.getLocation();
        BlockPos center = ProfileSupport.floorSpot(level, at.x, at.y, at.z);
        if (center == null) return;

        for (BlockPos spot : patch(center, radius)) {
            if (TemporaryBossBlock.place(level, spot, ModBlocks.LIFEWOOD_ROOTS.get(), ttl, ctx.boss())) {
                ProfileSupport.burst(ctx, Vec3.atCenterOf(spot), ParticleTypes.SPORE_BLOSSOM_AIR, 4);
            }
        }
    }

    @Override
    @Nullable
    public BossAction selectAction(EncounterContext ctx) {
        if (ctx.level() == null) return null;
        EncounterMemory memory = ctx.boss().getEncounterController().memory();
        if (memory.getInt(EncounterMemory.PENDING_ACTION) != 1) return null;

        memory.putInt(EncounterMemory.PENDING_ACTION, 0);
        return plantBloom;
    }

    @Override
    public void tickArena(EncounterContext ctx) {
        ServerLevel level = ctx.level();
        if (level == null) return;

        EncounterMemory memory = ctx.boss().getEncounterController().memory();
        scheduleBloom(ctx, memory, level.getGameTime());
        if (ctx.boss().tickCount % 10 == 0) {
            if (ctx.phaseIndex() == 1) {
                BossStrafeGoal strafe = ctx.boss().getStrafeGoal();
                if (strafe != null) {
                    strafe.setPreferredDistance(ProfileSupport.encounterDouble(ctx, "phase2_strafe_distance", 9.0));
                }
            }
            slowPlayersInRoots(ctx, level);
            healFromBlooms(ctx, level, memory);
        }
    }

    /** The final phase pushes Viren further out; the bow does the rest. */
    @Override
    public void onPhaseTransition(EncounterContext ctx) {
        BossStrafeGoal strafe = ctx.boss().getStrafeGoal();
        if (strafe != null) {
            strafe.setPreferredDistance(
                    ProfileSupport.encounterDouble(ctx, "phase2_strafe_distance", 9.0));
        }
    }

    /** Queues the next bloom once the interval has run out. */
    private static void scheduleBloom(EncounterContext ctx, EncounterMemory memory, long now) {
        int interval = ProfileSupport.encounterInt(ctx, "bloom_interval_ticks", 400);
        long last = memory.getLong(EncounterMemory.LAST_BLOOM_TICK);
        if (last == 0L) {
            memory.putLong(EncounterMemory.LAST_BLOOM_TICK, now);
            return;
        }
        if (now - last >= interval) {
            memory.putLong(EncounterMemory.LAST_BLOOM_TICK, now);
            memory.putInt(EncounterMemory.PENDING_ACTION, 1);
        }
    }

    /** Roots hold whoever stands in them, and only while they stand in them. */
    private static void slowPlayersInRoots(EncounterContext ctx, ServerLevel level) {
        for (Player player : ProfileSupport.arenaPlayers(ctx)) {
            BlockPos feet = player.blockPosition();
            if (level.getBlockState(feet).is(ModBlocks.LIFEWOOD_ROOTS.get())
                    || level.getBlockState(feet.below()).is(ModBlocks.LIFEWOOD_ROOTS.get())) {
                player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,
                        ROOTS_SLOW_REFRESH_TICKS, ROOTS_SLOW_AMPLIFIER));
            }
        }
    }

    /** Every standing bloom feeds the boss until the players cut it down. */
    private static void healFromBlooms(EncounterContext ctx, ServerLevel level, EncounterMemory memory) {
        int standing = blooms(level, memory).size();
        if (standing == 0) return;

        double perSecond = ProfileSupport.encounterDouble(ctx, "bloom_heal_per_second", 2.0);
        int cap = ProfileSupport.encounterInt(ctx, "bloom_heal_phase_cap", 60);
        String capKey = "bloom_healed_phase_" + ctx.phaseIndex();
        int healedSoFar = memory.getInt(capKey);
        if (cap > 0 && healedSoFar >= cap) return;
        float amount = (float) (perSecond * standing / 2.0);
        if (cap > 0) {
            amount = Math.min(amount, cap - healedSoFar);
            memory.putInt(capKey, healedSoFar + Math.max(1, Math.round(amount)));
        }
        ctx.boss().heal(amount);
    }

    /** Every bloom of this fight that is still standing. */
    private static List<BlockPos> blooms(ServerLevel level, EncounterMemory memory) {
        List<BlockPos> standing = new ArrayList<>();
        for (BlockPos pos : memory.tempBlocks()) {
            if (level.hasChunkAt(pos) && level.getBlockState(pos).is(ModBlocks.HEALING_BLOOM.get())) {
                standing.add(pos);
            }
        }
        return standing;
    }

    /** The floor spots one arrow's root patch covers. */
    private static List<BlockPos> patch(BlockPos center, double radius) {
        List<BlockPos> spots = new ArrayList<>();
        spots.add(center);
        int reach = (int) Math.floor(radius);
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            for (int step = 1; step <= reach; step++) {
                spots.add(center.relative(direction, step));
            }
        }
        return spots;
    }

    /** Plants blooms around the boss, never more than the fight's cap. */
    private static void castPlantBloom(ActionContext ctx) {
        ServerLevel level = ctx.level();
        GodDefinition.BossDefinition def = ctx.god() != null
                ? ctx.god().boss() : GodDefinition.BossDefinition.defaultBoss();
        EncounterMemory memory = ctx.boss().getEncounterController().memory();

        int phaseIndex = ctx.boss().getEncounterController().phaseIndex();
        int count = phaseIndex == 1
                ? def.getEncounterInt("phase2_bloom_count", 3)
                : def.getEncounterInt("bloom_count", 2);
        int cap = def.getEncounterInt("bloom_max", 3);

        RandomSource random = level.getRandom();
        int standing = blooms(level, memory).size();
        for (int i = 0; i < count && standing < cap; i++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double distance = BLOOM_MIN_DISTANCE
                    + random.nextDouble() * (BLOOM_MAX_DISTANCE - BLOOM_MIN_DISTANCE);
            double x = ctx.boss().getX() + Math.cos(angle) * distance;
            double z = ctx.boss().getZ() + Math.sin(angle) * distance;

            BlockPos spot = ProfileSupport.floorSpot(level, x, ctx.boss().getY(), z);
            if (spot == null) continue;
            if (TemporaryBossBlock.place(level, spot, ModBlocks.HEALING_BLOOM.get(), 0, ctx.boss())) {
                standing++;
                ProfileSupport.burst(ctx, Vec3.atCenterOf(spot), ParticleTypes.HAPPY_VILLAGER, 10);
            }
        }

        level.playSound(null, ctx.boss().blockPosition(),
                SoundEvents.GRASS_PLACE, SoundSource.HOSTILE, 1.0F, 1.2F);
    }

    /** Growth bursting out of the ground and clamping down on whoever is standing there. */
    private static void castRoots(ActionContext ctx) {
        ServerLevel level = ctx.level();
        Vec3 center = ctx.lockedPos();

        float damage = ProfileSupport.damage(ctx, ROOTS_DAMAGE_FRACTION);
        for (LivingEntity victim : ProfileSupport.livingAround(ctx, center, ROOTS_RADIUS)) {
            victim.hurt(ctx.boss().damageSources().mobAttack(ctx.boss()), damage);
            victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ROOTS_SLOW_TICKS, 2));
            ProfileSupport.burst(ctx, victim.position(), ParticleTypes.FALLING_SPORE_BLOSSOM, 16);
        }

        ProfileSupport.ring(ctx, center, ROOTS_RADIUS, ProfileSupport.dust(ctx.domain(), 1.6f), 28);
        level.playSound(null, ctx.boss().blockPosition(),
                SoundEvents.GRASS_BREAK, SoundSource.HOSTILE, 1.0F, 0.6F);
    }

    /** Pulls the boss's own health back up, undoing a slice of the fight. */
    private static void castHeal(ActionContext ctx) {
        ServerLevel level = ctx.level();
        EncounterMemory memory = ctx.boss().getEncounterController().memory();
        String countKey = "life_heals_phase_" + ctx.boss().getEncounterController().phaseIndex();
        if (memory.getInt(countKey) >= 2 || ctx.boss().getHealth() >= ctx.boss().getMaxHealth() * 0.85f
                || level.getGameTime() < memory.getLong("life_next_heal")) return;
        memory.addInt(countKey, 1);
        memory.putLong("life_next_heal", level.getGameTime() + 400);
        ctx.boss().heal(ctx.boss().getMaxHealth() * HEAL_FRACTION);

        ProfileSupport.burst(ctx, ctx.boss().position(), ParticleTypes.HAPPY_VILLAGER, 26);
        level.playSound(null, ctx.boss().blockPosition(),
                SoundEvents.PLAYER_LEVELUP, SoundSource.HOSTILE, 0.7F, 1.6F);
    }

    /** Calls in a small pack, capped so the arena never fills up with wolves. */
    private static void castSummon(ActionContext ctx) {
        ServerLevel level = ctx.level();
        String tag = SummonExpiryHandler.SUMMON_TAG_PREFIX + ctx.boss().getUUID();

        int alive = 0;
        for (java.util.UUID id : ctx.boss().getEncounterController().memory().summons()) {
            if (level.getEntity(id) instanceof Wolf wolf && wolf.isAlive()) alive++;
        }
        if (alive >= MAX_SUMMONS) return;

        RandomSource random = level.getRandom();
        for (int i = alive; i < MAX_SUMMONS; i++) {
            Wolf wolf = EntityType.WOLF.create(level);
            if (wolf == null) return;

            double x = ctx.boss().getX() + (random.nextDouble() - 0.5) * 4.0;
            double z = ctx.boss().getZ() + (random.nextDouble() - 0.5) * 4.0;
            Vec3 safe = ProfileSupport.findSafeSpot(level, x, ctx.boss().getY(), z);
            if (safe == null) safe = ctx.boss().position();
            wolf.moveTo(safe.x, safe.y, safe.z, random.nextFloat() * 360.0F, 0.0F);
            wolf.setPersistenceRequired();
            SummonExpiryHandler.markSummon(wolf, ctx.boss(), SUMMON_LIFETIME_TICKS);
            if (ctx.target() != null) {
                wolf.setTarget(ctx.target());
            }
            level.addFreshEntity(wolf);
            ProfileSupport.burst(ctx, wolf.position(), ParticleTypes.HAPPY_VILLAGER, 12);
        }

        level.playSound(null, ctx.boss().blockPosition(),
                SoundEvents.WOLF_HOWL, SoundSource.HOSTILE, 1.0F, 0.8F);
    }
}
