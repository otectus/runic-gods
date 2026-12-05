package com.otectus.runic_gods.rivalry;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Where each god's faithful have made their mark: standing per region, earned
 * only by explicit acts - a rival avatar defeated, a reconciliation prayed.
 *
 * Nothing here counts who is online. A player adds at most
 * {@link #DAILY_CAP} acts to one region per in-game day, a region's standing
 * halves every {@link #HALF_LIFE_TICKS} without new acts, and the ledger keeps
 * at most {@link #MAX_REGIONS} regions, so it stays bounded on any server.
 * Regions are 512-block squares per dimension.
 */
public final class RivalryLedger {

    /** What an act is. */
    public enum Act {
        RIVAL_VICTORY(3),
        RECONCILIATION(1);

        final int weight;

        Act(int weight) {
            this.weight = weight;
        }
    }

    public static final int DAILY_CAP = 3;
    public static final long DAY_TICKS = 24_000L;
    public static final long HALF_LIFE_TICKS = 7 * DAY_TICKS;
    public static final int MAX_REGIONS = 4096;
    /** The standing at which a rival's pressure reads as full. */
    public static final double FULL_PRESSURE = 20.0;
    public static final long RECONCILIATION_COOLDOWN_TICKS = DAY_TICKS;

    /** One god's standing in one region. */
    public record Standing(double points, int victories, int reconciliations, long lastTick) {
        static final Standing NONE = new Standing(0, 0, 0, 0L);

        /** The points as they stand at {@code now}, after decay. */
        public double pointsAt(long now) {
            if (points <= 0 || now <= lastTick) {
                return Math.max(0, points);
            }
            return points * Math.pow(0.5, (double) (now - lastTick) / HALF_LIFE_TICKS);
        }

        CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putDouble("Points", points);
            tag.putInt("Victories", victories);
            tag.putInt("Reconciliations", reconciliations);
            tag.putLong("Last", lastTick);
            return tag;
        }

        static Standing load(CompoundTag tag) {
            double points = tag.getDouble("Points");
            return new Standing(Double.isFinite(points) ? Math.max(0, points) : 0, Math.max(0, tag.getInt("Victories")),
                    Math.max(0, tag.getInt("Reconciliations")), tag.getLong("Last"));
        }
    }

    /** Region -> god id -> standing, least recently touched region first. */
    private final LinkedHashMap<String, Map<String, Standing>> regions = new LinkedHashMap<>(16, 0.75f, true);
    /** "player|region|day" -> acts counted that day. Only the current day's entries are kept. */
    private final Map<String, Integer> daily = new HashMap<>();
    private long dailyDay = Long.MIN_VALUE;
    /** "playerA|playerB" (sorted) -> game time of their last reconciliation. */
    private final LinkedHashMap<String, Long> reconciliations = new LinkedHashMap<>();

    public static String region(String dimension, BlockPos pos) {
        return dimension + "@" + (pos.getX() >> 9) + "," + (pos.getZ() >> 9);
    }

    /**
     * Records one act by {@code player} for {@code godId}.
     * @return false when the player's daily share for this region is spent and nothing was added
     */
    public boolean record(String region, String godId, UUID player, Act act, long now) {
        long day = Math.floorDiv(now, DAY_TICKS);
        if (day != dailyDay) {
            daily.clear();
            dailyDay = day;
        }
        String key = player + "|" + region + "|" + day;
        int used = daily.getOrDefault(key, 0);
        if (used >= DAILY_CAP) {
            return false;
        }
        daily.put(key, used + 1);
        Map<String, Standing> gods = regions.computeIfAbsent(region, ignored -> new HashMap<>());
        Standing old = gods.getOrDefault(godId, Standing.NONE);
        gods.put(godId, new Standing(old.pointsAt(now) + act.weight,
                old.victories() + (act == Act.RIVAL_VICTORY ? 1 : 0),
                old.reconciliations() + (act == Act.RECONCILIATION ? 1 : 0), now));
        while (regions.size() > MAX_REGIONS) {
            Iterator<String> eldest = regions.keySet().iterator();
            eldest.next();
            eldest.remove();
        }
        return true;
    }

    public Standing standing(String region, String godId) {
        Map<String, Standing> gods = regions.get(region);
        return gods == null ? Standing.NONE : gods.getOrDefault(godId, Standing.NONE);
    }

    /**
     * How strongly {@code rivals} (god id -> weight, 1 primary, 0.5 secondary)
     * press on a god in a region at {@code now}: 0 to 1.
     */
    public double pressure(String region, Map<String, Double> rivals, long now) {
        double total = 0;
        for (Map.Entry<String, Double> rival : rivals.entrySet()) {
            total += standing(region, rival.getKey()).pointsAt(now) * rival.getValue();
        }
        return Math.min(1.0, total / FULL_PRESSURE);
    }

    /** Whether two players may reconcile now; records the reconciliation when they may. */
    public boolean reconcile(UUID a, UUID b, long now) {
        String key = a.compareTo(b) < 0 ? a + "|" + b : b + "|" + a;
        Long last = reconciliations.get(key);
        if (last != null && now - last < RECONCILIATION_COOLDOWN_TICKS && now >= last) {
            return false;
        }
        reconciliations.remove(key);
        reconciliations.put(key, now);
        while (reconciliations.size() > 1024) {
            Iterator<String> eldest = reconciliations.keySet().iterator();
            eldest.next();
            eldest.remove();
        }
        return true;
    }

    public int regionCount() {
        return regions.size();
    }

    public CompoundTag save() {
        CompoundTag root = new CompoundTag();
        CompoundTag regionsTag = new CompoundTag();
        for (var region : regions.entrySet()) {
            CompoundTag gods = new CompoundTag();
            region.getValue().forEach((god, standing) -> gods.put(god, standing.save()));
            regionsTag.put(region.getKey(), gods);
        }
        root.put("Regions", regionsTag);
        ListTag pairs = new ListTag();
        reconciliations.forEach((pair, tick) -> {
            CompoundTag entry = new CompoundTag();
            entry.putString("Pair", pair);
            entry.putLong("Tick", tick);
            pairs.add(entry);
        });
        root.put("Reconciliations", pairs);
        return root;
    }

    public void load(CompoundTag root) {
        regions.clear();
        reconciliations.clear();
        daily.clear();
        CompoundTag regionsTag = root.getCompound("Regions");
        for (String region : regionsTag.getAllKeys()) {
            CompoundTag gods = regionsTag.getCompound(region);
            Map<String, Standing> loaded = new HashMap<>();
            for (String god : gods.getAllKeys()) {
                loaded.put(god, Standing.load(gods.getCompound(god)));
            }
            if (regions.size() < MAX_REGIONS) {
                regions.put(region, loaded);
            }
        }
        ListTag pairs = root.getList("Reconciliations", Tag.TAG_COMPOUND);
        for (int i = 0; i < pairs.size() && i < 1024; i++) {
            reconciliations.put(pairs.getCompound(i).getString("Pair"), pairs.getCompound(i).getLong("Tick"));
        }
    }
}
