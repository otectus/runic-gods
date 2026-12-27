package com.otectus.runic_gods.gametest;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.boss.BossPhase;
import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.network.ModNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Proves a boss keeps its health percentage, phase and final-phase index across
 * an NBT round trip, and that reloading never replays the enrage presentation.
 */
@GameTestHolder(RunicGodsMod.MODID)
@PrefixGameTestTemplate(false)
public class BossPersistenceTests {

    private static final String AUREX = "runic_gods:aurex";
    private static final BlockPos SPAWN = new BlockPos(12, 2, 12);

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena", timeoutTicks = 400)
    public static void healthPercentSurvivesNbtRoundTrip(GameTestHelper helper) {
        GodBossEntity boss = GameTestSupport.spawnBoss(helper, AUREX, SPAWN);
        helper.runAfterDelay(2, () -> {
            GameTestSupport.damageToPercent(boss, 0.51f);
            GodBossEntity copy = GameTestSupport.nbtRoundTrip(helper, boss);
            helper.runAfterDelay(5, () -> {
                float pct = copy.getHealth() / copy.getMaxHealth();
                helper.assertTrue(Math.abs(pct - 0.51f) < 0.01f,
                        "health percent after reload was " + pct + ", expected 0.51");
                copy.discard();
                helper.succeed();
            });
        });
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena", timeoutTicks = 400)
    public static void enragedStateSurvivesNbtRoundTrip(GameTestHelper helper) {
        GodBossEntity boss = GameTestSupport.spawnBoss(helper, AUREX, SPAWN);
        Player target = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        target.setPos(boss.getX() + 4, boss.getY(), boss.getZ());

        helper.runAfterDelay(2, () -> {
            boss.setTarget(target);
            GameTestSupport.damageToPercent(boss, 0.10f);
        });

        // The final phase opens only after the whole transition window has run
        helper.runAfterDelay(60, () -> {
            helper.assertTrue(boss.isEnraged(), "boss did not enrage at 10% health");
            boss.setSpellCooldown(37);
            float pctBefore = boss.getHealth() / boss.getMaxHealth();

            GodBossEntity copy = GameTestSupport.nbtRoundTrip(helper, boss);
            copy.setTarget(target);

            helper.runAfterDelay(5, () -> {
                assertEnragedAfterReload(helper, copy);
                helper.assertTrue(copy.getSpellCooldown() <= 37 && copy.getSpellCooldown() >= 30,
                        "spell cooldown was not carried over: " + copy.getSpellCooldown());
                float pct = copy.getHealth() / copy.getMaxHealth();
                helper.assertTrue(Math.abs(pct - pctBefore) < 0.01f,
                        "health percent after reload was " + pct + ", expected " + pctBefore);
                copy.discard();
                helper.succeed();
            });
        });
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena", timeoutTicks = 400)
    public static void reloadDoesNotReplayEnrageVfx(GameTestHelper helper) {
        GodBossEntity boss = GameTestSupport.spawnBoss(helper, AUREX, SPAWN);
        Player target = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        target.setPos(boss.getX() + 4, boss.getY(), boss.getZ());

        helper.runAfterDelay(2, () -> {
            boss.setTarget(target);
            GameTestSupport.damageToPercent(boss, 0.10f);
        });

        helper.runAfterDelay(60, () -> {
            helper.assertTrue(boss.isEnraged(), "boss did not enrage at 10% health");
            int sendsBefore = ModNetwork.TRACKING_SENDS.get();

            GodBossEntity copy = GameTestSupport.nbtRoundTrip(helper, boss);
            copy.setTarget(target);

            helper.runAfterDelay(5, () -> {
                int sendsAfter = ModNetwork.TRACKING_SENDS.get();
                helper.assertTrue(sendsAfter == sendsBefore,
                        "reload emitted " + (sendsAfter - sendsBefore) + " client packet(s)");
                copy.discard();
                helper.succeed();
            });
        });
    }

    private static void assertEnragedAfterReload(GameTestHelper helper, GodBossEntity copy) {
        helper.assertTrue(copy.getCurrentPhase() == BossPhase.ENRAGED,
                "phase after reload was " + copy.getCurrentPhase());
        helper.assertTrue(copy.isEnraged(), "DATA_ENRAGED was not synced after reload");

        helper.assertTrue(copy.getEncounterController().phaseIndex() == 1,
                "phase index after reload was " + copy.getEncounterController().phaseIndex());

        // The built-in gods set both multipliers to 1.0, so the final phase adds no
        // stat modifier at all - the action rate is its only pressure axis.
        var atkAttr = copy.getAttribute(Attributes.ATTACK_DAMAGE);
        helper.assertTrue(atkAttr != null
                        && atkAttr.getModifier(GodBossEntity.enrageDamageModifierId()) == null,
                "a 1.0 enrage damage multiplier still produced a modifier");

        var speedAttr = copy.getAttribute(Attributes.MOVEMENT_SPEED);
        helper.assertTrue(speedAttr != null
                        && speedAttr.getModifier(GodBossEntity.enrageSpeedModifierId()) == null,
                "a 1.0 enrage speed multiplier still produced a modifier");
    }
}
