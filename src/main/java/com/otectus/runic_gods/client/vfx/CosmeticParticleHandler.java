package com.otectus.runic_gods.client.vfx;

import com.otectus.runic_gods.client.ParticleBudget;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.network.CosmeticParticlesPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * Expands a decorative burst or ring from the server under this client's own
 * rules: its category's switch, the particle tier with Minecraft's setting,
 * the cosmetic distance and the per-tick budget shared with every other
 * cosmetic emitter. A ritual aura whose ring is not drawn - switched off,
 * Minimal, or cut by the budget - keeps a dashed line marker, so the area it
 * covers stays visible.
 */
public final class CosmeticParticleHandler {

    /** Fewer points than this no longer read as a ring. */
    private static final int MIN_RING_POINTS = 6;
    /** Read-only measurement counters for {@code /runic_vfx_stats}. */
    private static long received, requested, emitted, markers;

    private CosmeticParticleHandler() {
    }

    public static void accept(CosmeticParticlesPacket packet) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null) return;
        received++;
        requested += packet.count();
        Vec3 center = packet.center();
        double distance = Math.sqrt(mc.player.distanceToSqr(center));
        double reach = RunicGodsConfig.CLIENT.vfxDistance.get() + (packet.ring() ? packet.size() : 0);
        if (distance > reach) return;
        int granted = 0;
        int scaled = 0;
        if (enabled(packet) && ParticleBudget.allowCosmetic()) {
            scaled = ParticleBudget.scale(packet.count());
            // Decoration halves beyond 24 blocks and quarters beyond 48, as the semantic engine's does.
            if (distance > 48) scaled /= 4; else if (distance > 24) scaled /= 2;
            granted = ParticleBudget.claim(level.getGameTime(), packet.owner(), scaled);
            emitted += granted;
            if (packet.ring()) ring(level, packet, granted); else burst(level, packet, granted);
        }
        if (packet.ring() && (granted < MIN_RING_POINTS || granted < scaled / 2)) {
            markers++;
            GroundMarkers.zone(packet.owner(), center, packet.size());
        }
    }

    /** {bursts and rings received, particles they asked for, particles made, dashed markers drawn instead}. */
    public static long[] counters() {
        return new long[]{received, requested, emitted, markers};
    }

    public static void resetCounters() {
        received = requested = emitted = markers = 0;
    }

    private static boolean enabled(CosmeticParticlesPacket packet) {
        return switch (packet.category()) {
            case RITUAL -> RunicGodsConfig.COMMON.worshipVfxEnabled.get();
            case AURA -> RunicGodsConfig.CLIENT.persistentArenaEffectsEnabled.get();
            case DEPARTURE -> true;
        };
    }

    /** Scattered like a vanilla particle packet: gaussian offsets over the spread, gaussian drift at the speed. */
    private static void burst(ClientLevel level, CosmeticParticlesPacket packet, int count) {
        RandomSource random = level.random;
        Vec3 c = packet.center();
        for (int i = 0; i < count; i++) {
            level.addParticle(packet.particle(), true,
                    c.x + random.nextGaussian() * packet.size(), c.y + random.nextGaussian() * packet.size(),
                    c.z + random.nextGaussian() * packet.size(), random.nextGaussian() * packet.speed(),
                    random.nextGaussian() * packet.speed(), random.nextGaussian() * packet.speed());
        }
    }

    /** Evenly round the ring, however many points the budget allowed. */
    private static void ring(ClientLevel level, CosmeticParticlesPacket packet, int points) {
        Vec3 c = packet.center();
        for (int i = 0; i < points; i++) {
            double angle = Math.PI * 2 * i / points;
            level.addParticle(packet.particle(), true, c.x + Math.cos(angle) * packet.size(), c.y,
                    c.z + Math.sin(angle) * packet.size(), 0, 0, 0);
        }
    }
}
