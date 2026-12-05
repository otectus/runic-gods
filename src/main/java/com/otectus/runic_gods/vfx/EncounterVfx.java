package com.otectus.runic_gods.vfx;

import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.network.ModNetwork;
import com.otectus.runic_gods.network.SemanticVfxPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.PacketDistributor;

/** Server-only semantic dispatch. No client classes, particle registry, or Lodestone types. */
public final class EncounterVfx {
    private EncounterVfx() {}

    public static void send(GodBossEntity boss, VfxEvent event, VfxShape shape, String ability,
                            Vec3 origin, Vec3 target, double radius, int durationTicks, boolean interruptible) {
        if (!(boss.level() instanceof ServerLevel level)) return;
        var definition = boss.getGodDefinition();
        send(level, boss.getId(), boss.getGodId(), definition == null ? "" : definition.divineDomain(),
                ability, boss.getEncounterController().state().name(), event, shape, origin, target, radius, durationTicks, interruptible);
    }

    public static void send(ServerLevel level, int ownerId, String god, String domain, String ability,
                            String state, VfxEvent event, VfxShape shape, Vec3 origin, Vec3 target,
                            double radius, int durationTicks, boolean interruptible) {
        Vec3 delta = target.subtract(origin);
        if (delta.lengthSqr() > 127 * 127) target = origin.add(delta.normalize().scale(127));
        var packet = new SemanticVfxPacket(ownerId, god, domain, ability, state, event, shape,
                origin, target, (float) Math.max(0, Math.min(VfxBounds.MAX_RADIUS, radius)),
                Math.max(1, Math.min(VfxBounds.MAX_DURATION, durationTicks)),
                VfxBounds.seed(level.getGameTime(), ownerId, ability), interruptible);
        ModNetwork.CHANNEL.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(
                origin.x, origin.y, origin.z, 96, level.dimension())), packet);
    }
}
