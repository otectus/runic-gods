package com.otectus.runic_gods.prayer;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.content.MonumentBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;

import java.util.List;
import java.util.Optional;

/**
 * Everything that must interrupt a prayer.
 *
 * {@code PrayerManager.cancelPrayer} existed in 0.2.0 with no caller at all, so
 * a session survived logout, death and the monument being mined; only walking
 * away ended one. Each subscription here closes one of those holes.
 */
@EventBusSubscriber(modid = RunicGodsMod.MODID, bus = EventBusSubscriber.Bus.GAME)
public class PrayerLifecycleHandler {

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        // The player is already leaving, so there is nobody left to notify.
        PrayerManager.discardSession(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            PrayerManager.cancelPrayer(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            PrayerManager.cancelPrayer(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerHurt(LivingDamageEvent.Pre event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            PrayerManager.cancelPrayer(player);
        }
    }

    @SubscribeEvent
    public static void onBlockBroken(BlockEvent.BreakEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer breaker) || breaker.getServer() == null) {
            return;
        }
        if (event.getLevel().getBlockEntity(event.getPos()) instanceof MonumentBlockEntity) {
            cancelSessionsAt(breaker.getServer().getPlayerList().getPlayers(), event.getPos());
        }
    }

    @SubscribeEvent
    public static void onChunkUnload(ChunkEvent.Unload event) {
        if (!(event.getLevel() instanceof net.minecraft.server.level.ServerLevel level)) {
            return;
        }
        ChunkPos chunk = event.getChunk().getPos();
        for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
            Optional<PrayerSession> session = PrayerManager.getSession(player.getUUID());
            if (session.isPresent() && new ChunkPos(session.get().getMonumentPos()).equals(chunk)) {
                PrayerManager.cancelPrayer(player);
            }
        }
    }

    @SubscribeEvent
    public static void onServerStarting(ServerStartingEvent event) {
        PrayerManager.clearAllSessions();
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        PrayerManager.clearAllSessions();
    }

    private static void cancelSessionsAt(List<ServerPlayer> players, BlockPos pos) {
        for (ServerPlayer player : players) {
            Optional<PrayerSession> session = PrayerManager.getSession(player.getUUID());
            if (session.isPresent() && session.get().getMonumentPos().equals(pos)) {
                PrayerManager.cancelPrayer(player);
            }
        }
    }
}
