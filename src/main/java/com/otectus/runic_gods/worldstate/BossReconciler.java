package com.otectus.runic_gods.worldstate;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.util.RunicIds;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Keeps the tower records honest about the world. A record that claims a live
 * boss is only believed while an entity answers to its id; when nothing does,
 * and the arena is loaded enough that something should have, the record is
 * turned back into a scheduled respawn instead of staying stuck forever.
 *
 * A single miss is not enough - an entity that is mid-teleport or in a chunk
 * that has just gone away would read the same - so a god has to come back empty
 * for {@link #MISSES_BEFORE_RECOVERY} consecutive sweeps before it is written
 * off. The counters are memory-only; a restart simply starts counting again.
 */
@Mod.EventBusSubscriber(modid = RunicGodsMod.MODID)
public final class BossReconciler {

    /** Ticks between sweeps. Bounded work: one entity lookup per assigned god. */
    private static final int SWEEP_INTERVAL_TICKS = 600;
    /** Consecutive empty lookups before a record is written off as lost. */
    private static final int MISSES_BEFORE_RECOVERY = 3;
    /** Respawn delay used when the god definition is gone but the record is not. */
    private static final int FALLBACK_RESPAWN_TICKS = 72000;

    /** Arena id -> consecutive sweeps its boss failed to resolve. */
    private static final Map<String, Integer> MISSES = new HashMap<>();

    private static int tickCounter;

    private BossReconciler() {
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        MISSES.clear();
        tickCounter = 0;
        // Entity chunks are loaded asynchronously after server startup. Apply
        // the same grace window as every later sweep; a cold miss proves nothing.
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (++tickCounter < SWEEP_INTERVAL_TICKS) return;
        tickCounter = 0;
        if (event.getServer() == null) return;
        reconcile(event.getServer(), MISSES_BEFORE_RECOVERY);
    }

    /**
     * Checks every record that claims a live boss and schedules a respawn for
     * the ones no entity answers to. Public so a test can drive one sweep.
     *
     * @param missesAllowed how many empty lookups a god gets before recovery
     * @return how many records were recovered
     */
    public static int reconcile(MinecraftServer server, int missesAllowed) {
        GodWorldState state = GodWorldState.get(server);
        int recovered = 0;

        for (TowerAssignment record : List.copyOf(state.getAllArenas())) {
            String godId = record.godId();
            String arenaId = record.arenaId();
            if (!record.bossAlive()) {
                MISSES.remove(arenaId);
                continue;
            }

            ServerLevel level = RespawnTickHandler.resolveLevel(server, record);
            if (level == null) { MISSES.remove(arenaId); continue; }
            // An unloaded arena cannot answer for its boss either way.
            GodDefinition god = RunicIds.tryResolve(godId, RunicGodsMod.MODID)
                    .map(id -> RunicGodsDataManager.getGods().get(id)).orElse(null);
            int radius = (int) Math.ceil(god == null ? 32 : Math.min(128, god.boss().leashRadius()));
            if (!level.hasChunksAt(record.center().offset(-radius, 0, -radius),
                    record.center().offset(radius, 0, radius))) {
                MISSES.remove(arenaId);
                continue;
            }

            UUID bossId = record.bossEntityUUID();
            Entity resolved = bossId != null ? level.getEntity(bossId) : null;
            if (resolved instanceof GodBossEntity boss && boss.isAlive()) {
                MISSES.remove(arenaId);
                continue;
            }

            int misses = MISSES.merge(arenaId, 1, Integer::sum);
            if (misses < missesAllowed) continue;

            MISSES.remove(arenaId);
            com.otectus.runic_gods.arena.ChallengeRite.onArenaLost(server, record);
            state.markBossLost(arenaId, level.getGameTime(), respawnDelayFor(godId));
            recovered++;
            RunicGodsMod.LOGGER.info(
                    "Reconciled arena {} ({}): record claimed a live boss no entity answers to; {}",
                    arenaId, godId, record.respawns() ? "respawn scheduled" : "arena released");
        }
        return recovered;
    }

    /** Drops every miss counter. Server shutdown and tests only. */
    public static void resetForTests() {
        MISSES.clear();
        tickCounter = 0;
    }

    private static int respawnDelayFor(String godId) {
        GodDefinition god = RunicIds.tryResolve(godId, RunicGodsMod.MODID)
                .map(id -> RunicGodsDataManager.getGods().get(id))
                .orElse(null);
        return god != null ? god.boss().respawnDelayTicks() : FALLBACK_RESPAWN_TICKS;
    }
}
