package com.otectus.runic_gods.client;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.network.ClientSessionResetPacket;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;

/**
 * The one place every client-side cache is cleared.
 *
 * All of this mod's client state is static, so it outlives a world unload
 * unless something empties it: leaving a server and joining another would
 * otherwise show the first world's gods, boss set, prayer bar and screen
 * shake. Each cache is reset here rather than by its own listener, so a new
 * cache is a one-line addition instead of a leak nobody notices.
 */
@OnlyIn(Dist.CLIENT)
@EventBusSubscriber(modid = RunicGodsMod.MODID, value = Dist.CLIENT)
public final class ClientSessionState {

    private ClientSessionState() {
    }

    /** Drops everything: caches, tracked entities and in-flight screen state. */
    public static void resetSession() {
        ClientGodDataCache.clear();
        ClientStatus.reset();
        com.otectus.runic_gods.client.codex.ClientCodex.reset();
        resetLevel();
        com.otectus.runic_gods.client.vfx.VfxProfiles.clearResolved();
    }

    /**
     * Drops what belongs to the level being left: tracked avatars, their screen effects, effects and
     * markers placed in it, and the prayer bar. The server's god data, display names, status and codex
     * pages belong to the connection and stay.
     */
    public static void resetLevel() {
        ClientBossTracker.clear();
        ClientPrayerHandler.reset();
        BossFightScreenEffects.reset();
        com.otectus.runic_gods.client.vfx.DivineVfxEngine.reset();
        com.otectus.runic_gods.client.vfx.GroundMarkers.reset();
    }

    /** Drops only what the server owns and is about to resend. */
    public static void resetServerData() {
        ClientGodDataCache.clear();
        com.otectus.runic_gods.data.DisplaySnapshot.setClient(null);
        com.otectus.runic_gods.client.codex.ClientCodex.reset();
        com.otectus.runic_gods.client.vfx.DivineVfxEngine.reset();
        com.otectus.runic_gods.client.vfx.VfxProfiles.clearResolved();
    }

    public static void reset(ClientSessionResetPacket.Scope scope) {
        switch (scope) {
            case SESSION -> resetSession();
            case DATA -> resetServerData();
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        resetSession();
    }

    /**
     * A dimension change unloads the client level but keeps the connection, and the server resends only
     * the player's own divinity then - so clearing the whole session here left the HUD naming the patron
     * by its id, in the wrong colour, until the next login. Leaving a world logs out, which clears it all.
     */
    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (!event.getLevel().isClientSide()) return;
        resetLevel();
    }
}
