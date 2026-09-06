package com.otectus.runic_gods.network;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.GodRenderData;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

public class ModNetwork {
    private static final String PROTOCOL_VERSION = "3";

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(RunicGodsMod.MODID, "main"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals
    );

    private static int packetId = 0;

    /**
     * Counts per-player packet sends. Test hook only - GameTests use it to prove
     * that a path (e.g. boss reload) emits no client packets.
     */
    public static final AtomicInteger TRACKING_SENDS = new AtomicInteger();

    public static void register() {
        CHANNEL.registerMessage(
                packetId++,
                SyncDivinityPacket.class,
                SyncDivinityPacket::encode,
                SyncDivinityPacket::decode,
                SyncDivinityPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT)
        );

        CHANNEL.registerMessage(
                packetId++,
                PrayerProgressPacket.class,
                PrayerProgressPacket::encode,
                PrayerProgressPacket::decode,
                PrayerProgressPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT)
        );

        CHANNEL.registerMessage(
                packetId++,
                PrayerStartPacket.class,
                PrayerStartPacket::encode,
                PrayerStartPacket::decode,
                PrayerStartPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT)
        );

        CHANNEL.registerMessage(
                packetId++,
                PrayerEndPacket.class,
                PrayerEndPacket::encode,
                PrayerEndPacket::decode,
                PrayerEndPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT)
        );

        CHANNEL.registerMessage(
                packetId++,
                BossVisualEffectPacket.class,
                BossVisualEffectPacket::encode,
                BossVisualEffectPacket::decode,
                BossVisualEffectPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT)
        );

        CHANNEL.registerMessage(
                packetId++,
                DivineVfxPacket.class,
                DivineVfxPacket::encode,
                DivineVfxPacket::decode,
                DivineVfxPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT)
        );

        CHANNEL.registerMessage(
                packetId++,
                PlayerAnimationPacket.class,
                PlayerAnimationPacket::encode,
                PlayerAnimationPacket::decode,
                PlayerAnimationPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT)
        );

        CHANNEL.registerMessage(
                packetId++,
                SyncGodRenderDataPacket.class,
                SyncGodRenderDataPacket::encode,
                SyncGodRenderDataPacket::decode,
                SyncGodRenderDataPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT)
        );
    }

    /**
     * Sends god render data to a specific player. Called on login and data reload.
     */
    public static void sendGodRenderDataTo(ServerPlayer player) {
        Map<ResourceLocation, GodDefinition> gods = RunicGodsDataManager.getGods();
        Map<ResourceLocation, GodRenderData> renderData = new HashMap<>(gods.size());
        for (var entry : gods.entrySet()) {
            renderData.put(entry.getKey(), GodRenderData.from(entry.getValue()));
        }
        sendToPlayer(player, new SyncGodRenderDataPacket(renderData));
    }

    /**
     * Broadcasts god render data to all online players. Called on data reload.
     */
    public static void broadcastGodRenderData() {
        Map<ResourceLocation, GodDefinition> gods = RunicGodsDataManager.getGods();
        Map<ResourceLocation, GodRenderData> renderData = new HashMap<>(gods.size());
        for (var entry : gods.entrySet()) {
            renderData.put(entry.getKey(), GodRenderData.from(entry.getValue()));
        }
        sendToAllPlayers(new SyncGodRenderDataPacket(renderData));
    }

    public static void sendToPlayer(ServerPlayer player, Object packet) {
        TRACKING_SENDS.incrementAndGet();
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }

    public static void sendToServer(Object packet) {
        CHANNEL.sendToServer(packet);
    }

    public static void sendToAllPlayers(Object packet) {
        CHANNEL.send(PacketDistributor.ALL.noArg(), packet);
    }

    public static void sendToTrackingAndSelf(ServerPlayer player, Object packet) {
        TRACKING_SENDS.incrementAndGet();
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player), packet);
    }
}
