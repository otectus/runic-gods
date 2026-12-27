package com.otectus.runic_gods.prayer;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.content.MonumentBlockEntity;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.animation.PlayerAnimationType;
import com.otectus.runic_gods.network.DivineVfxPacket;
import com.otectus.runic_gods.network.ModNetwork;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.network.PlayerAnimationPacket;
import com.otectus.runic_gods.network.PrayerEndPacket;
import com.otectus.runic_gods.network.PrayerProgressPacket;
import com.otectus.runic_gods.network.PrayerStartPacket;
import com.otectus.runic_gods.time.ServerGameClock;
import com.otectus.runic_gods.util.RunicIds;
import com.otectus.runic_gods.worship.WorshipRequest;
import com.otectus.runic_gods.worship.WorshipResult;
import com.otectus.runic_gods.worship.WorshipService;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Collections;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Mod.EventBusSubscriber(modid = RunicGodsMod.MODID)
public class PrayerManager {
    private static final Map<UUID, PrayerSession> activeSessions = new ConcurrentHashMap<>();

    /** Nonces already committed. A second commit of the same session grants nothing. */
    private static final Set<UUID> completedNonces = Collections.newSetFromMap(new ConcurrentHashMap<>());

    private static final double MAX_DISTANCE_SQUARED = 16.0;
    /** Used only when the definition vanished between start and completion. */
    private static final float PRAYER_FAVOR_GAIN = 1.0f;

    public static boolean startPrayer(ServerPlayer player, MonumentBlockEntity monument) {
        UUID playerId = player.getUUID();

        if (activeSessions.containsKey(playerId)) {
            player.sendSystemMessage(Component.translatable("runic_gods.prayer.already_praying"));
            return false;
        }

        Optional<PlayerDivinityData> dataOpt = PlayerDivinityCapability.get(player);
        if (dataOpt.isEmpty()) {
            return false;
        }

        PlayerDivinityData data = dataOpt.get();
        if (data.getChosenGodId() == null) {
            player.sendSystemMessage(Component.translatable("runic_gods.prayer.not_bound"));
            return false;
        }

        GodDefinition god = resolveGod(data.getChosenGodId());
        if (god == null) {
            player.sendSystemMessage(Component.translatable("runic_gods.prayer.unknown_god"));
            return false;
        }

        // Prayer cooldowns run on play time on every profile: logging out does
        // not wait one out, and a server pause or clock jump cannot skip it.
        com.otectus.runic_gods.worship.WorshipService.settle(player, com.otectus.runic_gods.worship.WorshipCause.DECAY_SETTLE);
        long remainingSeconds = com.otectus.runic_gods.worship.FaithClock.prayerCooldownRemainingSeconds(data, god);
        if (remainingSeconds > 0L) {
            player.sendSystemMessage(Component.translatable("runic_gods.prayer.on_cooldown",
                    com.otectus.runic_gods.worship.FaithClock.describe(remainingSeconds * 1000L)));
            return false;
        }

        int minSeconds = god.worship().prayer().minSeconds();
        PrayerSession session = new PrayerSession(
                playerId,
                player.level().dimension(),
                monument.getBlockPos(),
                monument.getMonumentId(),
                data.getChosenGodId(),
                ServerGameClock.get().currentTick(),
                minSeconds);
        activeSessions.put(playerId, session);

        ModNetwork.sendToPlayer(player, new PrayerStartPacket(player.level().getGameTime(), minSeconds * 20));

        player.sendSystemMessage(Component.translatable("runic_gods.prayer.started", god.displayName()));

        // Play kneeling animation visible to all nearby players
        ModNetwork.sendToTrackingAndSelf(player, new PlayerAnimationPacket(
                player.getUUID(), PlayerAnimationType.PRAYER_KNEEL, PlayerAnimationPacket.Action.PLAY));

        RunicGodsMod.LOGGER.debug("Player {} started praying to {}", player.getName().getString(), god.displayName());

        return true;
    }

    public static void cancelPrayer(ServerPlayer player) {
        PrayerSession session = activeSessions.remove(player.getUUID());
        if (session != null) {
            session.setInterrupted(true);
            ModNetwork.sendToPlayer(player, new PrayerEndPacket(PrayerEndPacket.Reason.CANCEL));
            ModNetwork.sendToTrackingAndSelf(player, new PlayerAnimationPacket(
                    player.getUUID(), PlayerAnimationType.PRAYER_KNEEL, PlayerAnimationPacket.Action.STOP));
            player.sendSystemMessage(Component.translatable("runic_gods.prayer.interrupted"));
        }
    }

    /** Drops a session with no player reference - used when the actor is already gone. */
    public static void discardSession(UUID playerId) {
        activeSessions.remove(playerId);
    }

    public static boolean isPlayerPraying(UUID playerId) {
        return activeSessions.containsKey(playerId);
    }

    public static Optional<PrayerSession> getSession(UUID playerId) {
        return Optional.ofNullable(activeSessions.get(playerId));
    }

    /**
     * Whether decay should be paused for this player right now.
     *
     * The 0.2.0 rule looked at the time since the last completed prayer, which a
     * timestamp reset defeated. This asks whether a session is open, uninterrupted
     * and still describes the player's actual dimension and binding.
     */
    public static boolean hasValidActiveSession(ServerPlayer player) {
        PrayerSession session = activeSessions.get(player.getUUID());
        if (session == null || session.isInterrupted()) {
            return false;
        }
        if (!session.getDimension().equals(player.level().dimension())) {
            return false;
        }
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
        return session.getGodId() != null && session.getGodId().equals(data.getChosenGodId());
    }

    /**
     * Claims a session's completion nonce. The first call wins; every later call
     * for the same session is a no-op, so a duplicated completion grants nothing.
     */
    static boolean claimCompletion(PrayerSession session) {
        if (completedNonces.size() > 4096) {
            completedNonces.clear();
        }
        return completedNonces.add(session.getNonce());
    }

    public static void clearCompletedNonces() {
        completedNonces.clear();
    }

    /** Cleared on server start and stop: a session cannot outlive the world it began in. */
    public static void clearAllSessions() {
        activeSessions.clear();
        completedNonces.clear();
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }

        long currentTick = event.getServer().overworld().getGameTime();

        Iterator<Map.Entry<UUID, PrayerSession>> it = activeSessions.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, PrayerSession> entry = it.next();
            PrayerSession session = entry.getValue();

            ServerPlayer player = event.getServer().getPlayerList().getPlayer(entry.getKey());
            if (player == null) {
                it.remove();
                continue;
            }

            if (session.isInterrupted()) {
                endSession(player, PrayerEndPacket.Reason.CANCEL);
                it.remove();
                continue;
            }

            if (!session.getDimension().equals(player.level().dimension())) {
                session.setInterrupted(true);
                endSession(player, PrayerEndPacket.Reason.CANCEL);
                player.sendSystemMessage(Component.translatable("runic_gods.prayer.interrupted"));
                it.remove();
                continue;
            }

            double distSq = player.blockPosition().distSqr(session.getMonumentPos());
            if (distSq > MAX_DISTANCE_SQUARED) {
                session.setInterrupted(true);
                endSession(player, PrayerEndPacket.Reason.CANCEL);
                player.sendSystemMessage(Component.translatable("runic_gods.prayer.too_far"));
                it.remove();
                continue;
            }

            if (session.isComplete(currentTick)) {
                completePrayer(player, session);
                it.remove();
            } else {
                // The client interpolates its own bar; this is only a periodic reconcile.
                int reconcileInterval = RunicGodsConfig.COMMON.prayerReconcileIntervalTicks.get();
                if (player.tickCount % reconcileInterval == 0) {
                    ModNetwork.sendToPlayer(player, new PrayerProgressPacket(
                            true, session.getProgress(currentTick), session.getRemainingSeconds(currentTick)));
                }

                // One semantic prayer pulse per second; clients expand the authored pattern.
                if (player.tickCount % 20 == 0) {
                    spawnPrayerAmbientParticles(player);
                }
            }
        }
    }

    private static void endSession(ServerPlayer player, PrayerEndPacket.Reason reason) {
        ModNetwork.sendToPlayer(player, new PrayerEndPacket(reason));
        ModNetwork.sendToTrackingAndSelf(player, new PlayerAnimationPacket(
                player.getUUID(), PlayerAnimationType.PRAYER_KNEEL, PlayerAnimationPacket.Action.STOP));
    }

    private static void completePrayer(ServerPlayer player, PrayerSession session) {
        if (!claimCompletion(session)) {
            return;
        }

        Optional<PlayerDivinityData> dataOpt = PlayerDivinityCapability.get(player);
        if (dataOpt.isEmpty()) {
            return;
        }

        PlayerDivinityData data = dataOpt.get();
        if (!isSessionStillValid(player, session, data)) {
            endSession(player, PrayerEndPacket.Reason.CANCEL);
            player.sendSystemMessage(Component.translatable("runic_gods.prayer.interrupted"));
            return;
        }

        GodDefinition prayedTo = resolveGod(data.getChosenGodId());
        float favorGain = prayedTo != null ? prayedTo.worship().prayer().favor() : PRAYER_FAVOR_GAIN;
        WorshipResult result = WorshipService.submit(WorshipRequest.prayer(player, favorGain));
        if (!result.accepted()) {
            endSession(player, PrayerEndPacket.Reason.CANCEL);
            result.rejection().ifPresent(rejection -> player.sendSystemMessage(rejection.message()));
            return;
        }

        ModNetwork.sendToPlayer(player, new PrayerEndPacket(PrayerEndPacket.Reason.COMPLETE));

        GodDefinition god = resolveGod(data.getChosenGodId());
        String godName = god != null ? god.displayName() : "the divine";
        player.sendSystemMessage(Component.translatable("runic_gods.prayer.complete", godName));

        // Stop kneeling animation
        ModNetwork.sendToTrackingAndSelf(player, new PlayerAnimationPacket(
                player.getUUID(), PlayerAnimationType.PRAYER_KNEEL, PlayerAnimationPacket.Action.STOP));

        // Send prayer completion VFX
        String domain = god != null ? god.divineDomain() : "";
        ModNetwork.sendToPlayer(player, new DivineVfxPacket(
                DivineVfxPacket.VfxType.PRAYER_COMPLETE,
                player.getX(), player.getY(), player.getZ(),
                domain, 0));

        RunicGodsMod.LOGGER.debug("Player {} completed prayer, favor now {}",
                player.getName().getString(), result.newFavor());
    }

    /**
     * The monument prayed at must still be the same monument, in the same
     * dimension, for the same god the player is still bound to. Position alone
     * repeats across dimensions, which the 0.2.0 distance check did not catch.
     */
    private static boolean isSessionStillValid(ServerPlayer player, PrayerSession session, PlayerDivinityData data) {
        if (!session.getDimension().equals(player.level().dimension())) {
            return false;
        }
        if (session.getGodId() == null || !session.getGodId().equals(data.getChosenGodId())) {
            return false;
        }
        BlockEntity be = player.level().getBlockEntity(session.getMonumentPos());
        if (!(be instanceof MonumentBlockEntity monument)) {
            return false;
        }
        if (!monument.getMonumentId().equals(session.getMonumentToken())) {
            return false;
        }
        return session.getGodId().equals(monument.getGodId());
    }

    private static GodDefinition resolveGod(String godId) {
        if (godId == null) {
            return null;
        }
        return RunicIds.tryResolve(godId, RunicGodsMod.MODID)
                .map(id -> RunicGodsDataManager.getGods().get(id))
                .orElse(null);
    }

    private static void spawnPrayerAmbientParticles(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel serverLevel)) return;

        Optional<PlayerDivinityData> dataOpt = PlayerDivinityCapability.get(player);
        if (dataOpt.isEmpty() || dataOpt.get().getChosenGodId() == null) return;

        GodDefinition god = resolveGod(dataOpt.get().getChosenGodId());
        if (god == null) return;

        if (!com.otectus.runic_gods.config.RunicGodsConfig.COMMON.worshipVfxEnabled.get()) return;
        com.otectus.runic_gods.vfx.EncounterVfx.send(serverLevel, player.getId(), god.id().toString(), god.divineDomain(),
                "prayer_ambient", "", com.otectus.runic_gods.vfx.VfxEvent.PRAYER, com.otectus.runic_gods.vfx.VfxShape.RING,
                player.position(), player.position(), .75, 20, false);
    }
}
