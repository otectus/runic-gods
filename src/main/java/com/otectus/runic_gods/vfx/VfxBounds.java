package com.otectus.runic_gods.vfx;

/** Common, dependency-free validation shared by packets and profile tests. */
public final class VfxBounds {
    public static final int MAX_DURATION = 1200;
    public static final float MAX_RADIUS = 64;
    private VfxBounds() {}

    public static void position(double x, double y, double z) {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
                || Math.abs(x) > 30_000_000 || Math.abs(z) > 30_000_000 || Math.abs(y) > 4096) {
            throw new IllegalArgumentException("Invalid visual position");
        }
    }

    public static String text(String value, int length) {
        if (value == null) return "";
        if (value.length() > length) throw new IllegalArgumentException("Visual identifier too long");
        return value;
    }

    public static void extent(float radius, int duration) {
        if (!Float.isFinite(radius) || radius < 0 || radius > MAX_RADIUS
                || duration < 1 || duration > MAX_DURATION) {
            throw new IllegalArgumentException("Invalid visual extent or duration");
        }
    }

    public static long seed(long tick, int owner, String ability) {
        long value = tick ^ ((long) owner << 32) ^ ability.hashCode();
        value = (value ^ (value >>> 30)) * 0xbf58476d1ce4e5b9L;
        value = (value ^ (value >>> 27)) * 0x94d049bb133111ebL;
        return value ^ (value >>> 31);
    }
}
