package com.otectus.runic_gods.client.render.boss;

import com.otectus.runic_gods.RunicGodsMod;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Client-only resource-pack lifecycle; cached misses must be retried after F3+T. */
@Mod.EventBusSubscriber(modid = RunicGodsMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class BossRenderResourceReload {
    private BossRenderResourceReload() { }

    @SubscribeEvent
    public static void register(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) manager -> {
            GodBossModel.clearResourceCache();
            GodBossEmissiveLayer.clearResourceCache();
            if (net.minecraftforge.fml.ModList.get().isLoaded("playeranimator")) {
                com.otectus.runic_gods.client.anim.PlayerAnimatorBridge.clearResourceCache();
            }
        });
    }
}
