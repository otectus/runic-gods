package com.otectus.runic_gods.boss.telemetry;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.config.RunicGodsConfig;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One encounter's worth of balance data, accumulated from ENGAGE to the kill,
 * wipe or disengage that ends it. Rows are anonymous: no player names, no UUIDs.
 */
public class EncounterTelemetry {

    /** Outcomes recorded in the final column. */
    public static final String OUTCOME_KILL = "kill";
    public static final String OUTCOME_WIPE = "wipe";
    public static final String OUTCOME_DISENGAGE = "disengage";

    private static final String HEADER = "god,players_at_engage,gear_tier_bucket,duration_ticks,"
            + "dmg_received_per_player_avg,casts_by_action,player_deaths,boss_healing,leash_resets,outcome";

    private final String godId;
    private final int playersAtEngage;
    private final String gearTierBucket;
    private final Map<String, Integer> castsByAction = new LinkedHashMap<>();

    private int durationTicks;
    private double damageDealtToPlayers;
    private int playerDeaths;
    private double bossHealing;
    private int leashResets;

    public EncounterTelemetry(String godId, int playersAtEngage, String gearTierBucket) {
        this.godId = godId;
        this.playersAtEngage = playersAtEngage;
        this.gearTierBucket = gearTierBucket;
    }

    /**
     * Coarse gear bucket from the toughest armour in the arena. Thresholds are
     * the vanilla armour toughness of each tier; approximate on purpose.
     */
    public static String gearTierBucket(List<? extends Player> players) {
        double best = 0.0;
        for (Player player : players) {
            var attr = player.getAttribute(Attributes.ARMOR_TOUGHNESS);
            if (attr != null) {
                best = Math.max(best, attr.getValue());
            }
        }
        if (best >= 12.0) return "netherite";
        if (best >= 8.0) return "diamond";
        if (best >= 2.0) return "iron";
        return "none";
    }

    public void tick() {
        durationTicks++;
    }

    public void recordCast(String actionId) {
        castsByAction.merge(actionId, 1, Integer::sum);
    }

    public void recordDamageToPlayer(float amount) {
        damageDealtToPlayers += amount;
    }

    public void recordPlayerDeath() {
        playerDeaths++;
    }

    public void recordBossHealing(float amount) {
        bossHealing += amount;
    }

    public void recordLeashReset() {
        leashResets++;
    }

    public int playerDeaths() {
        return playerDeaths;
    }

    /** The file rows are appended to, created on first write. */
    public static Path csvPath() {
        return FMLPaths.GAMEDIR.get().resolve("runic_gods").resolve("telemetry").resolve("encounters.csv");
    }

    /** Appends this encounter as one CSV row, when the debug toggle asks for it. */
    public void write(String outcome) {
        if (!RunicGodsConfig.COMMON.telemetryCsvEnabled.get()) return;

        int players = Math.max(1, playersAtEngage);
        String row = String.join(",",
                godId,
                Integer.toString(playersAtEngage),
                gearTierBucket,
                Integer.toString(durationTicks),
                String.format(java.util.Locale.ROOT, "%.2f", damageDealtToPlayers / players),
                formatCasts(),
                Integer.toString(playerDeaths),
                String.format(java.util.Locale.ROOT, "%.2f", bossHealing),
                Integer.toString(leashResets),
                outcome);

        // Off the tick thread, and bounded: a slow disk can delay the file, never the server.
        if (PENDING_WRITES.incrementAndGet() > MAX_PENDING_WRITES) {
            PENDING_WRITES.decrementAndGet();
            if (DROP_WARNED.compareAndSet(false, true)) {
                RunicGodsMod.LOGGER.warn("Encounter telemetry is falling behind; dropping rows until it catches up");
            }
            return;
        }
        net.minecraft.Util.ioPool().execute(() -> {
            try {
                append(row);
            } finally {
                PENDING_WRITES.decrementAndGet();
            }
        });
    }

    private static final int MAX_PENDING_WRITES = 64;
    private static final java.util.concurrent.atomic.AtomicInteger PENDING_WRITES = new java.util.concurrent.atomic.AtomicInteger();
    private static final java.util.concurrent.atomic.AtomicBoolean DROP_WARNED = new java.util.concurrent.atomic.AtomicBoolean();

    /** Test seam: waits until every queued row is on disk, at most {@code timeoutMs}. */
    public static boolean awaitWrites(long timeoutMs) {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (PENDING_WRITES.get() > 0 && System.currentTimeMillis() < deadline) {
            Thread.onSpinWait();
        }
        return PENDING_WRITES.get() == 0;
    }

    /** One file, appended by one writer at a time. */
    private static synchronized void append(String row) {
        try {
            Path path = csvPath();
            Files.createDirectories(path.getParent());
            boolean fresh = !Files.exists(path);
            Files.writeString(path, (fresh ? HEADER + System.lineSeparator() : "") + row + System.lineSeparator(),
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            RunicGodsMod.LOGGER.warn("Could not append encounter telemetry: {}", e.getMessage());
        }
    }

    /** {@code id:count;id:count}, with the separators the CSV cannot contain. */
    private String formatCasts() {
        StringBuilder builder = new StringBuilder();
        for (Map.Entry<String, Integer> entry : castsByAction.entrySet()) {
            if (builder.length() > 0) builder.append(';');
            builder.append(entry.getKey()).append(':').append(entry.getValue());
        }
        return builder.toString();
    }
}
