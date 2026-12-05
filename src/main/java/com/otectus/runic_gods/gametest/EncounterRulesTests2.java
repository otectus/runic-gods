package com.otectus.runic_gods.gametest;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.boss.ability.ActionContext;
import com.otectus.runic_gods.boss.ability.BossAbilityProfile;
import com.otectus.runic_gods.boss.ability.BossAction;
import com.otectus.runic_gods.boss.ability.profile.ArcanaProfile;
import com.otectus.runic_gods.boss.ability.profile.ChaosSequencer;
import com.otectus.runic_gods.boss.ability.profile.OrderProfile;
import com.otectus.runic_gods.boss.ability.profile.TimeProfile;
import com.otectus.runic_gods.boss.encounter.BossEncounterController;
import com.otectus.runic_gods.boss.encounter.EncounterContext;
import com.otectus.runic_gods.boss.encounter.EncounterMemory;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Proves the four remaining rule sets: Chronyx's echo lands where the action did,
 * Meridian reads both position and offense, Nyxara casts its table in order, and
 * Umbriel's draw only ever moves the order around.
 */
@GameTestHolder(RunicGodsMod.MODID)
@PrefixGameTestTemplate(false)
public class EncounterRulesTests2 {

    private static final String CHRONYX = "runic_gods:chronyx";
    private static final String MERIDIAN = "runic_gods:meridian";
    private static final String NYXARA = "runic_gods:nyxara";
    private static final String UMBRIEL = "runic_gods:umbriel";

    private static final BlockPos SPAWN = new BlockPos(12, 2, 12);
    /** The arena template's footprint, used to keep every assertion inside it. */
    private static final int ARENA_SIZE = 24;

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
            timeoutTicks = 400, batch = "rules_chronyx_echo")
    public static void chronyxEchoFiresAtRecordedPosition(GameTestHelper helper) {
        GodBossEntity boss = offstageBoss(helper, CHRONYX, SPAWN);

        helper.runAfterDelay(2, () -> {
            BossEncounterController controller = boss.getEncounterController();
            BossAbilityProfile profile = controller.profile();
            EncounterMemory memory = controller.memory();

            Vec3 impact = boss.position().add(5.0, 0.0, 0.0);
            profile.onActionExecuted(controller.context(), profile.actions().get(0), impact);

            List<EncounterMemory.TimedMark> echoes = memory.marks(EncounterMemory.ECHOES);
            helper.assertTrue(echoes.size() == 1,
                    "the action left " + echoes.size() + " echoes, expected 1");
            helper.assertTrue(echoes.get(0).pos().distanceTo(impact) < 0.01,
                    "the echo was filed at " + echoes.get(0).pos() + ", expected " + impact);

            int delay = encounterInt(boss, "echo_delay_ticks", 60);
            helper.runAfterDelay(delay + 2, () -> {
                // The mock player is not in the level, so the counter is what the echo leaves behind
                profile.tickArena(controller.context());

                helper.assertTrue(memory.marks(EncounterMemory.ECHOES).isEmpty(),
                        "the echo never came due");
                helper.assertTrue(memory.getInt(TimeProfile.FIRED_ECHOES) == 1,
                        "chronyx fired " + memory.getInt(TimeProfile.FIRED_ECHOES) + " echoes, expected 1");

                boss.discard();
                helper.succeed();
            });
        });
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
            timeoutTicks = 400, batch = "rules_meridian_suppression")
    public static void meridianSuppressesRepeatedCategory(GameTestHelper helper) {
        GodBossEntity boss = offstageBoss(helper, MERIDIAN, SPAWN);
        Player attacker = mockPlayerNear(helper, boss, 2.0);

        helper.runAfterDelay(2, () -> {
            BossEncounterController controller = boss.getEncounterController();
            BossAbilityProfile profile = controller.profile();

            DamageSource arrows = helper.getLevel().damageSources()
                    .arrow(new Arrow(helper.getLevel(), attacker), attacker);
            for (int shot = 1; shot <= 3; shot++) {
                float dealt = profile.modifyIncomingDamage(controller.context(), arrows, 10.0F);
                profile.onDamageTaken(controller.context(), arrows, dealt);
                helper.assertTrue(Math.abs(dealt - 10.0F) < 0.01F,
                        "shot " + shot + " was cut to " + dealt + " before the streak was full");
            }

            float suppressed = profile.modifyIncomingDamage(controller.context(), arrows, 10.0F);
            helper.assertTrue(Math.abs(suppressed - 5.0F) < 0.01F,
                    "the fourth arrow dealt " + suppressed + ", expected 5");

            DamageSource blade = helper.getLevel().damageSources().playerAttack(attacker);
            float melee = profile.modifyIncomingDamage(controller.context(), blade, 10.0F);
            helper.assertTrue(Math.abs(melee - 10.0F) < 0.01F,
                    "the suppression bled onto melee: " + melee + ", expected 10");

            boss.discard();
            helper.succeed();
        });
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
            timeoutTicks = 400, batch = "rules_meridian_quadrant")
    public static void meridianIllegalQuadrantWeakens(GameTestHelper helper) {
        GodBossEntity boss = offstageBoss(helper, MERIDIAN, SPAWN);
        Player trespasser = helper.makeMockSurvivalPlayer();

        helper.runAfterDelay(2, () -> {
            BossEncounterController controller = boss.getEncounterController();
            BossAbilityProfile profile = controller.profile();

            profile.onEngage(controller.context());
            OrderProfile.setIllegalQuadrantForTests(controller.context(), 0);

            // Four blocks into the +x/+z quarter, which the decree has just closed
            trespasser.setPos(boss.getX() + 4.0, boss.getY(), boss.getZ() + 4.0);
            EncounterContext ctx = contextWith(controller, trespasser, 0);

            int grace = encounterInt(boss, "quadrant_grace_ticks", 40);
            for (int tick = 0; tick < grace + 5; tick++) {
                boss.tickCount++;
                profile.tickArena(ctx);
            }

            helper.assertTrue(trespasser.hasEffect(MobEffects.WEAKNESS),
                    "standing in the closed quarter cost the player nothing");

            boss.discard();
            helper.succeed();
        });
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
            timeoutTicks = 400, batch = "rules_nyxara_sequence")
    public static void nyxaraSequenceFollowsTable(GameTestHelper helper) {
        GodBossEntity boss = offstageBoss(helper, NYXARA, SPAWN);
        Player target = mockPlayerNear(helper, boss, 4.0);

        helper.runAfterDelay(2, () -> {
            BossEncounterController controller = boss.getEncounterController();
            EncounterContext ctx = contextWith(controller, target, 0);

            controller.profile().onEngage(ctx);
            List<BossAction> cast = castSequence(helper, controller, ctx);

            helper.assertTrue(ArcanaProfile.BOLT.equals(cast.get(0).id()),
                    "the row opened with " + cast.get(0).id() + ", expected arcana/bolt");
            helper.assertTrue(ArcanaProfile.ORB.equals(cast.get(1).id()),
                    "the row's second cast was " + cast.get(1).id() + ", expected arcana/orb");
            helper.assertTrue(ArcanaProfile.RIFT.equals(cast.get(2).id()),
                    "the row's third cast was " + cast.get(2).id() + ", expected arcana/rift");

            boss.discard();
            helper.succeed();
        });
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
            timeoutTicks = 400, batch = "rules_nyxara_rift")
    public static void nyxaraRiftEndsBehindTarget(GameTestHelper helper) {
        GodBossEntity boss = offstageBoss(helper, NYXARA, SPAWN);
        Player target = mockPlayerNear(helper, boss, 4.0);

        helper.runAfterDelay(2, () -> {
            BossEncounterController controller = boss.getEncounterController();
            EncounterContext ctx = contextWith(controller, target, 0);

            // Facing +x, so the rift belongs two blocks back along -x
            target.setYRot(-90.0F);
            target.setYHeadRot(-90.0F);
            target.setXRot(0.0F);

            controller.profile().onEngage(ctx);
            List<BossAction> cast = castSequence(helper, controller, ctx);
            BossAction rift = cast.get(2);
            helper.assertTrue(ArcanaProfile.RIFT.equals(rift.id()),
                    "the third cast was " + rift.id() + ", expected arcana/rift");

            Vec3 look = target.getLookAngle();
            Vec3 expected = target.position().subtract(look.scale(2.0));
            rift.execute().accept(actionContext(helper, boss, target, target.position()));

            double drift = boss.position().distanceTo(expected);
            helper.assertTrue(drift <= 2.5,
                    "the rift put nyxara " + drift + " blocks from the spot behind the target");
            helper.assertTrue(insideArena(helper, boss.position()),
                    "the rift put nyxara outside the arena at " + boss.position());

            boss.discard();
            helper.succeed();
        });
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
            timeoutTicks = 400, batch = "rules_umbriel_sequence")
    public static void umbrielSequenceIsPermutationWithFixedStats(GameTestHelper helper) {
        GodBossEntity boss = offstageBoss(helper, UMBRIEL, SPAWN);
        Player target = mockPlayerNear(helper, boss, 4.0);

        helper.runAfterDelay(2, () -> {
            BossEncounterController controller = boss.getEncounterController();
            EncounterContext ctx = contextWith(controller, target, 0);

            Set<String> drawn = new HashSet<>();
            for (BossAction action : castSequence(helper, controller, ctx)) {
                String component = action.id().getPath().substring("chaos/".length());
                helper.assertTrue(ChaosSequencer.BASE_POOL.contains(component),
                        "phase one drew '" + component + "', which is not in the base pool");
                drawn.add(component);
            }
            helper.assertTrue(drawn.size() == 3,
                    "the sequence repeated a component: " + drawn);

            // The final phase only ever adds the one extra piece to the same draw
            boolean sawBurst = false;
            for (int draw = 0; draw < 200 && !sawBurst; draw++) {
                sawBurst = ChaosSequencer.nextSequence(helper.getLevel().getRandom(), 1)
                        .contains("entropy_burst");
            }
            helper.assertTrue(sawBurst, "the final phase never drew entropy_burst");

            GodDefinition god = boss.getGodDefinition();
            helper.assertTrue(god != null, "umbriel spawned without its definition");
            assertMult(helper, god, "slash_damage_mult", 1.0);
            assertMult(helper, god, "bolt_damage_mult", 0.8);
            assertMult(helper, god, "upheaval_damage_mult", 0.4);
            assertMult(helper, god, "burst_damage_mult", 0.7);

            boss.discard();
            helper.succeed();
        });
    }

    // --- helpers ---

    /** Three selections in a row, which is one whole revealed sequence. */
    private static List<BossAction> castSequence(GameTestHelper helper,
                                                 BossEncounterController controller,
                                                 EncounterContext ctx) {
        List<BossAction> cast = new ArrayList<>();
        for (int step = 0; step < 3; step++) {
            BossAction action = controller.profile().selectAction(ctx);
            helper.assertTrue(action != null, "the sequence stalled at step " + step);
            cast.add(action);
        }
        return cast;
    }

    /** A snapshot with a target of our own, since a mock player is not in the level. */
    private static EncounterContext contextWith(BossEncounterController controller, Player target,
                                                int phaseIndex) {
        return new EncounterContext(controller.context().boss(), controller.context().level(),
                target, controller.state(), phaseIndex, 0, 1);
    }

    private static void assertMult(GameTestHelper helper, GodDefinition god, String key,
                                   double expected) {
        double actual = god.boss().getEncounterDouble(key, -1.0);
        helper.assertTrue(Math.abs(actual - expected) < 1.0E-6,
                key + " is " + actual + " in the datapack, expected " + expected);
    }

    private static int encounterInt(GodBossEntity boss, String key, int defaultValue) {
        GodDefinition god = boss.getGodDefinition();
        return god != null ? god.boss().getEncounterInt(key, defaultValue) : defaultValue;
    }

    /** True when a point is still inside the test arena's footprint. */
    private static boolean insideArena(GameTestHelper helper, Vec3 point) {
        BlockPos origin = helper.absolutePos(BlockPos.ZERO);
        return point.x >= origin.getX() && point.x <= origin.getX() + ARENA_SIZE
                && point.z >= origin.getZ() && point.z <= origin.getZ() + ARENA_SIZE;
    }

    /**
     * A boss that is set up but never added to the level. These rules are driven
     * by hand anyway, and the BABT tests count every boss entity in the world -
     * an arena boss ticking beside them turns their scan into a coin toss.
     */
    private static GodBossEntity offstageBoss(GameTestHelper helper, String godId, BlockPos relPos) {
        GodBossEntity boss = ModEntities.GOD_BOSS.get().create(helper.getLevel());
        BlockPos at = helper.absolutePos(relPos);
        boss.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0.0F, 0.0F);
        boss.initializeForGod(godId);
        return boss;
    }

    private static Player mockPlayerNear(GameTestHelper helper, GodBossEntity boss, double distance) {
        Player player = helper.makeMockSurvivalPlayer();
        player.setPos(boss.getX() + distance, boss.getY(), boss.getZ());
        return player;
    }

    private static ActionContext actionContext(GameTestHelper helper, GodBossEntity boss,
                                               Player target, Vec3 aim) {
        GodDefinition god = boss.getGodDefinition();
        return new ActionContext(boss, helper.getLevel(), target, aim, god,
                god != null ? god.divineDomain() : "");
    }
}
