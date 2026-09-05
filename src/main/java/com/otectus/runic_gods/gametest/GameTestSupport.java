package com.otectus.runic_gods.gametest;

import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;

/**
 * Shared helpers for the mod's GameTests. Server-side only - nothing in here
 * may touch client classes.
 */
public class GameTestSupport {

    /** Spawns a boss at a structure-relative position and binds it to a god. */
    public static GodBossEntity spawnBoss(GameTestHelper helper, String godId, BlockPos relPos) {
        GodBossEntity boss = helper.spawn(ModEntities.GOD_BOSS.get(), relPos);
        boss.initializeForGod(godId);
        return boss;
    }

    /** Saves a boss to NBT, discards it, and reloads a fresh copy into the level. */
    public static GodBossEntity nbtRoundTrip(GameTestHelper helper, GodBossEntity boss) {
        CompoundTag tag = new CompoundTag();
        boss.saveWithoutId(tag);
        boss.discard();
        GodBossEntity copy = ModEntities.GOD_BOSS.get().create(helper.getLevel());
        copy.load(tag);
        helper.getLevel().addFreshEntity(copy);
        return copy;
    }

    /** Sets the boss to the given fraction of its max health. */
    public static void damageToPercent(GodBossEntity boss, float pct) {
        boss.setHealth(boss.getMaxHealth() * pct);
    }
}
