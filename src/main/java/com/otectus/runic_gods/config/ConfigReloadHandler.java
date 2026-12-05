package com.otectus.runic_gods.config;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.apostasy.ScarEffectHandler;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.server.ServerLifecycleHooks;

/**
 * Re-derives what a configuration change affects on players who are already
 * online. Reloads arrive on the file-watcher thread, so the work is handed to
 * the server thread.
 */
@Mod.EventBusSubscriber(modid = RunicGodsMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ConfigReloadHandler {

    private ConfigReloadHandler() {
    }

    @SubscribeEvent
    public static void onReload(ModConfigEvent.Reloading event) {
        if (!RunicGodsMod.MODID.equals(event.getConfig().getModId())
                || event.getConfig().getType() == ModConfig.Type.CLIENT) {
            return;
        }
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null) {
            server.execute(() -> ScarEffectHandler.recomputeAll(server));
        }
    }
}
