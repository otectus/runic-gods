package com.otectus.runic_gods.boss.ability.profile;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.boss.ability.ActionContext;
import com.otectus.runic_gods.boss.ability.BossAbilityProfile;
import com.otectus.runic_gods.boss.ability.BossAction;
import com.otectus.runic_gods.boss.ability.SummonExpiryHandler;
import com.otectus.runic_gods.boss.encounter.EncounterContext;
import com.otectus.runic_gods.boss.encounter.EncounterMemory;
import com.otectus.runic_gods.content.TemporaryBossBlock;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.registry.ModBlocks;
import com.otectus.runic_gods.registry.ModEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;

import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Mortyss's domain: what it takes off the players it gives back to the boss, so
 * both of its actions come with a long, readable tell.
 */
public class DeathProfile implements BossAbilityProfile {

    public static final ResourceLocation ID = new ResourceLocation(RunicGodsMod.MODID, "death");
    public static final ResourceLocation DRAIN_BOLT = new ResourceLocation(RunicGodsMod.MODID, "death/drain_bolt");
    public static final ResourceLocation WITHER_PULSE =
            new ResourceLocation(RunicGodsMod.MODID, "death/wither_pulse");

    private static final double DRAIN_DAMAGE_FRACTION = 1.0;
    private static final int DRAIN_WITHER_TICKS = 100;
    private static final float DRAIN_LIFESTEAL = 0.25F;
    private static final double PULSE_RADIUS = 4.0;
    private static final double PULSE_DAMAGE_FRACTION = 0.4;
    private static final int PULSE_WITHER_TICKS = 80;

    /** Hard ceiling on the mark, so a long fight cannot stack it out of readability. */
    private static final int MAX_MARK_STACKS = 10;
    /** How often the final phase's drain ticks. */
    private static final int DRAIN_INTERVAL_TICKS = 20;
    /** How often a new undead may be called up in the final phase. */
    private static final int SUMMON_INTERVAL_TICKS = 100;
    /** How far around the boss its undead are counted. */
    private static final double SUMMON_SEARCH_RADIUS = 24.0;
    /** Nearest and furthest a candle is planted from the boss. */
    private static final double CANDLE_MIN_DISTANCE = 4.0;
    private static final double CANDLE_MAX_DISTANCE = 9.0;

    private final List<BossAction> actions = List.of(
            new BossAction(DRAIN_BOLT, 25, 0, GodDefinition.SpellEntry.TRACKING_TARGET,
                    true, false, DeathProfile::castDrainBolt),
            new BossAction(WITHER_PULSE, 20, 0, GodDefinition.SpellEntry.TRACKING_NONE,
                    false, false, DeathProfile::castWitherPulse)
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

    /** Every hit brands its victim one step deeper. */
    @Override
    public void onBossDealtDamage(EncounterContext ctx, LivingEntity target, float amount) {
        addMark(target, ProfileSupport.encounterInt(ctx, "mark_duration_ticks", 600));
    }

    /** The candles go up as the fight opens; they are the players' way out of the mark. */
    @Override
    public void onEngage(EncounterContext ctx) {
        ServerLevel level = ctx.level();
        if (level == null) return;

        EncounterMemory memory = ctx.boss().getEncounterController().memory();
        if (hasStandingCandle(level, memory)) return;
        plantCandles(ctx, level, memory);
    }

    @Override
    public void onPhaseTransition(EncounterContext ctx) {
        ServerLevel level = ctx.level();
        if (level == null) return;
        EncounterMemory memory = ctx.boss().getEncounterController().memory();
        pruneCandles(level, memory);
        if (memory.candlePositions().isEmpty()) {
            plantCandles(ctx, level, memory);
        }
    }

    private static void plantCandles(EncounterContext ctx, ServerLevel level, EncounterMemory memory) {
        RandomSource random = level.getRandom();
        int count = ProfileSupport.encounterInt(ctx, "candle_count", 3);
        for (int i = 0; i < count; i++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double distance = CANDLE_MIN_DISTANCE
                    + random.nextDouble() * (CANDLE_MAX_DISTANCE - CANDLE_MIN_DISTANCE);
            double x = ctx.boss().getX() + Math.cos(angle) * distance;
            double z = ctx.boss().getZ() + Math.sin(angle) * distance;

            BlockPos spot = ProfileSupport.floorSpot(level, x, ctx.boss().getY(), z);
            if (spot == null) continue;
            if (TemporaryBossBlock.place(level, spot, ModBlocks.SOUL_CANDLE.get(), 0, ctx.boss())) {
                memory.candlePositions().add(spot);
                ProfileSupport.burst(ctx, Vec3.atCenterOf(spot), ParticleTypes.SOUL_FIRE_FLAME, 10);
            }
        }
        memory.putLong("death_last_candle_plant", level.getGameTime());
    }

    private static void pruneCandles(ServerLevel level, EncounterMemory memory) {
        memory.candlePositions().removeIf(pos -> level.hasChunkAt(pos)
                && !level.getBlockState(pos).is(ModBlocks.SOUL_CANDLE.get()));
    }

    private static boolean hasStandingCandle(ServerLevel level, EncounterMemory memory) {
        for (BlockPos pos : memory.candlePositions()) {
            if (level.hasChunkAt(pos) && level.getBlockState(pos).is(ModBlocks.SOUL_CANDLE.get())) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void tickArena(EncounterContext ctx) {
        ServerLevel level = ctx.level();
        if (level == null) return;

        EncounterMemory memory = ctx.boss().getEncounterController().memory();
        long now = level.getGameTime();

        tickCandles(ctx, level, memory, now);
        if (ctx.phaseIndex() == 1) {
            tickDrain(ctx, level, memory, now);
            tickSummons(ctx, level, memory, now);
        }
    }

    /** A standing candle keeps branding the arena on its own cadence. */
    private static void tickCandles(EncounterContext ctx, ServerLevel level, EncounterMemory memory,
                                    long now) {
        int interval = ProfileSupport.encounterInt(ctx, "candle_tick_interval", 100);
        long last = memory.getLong(EncounterMemory.LAST_CANDLE_TICK);
        if (last == 0L) {
            memory.putLong(EncounterMemory.LAST_CANDLE_TICK, now);
            return;
        }
        if (now - last < interval) return;
        memory.putLong(EncounterMemory.LAST_CANDLE_TICK, now);

        pruneCandles(level, memory);
        if (memory.candlePositions().isEmpty()) {
            int respawnInterval = ProfileSupport.encounterInt(ctx, "candle_respawn_interval_ticks", 600);
            long lastPlant = memory.getLong("death_last_candle_plant");
            if (lastPlant == 0L || now - lastPlant >= respawnInterval) {
                plantCandles(ctx, level, memory);
            }
            return;
        }
        if (!hasStandingCandle(level, memory)) return;

        int duration = ProfileSupport.encounterInt(ctx, "mark_duration_ticks", 600);
        for (Player player : ProfileSupport.arenaPlayers(ctx)) {
            addMark(player, duration);
        }
    }

    /** Final phase: a deep mark bleeds the player straight into the boss. */
    private static void tickDrain(EncounterContext ctx, ServerLevel level, EncounterMemory memory,
                                  long now) {
        long last = memory.getLong(EncounterMemory.LAST_DRAIN_TICK);
        if (last == 0L) {
            memory.putLong(EncounterMemory.LAST_DRAIN_TICK, now);
            return;
        }
        if (now - last < DRAIN_INTERVAL_TICKS) return;
        memory.putLong(EncounterMemory.LAST_DRAIN_TICK, now);

        int threshold = ProfileSupport.encounterInt(ctx, "drain_threshold", 3);
        float drain = (float) ProfileSupport.encounterDouble(ctx, "drain_per_second", 1.0);
        for (Player player : ProfileSupport.arenaPlayers(ctx)) {
            if (markStacks(player) < threshold) continue;
            player.hurt(ctx.boss().damageSources().magic(), drain);
            ctx.boss().heal(drain);
            ProfileSupport.burst(ctx, player.position(), ParticleTypes.SCULK_SOUL, 6);
        }
    }

    /** Final phase: the dead keep getting back up until the cap is met. */
    private static void tickSummons(EncounterContext ctx, ServerLevel level, EncounterMemory memory,
                                    long now) {
        long last = memory.getLong(EncounterMemory.LAST_SUMMON_TICK);
        if (last == 0L) {
            memory.putLong(EncounterMemory.LAST_SUMMON_TICK, now);
            return;
        }
        if (now - last < SUMMON_INTERVAL_TICKS) return;
        memory.putLong(EncounterMemory.LAST_SUMMON_TICK, now);

        GodBossEntity boss = ctx.boss();
        String tag = SummonExpiryHandler.SUMMON_TAG_PREFIX + boss.getUUID();
        int alive = 0;
        for (java.util.UUID id : memory.summons()) {
            if (level.getEntity(id) instanceof LivingEntity e && e.isAlive()) alive++;
        }
        if (alive >= Math.min(16, ProfileSupport.encounterInt(ctx, "summon_cap", 4))) return;

        RandomSource random = level.getRandom();
        EntityType<? extends Mob> type = random.nextBoolean() ? EntityType.ZOMBIE : EntityType.SKELETON;
        Mob undead = type.create(level);
        if (undead == null) return;

        double x = boss.getX() + (random.nextDouble() - 0.5) * 4.0;
        double z = boss.getZ() + (random.nextDouble() - 0.5) * 4.0;
        Vec3 safe = ProfileSupport.findSafeSpot(level, x, boss.getY(), z);
        if (safe == null) safe = boss.position();
        undead.moveTo(safe.x, safe.y, safe.z, random.nextFloat() * 360.0F, 0.0F);
        undead.setPersistenceRequired();
        SummonExpiryHandler.markSummon(undead, boss,
                ProfileSupport.encounterInt(ctx, "summon_lifetime_ticks", 600));
        if (ctx.target() != null) {
            undead.setTarget(ctx.target());
        }
        level.addFreshEntity(undead);
        ProfileSupport.burst(ctx, undead.position(), ParticleTypes.SCULK_SOUL, 12);
    }

    /**
     * A candle has been put out. Everyone in the arena sheds a stack, which is
     * the whole reason the candles are breakable in the first place.
     */
    public static void onCandleBroken(ServerLevel level, BlockPos pos) {
        GodBossEntity boss = TemporaryBossBlock.ownerOf(level, pos);
        if (boss == null) return;

        EncounterContext ctx = boss.getEncounterController().context();
        boss.getEncounterController().memory().candlePositions().remove(pos);
        for (Player player : ProfileSupport.arenaPlayers(ctx)) {
            removeMark(player);
        }
        boss.playAction("mortyss_mark_cast");
        level.playSound(null, pos, SoundEvents.CANDLE_EXTINGUISH, SoundSource.HOSTILE, 1.0F, 0.7F);
    }

    /** How many stacks of the mark an entity carries; 0 when it is unmarked. */
    public static int markStacks(LivingEntity entity) {
        MobEffectInstance instance = entity.getEffect(ModEffects.DEATH_MARK.get());
        return instance != null ? instance.getAmplifier() + 1 : 0;
    }

    /** Adds one stack and refreshes the mark's duration. */
    public static void addMark(LivingEntity entity, int durationTicks) {
        MobEffect mark = ModEffects.DEATH_MARK.get();
        int stacks = Math.min(markStacks(entity) + 1, MAX_MARK_STACKS);
        entity.addEffect(new MobEffectInstance(mark, durationTicks, stacks - 1));
    }

    /** Takes one stack back off, clearing the mark entirely at the last one. */
    public static void removeMark(LivingEntity entity) {
        MobEffect mark = ModEffects.DEATH_MARK.get();
        MobEffectInstance instance = entity.getEffect(mark);
        if (instance == null) return;

        int duration = instance.getDuration();
        int amplifier = instance.getAmplifier();
        // A weaker instance never overwrites a stronger one, so drop it first
        entity.removeEffect(mark);
        if (amplifier > 0) {
            entity.addEffect(new MobEffectInstance(mark, duration, amplifier - 1));
        }
    }

    /** Siphon: the damage it deals comes back to the boss as health. */
    private static void castDrainBolt(ActionContext ctx) {
        ServerLevel level = ctx.level();
        LivingEntity hit = ProfileSupport.hitScan(ctx, 1.4f);
        if (hit != null) {
            float damage = ProfileSupport.damage(ctx, DRAIN_DAMAGE_FRACTION);
            float before = hit.getHealth();
            hit.hurt(ctx.boss().damageSources().magic(), damage);
            hit.addEffect(new MobEffectInstance(MobEffects.WITHER, DRAIN_WITHER_TICKS, 0));
            ctx.boss().heal(Math.max(0, before - hit.getHealth()) * DRAIN_LIFESTEAL);
            ProfileSupport.burst(ctx, hit.position(), ParticleTypes.SCULK_SOUL, 16);
            ProfileSupport.burst(ctx, ctx.boss().position(), ProfileSupport.dust(ctx.domain(), 1.4f), 14);
        }

        level.playSound(null, ctx.boss().blockPosition(),
                SoundEvents.WITHER_SHOOT, SoundSource.HOSTILE, 0.8F, 1.1F);
    }

    /** Rot spreading outward from the boss itself. */
    private static void castWitherPulse(ActionContext ctx) {
        ServerLevel level = ctx.level();
        Vec3 center = ctx.boss().position();

        float damage = ProfileSupport.damage(ctx, PULSE_DAMAGE_FRACTION);
        for (LivingEntity victim : ProfileSupport.livingAround(ctx, center, PULSE_RADIUS)) {
            victim.hurt(ctx.boss().damageSources().magic(), damage);
            victim.addEffect(new MobEffectInstance(MobEffects.WITHER, PULSE_WITHER_TICKS, 0));
            ProfileSupport.burst(ctx, victim.position(), ParticleTypes.SCULK_SOUL, 10);
        }

        ProfileSupport.ring(ctx, center, PULSE_RADIUS, ProfileSupport.dust(ctx.domain(), 1.8f), 40);
        level.playSound(null, ctx.boss().blockPosition(),
                SoundEvents.WITHER_SHOOT, SoundSource.HOSTILE, 0.7F, 0.6F);
    }
}
