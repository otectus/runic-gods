package com.otectus.runic_gods.gametest;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.boss.telemetry.EncounterMetrics;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.nio.file.Files;
import java.nio.file.StandardOpenOption;

/** Real server boss ticks against a durable, stationary dummy; raw data has no pass/fail speed threshold. */
@GameTestHolder(RunicGodsMod.MODID)
@PrefixGameTestTemplate(false)
public class EncounterProfilingTests {
    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena", timeoutTicks = 800, batch = "encounter_profile")
    public static void profile_aurex(GameTestHelper helper) { profile(helper, "aurex"); }
    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena", timeoutTicks = 800, batch = "encounter_profile")
    public static void profile_chronyx(GameTestHelper helper) { profile(helper, "chronyx"); }
    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena", timeoutTicks = 800, batch = "encounter_profile")
    public static void profile_khelr(GameTestHelper helper) { profile(helper, "khelr"); }
    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena", timeoutTicks = 800, batch = "encounter_profile")
    public static void profile_meridian(GameTestHelper helper) { profile(helper, "meridian"); }
    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena", timeoutTicks = 800, batch = "encounter_profile")
    public static void profile_mortyss(GameTestHelper helper) { profile(helper, "mortyss"); }
    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena", timeoutTicks = 800, batch = "encounter_profile")
    public static void profile_nyxara(GameTestHelper helper) { profile(helper, "nyxara"); }
    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena", timeoutTicks = 800, batch = "encounter_profile")
    public static void profile_umbriel(GameTestHelper helper) { profile(helper, "umbriel"); }
    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena", timeoutTicks = 800, batch = "encounter_profile")
    public static void profile_viren(GameTestHelper helper) { profile(helper, "viren"); }

    private static void profile(GameTestHelper helper, String god) {
        boolean shortFixture = Boolean.getBoolean("runic_gods.profile_short");
        BlockPos at = new BlockPos(8, 2, 8);
        var boss = GameTestSupport.spawnBoss(helper, "runic_gods:" + god, at);
        var target = helper.spawn(EntityType.HUSK, at.offset(7, 0, 0));
        target.setNoAi(true);
        target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(10000);
        target.setHealth(10000);
        boss.getRandom().setSeed(0x5EEDL + god.hashCode());
        helper.runAfterDelay(2, () -> boss.setTarget(target));
        helper.runAfterDelay(40, () -> boss.getEncounterController().metrics().enable());
        helper.runAfterDelay(80, () -> {
            for (int y = 0; y < 4; y++) helper.setBlock(at.offset(3, y, 0), Blocks.STONE);
        });
        helper.runAfterDelay(120, () -> {
            for (int y = 0; y < 4; y++) helper.setBlock(at.offset(3, y, 0), Blocks.AIR);
            var absolute = helper.absolutePos(at.offset(9, 0, 3));
            target.setPos(absolute.getX() + 0.5, absolute.getY(), absolute.getZ() + 0.5);
            boss.setTarget(target);
        });
        helper.runAfterDelay(shortFixture ? 170 : 320, () -> boss.setHealth(boss.getMaxHealth() * 0.25f));
        helper.runAfterDelay(shortFixture ? 240 : 640, () -> {
            var metrics = boss.getEncounterController().metrics();
            helper.assertTrue(metrics.sampleCount() >= (shortFixture ? 150 : 550), "insufficient real boss ticks captured");
            String row = metrics.row(god);
            try {
                var path = FMLPaths.GAMEDIR.get().resolve("runic_gods/telemetry/encounter-profile.csv");
                Files.createDirectories(path.getParent());
                boolean fresh = !Files.exists(path);
                Files.writeString(path, (fresh ? EncounterMetrics.HEADER + System.lineSeparator() : "")
                        + row + System.lineSeparator(), StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (java.io.IOException exception) {
                throw new RuntimeException(exception);
            }
            RunicGodsMod.LOGGER.info("Encounter profile: {}", row);
            target.discard();
            boss.discard();
            helper.succeed();
        });
    }
}


