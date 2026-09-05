package com.otectus.runic_gods.client;

import com.otectus.runic_gods.animation.PlayerAnimationType;
import com.otectus.runic_gods.capability.BlessingState;
import com.otectus.runic_gods.capability.DivineTier;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.data.GodRenderData;
import com.otectus.runic_gods.network.BossVisualEffectPacket;
import com.otectus.runic_gods.network.DivineVfxPacket;
import com.otectus.runic_gods.network.PlayerAnimationPacket;
import com.otectus.runic_gods.network.PrayerEndPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;
import java.util.UUID;

/**
 * Single entry point for the client half of every packet handler. Packet classes
 * are loaded on both dists, so they reach this class only through
 * {@code DistExecutor.unsafeRunWhenOn(Dist.CLIENT, ...)} and never import it.
 */
public final class ClientPacketHooks {

    private ClientPacketHooks() {
    }

    public static void handleDivinity(String godId, float favor, BlessingState blessingState,
                                      DivineTier currentTier, long lastOfferingEpochMs,
                                      long lastPrayerEpochMs, int scarCount, float totalHealthReduction) {
        var player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        player.getCapability(PlayerDivinityCapability.DIVINITY).ifPresent(data -> {
            data.setChosenGodId(godId);
            data.setFavor(favor);
            data.setBlessingState(blessingState);
            data.setCurrentTier(currentTier);
            data.setLastOfferingEpochMs(lastOfferingEpochMs);
            data.setLastPrayerEpochMs(lastPrayerEpochMs);
        });
        // Store scar info in persistent data for client-side rendering
        player.getPersistentData().putInt("runic_gods:scar_count", scarCount);
        player.getPersistentData().putFloat("runic_gods:scar_health_reduction", totalHealthReduction);
    }

    public static void handleBossVisualEffect(BossVisualEffectPacket.EffectType type,
                                              double x, double y, double z, String domain) {
        BossFightScreenEffects.handleEffect(type, x, y, z, domain);
    }

    public static void handleDivineVfx(DivineVfxPacket.VfxType type, double x, double y, double z,
                                       String domain, int intensity) {
        DivineVfxHandler.handleVfx(type, x, y, z, domain, intensity);
    }

    public static void handlePlayerAnimation(UUID targetPlayerId, PlayerAnimationType animationType,
                                             PlayerAnimationPacket.Action action) {
        PlayerAnimationHandler.handleAnimation(targetPlayerId, animationType, action);
    }

    public static void handleGodRenderData(Map<ResourceLocation, GodRenderData> data) {
        ClientGodDataCache.update(data);
    }

    public static void handlePrayerStart(long startServerTick, int durationTicks) {
        ClientPrayerHandler.handlePrayerStart(startServerTick, durationTicks);
    }

    public static void handlePrayerProgress(boolean isPraying, float progress, int remainingSeconds) {
        ClientPrayerHandler.handlePrayerProgress(isPraying, progress, remainingSeconds);
    }

    public static void handlePrayerEnd(PrayerEndPacket.Reason reason) {
        ClientPrayerHandler.handlePrayerEnd(reason);
    }
}
