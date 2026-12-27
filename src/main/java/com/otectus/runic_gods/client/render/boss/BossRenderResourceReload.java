package com.otectus.runic_gods.client.render.boss;

import com.otectus.runic_gods.RunicGodsMod;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;

/** Client-only resource-pack lifecycle; cached misses must be retried after F3+T. */
@EventBusSubscriber(modid = RunicGodsMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class BossRenderResourceReload {
    private BossRenderResourceReload() { }

    @SubscribeEvent
    public static void register(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) manager -> {
            GodBossModel.clearResourceCache();
            GodBossEmissiveLayer.clearResourceCache();
            if (net.neoforged.fml.ModList.get().isLoaded("playeranimator")) {
                com.otectus.runic_gods.client.anim.PlayerAnimatorBridge.clearResourceCache();
            }
        });
    }
}
