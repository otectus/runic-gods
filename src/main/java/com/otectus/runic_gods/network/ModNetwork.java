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
    /**
     * 5: compact semantic VFX and synchronized datapack presentation profiles.
     * 6: display snapshot, private status snapshots and their request, HUD state in the divinity sync,
     *    server-written codex pages and their request.
     * 7: decorative particle bursts expanded under each client's own settings and budget, and the
     *    Challenge Rite's site markers.
     * 8: Living Pantheon ceremony sync and expanded HUD state (Sanguine Pact, Entropy outcome, quests, omens).
     */
    private static final String PROTOCOL_VERSION = "8";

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
        CHANNEL.registerMessage(packetId++, SemanticVfxPacket.class, SemanticVfxPacket::encode,
                SemanticVfxPacket::decode, SemanticVfxPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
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

        CHANNEL.registerMessage(
                packetId++,
                ClientSessionResetPacket.class,
                ClientSessionResetPacket::encode,
                ClientSessionResetPacket::decode,
                ClientSessionResetPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT)
        );
        CHANNEL.registerMessage(packetId++, SyncDisplaySnapshotPacket.class, SyncDisplaySnapshotPacket::encode,
                SyncDisplaySnapshotPacket::decode, SyncDisplaySnapshotPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(packetId++, StatusSnapshotPacket.class, StatusSnapshotPacket::encode,
                StatusSnapshotPacket::decode, StatusSnapshotPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(packetId++, StatusRequestPacket.class, StatusRequestPacket::encode,
                StatusRequestPacket::decode, StatusRequestPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(packetId++, CodexPagePacket.class, CodexPagePacket::encode,
                CodexPagePacket::decode, CodexPagePacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(packetId++, CodexRequestPacket.class, CodexRequestPacket::encode,
                CodexRequestPacket::decode, CodexRequestPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(packetId++, CosmeticParticlesPacket.class, CosmeticParticlesPacket::encode,
                CosmeticParticlesPacket::decode, CosmeticParticlesPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(packetId++, SiteMarkersPacket.class, SiteMarkersPacket::encode,
                SiteMarkersPacket::decode, SiteMarkersPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(packetId++, CeremonySyncPacket.class, CeremonySyncPacket::encode,
                CeremonySyncPacket::decode, CeremonySyncPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    /** A codex page request from this client. */
    public static void requestCodexPage(String subject) {
        CHANNEL.sendToServer(new CodexRequestPacket(subject));
    }

    /** The sanitized display view of the pantheon, for one player. */
    public static void sendDisplaySnapshotTo(ServerPlayer player) {
        sendToPlayer(player, new SyncDisplaySnapshotPacket(com.otectus.runic_gods.status.StatusService.SESSION,
                com.otectus.runic_gods.data.DisplaySnapshot.current()));
    }

    /** Opens (or refreshes) a player's status screen with a fresh snapshot. */
    public static void sendStatus(ServerPlayer player, boolean open) {
        sendToPlayer(player, new StatusSnapshotPacket(com.otectus.runic_gods.status.StatusService.build(player), open));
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
        // The client's caches are static: a player joining a second world would
        // otherwise render the first world's pantheon until this arrives.
        sendToPlayer(player, new ClientSessionResetPacket(ClientSessionResetPacket.Scope.SESSION));
        sendToPlayer(player, new SyncGodRenderDataPacket(renderData));
        sendDisplaySnapshotTo(player);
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
        // Drop the superseded snapshot before the replacement lands.
        sendToAllPlayers(new ClientSessionResetPacket(ClientSessionResetPacket.Scope.DATA));
        sendToAllPlayers(new SyncGodRenderDataPacket(renderData));
        sendToAllPlayers(new SyncDisplaySnapshotPacket(com.otectus.runic_gods.status.StatusService.SESSION,
                com.otectus.runic_gods.data.DisplaySnapshot.current()));
    }

    public static void sendToPlayer(ServerPlayer player, Object packet) {
        // A player with no connection - a fake player, or one mid-disconnect -
        // has nothing to send down. Dropping the packet beats an NPE inside the
        // distributor on a path the caller cannot see.
        if (player.connection == null) {
            return;
        }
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
        if (player.connection == null) {
            return;
        }
        TRACKING_SENDS.incrementAndGet();
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player), packet);
    }
}
