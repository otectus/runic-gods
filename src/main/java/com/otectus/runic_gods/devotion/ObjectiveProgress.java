package com.otectus.runic_gods.devotion;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * One player's progress on one objective, and the accounting every objective
 * shares: a window after which unfinished progress and remembered kinds reset,
 * a cooldown after each completion, a limit on completions per four hours of
 * play, distinct-kind and per-kind caps. Times are online ticks.
 *
 * Bounded by construction: at most {@link #MAX_KEYS} remembered keys, kinds and
 * per-key counts, so a long session cannot grow a save.
 */
public final class ObjectiveProgress {

    public static final int MAX_KEYS = 32;
    /** The period {@code repeat_limit} counts completions over: four hours of play. */
    public static final long REPEAT_PERIOD_TICKS = 4L * 3600L * 20L;

    /** What happened to one offered unit of progress. */
    public enum Offer {
        COUNTED,
        /** A distinct objective already counted this key in the window. */
        DUPLICATE,
        /** This key reached its per-kind cap in the window. */
        CAPPED,
        /** The objective is cooling down after a completion. */
        COOLDOWN,
        /** The objective reached its completions for this period. */
        LIMITED
    }

    private int progress;
    private double partial;
    private final LinkedHashSet<String> seen = new LinkedHashSet<>();
    private final LinkedHashSet<String> kinds = new LinkedHashSet<>();
    private final LinkedHashMap<String, Integer> perKey = new LinkedHashMap<>();
    private long windowStart = -1L;
    private long cooldownEnd;
    private long periodStart = -1L;
    private int periodCompletions;
    private int completions;
    private CompoundTag scratch = new CompoundTag();

    /**
     * Offers {@code amount} units of progress under {@code key}.
     *
     * @param distinct   a key counts once per window
     * @param perKeyCap  most units one key may contribute per window; zero for no cap
     */
    public Offer offer(String key, int amount, boolean distinct, int perKeyCap, long now, ObjectiveSpec spec) {
        roll(now, spec);
        Offer blocked = blocked(now, spec);
        if (blocked != null) {
            return blocked;
        }
        if (distinct && seen.contains(key)) {
            return Offer.DUPLICATE;
        }
        int already = perKey.getOrDefault(key, 0);
        int granted = amount;
        if (perKeyCap > 0) {
            granted = Math.min(amount, perKeyCap - already);
            if (granted <= 0) {
                return Offer.CAPPED;
            }
        }
        progress += Math.max(0, granted);
        remember(seen, key);
        if (perKey.size() < MAX_KEYS || perKey.containsKey(key)) {
            perKey.put(key, already + granted);
        }
        if (windowStart < 0L) {
            windowStart = now;
        }
        return Offer.COUNTED;
    }

    /** Adds fractional progress (healing points) and converts whole units. */
    public Offer offerPartial(String key, double amount, int perKeyCap, long now, ObjectiveSpec spec) {
        roll(now, spec);
        Offer blocked = blocked(now, spec);
        if (blocked != null) {
            return blocked;
        }
        partial += Math.max(0.0, amount);
        int whole = (int) Math.floor(partial);
        if (whole <= 0) {
            if (windowStart < 0L) {
                windowStart = now;
            }
            return Offer.COUNTED;
        }
        partial -= whole;
        return offer(key, whole, false, perKeyCap, now, spec);
    }

    /** Why progress cannot count right now, or null when it can. */
    public Offer blocked(long now, ObjectiveSpec spec) {
        if (now < cooldownEnd) {
            return Offer.COOLDOWN;
        }
        if (periodStart >= 0L && now - periodStart < REPEAT_PERIOD_TICKS && periodCompletions >= spec.repeatLimit()) {
            return Offer.LIMITED;
        }
        return null;
    }

    /** Resets an expired window: unfinished progress and remembered keys go, completions stay. */
    public void roll(long now, ObjectiveSpec spec) {
        if (windowStart >= 0L && spec.windowTicks() > 0L && now - windowStart >= spec.windowTicks()) {
            progress = 0;
            partial = 0.0;
            seen.clear();
            kinds.clear();
            perKey.clear();
            scratch = new CompoundTag();
            windowStart = -1L;
        }
        if (periodStart >= 0L && now - periodStart >= REPEAT_PERIOD_TICKS) {
            periodStart = -1L;
            periodCompletions = 0;
        }
    }

    /** Drops unfinished progress without touching remembered keys, cooldown or completions. */
    public void resetProgress() {
        progress = 0;
        partial = 0.0;
    }

    public boolean reached(ObjectiveSpec spec) {
        return progress >= spec.goal();
    }

    /**
     * Records a completion: progress restarts, the cooldown begins and the
     * period count rises. Remembered keys stay until the window ends, so the
     * same kinds cannot complete the objective again straight away.
     */
    public void markCompleted(long now, ObjectiveSpec spec) {
        progress = 0;
        partial = 0.0;
        completions++;
        if (periodStart < 0L) {
            periodStart = now;
        }
        periodCompletions++;
        cooldownEnd = now + Math.max(0L, spec.cooldownTicks());
    }

    public void addKind(String kind) {
        remember(kinds, kind);
    }

    private static void remember(LinkedHashSet<String> set, String key) {
        set.remove(key);
        set.add(key);
        Iterator<String> oldest = set.iterator();
        while (set.size() > MAX_KEYS && oldest.hasNext()) {
            oldest.next();
            oldest.remove();
        }
    }

    public int progress() {
        return progress;
    }

    public int completions() {
        return completions;
    }

    public long cooldownEnd() {
        return cooldownEnd;
    }

    public Set<String> seen() {
        return java.util.Collections.unmodifiableSet(seen);
    }

    public Set<String> kinds() {
        return java.util.Collections.unmodifiableSet(kinds);
    }

    /** Type-specific state (a rhythm's last strike, a death's dropped items). Saved, bounded by its users. */
    public CompoundTag scratch() {
        return scratch;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Progress", progress);
        tag.putDouble("Partial", partial);
        tag.put("Seen", strings(seen));
        tag.put("Kinds", strings(kinds));
        CompoundTag keys = new CompoundTag();
        perKey.forEach(keys::putInt);
        tag.put("PerKey", keys);
        tag.putLong("WindowStart", windowStart);
        tag.putLong("CooldownEnd", cooldownEnd);
        tag.putLong("PeriodStart", periodStart);
        tag.putInt("PeriodCompletions", periodCompletions);
        tag.putInt("Completions", completions);
        if (!scratch.isEmpty()) {
            tag.put("Scratch", scratch.copy());
        }
        return tag;
    }

    public static ObjectiveProgress load(CompoundTag tag) {
        ObjectiveProgress p = new ObjectiveProgress();
        p.progress = Math.max(0, tag.getInt("Progress"));
        double partial = tag.getDouble("Partial");
        p.partial = Double.isFinite(partial) ? Math.max(0.0, Math.min(1.0, partial)) : 0.0;
        readStrings(tag.getList("Seen", Tag.TAG_STRING), p.seen);
        readStrings(tag.getList("Kinds", Tag.TAG_STRING), p.kinds);
        CompoundTag keys = tag.getCompound("PerKey");
        for (String key : keys.getAllKeys()) {
            if (p.perKey.size() < MAX_KEYS) {
                p.perKey.put(key, Math.max(0, keys.getInt(key)));
            }
        }
        p.windowStart = tag.contains("WindowStart") ? tag.getLong("WindowStart") : -1L;
        p.cooldownEnd = tag.getLong("CooldownEnd");
        p.periodStart = tag.contains("PeriodStart") ? tag.getLong("PeriodStart") : -1L;
        p.periodCompletions = Math.max(0, tag.getInt("PeriodCompletions"));
        p.completions = Math.max(0, tag.getInt("Completions"));
        p.scratch = tag.getCompound("Scratch").copy();
        return p;
    }

    private static ListTag strings(Set<String> values) {
        ListTag list = new ListTag();
        for (String value : values) {
            list.add(StringTag.valueOf(value));
        }
        return list;
    }

    private static void readStrings(ListTag list, LinkedHashSet<String> into) {
        for (int i = 0; i < list.size() && into.size() < MAX_KEYS; i++) {
            into.add(list.getString(i));
        }
    }

    /** Test seam: a progress record's per-key counts. */
    Map<String, Integer> perKeyCounts() {
        return java.util.Collections.unmodifiableMap(perKey);
    }
}
