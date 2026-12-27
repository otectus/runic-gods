package com.otectus.runic_gods.data.loader;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.worship.WorshipCause;
import com.otectus.runic_gods.worship.WorshipService;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * What happens after a reload committed a new snapshot: every online player is
 * settled against the new definitions on the next server tick, which rebuilds
 * their blessing profile from the new compiled effects and syncs the result.
 * Nobody has to relog, and no stale modifier survives, because reconciliation
 * removes the old profile through the owned-effect ledger before applying the
 * new one.
 */
final class ContentReconciler {

    private ContentReconciler() {
    }

    static void afterCommit() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            // Initial load: nobody is online yet, and login settles everyone.
            return;
        }
        server.execute(() -> {
            int settled = 0;
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                try {
                    WorshipService.settle(player, WorshipCause.RELOAD);
                    settled++;
                } catch (RuntimeException e) {
                    RunicGodsMod.LOGGER.error("Could not reconcile {} after a data reload",
                            player.getName().getString(), e);
                }
            }
            if (settled > 0) {
                RunicGodsMod.LOGGER.info("runic_gods data: reconciled {} online player(s) with the new snapshot", settled);
            }
        });
    }
}
