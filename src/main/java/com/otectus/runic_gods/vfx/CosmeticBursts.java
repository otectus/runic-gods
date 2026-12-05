package com.otectus.runic_gods.vfx;

import com.otectus.runic_gods.network.CosmeticParticlesPacket;
import com.otectus.runic_gods.network.ModNetwork;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.PacketDistributor;

/**
 * Server-side dispatch for the mod's decorative vanilla-sprite bursts: ritual
 * feedback, growth sparkles, ritual aura rings and an avatar's departure. Each
 * call sends one {@link CosmeticParticlesPacket} to players within
 * {@link #RANGE} blocks instead of one vanilla particle packet per point, so
 * every client applies its own particle tier, switches and shared budget.
 * No client classes.
 */
public final class CosmeticBursts {

    /** How far a decorative burst is sent; each client culls further by its own VFX distance. */
    public static final double RANGE = 96;

    private CosmeticBursts() {
    }

    /** {@code count} particles scattered over {@code spread} blocks around {@code at}, drifting at {@code speed}. */
    public static void burst(ServerLevel level, CosmeticCategory category, int owner, ParticleOptions particle, Vec3 at,
                             int count, double spread, double speed) {
        send(level, new CosmeticParticlesPacket(category, false, owner, particle, at,
                (float) Math.min(VfxBounds.MAX_RADIUS, spread), (float) speed,
                Math.min(CosmeticParticlesPacket.MAX_COUNT, count)));
    }

    /** {@code points} particles evenly round a ring of {@code radius} blocks at {@code center}. */
    public static void ring(ServerLevel level, CosmeticCategory category, int owner, ParticleOptions particle, Vec3 center,
                            double radius, int points) {
        send(level, new CosmeticParticlesPacket(category, true, owner, particle, center,
                (float) Math.min(VfxBounds.MAX_RADIUS, radius), 0f, Math.min(CosmeticParticlesPacket.MAX_COUNT, points)));
    }

    private static void send(ServerLevel level, CosmeticParticlesPacket packet) {
        Vec3 at = packet.center();
        ModNetwork.CHANNEL.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(
                at.x, at.y, at.z, RANGE, level.dimension())), packet);
    }
}
