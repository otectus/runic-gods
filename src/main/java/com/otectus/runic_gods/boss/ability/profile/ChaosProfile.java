package com.otectus.runic_gods.boss.ability.profile;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.boss.ability.ActionContext;
import com.otectus.runic_gods.boss.ability.BossAbilityProfile;
import com.otectus.runic_gods.boss.ability.BossAbilityRegistry;
import com.otectus.runic_gods.boss.ability.BossAction;
import com.otectus.runic_gods.boss.encounter.EncounterContext;
import com.otectus.runic_gods.boss.encounter.EncounterMemory;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.particle.DivineGlyphOptions;
import com.otectus.runic_gods.particle.DivineGlyphs;
import com.otectus.runic_gods.registry.ModSounds;
import com.otectus.runic_gods.util.DomainColors;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Umbriel's domain. The randomness is deliberately bounded: the bolt only ever
 * rolls one of the four known domain bolts, so a player can still learn every
 * outcome it has.
 */
public class ChaosProfile implements BossAbilityProfile {

    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "chaos");
    public static final ResourceLocation RANDOM_BOLT = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "chaos/random_bolt");
    public static final ResourceLocation BLINK = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "chaos/blink");

    /** The fixed set the random bolt draws from - every entry is a bounded, known effect. */
    public static final List<ResourceLocation> BOLT_POOL = List.of(
            TimeProfile.SLOW_BOLT,
            OrderProfile.DECREE_BOLT,
            DeathProfile.DRAIN_BOLT,
            ArcanaProfile.MAGIC_BOLT
    );

    private static final double BLINK_MIN_DISTANCE = 4.0;
    private static final double BLINK_MAX_DISTANCE = 7.0;
    private static final int BLINK_SPEED_TICKS = 60;

    /** Reach of the entropy slash's cone. */
    private static final double SLASH_RANGE = 3.0;
    /** How wide the slash cone opens: the dot product a victim's bearing has to clear. */
    private static final double SLASH_CONE_DOT = 0.5;
    /** Reach of the upheaval. */
    private static final double UPHEAVAL_RADIUS = 3.0;
    /** Sideways spacing of the three glyphs in a revealed sequence. */
    private static final double REVEAL_SPACING = 0.6;

    /** The drawn components, stored as their pool index plus one; 0 is none. */
    private static final String SEQUENCE_SLOT = "chaos_sequence_";
    /** How far into the current sequence the fight is. */
    private static final String SEQUENCE_STEP = "chaos_sequence_step";
    /** Game time the current sequence was revealed. */
    private static final String LAST_SEQUENCE_TICK = "last_chaos_sequence_tick";

    private final List<BossAction> actions = List.of(
            BossAction.of(RANDOM_BOLT, 15, 0, ChaosProfile::castRandomBolt),
            new BossAction(BLINK, 10, 0, GodDefinition.SpellEntry.TRACKING_NONE,
                    false, false, ChaosProfile::castBlink)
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

    @Override
    @Nullable
    public BossAction selectAction(EncounterContext ctx) {
        ServerLevel level = ctx.level();
        if (level == null || ctx.target() == null) return null;

        EncounterMemory memory = ctx.boss().getEncounterController().memory();
        long now = level.getGameTime();
        boolean drawn = memory.getInt(SEQUENCE_SLOT + 0) != 0;

        if (!drawn || memory.getInt(SEQUENCE_STEP) >= ChaosSequencer.SEQUENCE_LENGTH) {
            int interval = ProfileSupport.encounterInt(ctx, "sequence_interval_ticks", 160);
            if (drawn && now - memory.getLong(LAST_SEQUENCE_TICK) < interval) return null;
            beginSequence(ctx, level, memory, now);
        }

        int step = memory.getInt(SEQUENCE_STEP);
        memory.putInt(SEQUENCE_STEP, step + 1);
        String component = componentAt(memory, step);
        // Do not whiff close-range cone/burst components when the target is far across the arena.
        double distSq = ctx.boss().distanceToSqr(ctx.target());
        if (("entropy_slash".equals(component) && distSq > 5.5 * 5.5)
                || ("entropy_burst".equals(component) && distSq > 6.0 * 6.0)) {
            component = "chaos_bolt";
        }
        return componentAction(ctx, component);
    }

    /** Draws the next three components and shows them, in order, over Umbriel. */
    private static void beginSequence(EncounterContext ctx, ServerLevel level, EncounterMemory memory,
                                      long now) {
        long encounterSeed = memory.getLong("chaos_seed");
        if (encounterSeed == 0) {
            encounterSeed = ctx.boss().getRandom().nextLong();
            memory.putLong("chaos_seed", encounterSeed);
        }
        long seed = encounterSeed ^ memory.addInt("chaos_sequence_number", 1) * 0x9E3779B97F4A7C15L;
        List<String> sequence = ChaosSequencer.nextSequence(RandomSource.create(seed), ctx.phaseIndex());
        List<String> pool = ChaosSequencer.PHASE2_POOL;

        for (int i = 0; i < sequence.size(); i++) {
            memory.putInt(SEQUENCE_SLOT + i, pool.indexOf(sequence.get(i)) + 1);
        }
        memory.putInt(SEQUENCE_STEP, 0);
        memory.putLong(LAST_SEQUENCE_TICK, now);

        // One glyph sprite per component, so the order can be read off the reveal
        Vec3 above = ctx.boss().position().add(0.0, ctx.boss().getBbHeight() + 0.6, 0.0);
        int color = DomainColors.getVfxShadeRGB(domain(ctx));
        for (int i = 0; i < sequence.size(); i++) {
            DivineGlyphs.spawn(level, above.add((i - 1) * REVEAL_SPACING, 0.0, 0.0),
                    new DivineGlyphOptions(pool.indexOf(sequence.get(i)), color), 4, 0.1);
        }

        ctx.boss().playAction("umbriel_sequence_reveal");
        level.playSound(null, ctx.boss().blockPosition(), ModSounds.telegraph(godId(ctx)),
                SoundSource.HOSTILE, 1.0F, 1.0F);
    }

    /** The component filed in a sequence slot, or the first of the pool if none is. */
    private static String componentAt(EncounterMemory memory, int slot) {
        int stored = memory.getInt(SEQUENCE_SLOT + slot);
        if (stored <= 0 || stored > ChaosSequencer.PHASE2_POOL.size()) {
            return ChaosSequencer.BASE_POOL.get(0);
        }
        return ChaosSequencer.PHASE2_POOL.get(stored - 1);
    }

    /** Builds a component's action from its constant stat row. */
    private static BossAction componentAction(EncounterContext ctx, String component) {
        ChaosSequencer.ComponentStats stats = ChaosSequencer.STATS.get(component);
        int telegraph = stats != null ? stats.telegraphTicks() : 12;
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "chaos/" + component);

        return switch (component) {
            case "chaos_bolt" -> new BossAction(id, telegraph, 0,
                    GodDefinition.SpellEntry.TRACKING_TARGET, false, false,
                    ChaosProfile::castChaosBolt, "umbriel_sequence_reveal");
            case "blink_step" -> new BossAction(id, telegraph, 0,
                    GodDefinition.SpellEntry.TRACKING_TARGET, false, false,
                    ChaosProfile::castBlinkStep, "umbriel_sequence_reveal");
            case "upheaval" -> new BossAction(id, telegraph, 0,
                    GodDefinition.SpellEntry.TRACKING_LOCKED_POSITION, false, false,
                    ChaosProfile::castUpheaval, "umbriel_sequence_reveal");
            case "entropy_burst" -> new BossAction(id, telegraph, 0,
                    GodDefinition.SpellEntry.TRACKING_NONE, false, false,
                    ChaosProfile::castEntropyBurst, "umbriel_sequence_reveal");
            default -> new BossAction(id, telegraph, 0,
                    GodDefinition.SpellEntry.TRACKING_TARGET, false, false,
                    ChaosProfile::castEntropySlash, "umbriel_sequence_reveal");
        };
    }

    /** The cone in front of Umbriel, on the component's own multiplier. */
    private static void castEntropySlash(ActionContext ctx) {
        ServerLevel level = ctx.level();
        float damage = ProfileSupport.damage(ctx, mult(ctx, "slash_damage_mult", 1.0));
        Vec3 facing = ctx.boss().getLookAngle();
        Vec3 flat = new Vec3(facing.x, 0.0, facing.z);
        if (flat.lengthSqr() > 1.0E-4) {
            flat = flat.normalize();
        }

        for (LivingEntity victim : ProfileSupport.livingAround(ctx, ctx.boss().position(), SLASH_RANGE)) {
            Vec3 bearing = victim.position().subtract(ctx.boss().position());
            Vec3 flatBearing = new Vec3(bearing.x, 0.0, bearing.z);
            if (flatBearing.lengthSqr() < 1.0E-4
                    || flatBearing.normalize().dot(flat) >= SLASH_CONE_DOT) {
                victim.hurt(ctx.boss().damageSources().mobAttack(ctx.boss()), damage);
                ProfileSupport.burst(ctx, victim.position(),
                        ProfileSupport.dust(ctx.domain(), 1.4f), 12);
            }
        }

        level.playSound(null, ctx.boss().blockPosition(),
                SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 1.0F, 0.8F);
    }

    /** A straight line of unmade matter. */
    private static void castChaosBolt(ActionContext ctx) {
        ServerLevel level = ctx.level();
        LivingEntity hit = ProfileSupport.hitScan(ctx, 1.4f);
        if (hit != null) {
            hit.hurt(ctx.boss().damageSources().magic(),
                    ProfileSupport.damage(ctx, mult(ctx, "bolt_damage_mult", 0.8)));
            ProfileSupport.burst(ctx, hit.position(), ProfileSupport.dust(ctx.domain(), 1.4f), 18);
        }

        level.playSound(null, ctx.boss().blockPosition(),
                SoundEvents.ILLUSIONER_CAST_SPELL, SoundSource.HOSTILE, 0.9F, 0.9F);
    }

    /** A short step to a fresh angle, at the component's own fixed range, staying inside the arena. */
    private static void castBlinkStep(ActionContext ctx) {
        ServerLevel level = ctx.level();
        Vec3 anchor = ProfileSupport.center(ctx);
        double range = ctx.god() != null
                ? ctx.god().boss().getEncounterDouble("blink_range", 5.0) : 5.0;
        var targeting = ctx.boss().getEncounterController().targeting();

        Vec3 destination = null;
        for (int attempt = 0; attempt < 8; attempt++) {
            double angle = level.getRandom().nextDouble() * Math.PI * 2;
            Vec3 candidate = ProfileSupport.findSafeSpot(level,
                    anchor.x + Math.cos(angle) * range, anchor.y, anchor.z + Math.sin(angle) * range);
            if (candidate != null && targeting.inside(candidate)
                    && level.hasChunkAt(net.minecraft.core.BlockPos.containing(candidate))
                    && level.noCollision(ctx.boss(), ctx.boss().getBoundingBox().move(candidate.subtract(ctx.boss().position())))) {
                destination = candidate;
                break;
            }
        }
        if (destination == null) return;

        ProfileSupport.burst(ctx, ctx.boss().position(), ParticleTypes.REVERSE_PORTAL, 20);
        ctx.boss().teleportTo(destination.x, destination.y, destination.z);
        ProfileSupport.burst(ctx, destination, ParticleTypes.REVERSE_PORTAL, 20);

        level.playSound(null, ctx.boss().blockPosition(),
                SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1.0F, 0.9F);
    }

    /** The ground comes up under the aimed spot. */
    private static void castUpheaval(ActionContext ctx) {
        ServerLevel level = ctx.level();
        Vec3 center = ctx.lockedPos();
        float damage = ProfileSupport.damage(ctx, mult(ctx, "upheaval_damage_mult", 0.4));
        double lift = ctx.god() != null
                ? ctx.god().boss().getEncounterDouble("upheaval_lift", 1.0) : 1.0;

        for (LivingEntity victim : ProfileSupport.livingAround(ctx, center, UPHEAVAL_RADIUS)) {
            victim.hurt(ctx.boss().damageSources().mobAttack(ctx.boss()), damage);
            Vec3 motion = victim.getDeltaMovement();
            victim.setDeltaMovement(motion.x, lift, motion.z);
            victim.hurtMarked = true;
        }

        ProfileSupport.ring(ctx, center, UPHEAVAL_RADIUS, ProfileSupport.dust(ctx.domain(), 1.6f), 28);
        level.playSound(null, ctx.boss().blockPosition(),
                SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 0.6F, 0.8F);
    }

    /** The final phase's extra piece: everything around Umbriel at once. */
    private static void castEntropyBurst(ActionContext ctx) {
        ServerLevel level = ctx.level();
        Vec3 center = ctx.boss().position();
        double radius = ctx.god() != null
                ? ctx.god().boss().getEncounterDouble("burst_radius", 4.0) : 4.0;
        float damage = ProfileSupport.damage(ctx, mult(ctx, "burst_damage_mult", 0.7));

        for (LivingEntity victim : ProfileSupport.livingAround(ctx, center, radius)) {
            victim.hurt(ctx.boss().damageSources().magic(), damage);
            Vec3 push = victim.position().subtract(center);
            victim.knockback(0.8, -push.x, -push.z);
        }

        ProfileSupport.ring(ctx, center, radius, ProfileSupport.dust(ctx.domain(), 1.8f), 40);
        level.playSound(null, ctx.boss().blockPosition(),
                SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 0.6F, 1.4F);
    }

    /** A component's damage multiplier, read from the god's own encounter block. */
    private static double mult(ActionContext ctx, String key, double defaultValue) {
        return ctx.god() != null ? ctx.god().boss().getEncounterDouble(key, defaultValue) : defaultValue;
    }

    /** This boss's domain, for the reveal colour. */
    private static String domain(EncounterContext ctx) {
        return ctx.boss().getGodDefinition() != null
                ? ctx.boss().getGodDefinition().divineDomain() : "";
    }

    /** This boss's god id, or null when it is unbound. */
    @Nullable
    private static ResourceLocation godId(EncounterContext ctx) {
        String id = ctx.boss().getGodId();
        return id.isEmpty() ? null : ResourceLocation.parse(id);
    }

    /** Rolls one of the four pooled bolts and fires it with this boss's context. */
    private static void castRandomBolt(ActionContext ctx) {
        RandomSource random = ctx.level().getRandom();
        ResourceLocation pick = BOLT_POOL.get(random.nextInt(BOLT_POOL.size()));

        BossAction bolt = BossAbilityRegistry.findAction(pick);
        if (bolt == null) {
            RunicGodsMod.LOGGER.warn("Chaos bolt pool references unregistered action '{}'", pick);
            return;
        }
        bolt.execute().accept(ctx);
    }

    /** Steps the boss to a fresh angle on the fight and speeds it up on arrival, strictly inside the arena. */
    private static void castBlink(ActionContext ctx) {
        ServerLevel level = ctx.level();
        Vec3 anchor = ProfileSupport.center(ctx);
        RandomSource random = level.getRandom();
        var targeting = ctx.boss().getEncounterController().targeting();

        Vec3 destination = null;
        for (int attempt = 0; attempt < 8; attempt++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double distance = BLINK_MIN_DISTANCE + random.nextDouble() * (BLINK_MAX_DISTANCE - BLINK_MIN_DISTANCE);
            double x = anchor.x + Math.cos(angle) * distance;
            double z = anchor.z + Math.sin(angle) * distance;

            Vec3 candidate = ProfileSupport.findSafeSpot(level, x, anchor.y, z);
            if (candidate != null && targeting.inside(candidate)
                    && level.hasChunkAt(net.minecraft.core.BlockPos.containing(candidate))
                    && level.noCollision(ctx.boss(), ctx.boss().getBoundingBox().move(candidate.subtract(ctx.boss().position())))) {
                destination = candidate;
                break;
            }
        }
        if (destination == null) return;

        ProfileSupport.burst(ctx, ctx.boss().position(), ParticleTypes.REVERSE_PORTAL, 24);
        ctx.boss().teleportTo(destination.x, destination.y, destination.z);
        ProfileSupport.burst(ctx, destination, ParticleTypes.REVERSE_PORTAL, 24);
        ctx.boss().addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, BLINK_SPEED_TICKS, 0));

        level.playSound(null, ctx.boss().blockPosition(),
                SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1.0F, 0.8F);
    }
}
