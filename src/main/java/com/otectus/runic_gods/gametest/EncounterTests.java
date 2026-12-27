package com.otectus.runic_gods.gametest;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.boss.encounter.BossEncounterController;
import com.otectus.runic_gods.boss.encounter.EncounterScaling;
import com.otectus.runic_gods.boss.telemetry.EncounterTelemetry;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.network.ModNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Proves the encounter controller drives the fight: it engages, survives a
 * reload, scales for a party inside the published bound, and moves exactly one
 * pressure axis when the final phase opens.
 */
@GameTestHolder(RunicGodsMod.MODID)
@PrefixGameTestTemplate(false)
public class EncounterTests {

    private static final String AUREX = "runic_gods:aurex";
    private static final BlockPos SPAWN = new BlockPos(12, 2, 12);

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
            timeoutTicks = 400, batch = "encounter_engage")
    public static void controllerEntersAttackSelectOnTarget(GameTestHelper helper) {
        GodBossEntity boss = GameTestSupport.spawnBoss(helper, AUREX, SPAWN);
        Player target = mockPlayerNear(helper, boss);

        helper.runAfterDelay(2, () -> boss.setTarget(target));
        helper.runAfterDelay(7, () -> {
            BossEncounterController controller = boss.getEncounterController();
            helper.assertTrue(controller.state().isCombat(),
                    "controller was in " + controller.state() + ", expected a combat state");
            boss.discard();
            helper.succeed();
        });
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
            timeoutTicks = 400, batch = "encounter_reload")
    public static void controllerStateSurvivesReload(GameTestHelper helper) {
        GodBossEntity boss = GameTestSupport.spawnBoss(helper, AUREX, SPAWN);
        Player target = mockPlayerNear(helper, boss);

        helper.runAfterDelay(2, () -> {
            boss.setTarget(target);
            GameTestSupport.damageToPercent(boss, 0.1f);
        });

        helper.runAfterDelay(60, () -> {
            helper.assertTrue(boss.getEncounterController().phaseIndex() == 1,
                    "boss never reached the final phase before the reload");
            int sendsBefore = ModNetwork.TRACKING_SENDS.get();

            GodBossEntity copy = GameTestSupport.nbtRoundTrip(helper, boss);
            copy.setTarget(target);

            helper.runAfterDelay(4, () -> {
                BossEncounterController controller = copy.getEncounterController();
                helper.assertTrue(controller.state().isCombat(),
                        "state after reload was " + controller.state());
                helper.assertTrue(controller.phaseIndex() == 1,
                        "phase index after reload was " + controller.phaseIndex());
                // A reloaded boss re-enters the final phase silently: no clip, no packet
                helper.assertTrue(copy.getLastAction().isEmpty(),
                        "reload replayed a transition clip: " + copy.getLastAction());
                helper.assertTrue(ModNetwork.TRACKING_SENDS.get() == sendsBefore,
                        "reload replayed the transition presentation");
                copy.discard();
                helper.succeed();
            });
        });
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
            timeoutTicks = 400, batch = "encounter_scaling")
    public static void multiplayerScalingIsBounded(GameTestHelper helper) {
        GodBossEntity solo = GameTestSupport.spawnBoss(helper, AUREX, SPAWN);
        GodBossEntity party = GameTestSupport.spawnBoss(helper, AUREX, SPAWN.offset(4, 0, 0));

        helper.runAfterDelay(2, () -> {
            solo.getEncounterController().applyScaling(1);
            party.getEncounterController().applyScaling(4);

            double healthRatio = party.getMaxHealth() / solo.getMaxHealth();
            double expected = EncounterScaling.healthMultiplier(4);
            helper.assertTrue(Math.abs(healthRatio - expected) < 0.01,
                    "health ratio was " + healthRatio + ", expected " + expected);

            double attackRatio = attack(party) / attack(solo);
            helper.assertTrue(attackRatio < healthRatio,
                    "attack ratio " + attackRatio + " was not below health ratio " + healthRatio);

            // Scaling a wounded boss keeps its health fraction
            GameTestSupport.damageToPercent(solo, 0.5f);
            solo.getEncounterController().applyScaling(3);
            float pct = solo.getHealth() / solo.getMaxHealth();
            helper.assertTrue(Math.abs(pct - 0.5f) < 0.01f,
                    "health percent after scaling was " + pct + ", expected 0.5");

            solo.discard();
            party.discard();
            helper.succeed();
        });
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
            timeoutTicks = 400, batch = "encounter_final_phase")
    public static void finalPhaseChangesOneAxis(GameTestHelper helper) {
        GodBossEntity boss = GameTestSupport.spawnBoss(helper, AUREX, SPAWN);
        Player target = mockPlayerNear(helper, boss);

        helper.runAfterDelay(2, () -> {
            boss.setTarget(target);
            GameTestSupport.damageToPercent(boss, 0.2f);
        });

        helper.runAfterDelay(80, () -> {
            BossEncounterController controller = boss.getEncounterController();
            helper.assertTrue(controller.phaseIndex() == 1,
                    "boss never entered the final phase, state=" + controller.state());

            var atkAttr = boss.getAttribute(Attributes.ATTACK_DAMAGE);
            helper.assertTrue(atkAttr != null
                            && atkAttr.getModifier(GodBossEntity.enrageDamageModifierId()) == null,
                    "the final phase still raises attack damage");
            var speedAttr = boss.getAttribute(Attributes.MOVEMENT_SPEED);
            helper.assertTrue(speedAttr != null
                            && speedAttr.getModifier(GodBossEntity.enrageSpeedModifierId()) == null,
                    "the final phase still raises movement speed");

            helper.assertTrue(controller.scaleTicks(60) == 50,
                    "action rate did not tighten: scaleTicks(60) = " + controller.scaleTicks(60));
            helper.assertTrue("enrage_transition".equals(boss.getLastAction()),
                    "transition clip was " + boss.getLastAction());

            boss.discard();
            helper.succeed();
        });
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
            timeoutTicks = 400, batch = "encounter_telemetry")
    public static void telemetryWritesRow(GameTestHelper helper) {
        Path csv = EncounterTelemetry.csvPath();
        deleteQuietly(helper, csv);
        RunicGodsConfig.COMMON.telemetryCsvEnabled.set(true);

        GodBossEntity boss = GameTestSupport.spawnBoss(helper, AUREX, SPAWN);
        Player target = mockPlayerNear(helper, boss);

        helper.runAfterDelay(2, () -> boss.setTarget(target));
        helper.runAfterDelay(10, () -> {
            boss.setLastHurtByPlayer(target);
            boss.hurt(boss.damageSources().playerAttack(target), 1.0E6F);
            RunicGodsConfig.COMMON.telemetryCsvEnabled.set(false);
            helper.assertTrue(EncounterTelemetry.awaitWrites(5000), "the telemetry row was never written");

            helper.assertTrue(Files.isRegularFile(csv), "no telemetry file at " + csv);
            List<String> lines = readLines(helper, csv);
            helper.assertTrue(lines.size() >= 2, "telemetry file has no data row");

            String row = lines.get(lines.size() - 1);
            helper.assertTrue(row.startsWith(AUREX + ","), "last telemetry row was: " + row);
            helper.assertTrue(row.split(",", -1).length == 10,
                    "telemetry row had " + row.split(",", -1).length + " columns: " + row);

            deleteQuietly(helper, csv);
            helper.succeed();
        });
    }

    // --- helpers ---

    private static Player mockPlayerNear(GameTestHelper helper, GodBossEntity boss) {
        Player player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        player.setPos(boss.getX() + 6.0, boss.getY(), boss.getZ());
        return player;
    }

    private static double attack(GodBossEntity boss) {
        var attr = boss.getAttribute(Attributes.ATTACK_DAMAGE);
        return attr != null ? attr.getValue() : 0.0;
    }

    private static List<String> readLines(GameTestHelper helper, Path path) {
        try {
            return Files.readAllLines(path);
        } catch (IOException e) {
            helper.fail("could not read " + path + ": " + e.getMessage());
            return List.of();
        }
    }

    private static void deleteQuietly(GameTestHelper helper, Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException e) {
            helper.fail("could not delete " + path + ": " + e.getMessage());
        }
    }
}
