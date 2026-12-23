package com.otectus.runic_gods.effect;

/** Bounded, deterministic rounding independent of Minecraft and random Unbreaking rolls. */
public final class DurabilityMath {
    private DurabilityMath() {}

    public static double validMultiplier(double multiplier) {
        return Double.isFinite(multiplier) && multiplier >= 0 ? Math.min(4, multiplier) : 1;
    }

    /**
     * Scales positive durability wear ({@code amount > 0}) deterministically with fractional carry.
     * Callers intercepting {@code ItemStack#hurt} must pass non-positive deltas (including negative
     * repair amounts) through unchanged before calling this method.
     */
    public static Result scale(int amount, double multiplier, double remainder) {
        double carry = Double.isFinite(remainder) && remainder >= 0 && remainder < 1 ? remainder : 0;
        if (amount <= 0) return new Result(0, carry);
        double factor = validMultiplier(multiplier);
        if (factor == 0) return new Result(0, carry);
        if (factor == 1) return new Result(amount, carry);
        double scaled = amount * factor + carry;
        if (scaled >= Integer.MAX_VALUE) return new Result(Integer.MAX_VALUE, 0);
        // Tier values originate as floats: ten .9 hits must resolve to nine, not eight.
        int damage = (int) Math.floor(scaled + 0.000001);
        return new Result(damage, Math.max(0, Math.min(Math.nextDown(1.0), scaled - damage)));
    }

    public record Result(int damage, double remainder) {}
}
