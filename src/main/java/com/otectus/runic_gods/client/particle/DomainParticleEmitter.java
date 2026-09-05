package com.otectus.runic_gods.client.particle;

import com.otectus.runic_gods.boss.BossPhase;
import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.client.ParticleBudget;
import com.otectus.runic_gods.registry.ModParticles;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import org.joml.Vector3f;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Per-school ambient particle emission strategies for god bosses.
 * Each school has a unique visual pattern that reflects its magical theme.
 * Particle counts scale with boss phase: IDLE=baseline, COMBAT=1.5x, ENRAGED=2.5x.
 */
public final class DomainParticleEmitter {

    private DomainParticleEmitter() {}

    public static void emit(ClientLevel level, GodBossEntity boss, String domain, BossPhase phase) {
        if (!ParticleBudget.allowCosmetic()) return;

        int tick = boss.tickCount;
        double x = boss.getX();
        double y = boss.getY();
        double z = boss.getZ();
        ThreadLocalRandom rng = ThreadLocalRandom.current();

        switch (domain.toLowerCase()) {
            case "holy" -> emitHoly(level, tick, x, y, z, phase, rng);
            case "fire" -> emitFire(level, tick, x, y, z, phase, rng);
            case "ice" -> emitIce(level, tick, x, y, z, phase, rng);
            case "lightning" -> emitLightning(level, tick, x, y, z, phase, rng);
            case "blood" -> emitBlood(level, tick, x, y, z, phase, rng);
            case "nature" -> emitNature(level, tick, x, y, z, phase, rng);
            case "ender" -> emitEnder(level, tick, x, y, z, phase, rng);
            case "eldritch" -> emitEldritch(level, tick, x, y, z, phase, rng);
            case "evocation" -> emitEvocation(level, tick, x, y, z, phase, rng);
        }
    }

    private static int spawnInterval(int baseInterval, BossPhase phase) {
        return switch (phase) {
            case IDLE -> baseInterval;
            case COMBAT -> Math.max(1, (int) (baseInterval / 1.5));
            case ENRAGED -> Math.max(1, (int) (baseInterval / 2.5));
        };
    }

    // ---- HOLY: Golden double helix with light flashes ----
    private static void emitHoly(ClientLevel level, int tick, double x, double y, double z,
                                  BossPhase phase, ThreadLocalRandom rng) {
        if (tick % spawnInterval(4, phase) != 0) return;

        double radius = 0.6;
        double heightRange = 2.5;
        double progress = (tick * 0.08) % (Math.PI * 2);

        // Two helix strands 180 degrees apart
        for (int strand = 0; strand < 2; strand++) {
            double angle = progress + strand * Math.PI;
            double height = ((tick * 0.04 + strand * 0.5) % 1.0) * heightRange;
            double px = x + Math.cos(angle) * radius;
            double pz = z + Math.sin(angle) * radius;
            level.addParticle(ParticleTypes.END_ROD, px, y + height, pz, 0, 0.01, 0);
        }

        // Occasional bright flash at head level
        if (tick % 80 == 0) {
            level.addParticle(ModParticles.DIVINE_BURST.get(), x, y + 2.0, z, 0, 0.02, 0);
        }
    }

    // ---- FIRE: Swirling embers + trailing smoke ----
    private static void emitFire(ClientLevel level, int tick, double x, double y, double z,
                                  BossPhase phase, ThreadLocalRandom rng) {
        if (tick % spawnInterval(3, phase) != 0) return;

        double radius = 0.5;
        double px = x + rng.nextDouble(-radius, radius);
        double py = y + rng.nextDouble(0.2, 1.8);
        double pz = z + rng.nextDouble(-radius, radius);

        // Rising ember
        level.addParticle(ParticleTypes.FLAME, px, py, pz,
                rng.nextDouble(-0.01, 0.01), rng.nextDouble(0.03, 0.06), rng.nextDouble(-0.01, 0.01));

        // Trailing smoke (slightly behind/below)
        if (tick % 6 == 0) {
            level.addParticle(ParticleTypes.SMOKE, px, py - 0.15, pz, 0, 0.01, 0);
        }

        // Enraged: lava drips at feet
        if (phase == BossPhase.ENRAGED && tick % 10 == 0) {
            level.addParticle(ParticleTypes.LAVA,
                    x + rng.nextDouble(-0.4, 0.4), y + 0.1, z + rng.nextDouble(-0.4, 0.4),
                    0, 0, 0);
        }
    }

    // ---- ICE: Slow orbit snowflakes + frost mist puffs ----
    private static void emitIce(ClientLevel level, int tick, double x, double y, double z,
                                 BossPhase phase, ThreadLocalRandom rng) {
        if (tick % spawnInterval(5, phase) != 0) return;

        double angle = tick * 0.03 + rng.nextDouble(0, Math.PI * 2);
        double radius = 0.8;
        double px = x + Math.cos(angle) * radius;
        double py = y + 0.5 + rng.nextDouble(0, 1.5);
        double pz = z + Math.sin(angle) * radius;

        level.addParticle(ParticleTypes.SNOWFLAKE, px, py, pz,
                rng.nextDouble(-0.005, 0.005), -0.01, rng.nextDouble(-0.005, 0.005));

        // Frost mist puff at feet
        if (tick % 40 == 0) {
            var dustColor = new DustParticleOptions(new Vector3f(0.8f, 0.9f, 1.0f), 1.0f);
            for (int i = 0, n = ParticleBudget.scale(3); i < n; i++) {
                level.addParticle(dustColor,
                        x + rng.nextDouble(-0.5, 0.5), y + 0.1, z + rng.nextDouble(-0.5, 0.5),
                        rng.nextDouble(-0.02, 0.02), 0.01, rng.nextDouble(-0.02, 0.02));
            }
        }
    }

    // ---- LIGHTNING: Erratic sparks + brief arc lines ----
    private static void emitLightning(ClientLevel level, int tick, double x, double y, double z,
                                       BossPhase phase, ThreadLocalRandom rng) {
        if (tick % spawnInterval(3, phase) != 0) return;

        double radius = 1.2;
        double px = x + rng.nextDouble(-radius, radius);
        double py = y + rng.nextDouble(0.3, 2.2);
        double pz = z + rng.nextDouble(-radius, radius);

        // Erratic spark with high random velocity
        level.addParticle(ParticleTypes.ELECTRIC_SPARK, px, py, pz,
                rng.nextDouble(-0.15, 0.15), rng.nextDouble(-0.05, 0.1), rng.nextDouble(-0.15, 0.15));

        // Brief arc: 3-4 sparks in a line between two random points
        if (tick % 20 == 0) {
            double ax = x + rng.nextDouble(-0.8, 0.8);
            double ay = y + rng.nextDouble(0.5, 2.0);
            double az = z + rng.nextDouble(-0.8, 0.8);
            double bx = x + rng.nextDouble(-0.8, 0.8);
            double by = y + rng.nextDouble(0.5, 2.0);
            double bz = z + rng.nextDouble(-0.8, 0.8);
            for (int i = 0, n = ParticleBudget.scale(4); i < n; i++) {
                double t = i / 3.0;
                level.addParticle(ParticleTypes.ELECTRIC_SPARK,
                        ax + (bx - ax) * t, ay + (by - ay) * t, az + (bz - az) * t,
                        0, 0, 0);
            }
        }
    }

    // ---- BLOOD: Rising crimson drops that fall back ----
    private static void emitBlood(ClientLevel level, int tick, double x, double y, double z,
                                   BossPhase phase, ThreadLocalRandom rng) {
        if (tick % spawnInterval(5, phase) != 0) return;

        double offset = 0.6;
        double px = x + rng.nextDouble(-offset, offset);
        double pz = z + rng.nextDouble(-offset, offset);

        // Crimson drop rising then falling
        level.addParticle(ParticleTypes.DAMAGE_INDICATOR,
                px, y + 0.8 + rng.nextDouble(0, 0.5), pz,
                rng.nextDouble(-0.005, 0.005), 0.02, rng.nextDouble(-0.005, 0.005));

        // Supplementary crimson dust
        if (tick % 8 == 0) {
            var crimsonDust = new DustParticleOptions(new Vector3f(0.7f, 0.0f, 0.0f), 0.8f);
            level.addParticle(crimsonDust,
                    x + rng.nextDouble(-0.4, 0.4), y + 1.0 + rng.nextDouble(0, 0.6),
                    z + rng.nextDouble(-0.4, 0.4),
                    0, -0.02, 0);
        }
    }

    // ---- NATURE: Gentle orbit + leaf sparkles ----
    private static void emitNature(ClientLevel level, int tick, double x, double y, double z,
                                    BossPhase phase, ThreadLocalRandom rng) {
        if (tick % spawnInterval(5, phase) != 0) return;

        double angle = tick * 0.05;
        double radius = 1.0;
        double px = x + Math.cos(angle) * radius;
        double py = y + 0.8 + rng.nextDouble(0, 1.0);
        double pz = z + Math.sin(angle) * radius;

        level.addParticle(ParticleTypes.SPORE_BLOSSOM_AIR, px, py, pz, 0, -0.005, 0);

        // Green aura supplement
        if (tick % 8 == 0) {
            level.addParticle(ModParticles.DIVINE_AURA.get(),
                    x + rng.nextDouble(-0.7, 0.7), y + 0.5 + rng.nextDouble(0, 1.0),
                    z + rng.nextDouble(-0.7, 0.7),
                    0, 0.005, 0);
        }

        // Leaf sparkle
        if (tick % 30 == 0) {
            level.addParticle(ParticleTypes.HAPPY_VILLAGER,
                    x + rng.nextDouble(-1.0, 1.0), y + 1.0 + rng.nextDouble(0, 1.0),
                    z + rng.nextDouble(-1.0, 1.0),
                    0, 0, 0);
        }
    }

    // ---- ENDER: Implosion — particles spawn at distance, drift inward ----
    private static void emitEnder(ClientLevel level, int tick, double x, double y, double z,
                                   BossPhase phase, ThreadLocalRandom rng) {
        if (tick % spawnInterval(4, phase) != 0) return;

        // Particles appear at distance and drift toward center
        double dist = 0.8 + rng.nextDouble(0, 0.7);
        double angle = rng.nextDouble(0, Math.PI * 2);
        double spawnX = x + Math.cos(angle) * dist;
        double spawnZ = z + Math.sin(angle) * dist;
        double spawnY = y + 0.5 + rng.nextDouble(0, 1.5);

        // Velocity points toward entity center
        double vx = (x - spawnX) * 0.04;
        double vy = (y + 1.0 - spawnY) * 0.02;
        double vz = (z - spawnZ) * 0.04;

        level.addParticle(ParticleTypes.REVERSE_PORTAL, spawnX, spawnY, spawnZ, vx, vy, vz);

        // Counter-point: outward portal particle from center
        if (tick % 15 == 0) {
            level.addParticle(ParticleTypes.PORTAL, x, y + 1.0, z,
                    rng.nextDouble(-0.1, 0.1), rng.nextDouble(-0.05, 0.1), rng.nextDouble(-0.1, 0.1));
        }

        // Random teleport shimmer at distance
        if (rng.nextFloat() < 0.05f) {
            level.addParticle(ParticleTypes.REVERSE_PORTAL,
                    x + rng.nextDouble(-3, 3), y + rng.nextDouble(0, 2.5), z + rng.nextDouble(-3, 3),
                    0, 0, 0);
        }
    }

    // ---- ELDRITCH: Lissajous orbit (non-repeating spiraling paths) ----
    private static void emitEldritch(ClientLevel level, int tick, double x, double y, double z,
                                      BossPhase phase, ThreadLocalRandom rng) {
        if (tick % spawnInterval(4, phase) != 0) return;

        // Lissajous curve: irrational frequency ratios create non-repeating paths
        double t = tick * 0.04;
        double baseRadius = 0.6 + 0.3 * Math.sin(t * 0.03);
        double px = x + Math.sin(t * 0.07) * baseRadius;
        double py = y + 1.0 + 0.5 * Math.sin(t * 0.05);
        double pz = z + Math.cos(t * 0.11) * baseRadius;

        level.addParticle(ParticleTypes.SCULK_SOUL, px, py, pz, 0, 0.005, 0);

        // Supplementary soul wisps
        if (tick % 7 == 0) {
            level.addParticle(ParticleTypes.SOUL,
                    x + rng.nextDouble(-0.5, 0.5), y + 0.3 + rng.nextDouble(0, 1.5),
                    z + rng.nextDouble(-0.5, 0.5),
                    rng.nextDouble(-0.01, 0.01), 0.01, rng.nextDouble(-0.01, 0.01));
        }
    }

    // ---- EVOCATION: Floating runes + ascending arcane symbols ----
    private static void emitEvocation(ClientLevel level, int tick, double x, double y, double z,
                                       BossPhase phase, ThreadLocalRandom rng) {
        if (tick % spawnInterval(4, phase) != 0) return;

        // Orbiting runes at head height
        double angle = tick * 0.08;
        double radius = 0.7;
        double px = x + Math.cos(angle) * radius;
        double pz = z + Math.sin(angle) * radius;

        level.addParticle(ModParticles.DIVINE_RUNE.get(), px, y + 1.8, pz, 0, 0.003, 0);

        // Ascending witch particles from hands
        if (tick % 6 == 0) {
            double handOffset = (tick % 12 < 6) ? -0.4 : 0.4;
            level.addParticle(ParticleTypes.WITCH,
                    x + handOffset, y + 1.2, z, 0, 0.02, 0);
        }

        // Enchant spiral from feet
        if (tick % 8 == 0) {
            double spiralAngle = tick * 0.15;
            level.addParticle(ParticleTypes.ENCHANT,
                    x + Math.cos(spiralAngle) * 0.5, y + 0.1, z + Math.sin(spiralAngle) * 0.5,
                    0, 0.05, 0);
        }
    }
}
