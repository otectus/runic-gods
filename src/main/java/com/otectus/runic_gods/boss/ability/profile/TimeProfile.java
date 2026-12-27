package com.otectus.runic_gods.boss.ability.profile;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.boss.ability.ActionContext;
import com.otectus.runic_gods.boss.ability.BossAbilityProfile;
import com.otectus.runic_gods.boss.ability.BossAction;
import com.otectus.runic_gods.boss.encounter.EncounterContext;
import com.otectus.runic_gods.boss.encounter.EncounterMemory;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.particle.DivineGlyphs;
import com.otectus.runic_gods.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.Iterator;
import java.util.List;

/**
 * Chronyx's domain: nothing here bursts a player down, it takes their tempo
 * away so the rest of the fight lands.
 */
public class TimeProfile implements BossAbilityProfile {

    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "time");
    public static final ResourceLocation SLOW_BOLT = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "time/slow_bolt");
    public static final ResourceLocation SLOW_ZONE = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "time/slow_zone");
    public static final ResourceLocation CHRONO_ZONE = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "time/chrono_zone");

    private static final double BOLT_DAMAGE_FRACTION = 0.8;
    private static final int BOLT_SLOW_TICKS = 100;
    private static final float ZONE_RADIUS = 4.0F;
    private static final int ZONE_DURATION = 140;

    /** How often an echo's tell redraws its ring while it counts down. */
    private static final int TELL_RING_INTERVAL = 5;
    /** Points in an echo's ground ring. */
    private static final int TELL_RING_POINTS = 20;
    /** Below this speed a projectile is already crawling; slowing it would stop it dead. */
    private static final double MIN_SLOWED_SPEED = 0.05;
    /** Echoes landed this fight, so a rule test can see one without reading health. */
    public static final String FIRED_ECHOES = "fired_echoes";
    /** Round-robin cursor into the final phase's echo delay list. */
    private static final String ECHO_DELAY_INDEX = "echo_delay_index";
    /** Game time of the last chrono zone Chronyx dropped. */
    private static final String LAST_ZONE_TICK = "last_chrono_zone_tick";

    /**
     * The chrono zone. Rule-driven rather than part of the fallback table, so a
     * spell fallback never rolls it by accident.
     */
    private final BossAction chronoZone = new BossAction(CHRONO_ZONE, 20, 0,
            GodDefinition.SpellEntry.TRACKING_LOCKED_POSITION, false, false,
            TimeProfile::castChronoZone, "chronyx_echo_cast");

    private final List<BossAction> actions = List.of(
            BossAction.of(SLOW_BOLT, 12, 0, TimeProfile::castSlowBolt),
            new BossAction(SLOW_ZONE, 20, 0, GodDefinition.SpellEntry.TRACKING_LOCKED_POSITION,
                    false, false, TimeProfile::castSlowZone)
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

    /** Everything Chronyx does happens twice: the echo is filed the moment it lands. */
    @Override
    public void onActionExecuted(EncounterContext ctx, BossAction action, Vec3 impactPos) {
        ServerLevel level = ctx.level();
        if (level == null) return;
        var echoes = ctx.boss().getEncounterController().memory().marks(EncounterMemory.ECHOES);
        if (echoes.size() < 8) echoes.add(new EncounterMemory.TimedMark(impactPos,
                level.getGameTime() + Math.max(20, Math.min(1200, echoDelay(ctx)))));
    }

    @Override
    @Nullable
    public BossAction selectAction(EncounterContext ctx) {
        if (ctx.level() == null || ctx.target() == null) return null;
        EncounterMemory memory = ctx.boss().getEncounterController().memory();
        if (memory.getInt(EncounterMemory.PENDING_ACTION) != 1) return null;

        memory.putInt(EncounterMemory.PENDING_ACTION, 0);
        return chronoZone;
    }

    @Override
    public void tickArena(EncounterContext ctx) {
        ServerLevel level = ctx.level();
        if (level == null) return;

        EncounterMemory memory = ctx.boss().getEncounterController().memory();
        long now = level.getGameTime();

        tickEchoes(ctx, level, memory, now);
        tickZones(ctx, level, memory, now);
        scheduleZone(ctx, memory, now);
    }

    /**
     * The delay this echo lands on. The final phase walks the configured list
     * round-robin instead, so the echoes drift apart rather than share a beat.
     */
    private static int echoDelay(EncounterContext ctx) {
        int base = ProfileSupport.encounterInt(ctx, "echo_delay_ticks", 60);
        if (ctx.phaseIndex() != 1) return base;

        int[] delays = parseDelays(ProfileSupport.bossDef(ctx)
                .getEncounterString("phase2_echo_delays", "40,60,80"));
        if (delays.length == 0) return base;

        EncounterMemory memory = ctx.boss().getEncounterController().memory();
        int cursor = Math.floorMod(memory.getInt(ECHO_DELAY_INDEX), delays.length);
        memory.putInt(ECHO_DELAY_INDEX, cursor + 1);
        return delays[cursor];
    }

    /** Parses "40,60,80" into its ticks, dropping anything that is not a number. */
    private static int[] parseDelays(String raw) {
        String[] parts = raw.split(",");
        int[] parsed = new int[parts.length];
        int count = 0;
        for (String part : parts) {
            try {
                parsed[count] = Integer.parseInt(part.trim());
                count++;
            } catch (NumberFormatException ignored) {
                // A malformed entry simply does not contribute a delay
            }
        }
        return Arrays.copyOf(parsed, count);
    }

    /** Draws each echo's tell, then lands it on the spot the action resolved at. */
    private static void tickEchoes(EncounterContext ctx, ServerLevel level, EncounterMemory memory,
                                   long now) {
        int tell = ProfileSupport.encounterInt(ctx, "echo_tell_ticks", 15);
        double radius = ProfileSupport.encounterDouble(ctx, "echo_radius", 3.0);
        float damage = ProfileSupport.damage(ctx,
                ProfileSupport.encounterDouble(ctx, "echo_damage_mult", 0.6));

        Iterator<EncounterMemory.TimedMark> echoes =
                memory.marks(EncounterMemory.ECHOES).iterator();
        while (echoes.hasNext()) {
            EncounterMemory.TimedMark echo = echoes.next();
            long remaining = echo.due() - now;
            if (remaining < -5 || !level.hasChunkAt(BlockPos.containing(echo.pos()))) {
                echoes.remove();
                continue;
            }
            if (remaining > tell) continue;

            if (remaining > 0) {
                if (remaining == tell) {
                    com.otectus.runic_gods.vfx.EncounterVfx.send(ctx.boss(),
                            com.otectus.runic_gods.vfx.VfxEvent.TELEGRAPH, com.otectus.runic_gods.vfx.VfxShape.RING,
                            "time/echo", echo.pos(), echo.pos(), radius, tell, false);
                }
                // The ring is the whole counterplay: it says where, and when
                if (remaining % TELL_RING_INTERVAL == 0) {
                    ProfileSupport.ring(ctx, echo.pos(), radius,
                            ProfileSupport.dust(domain(ctx), 1.4f), TELL_RING_POINTS);
                    DivineGlyphs.spawn(level, echo.pos().add(0.0, 0.2, 0.0), godId(ctx), 3, 0.4);
                }
                continue;
            }

            fireEcho(ctx, level, echo.pos(), radius, damage);
            memory.addInt(FIRED_ECHOES, 1);
            echoes.remove();
        }
    }

    /** The echo itself: the same beat again, on the spot, for a fraction of the damage. */
    private static void fireEcho(EncounterContext ctx, ServerLevel level, Vec3 center,
                                 double radius, float damage) {
        AABB area = new AABB(center, center).inflate(radius);
        for (Player player : level.getEntitiesOfClass(Player.class, area,
                p -> p.isAlive() && !p.isSpectator() && !p.isCreative()
                        && p.position().distanceToSqr(center) <= radius * radius)) {
            player.hurt(ctx.boss().damageSources().magic(), damage);
        }

        ProfileSupport.ring(ctx, center, radius, ProfileSupport.dust(domain(ctx), 1.8f), 32);
        DivineGlyphs.spawn(level, center.add(0.0, 0.5, 0.0), godId(ctx), 8, 0.6);
        // Delayed impacts must not replace the boss's current action animation.
        level.playSound(null, BlockPos.containing(center), ModSounds.telegraph(godId(ctx)),
                SoundSource.HOSTILE, 0.8F, 1.5F);
    }

    /** A live zone drags every projectile that is not the boss's own down to a crawl. */
    private static void tickZones(EncounterContext ctx, ServerLevel level, EncounterMemory memory,
                                  long now) {
        List<EncounterMemory.TimedMark> zones = memory.marks(EncounterMemory.SLOW_ZONES);
        if (zones.isEmpty()) return;

        zones.removeIf(zone -> zone.due() <= now);
        if (ctx.boss().tickCount % 4 != 0) return;
        double radius = ProfileSupport.encounterDouble(ctx, "slow_zone_radius", ZONE_RADIUS);
        double factor = ProfileSupport.encounterDouble(ctx, "projectile_slow_factor", 0.5);

        for (EncounterMemory.TimedMark zone : zones) {
            AABB area = new AABB(zone.pos(), zone.pos()).inflate(radius);
            for (Projectile projectile : level.getEntitiesOfClass(Projectile.class, area)) {
                if (projectile.getOwner() == ctx.boss()) continue;
                Vec3 motion = projectile.getDeltaMovement();
                if (motion.length() <= MIN_SLOWED_SPEED) continue;
                if (projectile.position().distanceToSqr(zone.pos()) > radius * radius) continue;
                double slowedSpeed = Math.max(MIN_SLOWED_SPEED, motion.length() * Math.pow(factor, 4));
                projectile.setDeltaMovement(motion.normalize().scale(slowedSpeed));
                projectile.hurtMarked = true;
            }
        }
    }

    /** Queues the next chrono zone once its interval has run out. */
    private static void scheduleZone(EncounterContext ctx, EncounterMemory memory, long now) {
        int interval = ProfileSupport.encounterInt(ctx, "slow_zone_interval_ticks", 300);
        long last = memory.getLong(LAST_ZONE_TICK);
        if (last == 0L) {
            memory.putLong(LAST_ZONE_TICK, now);
            return;
        }
        if (now - last >= interval) {
            memory.putLong(LAST_ZONE_TICK, now);
            memory.putInt(EncounterMemory.PENDING_ACTION, 1);
        }
    }

    /**
     * A stalled patch that also holds arrows back: the cloud slows whoever stands
     * in it, and the recorded zone slows whatever flies through it.
     */
    private static void castChronoZone(ActionContext ctx) {
        ServerLevel level = ctx.level();
        Vec3 center = ctx.lockedPos();
        GodDefinition.BossDefinition def = ctx.god() != null
                ? ctx.god().boss() : GodDefinition.BossDefinition.defaultBoss();

        float radius = (float) def.getEncounterDouble("slow_zone_radius", ZONE_RADIUS);
        int duration = def.getEncounterInt("slow_zone_duration_ticks", ZONE_DURATION);

        ProfileSupport.spawnZone(ctx, center, radius, duration,
                new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, duration, 1));
        ProfileSupport.ring(ctx, center, radius, ProfileSupport.dust(ctx.domain(), 1.6f), 32);

        ctx.boss().getEncounterController().memory().marks(EncounterMemory.SLOW_ZONES)
                .add(new EncounterMemory.TimedMark(center, level.getGameTime() + duration));

        level.playSound(null, ctx.boss().blockPosition(),
                SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 0.8F, 0.6F);
    }

    /** This boss's domain, for the tell dust. */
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

    /** Hit-scan that chills whoever it strikes down to a crawl. */
    private static void castSlowBolt(ActionContext ctx) {
        ServerLevel level = ctx.level();
        LivingEntity hit = ProfileSupport.hitScan(ctx, 1.4f);
        if (hit != null) {
            hit.hurt(ctx.boss().damageSources().magic(), ProfileSupport.damage(ctx, BOLT_DAMAGE_FRACTION));
            hit.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, BOLT_SLOW_TICKS, 1));
            ProfileSupport.burst(ctx, hit.position(), ProfileSupport.dust(ctx.domain(), 1.4f), 18);
        }

        level.playSound(null, ctx.boss().blockPosition(),
                SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 0.9F, 1.4F);
    }

    /** A stalled patch of ground that keeps slowing anything standing in it. */
    private static void castSlowZone(ActionContext ctx) {
        ServerLevel level = ctx.level();
        Vec3 center = ctx.lockedPos();

        ProfileSupport.spawnZone(ctx, center, ZONE_RADIUS, ZONE_DURATION,
                new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ZONE_DURATION, 1));
        ProfileSupport.ring(ctx, center, ZONE_RADIUS, ProfileSupport.dust(ctx.domain(), 1.6f), 32);

        level.playSound(null, ctx.boss().blockPosition(),
                SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 0.8F, 0.7F);
    }
}
