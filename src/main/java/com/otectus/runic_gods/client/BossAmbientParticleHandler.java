package com.otectus.runic_gods.client;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.client.particle.DomainParticleEmitter;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.data.GodRenderData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Client-side tick handler that spawns domain-themed ambient particles
 * around nearby god boss entities. Purely cosmetic — no server packets.
 */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = RunicGodsMod.MODID, value = Dist.CLIENT)
public class BossAmbientParticleHandler {

    private static final double MAX_RENDER_DIST_SQ = 48.0 * 48.0;

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!RunicGodsConfig.COMMON.bossAmbientParticlesEnabled.get()) return;
        if (!RunicGodsConfig.CLIENT.ambientEffectsEnabled.get()) return;
        if (!ParticleBudget.allowCosmetic()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.isPaused()) return;

        ClientLevel level = mc.level;

        for (GodBossEntity boss : ClientBossTracker.bosses()) {
            if (boss.isRemoved()) {
                ClientBossTracker.bosses().remove(boss);
                continue;
            }
            if (boss.level() != level) continue;
            if (!boss.isAlive() || boss.isEmerging()) continue;
            if (boss.distanceToSqr(mc.player) > MAX_RENDER_DIST_SQ) continue;
            if ((boss.tickCount + boss.getId()) % 16 != 0) continue;

            GodRenderData data = boss.getGodRenderData();
            if (data == null) continue;

            DomainParticleEmitter.emit(level, boss, data.divineDomain(), boss.getCurrentPhase());
        }
    }
}
