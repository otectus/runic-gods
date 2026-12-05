package com.otectus.runic_gods.client.particle;

import com.otectus.runic_gods.boss.BossPhase;
import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.client.vfx.DivineVfxEngine;
import com.otectus.runic_gods.network.SemanticVfxPacket;
import com.otectus.runic_gods.vfx.VfxBounds;
import com.otectus.runic_gods.vfx.VfxEvent;
import com.otectus.runic_gods.vfx.VfxShape;
import net.minecraft.client.multiplayer.ClientLevel;

/** Legacy entry point now routed to the same authored Lodestone language as combat and worship. */
public final class DomainParticleEmitter {
    private DomainParticleEmitter() {}

    public static void emit(ClientLevel level, GodBossEntity boss, String domain, BossPhase phase) {
        DivineVfxEngine.accept(new SemanticVfxPacket(boss.getId(), boss.getGodId(), domain, "ambient", phase.name(),
                VfxEvent.IDLE, VfxShape.POINT, boss.position(), boss.position(), .7f, 16,
                VfxBounds.seed(level.getGameTime(), boss.getId(), "ambient"), false));
    }
}
