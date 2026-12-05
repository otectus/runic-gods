package com.otectus.runic_gods.vfx;

import java.util.HashMap;
import java.util.Map;

/** Tick-scoped emission budget. No Minecraft dependency so overload policy is testable. */
public final class VfxBudget {
    private final Map<Integer, Integer> owners = new HashMap<>();
    private long tick = Long.MIN_VALUE;
    private int spent;

    public int claim(long now, int owner, int requested, int totalLimit, int ownerLimit) {
        if (now != tick) { tick = now; spent = 0; owners.clear(); }
        if (requested <= 0 || totalLimit <= 0 || ownerLimit <= 0) return 0;
        int used = owners.getOrDefault(owner, 0);
        int accepted = Math.max(0, Math.min(requested, Math.min(totalLimit - spent, ownerLimit - used)));
        if (accepted > 0) { owners.put(owner, used + accepted); spent += accepted; }
        return accepted;
    }

    public void clear() { owners.clear(); tick = Long.MIN_VALUE; spent = 0; }

    /** Particles claimed so far in the current tick, by every owner together. */
    public int spent() { return spent; }

    public static int scale(int count, int tierPercent, int minecraftPercent, double distanceSquared) {
        if (count <= 0 || tierPercent <= 0 || minecraftPercent <= 0 || !Double.isFinite(distanceSquared)) return 0;
        double distanceFactor = distanceSquared > 48 * 48 ? .25 : distanceSquared > 24 * 24 ? .5 : 1;
        return Math.max(1, (int) (Math.min(count, 512) * tierPercent * minecraftPercent * distanceFactor / 10_000.0));
    }
}
