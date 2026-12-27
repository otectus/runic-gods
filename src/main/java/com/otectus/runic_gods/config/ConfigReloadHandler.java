package com.otectus.runic_gods.config;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.apostasy.ScarEffectHandler;
import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * Re-derives what a configuration change affects on players who are already
 * online. Reloads arrive on the file-watcher thread, so the work is handed to
 * the server thread.
 */
@EventBusSubscriber(modid = RunicGodsMod.MODID, bus = EventBusSubscriber.Bus.MOD)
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
