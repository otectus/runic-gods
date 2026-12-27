package com.otectus.runic_gods.gametest;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Smoke tests proving the GameTest harness itself works: the arena template
 * loads, the mod's entities are registered, and a boss can be spawned.
 */
@GameTestHolder(RunicGodsMod.MODID)
@PrefixGameTestTemplate(false)
public class HarnessTests {

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena", timeoutTicks = 400)
    public static void harnessBoots(GameTestHelper helper) {
        helper.spawn(ModEntities.GOD_BOSS.get(), new BlockPos(12, 2, 12));
        helper.succeedWhenEntityPresent(ModEntities.GOD_BOSS.get(), 12, 2, 12);
    }
}
