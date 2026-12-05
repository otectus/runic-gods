package com.otectus.runic_gods.compat.jade;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.compat.IntegrationRegistry;
import net.minecraftforge.fml.loading.FMLEnvironment;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;

/**
 * Jade: what a monument or a ruined idol tells anyone who looks at it - its
 * god, its keeper, who may worship there and whether the viewer may. Built
 * from the block's public client data only; nobody's favor, cooldowns or
 * trial is shown. Discovered by Jade's own scan, so client classes are loaded
 * reflectively only when {@code FMLEnvironment.dist.isClient()}.
 */
@WailaPlugin
public final class RunicGodsJadePlugin implements IWailaPlugin {

    private static final String CLIENT_PROVIDERS = "com.otectus.runic_gods.client.compat.jade.JadeClientProviders";

    @Override
    public void registerClient(IWailaClientRegistration registration) {
        if (!IntegrationRegistry.mayHook(IntegrationRegistry.Integration.JADE) || !FMLEnvironment.dist.isClient()) {
            return;
        }
        try {
            Class.forName(CLIENT_PROVIDERS)
                    .getMethod("register", IWailaClientRegistration.class)
                    .invoke(null, registration);
        } catch (Throwable t) {
            RunicGodsMod.LOGGER.warn("[RunicGods] Failed to register client Jade providers: {}", t.getMessage());
        }
    }
}
