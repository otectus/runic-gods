package com.otectus.runic_gods.gametest;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.boss.ParticipationLedger;
import com.otectus.runic_gods.content.TemporaryBossBlock;
import com.otectus.runic_gods.registry.ModBlocks;
import com.otectus.runic_gods.worldstate.BossReconciler;
import com.otectus.runic_gods.worldstate.GodWorldState;
import com.otectus.runic_gods.worldstate.TowerAssignment;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/**
 * Phase 4 lifecycle coverage: who a defeat actually pays, what a fight is
 * allowed to build, and what happens to a record whose boss is not there.
 *
 * The reward test works on the participation ledger rather than on the loot
 * drop itself. A mock {@code ServerPlayer} cannot log in under GameTest (its
 * connection has no channel) and {@code makeMockPlayer(net.minecraft.world.level.GameType.CREATIVE)} is not in the level,
 * so {@code collectParticipants} could never resolve one; the ledger and its
 * gate are the layer directly below that lookup and are what decides the
 * answer. Each state-mutating test owns its batch.
 */
@GameTestHolder(RunicGodsMod.MODID)
@PrefixGameTestTemplate(false)
public class BossLifecycleTests {

    private static final String AUREX = "runic_gods:aurex";
    private static final BlockPos SPAWN = new BlockPos(12, 2, 12);

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 400, batch = "lifecycle_participation")
    public static void defeatRewardsOnlyRealParticipants(GameTestHelper helper) {
        GodBossEntity boss = GameTestSupport.spawnBoss(helper, AUREX, SPAWN);

        helper.runAfterDelay(2, () -> {
            Player fighter = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
            fighter.setPos(boss.getX() + 2, boss.getY(), boss.getZ());
            Player bystander = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
            bystander.setPos(boss.getX() + 3, boss.getY(), boss.getZ());

            float maxHealth = boss.getMaxHealth();
            float bar = ParticipationLedger.threshold(maxHealth);

            // One player fights; the other only stands in the arena
            boss.hurt(helper.getLevel().damageSources().playerAttack(fighter), bar * 5.0F);

            helper.assertTrue(boss.participation().damageBy(fighter.getUUID()) > 0.0F,
                    "the ledger did not credit the player who hit the boss");
            helper.assertTrue(
                    boss.participation().isRewardable(fighter.getUUID(), maxHealth, false, false),
                    "the player who fought was not counted as a participant");
            helper.assertTrue(
                    !boss.participation().isRewardable(bystander.getUUID(), maxHealth, false, false),
                    "a bystander who never hit the boss was counted as a participant");
            helper.assertTrue(
                    !boss.participation().isRewardable(fighter.getUUID(), maxHealth, true, false),
                    "a spectator was counted as a participant");
            helper.assertTrue(
                    !boss.participation().isRewardable(fighter.getUUID(), maxHealth, false, true),
                    "a creative player was counted as a participant");

            boss.discard();
            helper.succeed();
        });
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 400, batch = "lifecycle_temp_blocks")
    public static void temporaryBlocksAreAirOnlyAndDimensionScoped(GameTestHelper helper) {
        GodBossEntity boss = GameTestSupport.spawnBoss(helper, AUREX, SPAWN);

        helper.runAfterDelay(2, () -> {
            ServerLevel level = helper.getLevel();
            BlockPos floor = helper.absolutePos(SPAWN).offset(3, -1, 0);
            level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
            BlockPos above = floor.above();
            level.setBlockAndUpdate(above, Blocks.SNOW.defaultBlockState());

            // A snow layer is replaceable in vanilla terms but it is not air
            helper.assertTrue(!TemporaryBossBlock.place(level, above,
                            ModBlocks.CONSTRUCT_ANCHOR.get(), 40, boss),
                    "a temporary block overwrote a non-air block");
            helper.assertTrue(level.getBlockState(above).is(Blocks.SNOW),
                    "the replaced block was not left alone at " + above);

            level.setBlockAndUpdate(above, Blocks.AIR.defaultBlockState());
            helper.assertTrue(TemporaryBossBlock.place(level, above,
                            ModBlocks.CONSTRUCT_ANCHOR.get(), 40, boss),
                    "a temporary block refused an empty spot over a floor");

            helper.assertTrue(TemporaryBossBlock.ownerOf(level, above) == boss,
                    "the raised block did not resolve back to the boss that raised it");
            helper.assertTrue(TemporaryBossBlock.ownerOf(level, above.above()) == null,
                    "an unrecorded position guessed at an owner instead of failing closed");

            // The same coordinates in another dimension belong to nobody
            ServerLevel nether = level.getServer().getLevel(Level.NETHER);
            if (nether != null) {
                helper.assertTrue(TemporaryBossBlock.ownerOf(nether, above) == null,
                        "a block in the nether resolved to an overworld fight");
                TemporaryBossBlock.clear(nether, above);
                helper.assertTrue(level.getBlockState(above).is(ModBlocks.CONSTRUCT_ANCHOR.get()),
                        "clearing in the nether took the overworld block");
            }

            boss.getEncounterController().releaseOwnedObjects();
            helper.assertTrue(level.getBlockState(above).isAir(),
                    "the arena sweep left the block standing at " + above);
            helper.assertTrue(level.getBlockState(floor).is(Blocks.STONE),
                    "the sweep took the floor with it");

            boss.discard();
            helper.succeed();
        });
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 400, batch = "lifecycle_reconcile")
    public static void staleAliveRecordIsReconciledIntoARespawn(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        GodWorldState state = GodWorldState.get(level.getServer());
        state.clearAllForTests();
        BossReconciler.resetForTests();

        // A record that claims a live boss no entity has ever answered to
        BlockPos center = helper.absolutePos(SPAWN);
        BoundingBox bounds = new BoundingBox(
                center.getX() - 12, center.getY() - 6, center.getZ() - 12,
                center.getX() + 12, center.getY() + 6, center.getZ() + 12);
        state.setTower(AUREX, TowerAssignment.pending(AUREX, center, bounds,
                        level.dimension().location().toString())
                .markAlive(UUID.randomUUID()));

        int recovered = BossReconciler.reconcile(level.getServer(), 1);
        helper.assertTrue(recovered == 1, "the reconciler recovered " + recovered + " records, expected 1");

        TowerAssignment record = state.getTower(AUREX).orElseThrow();
        helper.assertTrue(!record.bossAlive(), "the stale record still claims a live boss");
        helper.assertTrue(record.bossEntityUUID() == null, "the stale entity id survived recovery");
        helper.assertTrue(record.respawnDueTime() > level.getGameTime(),
                "no respawn was scheduled; due time is " + record.respawnDueTime());

        // A record with nothing to reconcile is left where it is
        int again = BossReconciler.reconcile(level.getServer(), 1);
        helper.assertTrue(again == 0, "a dead record was reconciled a second time");

        state.clearAllForTests();
        BossReconciler.resetForTests();
        helper.succeed();
    }
}

