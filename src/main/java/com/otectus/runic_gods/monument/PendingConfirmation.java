package com.otectus.runic_gods.monument;

import net.neoforged.neoforge.event.tick.ServerTickEvent;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.content.MonumentBlockEntity;
import com.otectus.runic_gods.time.ServerGameClock;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;

import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The server-side half of every monument gesture that spends something.
 *
 * A gesture previews once and commits on a repeat within the TTL, so a
 * misclick costs nothing and a double click cannot spend twice: the first
 * click registers a preview, the second consumes it, and the entry is gone
 * before the action runs. Entries are keyed by player, monument instance and
 * action, and never survive the server they were made on.
 */
@EventBusSubscriber(modid = RunicGodsMod.MODID)
public final class PendingConfirmation {

    /** Every gesture that spends an item, a cooldown or a binding. */
    public enum Action {
        OFFERING,
        ABILITY,
        APOSTASY,
        RECONCILE,
        CHALLENGE,
        GAMBLE,
        RETURN
    }

    /**
     * Identifies one monument instance. The monument's own id is part of the
     * identity, so breaking and replacing a monument invalidates its previews
     * instead of letting one carry over to the new block.
     */
    public record MonumentToken(String dimension, BlockPos pos, UUID monumentId) {
        public static MonumentToken of(Level level, MonumentBlockEntity monument) {
            return new MonumentToken(level.dimension().location().toString(),
                    monument.getBlockPos(), monument.getMonumentId());
        }
    }

    private record Key(UUID player, MonumentToken monument, Action action) {
    }

    private record Pending(String detail, long expiresAtTick) {
    }

    /** Ten seconds: long enough to read a preview, short enough to forget. */
    public static final int DEFAULT_TTL_TICKS = 200;

    private static final Map<Key, Pending> PENDING = new ConcurrentHashMap<>();

    private PendingConfirmation() {
    }

    /**
     * Returns true when this gesture confirms a live preview of the same action
     * and detail, false when it registers one. {@code detail} describes what the
     * preview promised - the exact item and count for an offering - so changing
     * the held stack restarts the confirmation instead of committing the old one.
     */
    public static boolean confirm(ServerPlayer player, MonumentToken monument, Action action, String detail) {
        return confirm(player.getUUID(), monument, action, detail);
    }

    /** The rule itself, keyed by id so a test can drive it without a connection. */
    public static boolean confirm(UUID playerId, MonumentToken monument, Action action, String detail) {
        long now = ServerGameClock.get().currentTick();
        Key key = new Key(playerId, monument, action);

        Pending pending = PENDING.remove(key);
        if (pending != null && pending.expiresAtTick() >= now && pending.detail().equals(detail)) {
            return true;
        }

        PENDING.put(key, new Pending(detail, now + DEFAULT_TTL_TICKS));
        return false;
    }

    /** Drops a live preview without committing it. */
    public static void cancel(ServerPlayer player, MonumentToken monument, Action action) {
        PENDING.remove(new Key(player.getUUID(), monument, action));
    }

    /** Whether this player holds a live preview for the action right now. */
    public static boolean hasPending(UUID playerId, MonumentToken monument, Action action) {
        Pending pending = PENDING.get(new Key(playerId, monument, action));
        return pending != null && pending.expiresAtTick() >= ServerGameClock.get().currentTick();
    }

    /** Clears every preview against one monument, whoever holds it. */
    public static void clearForMonument(Level level, BlockPos pos) {
        String dimension = level.dimension().location().toString();
        PENDING.keySet().removeIf(key -> key.monument().pos().equals(pos)
                && key.monument().dimension().equals(dimension));
    }

    public static void clearForPlayer(UUID playerId) {
        PENDING.keySet().removeIf(key -> key.player().equals(playerId));
    }

    /** Cleared on server start and stop: a preview cannot outlive its world. */
    public static void clearAll() {
        PENDING.clear();
    }

    /** Test seam - how many previews are live right now. */
    public static int pendingCount() {
        return PENDING.size();
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (PENDING.isEmpty()) {
            return;
        }
        long now = ServerGameClock.get().currentTick();
        Iterator<Map.Entry<Key, Pending>> iterator = PENDING.entrySet().iterator();
        while (iterator.hasNext()) {
            if (iterator.next().getValue().expiresAtTick() < now) {
                iterator.remove();
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        clearForPlayer(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStarting(ServerStartingEvent event) {
        clearAll();
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        clearAll();
    }
}
