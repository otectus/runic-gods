package com.otectus.runic_gods.offering;

import net.minecraft.nbt.CompoundTag;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * How much of each offering category a player has given each god recently.
 *
 * One number per {@code god|category}: the accepted units, decaying with a
 * half-life on the player's own clock. Diminishing returns are computed per
 * unit from that number, so offering a stack at once is worth exactly the
 * same as offering its units one click at a time - splitting a stack can never
 * earn more - and only accepted units ever count, never clicks.
 *
 * This replaces the 0.2 history of the last fifty offerings, which counted
 * clicks, could be reset by mixing items, and grew without saying what a
 * "repeat" was.
 */
public final class OfferingLedger {

    /** Categories remembered; the least recently used is dropped past this. */
    public static final int MAX_CATEGORIES = 128;
    /** A count below this is forgotten. */
    private static final double FORGET_BELOW = 0.05;

    /** god|category -> {count, time}. Time is on the player's clock (online ticks or epoch ms). */
    private final LinkedHashMap<String, double[]> entries = new LinkedHashMap<>(16, 0.75f, true);

    public static String key(String godId, String category) {
        return godId + "|" + category;
    }

    /** The decayed count at {@code now}, with {@code halfLife} in the same units as {@code now}. */
    public double count(String key, long now, long halfLife) {
        double[] entry = entries.get(key);
        if (entry == null) {
            return 0.0;
        }
        return decayed(entry[0], (long) entry[1], now, halfLife);
    }

    /** Adds accepted units after decaying the existing count to {@code now}. */
    public void record(String key, double units, long now, long halfLife) {
        double current = count(key, now, halfLife);
        entries.put(key, new double[]{current + Math.max(0.0, units), now});
        prune(now, halfLife);
    }

    static double decayed(double count, long then, long now, long halfLife) {
        if (count <= 0.0) {
            return 0.0;
        }
        long elapsed = Math.max(0L, now - then);
        if (halfLife <= 0L || elapsed == 0L) {
            return count;
        }
        return count * Math.pow(0.5, (double) elapsed / halfLife);
    }

    /**
     * The value of the next {@code units} units when each unit is worth
     * {@code unitValue * factor^(count + i)}. Stops early, returning fewer
     * accepted units, once a unit would be worth less than {@code minimumUnit}.
     */
    public static Valuation value(double count, int units, double unitValue, double factor, double minimumUnit) {
        double total = 0.0;
        int accepted = 0;
        double multiplier = Math.pow(factor, count);
        for (int i = 0; i < units; i++) {
            double unit = unitValue * multiplier;
            if (unit < minimumUnit) {
                break;
            }
            total += unit;
            accepted++;
            multiplier *= factor;
        }
        return new Valuation(accepted, total, unitValue * Math.pow(factor, count));
    }

    /** {@code firstUnit} is what the very next unit is worth, before any are accepted. */
    public record Valuation(int accepted, double total, double firstUnit) {
    }

    /**
     * The fewest of the next {@code maxUnits} units whose value reaches
     * {@code target}, or {@code maxUnits} when even all of them fall short. Used
     * to stop an offering at the favor cap instead of consuming units for nothing.
     */
    public static int unitsToReach(double count, int maxUnits, double unitValue, double factor, double target) {
        if (maxUnits <= 0) {
            return 0;
        }
        if (!(target > 0.0)) {
            return 1;
        }
        double sum = 0.0;
        double multiplier = Math.pow(factor, count);
        for (int i = 0; i < maxUnits; i++) {
            sum += unitValue * multiplier;
            if (sum >= target - 1.0e-6) {
                return i + 1;
            }
            multiplier *= factor;
        }
        return maxUnits;
    }

    /**
     * How long, in the ledger's own time units, until the next unit is worth
     * {@code minimumUnit} again; zero when it already is. Undefined (returned as
     * {@link Long#MAX_VALUE}) when a single fresh unit is worth less than that.
     */
    public static long recoveryTime(double count, double unitValue, double factor, double minimumUnit, long halfLife) {
        if (unitValue < minimumUnit) {
            return Long.MAX_VALUE;
        }
        if (factor >= 1.0 || unitValue * Math.pow(factor, count) >= minimumUnit) {
            return 0L;
        }
        // The count at which the next unit is worth exactly the minimum.
        double threshold = Math.log(minimumUnit / unitValue) / Math.log(factor);
        if (threshold <= 0.0) {
            return Long.MAX_VALUE;
        }
        double halvings = Math.log(count / threshold) / Math.log(2.0);
        return (long) Math.ceil(Math.max(0.0, halvings) * halfLife);
    }

    private void prune(long now, long halfLife) {
        entries.entrySet().removeIf(entry ->
                decayed(entry.getValue()[0], (long) entry.getValue()[1], now, halfLife) < FORGET_BELOW);
        Iterator<String> eldest = entries.keySet().iterator();
        while (entries.size() > MAX_CATEGORIES && eldest.hasNext()) {
            eldest.next();
            eldest.remove();
        }
    }

    /**
     * Restarts every entry's time at {@code now} without changing its count:
     * used when the player's clock changes, so a value measured in epoch
     * milliseconds is never read as online ticks.
     */
    public void rebase(long now) {
        entries.replaceAll((key, entry) -> new double[]{entry[0], now});
    }

    public void clear() {
        entries.clear();
    }

    public int size() {
        return entries.size();
    }

    public Map<String, Double> snapshot(long now, long halfLife) {
        Map<String, Double> out = new LinkedHashMap<>();
        entries.forEach((key, entry) -> out.put(key, decayed(entry[0], (long) entry[1], now, halfLife)));
        return out;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        for (var entry : entries.entrySet()) {
            CompoundTag value = new CompoundTag();
            value.putDouble("Count", entry.getValue()[0]);
            value.putLong("Time", (long) entry.getValue()[1]);
            tag.put(entry.getKey(), value);
        }
        return tag;
    }

    public void load(CompoundTag tag) {
        entries.clear();
        for (String key : tag.getAllKeys()) {
            CompoundTag value = tag.getCompound(key);
            double count = value.getDouble("Count");
            if (Double.isFinite(count) && count > 0.0 && entries.size() < MAX_CATEGORIES) {
                entries.put(key, new double[]{count, value.getLong("Time")});
            }
        }
    }

    public void copyFrom(OfferingLedger other) {
        load(other.save());
    }
}
