package com.otectus.runic_gods.boss.telemetry;

import java.util.Arrays;
import java.util.Locale;

/** Opt-in bounded measurements. Disabled encounters do not read the clock or allocate samples. */
public final class EncounterMetrics {
    public static final String HEADER = "god,samples,mean_boss_tick_us,p95_boss_tick_us,max_boss_tick_us,path_requests,path_failures,target_visibility_checks,spatial_queries,peak_summons,peak_hazards,peak_temp_blocks";
    private long[] samples;
    private int count;
    private long total;
    private long maximum;
    private int paths;
    private int failedPaths;
    private int visibilityChecks;
    private int spatialQueries;
    private int summons;
    private int hazards;
    private int tempBlocks;

    public void enable() { samples = new long[1200]; }

    public long beginTick() { return samples == null ? 0 : System.nanoTime(); }

    public void endTick(long started, int liveSummons, int liveHazards, int liveTempBlocks) {
        if (started == 0 || samples == null || count >= samples.length) return;
        long elapsed = Math.max(0, System.nanoTime() - started);
        samples[count++] = elapsed;
        total += elapsed;
        maximum = Math.max(maximum, elapsed);
        summons = Math.max(summons, liveSummons);
        hazards = Math.max(hazards, liveHazards);
        tempBlocks = Math.max(tempBlocks, liveTempBlocks);
    }

    public void path(boolean success) { if (samples != null) { paths++; if (!success) failedPaths++; } }
    public void visibilityCheck() { if (samples != null) visibilityChecks++; }
    public void spatialQuery() { if (samples != null) spatialQueries++; }
    public int sampleCount() { return count; }

    public String row(String god) {
        long[] ordered = samples == null ? new long[0] : Arrays.copyOf(samples, count);
        Arrays.sort(ordered);
        long p95 = count == 0 ? 0 : ordered[Math.max(0, (int) Math.ceil(count * 0.95) - 1)];
        return String.format(Locale.ROOT, "%s,%d,%.3f,%.3f,%.3f,%d,%d,%d,%d,%d,%d,%d",
                god, count, count == 0 ? 0 : total / (double) count / 1000, p95 / 1000.0, maximum / 1000.0,
                paths, failedPaths, visibilityChecks, spatialQueries, summons, hazards, tempBlocks);
    }
}
