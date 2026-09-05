package com.otectus.runic_gods.worldstate;

import net.minecraft.nbt.CompoundTag;

/**
 * One player's standing against one god: how many times they have helped kill
 * it, and how many kills have passed since the signature weapon last dropped.
 * The miss counter drives the pity roll in {@code GodBossEntity}.
 */
public record BossProgress(int kills, int missesSinceWeapon) {

    /** Standing of a player who has never faced the god. */
    public static final BossProgress NONE = new BossProgress(0, 0);

    private static final String KILLS = "Kills";
    private static final String MISSES = "Misses";

    /** One more kill, everything else untouched. */
    public BossProgress withKill() {
        return new BossProgress(kills + 1, missesSinceWeapon);
    }

    /** The weapon roll failed for this kill. */
    public BossProgress withMiss() {
        return new BossProgress(kills, missesSinceWeapon + 1);
    }

    /** The weapon dropped, so the pity counter starts over. */
    public BossProgress withWeaponDropped() {
        return new BossProgress(kills, 0);
    }

    public CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        tag.putInt(KILLS, kills);
        tag.putInt(MISSES, missesSinceWeapon);
        return tag;
    }

    /** Absent keys read as zero, so pre-schema-3 saves load as untouched gods. */
    public static BossProgress fromTag(CompoundTag tag) {
        if (tag == null) return NONE;
        return new BossProgress(tag.getInt(KILLS), tag.getInt(MISSES));
    }
}
