package com.otectus.runic_gods.capability;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.network.ModNetwork;
import com.otectus.runic_gods.network.SyncDivinityPacket;
import com.otectus.runic_gods.worship.WorshipService;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

@EventBusSubscriber(modid = RunicGodsMod.MODID, bus = EventBusSubscriber.Bus.GAME)
public class CapabilityHandler {

    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        com.otectus.runic_gods.item.DivineCooldowns.copy(event.getOriginal(), event.getEntity());
        com.otectus.runic_gods.item.ability.impl.EntropyRotationAbility.copy(event.getOriginal(), event.getEntity());
        boolean death = event.isWasDeath();
        PlayerDivinityData oldData = PlayerDivinityCapability.getOrCreate(event.getOriginal());
        PlayerDivinityData newData = PlayerDivinityCapability.getOrCreate(event.getEntity());
        if (death) {
            WorshipService.copyForDeathClone(newData, oldData);
        } else {
            newData.copyFrom(oldData);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onPlayerLoggedInClock(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer serverPlayer && serverPlayer.getServer() != null) {
            PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(serverPlayer);
            data.getClock().beginSampling(serverPlayer.getServer().overworld().getGameTime());
            if (data.getLoadedSchema() < PlayerDivinityData.CURRENT_SCHEMA && data.hasWorshipHistory()) {
                com.otectus.runic_gods.worldstate.GodWorldState.get(serverPlayer.getServer()).markLegacyWorld();
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer serverPlayer) {
            // Send session reset + god render/display snapshots BEFORE divinity sync so
            // ClientSessionResetPacket(SESSION) never wipes the just-synced HUD state.
            ModNetwork.sendGodRenderDataTo(serverPlayer);
            syncToClient(serverPlayer);
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer serverPlayer && serverPlayer.getServer() != null) {
            PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(serverPlayer);
            data.getClock().sample(serverPlayer.getServer().overworld().getGameTime(), false);
            data.getClock().stopSampling();
        }
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer serverPlayer) {
            syncToClient(serverPlayer);
        }
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer serverPlayer) {
            syncToClient(serverPlayer);
        }
    }

    public static void syncToClient(ServerPlayer player) {
        PlayerDivinityCapability.get(player).ifPresent(data ->
                ModNetwork.sendToPlayer(player, new SyncDivinityPacket(
                        data.getChosenGodId(),
                        data.getFavor(),
                        data.getBlessingState(),
                        data.getCurrentTier(),
                        data.getLastOfferingEpochMs(),
                        data.getLastPrayerEpochMs(),
                        data.getScarData().getScarCount(),
                        data.getScarData().getTotalHealthReduction(),
                        com.otectus.runic_gods.status.HudState.of(player, data)
                )));
    }
}
