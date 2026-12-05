package com.otectus.runic_gods.client;

import com.otectus.runic_gods.client.vfx.DivineVfxEngine;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.network.DivineVfxPacket;
import com.otectus.runic_gods.network.SemanticVfxPacket;
import com.otectus.runic_gods.vfx.VfxBounds;
import com.otectus.runic_gods.vfx.VfxEvent;
import com.otectus.runic_gods.vfx.VfxShape;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/** Worship uses the same domain language and emission budget as encounters. */
public final class DivineVfxHandler {
    private DivineVfxHandler() {}

    public static void handleVfx(DivineVfxPacket.VfxType type, double x, double y, double z,
                                  String domain, int intensity) {
        if (!RunicGodsConfig.COMMON.worshipVfxEnabled.get()) return;
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        VfxEvent event = switch (type) {
            case OFFERING_ACCEPTED -> VfxEvent.OFFERING;
            case BINDING_COMPLETE -> VfxEvent.BINDING;
            case TIER_UP -> VfxEvent.TIER_UP;
            case APOSTASY_COMPLETE, APOSTASY_TRIAL_START -> VfxEvent.APOSTASY;
            case PRAYER_COMPLETE -> VfxEvent.PRAYER;
            case CURSE_LIFTED -> VfxEvent.CURSE_LIFTED;
        };
        Vec3 origin = new Vec3(x, y, z);
        DivineVfxEngine.accept(new SemanticVfxPacket(-1, "", domain, type.name().toLowerCase(java.util.Locale.ROOT), "",
                event, VfxShape.RING, origin, origin, event == VfxEvent.TIER_UP ? 1.8f : .8f, 30,
                VfxBounds.seed(level.getGameTime(), -1, type.name()), false));
        // Sound feedback is independent of particle budget and therefore remains on MINIMAL.
        var sound = switch (type) {
            case OFFERING_ACCEPTED -> SoundEvents.EXPERIENCE_ORB_PICKUP;
            case BINDING_COMPLETE, CURSE_LIFTED -> SoundEvents.TOTEM_USE;
            case TIER_UP -> SoundEvents.PLAYER_LEVELUP;
            case APOSTASY_COMPLETE -> SoundEvents.WARDEN_HEARTBEAT;
            case APOSTASY_TRIAL_START -> SoundEvents.WARDEN_NEARBY_CLOSER;
            case PRAYER_COMPLETE -> SoundEvents.AMETHYST_BLOCK_CHIME;
        };
        level.playLocalSound(x, y, z, sound, SoundSource.PLAYERS, .65f,
                type == DivineVfxPacket.VfxType.TIER_UP ? .7f + Math.min(4, intensity) * .1f : 1f, false);
    }
}
