package com.otectus.runic_gods.capability;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.network.ModNetwork;
import com.otectus.runic_gods.network.SyncDivinityPacket;
import com.otectus.runic_gods.worship.WorshipService;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = RunicGodsMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class CapabilityHandler {

    @SubscribeEvent
    public static void onAttachCapabilities(AttachCapabilitiesEvent<Entity> event) {
        if (event.getObject() instanceof Player) {
            if (!event.getObject().getCapability(PlayerDivinityCapability.DIVINITY).isPresent()) {
                event.addCapability(PlayerDivinityCapability.ID, new PlayerDivinityCapability());
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        com.otectus.runic_gods.item.DivineCooldowns.copy(event.getOriginal(), event.getEntity());
        com.otectus.runic_gods.item.ability.impl.EntropyRotationAbility.copy(event.getOriginal(), event.getEntity());
        boolean death = event.isWasDeath();
        if (death) {
            event.getOriginal().reviveCaps();
        }
        // Forge copies no capability on either clone path: the player who leaves
        // the End through its exit portal is a new entity too, and used to come
        // back with no god, no favor and no scars.
        event.getOriginal().getCapability(PlayerDivinityCapability.DIVINITY).ifPresent(oldData -> {
            event.getEntity().getCapability(PlayerDivinityCapability.DIVINITY).ifPresent(newData -> {
                if (death) {
                    // The transaction owns what a death carries over.
                    WorshipService.copyForDeathClone(newData, oldData);
                } else {
                    newData.copyFrom(oldData);
                }
            });
        });
        if (death) {
            event.getOriginal().invalidateCaps();
        }
    }

    /**
     * Starts the play-time clock (offline time is never counted) and notes a
     * pre-0.3.0 record, which keeps the world on the Classic profile under AUTO.
     * Runs before the other login handlers so their first settlement already
     * samples from here.
     */
    @SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.HIGH)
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

    /** Banks the last stretch of play time and stops the clock while the player is away. */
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
        player.getCapability(PlayerDivinityCapability.DIVINITY).ifPresent(data -> {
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
            ));
        });
    }

    @Mod.EventBusSubscriber(modid = RunicGodsMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static class ModEvents {
        @SubscribeEvent
        public static void onRegisterCapabilities(RegisterCapabilitiesEvent event) {
            event.register(PlayerDivinityData.class);
        }
    }
}
