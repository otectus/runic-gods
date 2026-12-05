package com.otectus.runic_gods.gametest;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.boss.ability.ActionContext;
import com.otectus.runic_gods.boss.ability.BossAbilityProfile;
import com.otectus.runic_gods.boss.ability.BossAction;
import com.otectus.runic_gods.boss.ability.profile.CreationProfile;
import com.otectus.runic_gods.boss.ability.profile.DeathProfile;
import com.otectus.runic_gods.boss.encounter.BossEncounterController;
import com.otectus.runic_gods.boss.encounter.EncounterMemory;
import com.otectus.runic_gods.boss.encounter.EncounterState;
import com.otectus.runic_gods.content.TemporaryBossBlock;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/**
 * Proves the four exclusive encounter rule sets do what the fight design says:
 * blocks only ever go up where there was nothing, they always come back down,
 * the mark stacks and unstacks, and Khelr's recovery is worth punishing.
 */
@GameTestHolder(RunicGodsMod.MODID)
@PrefixGameTestTemplate(false)
public class EncounterRulesTests {

    private static final String AUREX = "runic_gods:aurex";
    private static final String MORTYSS = "runic_gods:mortyss";
    private static final String VIREN = "runic_gods:viren";
    private static final String KHELR = "runic_gods:khelr";

    private static final BlockPos SPAWN = new BlockPos(12, 2, 12);

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
            timeoutTicks = 400, batch = "rules_aurex_anchors")
    public static void aurexAnchorsPlaceOnlyOnReplaceableAndExpire(GameTestHelper helper) {
        GodBossEntity boss = GameTestSupport.spawnBoss(helper, AUREX, SPAWN);
        Player target = mockPlayerNear(helper, boss, 8.0);

        helper.runAfterDelay(2, () -> {
            ServerLevel level = helper.getLevel();
            seat(target, boss, 8.0);
            boss.setTarget(target);
            BossEncounterController controller = boss.getEncounterController();
            controller.memory().putInt(EncounterMemory.PENDING_ACTION, 1);

            BossAction wall = controller.profile().selectAction(controller.context());
            helper.assertTrue(wall != null && CreationProfile.RAISE_WALL.equals(wall.id()),
                    "the wall rule did not offer creation/raise_wall");
            wall.execute().accept(actionContext(helper, boss, target, target.position()));

            List<BlockPos> anchors = standing(level, controller, ModBlocks.CONSTRUCT_ANCHOR.get());
            helper.assertTrue(!anchors.isEmpty(), "the wall raised no anchors at all");
            helper.assertTrue(anchors.size() <= 3, "the wall raised " + anchors.size() + " anchors");
            for (BlockPos anchor : anchors) {
                // The anchor stands on the floor, and the floor itself is untouched
                helper.assertTrue(level.getBlockState(anchor.below()).is(Blocks.STONE),
                        "the wall replaced the arena floor under " + anchor);
            }

            controller.clearTemporaryBlocks();
            for (BlockPos anchor : anchors) {
                helper.assertTrue(level.getBlockState(anchor).isAir(),
                        "an anchor survived the arena sweep at " + anchor);
            }

            boss.discard();
            helper.succeed();
        });
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
            timeoutTicks = 400, batch = "rules_mortyss_mark")
    public static void mortyssMarksStackAndCandleClears(GameTestHelper helper) {
        GodBossEntity boss = GameTestSupport.spawnBoss(helper, MORTYSS, SPAWN);
        Player target = mockPlayerNear(helper, boss, 3.0);

        helper.runAfterDelay(2, () -> {
            seat(target, boss, 3.0);
            boss.setTarget(target);
            BossEncounterController controller = boss.getEncounterController();
            BossAbilityProfile profile = controller.profile();

            for (int i = 0; i < 3; i++) {
                profile.onBossDealtDamage(controller.context(), target, 4.0F);
            }
            helper.assertTrue(DeathProfile.markStacks(target) == 3,
                    "three hits left " + DeathProfile.markStacks(target) + " stacks, expected 3");

            profile.onEngage(controller.context());
            List<BlockPos> candles = new ArrayList<>(controller.memory().candlePositions());
            helper.assertTrue(!candles.isEmpty(), "mortyss lit no candles when the fight opened");

            helper.getLevel().destroyBlock(candles.get(0), false);
            helper.assertTrue(DeathProfile.markStacks(target) == 2,
                    "breaking a candle left " + DeathProfile.markStacks(target) + " stacks, expected 2");

            controller.clearTemporaryBlocks();
            boss.discard();
            helper.succeed();
        });
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
            timeoutTicks = 400, batch = "rules_viren_growth")
    public static void virenArrowImpactSpawnsRootsAndBloomHeals(GameTestHelper helper) {
        GodBossEntity boss = GameTestSupport.spawnBoss(helper, VIREN, SPAWN);

        helper.runAfterDelay(2, () -> {
            ServerLevel level = helper.getLevel();
            BossEncounterController controller = boss.getEncounterController();
            BossAbilityProfile profile = controller.profile();

            BlockPos impact = boss.blockPosition().offset(5, 0, 0);
            BlockHitResult hit = new BlockHitResult(
                    Vec3.atCenterOf(impact), Direction.UP, impact, false);
            profile.onProjectileImpact(controller.context(), new Arrow(level, boss), hit);

            helper.assertTrue(!standing(level, controller, ModBlocks.LIFEWOOD_ROOTS.get()).isEmpty(),
                    "the arrow seeded no roots where it landed");

            GameTestSupport.damageToPercent(boss, 0.5f);
            controller.memory().putInt(EncounterMemory.PENDING_ACTION, 1);
            BossAction bloom = controller.profile().selectAction(controller.context());
            helper.assertTrue(bloom != null, "the bloom rule offered no action");
            bloom.execute().accept(actionContext(helper, boss, null, boss.position()));

            int blooms = standing(level, controller, ModBlocks.HEALING_BLOOM.get()).size();
            helper.assertTrue(blooms > 0, "viren planted no blooms");

            float before = boss.getHealth();
            for (int tick = 0; tick < 40; tick++) {
                boss.tickCount++;
                profile.tickArena(controller.context());
            }
            // 2 hp/s per bloom over two seconds
            float expected = 2.0F * blooms * 2.0F;
            float healed = boss.getHealth() - before;
            helper.assertTrue(Math.abs(healed - expected) <= 1.0F,
                    "blooms healed " + healed + ", expected about " + expected);

            controller.clearTemporaryBlocks();
            boss.discard();
            helper.succeed();
        });
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
            timeoutTicks = 400, batch = "rules_khelr_recovery")
    public static void khelrRecoveryVulnerability(GameTestHelper helper) {
        GodBossEntity boss = GameTestSupport.spawnBoss(helper, KHELR, SPAWN);
        Player attacker = mockPlayerNear(helper, boss, 2.0);

        helper.runAfterDelay(2, () -> {
            BossEncounterController controller = boss.getEncounterController();
            BossAbilityProfile profile = controller.profile();
            var source = helper.getLevel().damageSources().playerAttack(attacker);

            controller.forceStateForTests(EncounterState.RECOVERY);
            float punished = profile.modifyIncomingDamage(controller.context(), source, 10.0F);
            helper.assertTrue(Math.abs(punished - 15.0F) < 0.01F,
                    "recovery damage was " + punished + ", expected 15");

            controller.forceStateForTests(EncounterState.ATTACK_SELECT);
            float normal = profile.modifyIncomingDamage(controller.context(), source, 10.0F);
            helper.assertTrue(Math.abs(normal - 10.0F) < 0.01F,
                    "damage outside the recovery window was " + normal + ", expected 10");

            boss.discard();
            helper.succeed();
        });
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
            timeoutTicks = 400, batch = "rules_temp_blocks")
    public static void temporaryBlocksNeverReplaceSolid(GameTestHelper helper) {
        GodBossEntity boss = GameTestSupport.spawnBoss(helper, AUREX, SPAWN);

        helper.runAfterDelay(2, () -> {
            ServerLevel level = helper.getLevel();
            BlockPos floor = floorUnder(level, boss.blockPosition().offset(3, 0, 0));
            BlockPos above = floor.above();
            helper.assertTrue(level.getBlockState(floor).is(Blocks.STONE),
                    "the arena floor probe found " + level.getBlockState(floor));

            helper.assertTrue(!TemporaryBossBlock.place(level, floor,
                            ModBlocks.CONSTRUCT_ANCHOR.get(), 40, boss),
                    "a temporary block replaced the arena floor");
            helper.assertTrue(level.getBlockState(floor).is(Blocks.STONE),
                    "the arena floor was overwritten at " + floor);

            helper.assertTrue(TemporaryBossBlock.place(level, above,
                            ModBlocks.CONSTRUCT_ANCHOR.get(), 40, boss),
                    "a temporary block refused an empty spot above the floor");
            helper.assertTrue(level.getBlockState(above).is(ModBlocks.CONSTRUCT_ANCHOR.get()),
                    "the anchor did not go up at " + above);

            boss.getEncounterController().clearTemporaryBlocks();
            helper.assertTrue(level.getBlockState(above).isAir(),
                    "the arena sweep left the block standing");

            boss.discard();
            helper.succeed();
        });
    }

    // --- helpers ---

    private static Player mockPlayerNear(GameTestHelper helper, GodBossEntity boss, double distance) {
        Player player = helper.makeMockSurvivalPlayer();
        seat(player, boss, distance);
        return player;
    }

    /** The first solid block at or below a column, so the tests never guess the frame. */
    private static BlockPos floorUnder(ServerLevel level, BlockPos from) {
        BlockPos probe = from;
        while (level.getBlockState(probe).isAir() && probe.getY() > level.getMinBuildHeight()) {
            probe = probe.below();
        }
        return probe;
    }

    /** Puts a mock player back beside the boss; it is not in the level to hold itself there. */
    private static void seat(Player player, GodBossEntity boss, double distance) {
        player.setPos(boss.getX() + distance, boss.getY(), boss.getZ());
    }

    /** Everything this fight raised that is still standing, as absolute positions. */
    private static List<BlockPos> standing(ServerLevel level, BossEncounterController controller,
                                           net.minecraft.world.level.block.Block block) {
        List<BlockPos> found = new ArrayList<>();
        for (BlockPos pos : controller.memory().tempBlocks()) {
            if (level.getBlockState(pos).is(block)) {
                found.add(pos);
            }
        }
        return found;
    }

    private static ActionContext actionContext(GameTestHelper helper, GodBossEntity boss,
                                               Player target, Vec3 aim) {
        GodDefinition god = boss.getGodDefinition();
        return new ActionContext(boss, helper.getLevel(), target, aim, god,
                god != null ? god.divineDomain() : "");
    }
}
