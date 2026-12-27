package com.otectus.runic_gods.gametest;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.boss.ability.ActionContext;
import com.otectus.runic_gods.boss.ability.BossAction;
import com.otectus.runic_gods.boss.ability.profile.ArcanaProfile;
import com.otectus.runic_gods.boss.encounter.ActionRunner;
import com.otectus.runic_gods.boss.encounter.EncounterMemory;
import com.otectus.runic_gods.boss.encounter.EncounterState;
import com.otectus.runic_gods.boss.encounter.GoalKind;
import com.otectus.runic_gods.data.GodDefinition;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.concurrent.atomic.AtomicInteger;

@GameTestHolder(RunicGodsMod.MODID)
@PrefixGameTestTemplate(false)
public class CombatStabilizationTests {
    private static final BlockPos SPAWN = new BlockPos(8, 2, 8);

    private static GodBossEntity boss(GameTestHelper helper) {
        GodBossEntity boss = GameTestSupport.spawnBoss(helper, "runic_gods:aurex", SPAWN);
        boss.setNoAi(true);
        return boss;
    }

    private static Player target(GameTestHelper helper, GodBossEntity boss) {
        Player target = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        target.setPos(boss.getX() + 3, boss.getY(), boss.getZ());
        boss.setTarget(target);
        return target;
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena", batch = "combat_target_bounds")
    public static void targetingRejectsCreativeAndPlayersOutsideTheArena(GameTestHelper helper) {
        GodBossEntity boss = boss(helper);
        Player survival = target(helper, boss);
        var targeting = boss.getEncounterController().targeting();
        helper.assertTrue(targeting.valid(survival), "nearby survival player was rejected");
        Player creative = helper.makeMockPlayer(net.minecraft.world.level.GameType.CREATIVE);
        creative.setPos(survival.position());
        helper.assertTrue(!targeting.valid(creative), "creative player could engage boss");
        survival.setPos(targeting.anchor().add(targeting.radius() + 2, 0, 0));
        helper.assertTrue(!targeting.valid(survival), "player beyond arena boundary stayed a valid target");
        boss.discard();
        helper.succeed();
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena", batch = "combat_reload_marks")
    public static void reloadDropsUnseenDelayedDamageAndRetainsCleanupOwnership(GameTestHelper helper) {
        GodBossEntity boss = boss(helper);
        var controller = boss.getEncounterController();
        java.util.UUID hazard = java.util.UUID.randomUUID();
        controller.memory().hazards().add(hazard);
        controller.memory().marks(EncounterMemory.ECHOES).add(new EncounterMemory.TimedMark(
                boss.position(), helper.getLevel().getGameTime() + 1));
        net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        controller.save(tag);
        controller.load(tag);
        helper.assertTrue(controller.memory().marks(EncounterMemory.ECHOES).isEmpty(), "reload retained invisible pending impact");
        helper.assertTrue(controller.memory().hazards().contains(hazard), "reload lost hazard cleanup identity");
        boss.discard();
        helper.succeed();
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena", batch = "combat_claims")
    public static void weaponCommitmentRejectsCompetingActions(GameTestHelper helper) {
        GodBossEntity boss = boss(helper);
        target(helper, boss);
        var controller = boss.getEncounterController();
        controller.forceStateForTests(EncounterState.ATTACK_SELECT);
        helper.assertTrue(controller.tryBeginGoalAction(GoalKind.RANGED), "ranged action did not claim selection");
        helper.assertTrue(!controller.tryBeginGoalAction(GoalKind.MELEE), "melee replaced committed ranged draw");
        helper.assertTrue(!controller.permits(GoalKind.SPELL), "spell can interrupt a committed weapon action");
        controller.tick();
        helper.assertTrue(controller.state() == EncounterState.ATTACK_SELECT, "profile preempted weapon action");
        controller.finishGoalAction(GoalKind.RANGED, 0);
        helper.assertTrue(controller.state() == EncounterState.RECOVERY, "weapon contact has no recovery");
        for (int i = 0; i < 9; i++) controller.tick();
        helper.assertTrue(controller.state() == EncounterState.RECOVERY, "minimum recovery was erased");
        boss.discard();
        helper.succeed();
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena", batch = "combat_interrupt")
    public static void damageEventInterruptsCastEvenWithExistingHurtAnimation(GameTestHelper helper) {
        GodBossEntity boss = boss(helper);
        Player target = target(helper, boss);
        var controller = boss.getEncounterController();
        controller.forceStateForTests(EncounterState.ATTACK_SELECT);
        AtomicInteger executions = new AtomicInteger();
        BossAction action = new BossAction(ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "test/interrupt"),
                12, 12, GodDefinition.SpellEntry.TRACKING_NONE, false, true,
                ctx -> executions.incrementAndGet());
        boss.hurtTime = 10;
        controller.beginAction(action);
        // A monotonic server damage callback, even when hurtTime was already 10.
        controller.onDamage(boss.damageSources().playerAttack(target), 1);
        controller.tick();
        helper.assertTrue(controller.state() == EncounterState.RECOVERY, "interrupted cast stayed active");
        helper.assertTrue(!boss.isCasting() && executions.get() == 0, "interrupted action executed or kept cast pose");
        boss.discard();
        helper.succeed();
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena", batch = "combat_self_action")
    public static void selfActionCanReleaseWithoutLiveTarget(GameTestHelper helper) {
        GodBossEntity boss = boss(helper);
        AtomicInteger executions = new AtomicInteger();
        ActionRunner runner = new ActionRunner(boss);
        runner.begin(new BossAction(ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "test/self"), 10, 10,
                GodDefinition.SpellEntry.TRACKING_NONE, false, false, ctx -> executions.incrementAndGet()), null, 10);
        for (int i = 0; i < 9; i++) helper.assertTrue(runner.tickTelegraph() == ActionRunner.Beat.TELEGRAPHING,
                "self action released early");
        helper.assertTrue(runner.tickTelegraph() == ActionRunner.Beat.RELEASE, "telegraph exceeded its server duration");
        helper.assertTrue(runner.release() && executions.get() == 1, "self action incorrectly requires a target");
        runner.finish(40);
        boss.discard();
        helper.succeed();
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena", batch = "combat_cleanup")
    public static void encounterCleanupRemovesHazardsSummonsAndDelayedMarks(GameTestHelper helper) {
        GodBossEntity boss = boss(helper);
        var memory = boss.getEncounterController().memory();
        AreaEffectCloud cloud = new AreaEffectCloud(helper.getLevel(), boss.getX(), boss.getY(), boss.getZ());
        cloud.setDuration(200);
        helper.getLevel().addFreshEntity(cloud);
        memory.hazards().add(cloud.getUUID());
        var summon = helper.spawn(EntityType.WOLF, SPAWN.offset(2, 0, 0));
        summon.setNoAi(true);
        memory.summons().add(summon.getUUID());
        memory.marks(EncounterMemory.ECHOES).add(new EncounterMemory.TimedMark(boss.position(), 100));
        boss.setCasting(true);
        helper.runAfterDelay(3, () -> {
            boss.getEncounterController().releaseOwnedObjects();
            helper.assertTrue(cloud.isRemoved() && summon.isRemoved(), "owned entities outlived encounter");
            helper.assertTrue(memory.marks(EncounterMemory.ECHOES).isEmpty() && !boss.isCasting(),
                    "delayed damage or pose survived cleanup");
            boss.discard();
            helper.succeed();
        });
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena", batch = "combat_cover")
    public static void arcaneHitscanStopsAtSolidCover(GameTestHelper helper) {
        GodBossEntity boss = boss(helper);
        var victim = helper.spawn(EntityType.ZOMBIE, SPAWN.offset(6, 0, 0));
        victim.setNoAi(true);
        float before = victim.getHealth();
        for (int y = 0; y <= 4; y++) {
            helper.setBlock(SPAWN.offset(3, y, 0), Blocks.STONE);
            helper.setBlock(SPAWN.offset(3, y, 1), Blocks.STONE);
        }
        new ArcanaProfile().actions().get(0).execute().accept(new ActionContext(boss, helper.getLevel(),
                victim, victim.position(), boss.getGodDefinition(), "arcana"));
        helper.assertTrue(victim.getHealth() == before, "arcane hitscan damaged victim through wall");
        for (int y = 0; y <= 4; y++) {
            helper.setBlock(SPAWN.offset(3, y, 0), Blocks.AIR);
            helper.setBlock(SPAWN.offset(3, y, 1), Blocks.AIR);
        }
        new ArcanaProfile().actions().get(0).execute().accept(new ActionContext(boss, helper.getLevel(),
                victim, victim.position(), boss.getGodDefinition(), "arcana"));
        helper.assertTrue(victim.getHealth() < before, "control cast failed without cover");
        victim.discard();
        boss.discard();
        helper.succeed();
    }
}

