package com.otectus.runic_gods.network;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.GodRenderData;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

public class ModNetwork {
    private static final String PROTOCOL_VERSION = "8";

    public static final AtomicInteger TRACKING_SENDS = new AtomicInteger();

    public static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(PROTOCOL_VERSION);

        registrar.playToClient(SemanticVfxPacket.TYPE, SemanticVfxPacket.STREAM_CODEC, SemanticVfxPacket::handle);
        registrar.playToClient(SyncDivinityPacket.TYPE, SyncDivinityPacket.STREAM_CODEC, SyncDivinityPacket::handle);
        registrar.playToClient(PrayerProgressPacket.TYPE, PrayerProgressPacket.STREAM_CODEC, PrayerProgressPacket::handle);
        registrar.playToClient(PrayerStartPacket.TYPE, PrayerStartPacket.STREAM_CODEC, PrayerStartPacket::handle);
        registrar.playToClient(PrayerEndPacket.TYPE, PrayerEndPacket.STREAM_CODEC, PrayerEndPacket::handle);
        registrar.playToClient(BossVisualEffectPacket.TYPE, BossVisualEffectPacket.STREAM_CODEC, BossVisualEffectPacket::handle);
        registrar.playToClient(DivineVfxPacket.TYPE, DivineVfxPacket.STREAM_CODEC, DivineVfxPacket::handle);
        registrar.playToClient(PlayerAnimationPacket.TYPE, PlayerAnimationPacket.STREAM_CODEC, PlayerAnimationPacket::handle);
        registrar.playToClient(SyncGodRenderDataPacket.TYPE, SyncGodRenderDataPacket.STREAM_CODEC, SyncGodRenderDataPacket::handle);
        registrar.playToClient(ClientSessionResetPacket.TYPE, ClientSessionResetPacket.STREAM_CODEC, ClientSessionResetPacket::handle);
        registrar.playToClient(SyncDisplaySnapshotPacket.TYPE, SyncDisplaySnapshotPacket.STREAM_CODEC, SyncDisplaySnapshotPacket::handle);
        registrar.playToClient(StatusSnapshotPacket.TYPE, StatusSnapshotPacket.STREAM_CODEC, StatusSnapshotPacket::handle);
        registrar.playToClient(CodexPagePacket.TYPE, CodexPagePacket.STREAM_CODEC, CodexPagePacket::handle);
        registrar.playToClient(CosmeticParticlesPacket.TYPE, CosmeticParticlesPacket.STREAM_CODEC, CosmeticParticlesPacket::handle);
        registrar.playToClient(SiteMarkersPacket.TYPE, SiteMarkersPacket.STREAM_CODEC, SiteMarkersPacket::handle);
        registrar.playToClient(CeremonySyncPacket.TYPE, CeremonySyncPacket.STREAM_CODEC, CeremonySyncPacket::handle);

        registrar.playToServer(StatusRequestPacket.TYPE, StatusRequestPacket.STREAM_CODEC, StatusRequestPacket::handle);
        registrar.playToServer(CodexRequestPacket.TYPE, CodexRequestPacket.STREAM_CODEC, CodexRequestPacket::handle);
    }

    public static void requestCodexPage(String subject) {
        sendToServer(new CodexRequestPacket(subject));
    }

    public static void sendDisplaySnapshotTo(ServerPlayer player) {
        sendToPlayer(player, new SyncDisplaySnapshotPacket(com.otectus.runic_gods.status.StatusService.SESSION,
                com.otectus.runic_gods.data.DisplaySnapshot.current()));
    }

    public static void sendStatus(ServerPlayer player, boolean open) {
        sendToPlayer(player, new StatusSnapshotPacket(com.otectus.runic_gods.status.StatusService.build(player), open));
    }

    public static void sendGodRenderDataTo(ServerPlayer player) {
        Map<ResourceLocation, GodDefinition> gods = RunicGodsDataManager.getGods();
        Map<ResourceLocation, GodRenderData> renderData = new HashMap<>(gods.size());
        for (var entry : gods.entrySet()) {
            renderData.put(entry.getKey(), GodRenderData.from(entry.getValue()));
        }
        sendToPlayer(player, new ClientSessionResetPacket(ClientSessionResetPacket.Scope.SESSION));
        sendToPlayer(player, new SyncGodRenderDataPacket(renderData));
        sendDisplaySnapshotTo(player);
    }

    public static void broadcastGodRenderData() {
        Map<ResourceLocation, GodDefinition> gods = RunicGodsDataManager.getGods();
        Map<ResourceLocation, GodRenderData> renderData = new HashMap<>(gods.size());
        for (var entry : gods.entrySet()) {
            renderData.put(entry.getKey(), GodRenderData.from(entry.getValue()));
        }
        sendToAllPlayers(new ClientSessionResetPacket(ClientSessionResetPacket.Scope.DATA));
        sendToAllPlayers(new SyncGodRenderDataPacket(renderData));
        sendToAllPlayers(new SyncDisplaySnapshotPacket(com.otectus.runic_gods.status.StatusService.SESSION,
                com.otectus.runic_gods.data.DisplaySnapshot.current()));
    }

    public static void sendToPlayer(ServerPlayer player, CustomPacketPayload packet) {
        if (player == null || player.connection == null) {
            return;
        }
        TRACKING_SENDS.incrementAndGet();
        PacketDistributor.sendToPlayer(player, packet);
    }

    public static void sendToServer(CustomPacketPayload packet) {
        PacketDistributor.sendToServer(packet);
    }

    public static void sendToAllPlayers(CustomPacketPayload packet) {
        if (net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer() == null) {
            return;
        }
        PacketDistributor.sendToAllPlayers(packet);
    }

    public static void sendToTrackingAndSelf(ServerPlayer player, CustomPacketPayload packet) {
        if (player == null || player.connection == null) {
            return;
        }
        TRACKING_SENDS.incrementAndGet();
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, packet);
    }

    public static void sendToNear(net.minecraft.server.level.ServerLevel level,
                                  double x, double y, double z, double range,
                                  CustomPacketPayload packet) {
        double maxDistSq = range * range;
        for (ServerPlayer player : level.players()) {
            if (player.connection != null && player.distanceToSqr(x, y, z) <= maxDistSq) {
                TRACKING_SENDS.incrementAndGet();
                PacketDistributor.sendToPlayer(player, packet);
            }
        }
    }
}
