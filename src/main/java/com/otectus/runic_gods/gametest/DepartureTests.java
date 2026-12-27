package com.otectus.runic_gods.gametest;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.apostasy.ApostasyHandler;
import com.otectus.runic_gods.apostasy.ApostasyTrialManager;
import com.otectus.runic_gods.apostasy.Atonement;
import com.otectus.runic_gods.apostasy.FaithReturn;
import com.otectus.runic_gods.apostasy.LatentCurseManager;
import com.otectus.runic_gods.apostasy.ScarEffectHandler;
import com.otectus.runic_gods.apostasy.TrialFinale;
import com.otectus.runic_gods.apostasy.TrialRecord;
import com.otectus.runic_gods.capability.BlessingState;
import com.otectus.runic_gods.capability.DivineTier;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.capability.ScarData;
import com.otectus.runic_gods.content.MonumentBlock;
import com.otectus.runic_gods.content.MonumentBlockEntity;
import com.otectus.runic_gods.content.RuinedIdolBlockEntity;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.effect.OwnedEffectLedger;
import com.otectus.runic_gods.worship.FaithPolicy;
import com.otectus.runic_gods.worship.WorshipCause;
import com.otectus.runic_gods.worship.WorshipRequest;
import com.otectus.runic_gods.worship.WorshipService;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/**
 * RG-12: leaving a god. The trial is persisted and resumes behind a warning,
 * runs on its own clock, ends in the god's own finale, can be cancelled before
 * that finale, and never costs a player their god over missing bookkeeping.
 * Curses cannot kill under Adventurer, scars keep a health floor, devotion
 * atones, a Return restores the bond, and neither a rebind after the cooldown
 * nor leaving the End loses the player's faith.
 */
@GameTestHolder(RunicGodsMod.MODID)
@PrefixGameTestTemplate(false)
public class DepartureTests {

    private static final BlockPos CENTER = new BlockPos(12, 2, 12);
    /**
     * The GameTest world is reused between runs, and one first saved by 0.2
     * resolves AUTO to Classic; every test here pins the profile it is about.
     */
    private static final FaithPolicy ADVENTURER = FaithPolicy.adventurer(1.0, true);
    private static final BlockPos MONUMENT_POS = new BlockPos(9, 2, 12);

    /**
     * Runs a body a few ticks in, under Adventurer. Summons land up to ten blocks
     * out, and on a test's first tick a neighbouring chunk's entities may not be
     * visible yet while its force-load ticket settles.
     */
    private static void later(GameTestHelper helper, Runnable body) {
        helper.runAfterDelay(10, () -> {
            FaithPolicy.pin(ADVENTURER);
            try {
                body.run();
            } finally {
                FaithPolicy.unpin();
            }
        });
    }

    private static GodDefinition god(String path) {
        return RunicGodsDataManager.getGods().get(ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, path));
    }

    private static ServerPlayer worshipper(GameTestHelper helper, String god, float favor) {
        ServerPlayer player = GameTestSupport.mockServerPlayer(helper, CENTER);
        WorshipService.submit(WorshipRequest.bind(player, WorshipCause.ADMIN_COMMAND, RunicGodsMod.MODID + ":" + god));
        WorshipService.submit(WorshipRequest.setFavor(player, WorshipCause.ADMIN_COMMAND, favor));
        return player;
    }

    private static TrialRecord start(GameTestHelper helper, ServerPlayer player, String god) {
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
        data.setLastAbandonedGodId(RunicGodsMod.MODID + ":" + god);
        TrialRecord record = ApostasyTrialManager.startTrials(player, god(god), null);
        helper.assertTrue(record != null, "the trial for " + god + " did not start");
        return record;
    }

    /** Puts a started trial at the opening of its finale, past the telegraph. */
    private static TrialRecord atFinale(ServerPlayer player, TrialRecord record) {
        record.enterPhase(3, ApostasyTrialManager.TICK_INTERVAL);
        ApostasyTrialManager.tick(player);
        return record;
    }

    private static TrialRecord trialOf(ServerPlayer player) {
        return PlayerDivinityCapability.getOrCreate(player).getTrial();
    }

    private static void tickSeconds(ServerPlayer player, int seconds) {
        for (int i = 0; i < seconds; i++) {
            ApostasyTrialManager.tick(player);
        }
    }

    private static MonumentBlockEntity monument(GameTestHelper helper, ServerPlayer owner, String god) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, god);
        BlockPos at = helper.absolutePos(MONUMENT_POS);
        helper.getLevel().setBlock(at, MonumentBlock.stateFor(id, Direction.EAST), 3);
        MonumentBlockEntity monument = (MonumentBlockEntity) helper.getLevel().getBlockEntity(at);
        monument.initialize(owner.getUUID(), "gametest", id.toString(), UUID.randomUUID(), UUID.randomUUID(), 1L);
        return monument;
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "departure_persist")
    public static void aDepartureIsPreviewedPersistedAndResumed(GameTestHelper helper) {
        FaithPolicy.pin(ADVENTURER);
        try {
            ServerPlayer player = worshipper(helper, "aurex", 40f);
            MonumentBlockEntity monument = monument(helper, player, "aurex");
            PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);

            helper.assertTrue(ApostasyHandler.preview(player).size() >= 9, "the departure preview leaves out its terms");

            var result = ApostasyHandler.initiateApostasy(player, monument);
            helper.assertTrue(result.success(), "the departure did not start: " + result.messageKey());
            TrialRecord record = trialOf(player);
            helper.assertTrue(record != null && record.status() == TrialRecord.Status.ACTIVE && record.phase() == 1,
                    "no active phase 1 record");
            helper.assertTrue(record.finale() == TrialFinale.MEND, "Aurex's finale is " + record.finale());
            helper.assertTrue(record.warmupTicks() == ApostasyTrialManager.TELEGRAPH_TICKS, "the trial opened without a warning");
            helper.assertTrue(data.isInApostasyTrial(), "the trial flag was not raised");

            PlayerDivinityData reloaded = new PlayerDivinityData();
            reloaded.load(data.save());
            helper.assertTrue(reloaded.getTrial() != null && reloaded.getTrial().trialId().equals(record.trialId())
                            && reloaded.getTrial().finale() == TrialFinale.MEND,
                    "the trial did not survive a save");

            tickSeconds(player, 5);
            helper.assertTrue(player.hasEffect(MobEffects.GLOWING), "phase 1 did not mark the apostate after its warning");
            ApostasyTrialManager.pauseForLogout(player);
            helper.assertTrue(trialOf(player).status() == TrialRecord.Status.PAUSED, "a logout did not pause the trial");
            helper.assertFalse(player.hasEffect(MobEffects.GLOWING), "a paused trial kept its mark");

            ApostasyTrialManager.restoreTrial(player);
            record = trialOf(player);
            helper.assertTrue(record.status() == TrialRecord.Status.ACTIVE && record.phase() == 1
                            && record.warmupTicks() == ApostasyTrialManager.TELEGRAPH_TICKS,
                    "the resumed trial did not restart its phase behind a warning");

            helper.assertTrue(ApostasyTrialManager.recover(player, true), "the operator could not recover the trial");
            helper.assertTrue(trialOf(player) == null && !data.isInApostasyTrial(), "the recovered trial lingered");
            helper.assertTrue("runic_gods:aurex".equals(data.getChosenGodId()) && Math.abs(data.getFavor() - 40f) < 0.5f,
                    "recovery cost the player their god or favor");
            helper.getLevel().removeBlock(monument.getBlockPos(), false);
            helper.succeed();
        } finally {
            FaithPolicy.unpin();
        }
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "departure_clock")
    public static void phasesAdvanceOnTheirOwnClockAndADeathRestartsOne(GameTestHelper helper) {
        later(helper, () -> {
            ServerPlayer player = worshipper(helper, "aurex", 40f);
            TrialRecord record = start(helper, player, "aurex");
            int phaseOne = god("aurex").apostasy().trials().phase1().durationSeconds();

            tickSeconds(player, 5 + phaseOne);
            record = trialOf(player);
            helper.assertTrue(record.phase() == 2 && record.warmupTicks() == ApostasyTrialManager.TELEGRAPH_TICKS,
                    "phase 1 did not hand over to a telegraphed phase 2");

            tickSeconds(player, 5);
            helper.assertTrue(!record.ownedSummons().isEmpty(), "phase 2 called no pursuers");
            UUID pursuer = record.ownedSummons().get(0);
            helper.assertTrue(helper.getLevel().getEntity(pursuer) != null, "the pursuer is not in the world");

            ApostasyTrialManager.onPlayerDeath(player);
            helper.assertTrue(record.status() == TrialRecord.Status.ACTIVE && record.phase() == 2 && record.deaths() == 1,
                    "an Adventurer death ended or skipped the trial");
            helper.assertTrue(record.warmupTicks() == ApostasyTrialManager.TELEGRAPH_TICKS * 2,
                    "the restarted phase came back without its longer warning");
            helper.assertTrue(helper.getLevel().getEntity(pursuer) == null, "the dead player's pursuers stayed");

            ApostasyTrialManager.recover(player, true);
            helper.succeed();
        });
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "departure_summons")
    public static void aStaleTrialSummonIsRefusedAsItLoads(GameTestHelper helper) {
        FaithPolicy.pin(ADVENTURER);
        try {
            Zombie stale = EntityType.ZOMBIE.create(helper.getLevel());
            stale.moveTo(helper.absolutePos(CENTER).getX() + 0.5, helper.absolutePos(CENTER).getY(),
                    helper.absolutePos(CENTER).getZ() + 0.5);
            stale.getPersistentData().putUUID(ApostasyTrialManager.SUMMON_OWNER, UUID.randomUUID());
            stale.getPersistentData().putUUID(ApostasyTrialManager.SUMMON_TRIAL, UUID.randomUUID());

            boolean added = helper.getLevel().addFreshEntity(stale);

            helper.assertFalse(added, "a summon of a trial no longer running joined the world");
            helper.succeed();
        } finally {
            FaithPolicy.unpin();
        }
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "finale_mend")
    public static void aurexsFinaleIsWonByMendingTheConstruct(GameTestHelper helper) {
        later(helper, () -> {
            ServerPlayer player = worshipper(helper, "aurex", 40f);
            TrialRecord record = atFinale(player, start(helper, player, "aurex"));
            PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);

            helper.assertTrue(record.data().hasUUID("Construct"), "no construct was raised");
            LivingEntity construct = (LivingEntity) helper.getLevel().getEntity(record.data().getUUID("Construct"));
            helper.assertTrue(construct != null && construct.getHealth() < construct.getMaxHealth(),
                    "the construct is not broken");

            ApostasyTrialManager.tick(player);
            helper.assertTrue(trialOf(player) != null, "a broken construct already won the finale");

            construct.heal(construct.getMaxHealth());
            ApostasyTrialManager.tick(player);

            helper.assertTrue(trialOf(player) == null, "the mended construct did not end the trial");
            helper.assertTrue(data.getBlessingState() == BlessingState.UNBOUND_COOLDOWN && data.getChosenGodId() == null,
                    "a won trial did not complete the departure");
            helper.assertTrue(data.getScarData().getActiveScarCount() == 1, "the departure left no scar");
            helper.assertTrue(construct.isRemoved(), "the construct outlived its trial");
            helper.succeed();
        });
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "finale_sequence")
    public static void nyxarasFinaleIsTheSequenceSpokenInOrder(GameTestHelper helper) {
        FaithPolicy.pin(ADVENTURER);
        try {
            ServerPlayer player = worshipper(helper, "nyxara", 40f);
            TrialRecord record = atFinale(player, start(helper, player, "nyxara"));
            String[] steps = record.data().getString("SeededSequence").split(",");
            helper.assertTrue(steps.length == 5, "the sequence has " + steps.length + " steps");

            ApostasyTrialManager.speak(player, record, steps[0]);
            String wrong = steps[1].equals("up") ? "down" : "up";
            ApostasyTrialManager.speak(player, record, wrong);
            helper.assertTrue(record.objectiveProgress() == 0, "a wrong direction did not break the sequence");

            for (String step : steps) {
                ApostasyTrialManager.speak(player, record, step);
            }
            ApostasyTrialManager.tick(player);
            helper.assertTrue(trialOf(player) == null, "the spoken sequence did not end the trial");
            helper.succeed();
        } finally {
            FaithPolicy.unpin();
        }
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "finale_grove")
    public static void virensFinaleCountsEachPlantingOnce(GameTestHelper helper) {
        FaithPolicy.pin(ADVENTURER);
        try {
            ServerPlayer player = worshipper(helper, "viren", 40f);
            TrialRecord record = atFinale(player, start(helper, player, "viren"));

            for (int i = 0; i < 6; i++) {
                BlockPos soil = new BlockPos(4 + i * 2, 1, 4);
                helper.setBlock(soil, Blocks.GRASS_BLOCK);
                helper.setBlock(soil.above(), Blocks.OAK_SAPLING);
                ApostasyTrialManager.notePlanting(record, helper.absolutePos(soil.above()));
                ApostasyTrialManager.notePlanting(record, helper.absolutePos(soil.above()));
                if (i < 5) {
                    ApostasyTrialManager.tick(player);
                    helper.assertTrue(trialOf(player) != null, "the grove was restored after " + (i + 1) + " plantings");
                }
            }
            ApostasyTrialManager.tick(player);
            helper.assertTrue(trialOf(player) == null, "six plantings did not restore the grove");
            helper.succeed();
        } finally {
            FaithPolicy.unpin();
        }
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "finale_edict")
    public static void meridiansEdictBreaksOnAnUnprovokedStrike(GameTestHelper helper) {
        FaithPolicy.pin(ADVENTURER);
        try {
            ServerPlayer player = worshipper(helper, "meridian", 40f);
            TrialRecord record = atFinale(player, start(helper, player, "meridian"));
            var pig = helper.spawn(EntityType.PIG, CENTER.east(2));

            NeoForge.EVENT_BUS.post(new LivingIncomingDamageEvent(pig, new DamageContainer(player.damageSources().playerAttack(player), 1f)));
            ApostasyTrialManager.tick(player);
            helper.assertTrue(record.phase() == 3 && record.warmupTicks() > 0, "breaking the edict did not restart it");

            int seconds = god("meridian").apostasy().trials().phase3().durationSeconds();
            tickSeconds(player, 5 + seconds + 1);
            helper.assertTrue(trialOf(player) == null, "keeping the edict for the whole phase did not end the trial");
            pig.discard();
            helper.succeed();
        } finally {
            FaithPolicy.unpin();
        }
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "finale_route")
    public static void chronyxsRouteIsRunWaypointByWaypoint(GameTestHelper helper) {
        FaithPolicy.pin(ADVENTURER);
        try {
            ServerPlayer player = worshipper(helper, "chronyx", 40f);
            TrialRecord record = atFinale(player, start(helper, player, "chronyx"));
            long[] route = record.data().getLongArray("SeededRoute");
            helper.assertTrue(route.length == 3, "the route has " + route.length + " waypoints");

            for (long packed : route) {
                BlockPos waypoint = BlockPos.of(packed);
                player.moveTo(waypoint.getX() + 0.5, player.getY(), waypoint.getZ() + 0.5);
                ApostasyTrialManager.tick(player);
            }
            helper.assertTrue(trialOf(player) == null || record.objectiveProgress() == 3, "the waypoints were not counted");
            ApostasyTrialManager.tick(player);
            helper.assertTrue(trialOf(player) == null, "running the route did not end the trial");
            helper.succeed();
        } finally {
            FaithPolicy.unpin();
        }
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "finale_duel")
    public static void khelrsDuelIsWonByTheChampionsFallAndLostByFleeing(GameTestHelper helper) {
        later(helper, () -> {
            ServerPlayer player = worshipper(helper, "khelr", 40f);
            TrialRecord record = atFinale(player, start(helper, player, "khelr"));
            helper.assertTrue(record.data().hasUUID("Champion"), "no champion answered the duel");

            BlockPos ring = player.blockPosition();
            player.moveTo(player.getX() + 40, player.getY(), player.getZ());
            ApostasyTrialManager.tick(player);
            helper.assertTrue(record.warmupTicks() > 0 && !record.data().contains("Champion"), "fleeing the ring did not restart the duel");
            player.moveTo(ring.getX() + 0.5, ring.getY(), ring.getZ() + 0.5);

            tickSeconds(player, 5);
            LivingEntity champion = record.data().hasUUID("Champion")
                    ? (LivingEntity) helper.getLevel().getEntity(record.data().getUUID("Champion")) : null;
            helper.assertTrue(champion != null, "the restarted duel has no champion: data " + record.data()
                    + ", summons " + record.ownedSummons() + ", player at " + player.blockPosition()
                    + ", vindicators near " + helper.getLevel().getEntities(EntityType.VINDICATOR,
                    player.getBoundingBox().inflate(32), e -> true));
            champion.kill();
            ApostasyTrialManager.tick(player);
            helper.assertTrue(trialOf(player) == null, "the champion's fall did not end the trial");
            helper.succeed();
        });
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "finale_escort")
    public static void mortyssEscortEndsWhenTheSoulReachesItsRest(GameTestHelper helper) {
        later(helper, () -> {
            ServerPlayer player = worshipper(helper, "mortyss", 40f);
            TrialRecord record = atFinale(player, start(helper, player, "mortyss"));
            helper.assertTrue(record.data().hasUUID("Soul"), "no soul came to be escorted");
            LivingEntity soul = (LivingEntity) helper.getLevel().getEntity(record.data().getUUID("Soul"));
            helper.assertTrue(soul != null && soul.getType() == EntityType.ALLAY, "the soul is not in the world");

            float before = soul.getHealth();
            soul.hurt(player.damageSources().playerAttack(player), 100f);
            helper.assertTrue(soul.isAlive() && soul.getHealth() == before, "the escort's own swing hurt the soul");
            ApostasyTrialManager.tick(player);
            helper.assertTrue(trialOf(player) != null, "the escort ended before the soul reached its rest");

            // The rest is 36 blocks out; bring it to the soul rather than fly the soul through unloaded chunks.
            record.data().putInt("SeededRestX", soul.getBlockX());
            record.data().putInt("SeededRestZ", soul.getBlockZ());
            ApostasyTrialManager.tick(player);
            helper.assertTrue(trialOf(player) == null, "the soul at its rest did not end the trial");
            helper.succeed();
        });
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "finale_gamble")
    public static void umbrielsGambleIsBoundedEitherWay(GameTestHelper helper) {
        FaithPolicy.pin(ADVENTURER);
        try {
            ServerPlayer player = worshipper(helper, "umbriel", 40f);
            TrialRecord record = atFinale(player, start(helper, player, "umbriel"));
            boolean heads = record.data().getBoolean("SeededHeads");
            if (!heads) {
                helper.assertTrue(player.hasEffect(MobEffects.WEAKNESS), "tails cost nothing");
            }
            int seconds = god("umbriel").apostasy().trials().phase3().durationSeconds();
            tickSeconds(player, seconds + 1);
            helper.assertTrue(trialOf(player) == null, "the gamble did not end within its phase (" + (heads ? "heads" : "tails") + ")");
            helper.assertFalse(PlayerDivinityCapability.getOrCreate(player).getOwnedEffectKeys()
                            .contains(OwnedEffectLedger.key(OwnedEffectLedger.SOURCE_TRIAL, "minecraft:weakness")),
                    "the gamble's weakness outlived it");
            helper.succeed();
        } finally {
            FaithPolicy.unpin();
        }
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "departure_cancel")
    public static void aTrialMayBeCancelledOnlyBeforeItsFinale(GameTestHelper helper) {
        FaithPolicy.pin(ADVENTURER);
        try {
            ServerPlayer player = worshipper(helper, "aurex", 40f);
            PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
            start(helper, player, "aurex");

            ApostasyTrialManager.cancel(player);
            helper.assertTrue(trialOf(player) == null && !data.isInApostasyTrial(), "the cancelled trial lingered");
            helper.assertTrue("runic_gods:aurex".equals(data.getChosenGodId()) && Math.abs(data.getFavor() - 40f) < 0.5f,
                    "cancelling cost the player their god or favor");
            helper.assertTrue(data.getScarData().getScarCount() == 0 && !data.hasCurseRecord(),
                    "cancelling scarred or cursed the player");

            TrialRecord second = atFinale(player, start(helper, player, "aurex"));
            ApostasyTrialManager.cancel(player);
            helper.assertTrue(trialOf(player) == second && second.status() == TrialRecord.Status.ACTIVE,
                    "a finale was cancelled");
            ApostasyTrialManager.recover(player, true);
            helper.succeed();
        } finally {
            FaithPolicy.unpin();
        }
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "departure_recovery")
    public static void aTrialForAMissingGodWaitsForRecovery(GameTestHelper helper) {
        FaithPolicy.pin(ADVENTURER);
        try {
            ServerPlayer player = worshipper(helper, "aurex", 40f);
            PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
            TrialRecord ghost = new TrialRecord(UUID.randomUUID(), "runic_gods:forgotten", null, null, 1L, TrialFinale.LEGACY);
            ghost.enterPhase(2, 0);
            data.setTrial(ghost);
            data.setInApostasyTrial(true);

            ApostasyTrialManager.tick(player);

            helper.assertTrue(ghost.status() == TrialRecord.Status.RECOVERY_REQUIRED, "the trial for a missing god ran on");
            helper.assertTrue("runic_gods:aurex".equals(data.getChosenGodId()) && Math.abs(data.getFavor() - 40f) < 0.5f,
                    "a missing trial god cost the player theirs");
            helper.assertFalse(ApostasyHandler.canInitiateApostasy(player, null).success(),
                    "a new departure started over a suspended trial");
            helper.assertTrue(ApostasyTrialManager.recover(player, false), "the player could not clear the suspended trial");
            helper.assertTrue(trialOf(player) == null, "the suspended trial survived recovery");
            helper.succeed();
        } finally {
            FaithPolicy.unpin();
        }
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "curse_adventurer")
    public static void anAdventurerCurseCannotKillAndHoldsOffAfterARespawn(GameTestHelper helper) {
        FaithPolicy.pin(ADVENTURER);
        try {
            ServerPlayer player = GameTestSupport.mockServerPlayer(helper, CENTER);
            LatentCurseManager.applyCurse(player, god("mortyss"));

            helper.assertFalse(player.hasEffect(MobEffects.WITHER), "an Adventurer curse withers");
            helper.assertTrue(player.hasEffect(MobEffects.WEAKNESS), "the softened curse did not take hold");
            helper.assertTrue(player.getEffect(MobEffects.HUNGER) == null || player.getEffect(MobEffects.HUNGER).getAmplifier() == 0,
                    "the curse's hunger is above level I");
            float multiplier = LatentCurseManager.getDamageMultiplier(player);
            helper.assertTrue(multiplier > 1.0f && multiplier <= 1.15f + 1e-4f, "curse damage multiplier " + multiplier);

            LivingDamageEvent.Pre hurt = new LivingDamageEvent.Pre(player, new DamageContainer(player.damageSources().generic(), 10f));
            NeoForge.EVENT_BUS.post(hurt);
            helper.assertTrue(Math.abs(hurt.getNewDamage() - 10f * multiplier) < 1e-3f, "the curse's extra damage was not applied");

            LatentCurseManager.setGrace(player, helper.getLevel().getServer().overworld().getGameTime() + 200L);
            helper.assertTrue(LatentCurseManager.getDamageMultiplier(player) == 1.0f, "the respawn grace did not hold the curse off");
            LatentCurseManager.setGrace(player, null);

            LatentCurseManager.endCurse(player, WorshipCause.ADMIN_COMMAND);
            helper.assertFalse(player.hasEffect(MobEffects.WEAKNESS), "the curse's own weakness stayed after it ended");
            helper.succeed();
        } finally {
            FaithPolicy.unpin();
        }
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "scar_floor")
    public static void scarsNeverTakeHealthBelowTheFloor(GameTestHelper helper) {
        FaithPolicy.pin(ADVENTURER);
        try {
            ServerPlayer player = GameTestSupport.mockServerPlayer(helper, CENTER);
            ScarData scars = PlayerDivinityCapability.getOrCreate(player).getScarData();
            for (int i = 0; i < 20; i++) {
                scars.addScar(new ScarData.ScarRecord("runic_gods:aurex", i, 0.05f, 0f, 0f, 0.05f, 0f));
            }
            ScarEffectHandler.recomputeScarEffects(player);
            helper.assertTrue(Math.abs(player.getMaxHealth() - 10f) < 1e-3f, "twenty scars left " + player.getMaxHealth() + " health");

            var health = player.getAttribute(Attributes.MAX_HEALTH);
            ResourceLocation other = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "test_other_mod");
            health.addTransientModifier(new AttributeModifier(other, -8, AttributeModifier.Operation.ADD_VALUE));
            ScarEffectHandler.recomputeScarEffects(player);
            helper.assertTrue(player.getMaxHealth() >= ScarEffectHandler.HEALTH_FLOOR - 1e-3f,
                    "scars took a lowered maximum to " + player.getMaxHealth());

            scars.cleanseFrom("runic_gods:aurex");
            ScarEffectHandler.recomputeScarEffects(player);
            helper.assertTrue(Math.abs(player.getMaxHealth() - 12f) < 1e-3f, "cleansed scars still cost health");
            helper.assertTrue(scars.getScarCount() == 20, "cleansing erased the marks");
            health.removeModifier(other);
            ScarEffectHandler.clearScarEffects(player);
            helper.succeed();
        } finally {
            FaithPolicy.unpin();
        }
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "atonement")
    public static void devotionAtonesForTheCurseThenTheScar(GameTestHelper helper) {
        FaithPolicy.pin(ADVENTURER);
        try {
            ServerPlayer player = worshipper(helper, "aurex", 40f);
            PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
            data.getScarData().addScar(new ScarData.ScarRecord("runic_gods:khelr", 1L, 0.05f, 0.1f, 0f, 0f, 0f));
            LatentCurseManager.applyCurse(player, god("khelr"));
            int needed = Atonement.required();

            for (int i = 1; i < needed; i++) {
                helper.assertTrue(Atonement.credit(player) == Atonement.Outcome.PROGRESS, "atonement step " + i + " did nothing");
            }
            NeoForge.EVENT_BUS.post(new com.otectus.runic_gods.compat.RunicGodsEvents.DevotionCompletedEvent(
                    player, "runic_gods:aurex", "runic_gods:aurex/test", 1f, false));
            helper.assertFalse(data.hasCurseRecord(), "completed devotion did not lift the curse");

            for (int i = 1; i < needed; i++) {
                Atonement.credit(player);
            }
            helper.assertTrue(Atonement.credit(player) == Atonement.Outcome.SCAR_CLEANSED, "the next atonement did not cleanse the scar");
            helper.assertTrue(data.getScarData().getActiveScarCount() == 0 && data.getScarData().getScarCount() == 1,
                    "the scar was not cleansed, or its mark was erased");
            helper.assertTrue(Atonement.credit(player) == Atonement.Outcome.NOTHING_TO_ATONE, "atonement counted with nothing to mend");
            helper.succeed();
        } finally {
            FaithPolicy.unpin();
        }
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "faith_return")
    public static void aReturnRestoresTheIdolAndTheBond(GameTestHelper helper) {
        FaithPolicy.pin(ADVENTURER);
        try {
            ServerPlayer player = worshipper(helper, "aurex", 40f);
            MonumentBlockEntity monument = monument(helper, player, "aurex");
            PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
            BlockPos at = monument.getBlockPos();
            data.setApostasyMonumentPos(helper.getLevel().dimension().location().toString(), at.getX(), at.getY(), at.getZ());

            ApostasyHandler.forceApostasy(player);
            helper.assertTrue(data.getBlessingState() == BlessingState.UNBOUND_COOLDOWN, "the departure did not complete");
            helper.assertTrue(helper.getLevel().getBlockEntity(at) instanceof RuinedIdolBlockEntity, "the monument was not ruined");
            RuinedIdolBlockEntity idol = (RuinedIdolBlockEntity) helper.getLevel().getBlockEntity(at);

            FaithReturn.gesture(player, helper.getLevel(), idol);
            helper.assertTrue(data.getChosenGodId() == null, "the Return committed without a confirmation");
            FaithReturn.gesture(player, helper.getLevel(), idol);

            helper.assertTrue("runic_gods:aurex".equals(data.getChosenGodId()) && data.getBlessingState() == BlessingState.ACTIVE,
                    "the Return did not rebind the player: " + data.getBlessingState());
            helper.assertTrue(helper.getLevel().getBlockEntity(at) instanceof MonumentBlockEntity restored
                            && player.getUUID().equals(restored.getOwner()), "the idol was not restored as the player's monument");
            helper.assertTrue(data.getScarData().getActiveScarCount() == 0 && data.getScarData().getScarCount() == 1,
                    "Aurex's scar still hurts after the Return");
            helper.assertFalse(data.hasCurseRecord(), "the curse survived the Return");
            helper.assertTrue(data.getHomeMonument() != null, "the restored monument is not the player's home");
            helper.getLevel().removeBlock(at, false);
            helper.succeed();
        } finally {
            FaithPolicy.unpin();
        }
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "cooldown_rebind")
    public static void aBindingAfterTheCooldownEarnsTiersAgain(GameTestHelper helper) {
        FaithPolicy.pin(ADVENTURER);
        try {
            ServerPlayer player = worshipper(helper, "aurex", 40f);
            PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
            ApostasyHandler.forceApostasy(player);
            helper.assertTrue(data.getBlessingState() == BlessingState.UNBOUND_COOLDOWN, "the departure did not complete");
            data.setApostasyCooldownEndMs(0L);
            data.getClock().setFaithCooldownEnd(0L);

            WorshipService.submit(WorshipRequest.bind(player, WorshipCause.BINDING, "runic_gods:khelr"));
            WorshipService.submit(WorshipRequest.setFavor(player, WorshipCause.ADMIN_COMMAND, 40f));

            helper.assertTrue(data.getBlessingState() == BlessingState.ACTIVE,
                    "the new binding kept the cooldown state: " + data.getBlessingState());
            helper.assertTrue(data.getCurrentTier() == DivineTier.DEVOUT, "the new binding earns no tier: " + data.getCurrentTier());
            helper.succeed();
        } finally {
            FaithPolicy.unpin();
        }
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "end_clone")
    public static void leavingTheEndKeepsTheFaith(GameTestHelper helper) {
        FaithPolicy.pin(ADVENTURER);
        try {
            ServerPlayer original = worshipper(helper, "aurex", 40f);
            ServerPlayer returned = GameTestSupport.mockServerPlayer(helper, CENTER);

            NeoForge.EVENT_BUS.post(new PlayerEvent.Clone(returned, original, false));

            PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(returned);
            helper.assertTrue("runic_gods:aurex".equals(data.getChosenGodId()) && Math.abs(data.getFavor() - 40f) < 0.5f,
                    "the player who left the End came back without their god");
            CompoundTag saved = data.save();
            helper.assertTrue(saved.getString("ChosenGodId").equals("runic_gods:aurex"), "the cloned faith does not save");
            helper.succeed();
        } finally {
            FaithPolicy.unpin();
        }
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "departure_classic")
    public static void theClassicPresetKeepsTheLegacyFinaleAndADeathFails(GameTestHelper helper) {
        FaithPolicy.pin(FaithPolicy.classic(1.0, 21L, 72L, true));
        try {
            ServerPlayer player = worshipper(helper, "aurex", 40f);
            PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
            TrialRecord record = start(helper, player, "aurex");
            helper.assertTrue(record.finale() == TrialFinale.LEGACY, "Classic dropped the legacy finale: " + record.finale());

            ApostasyTrialManager.onPlayerDeath(player);

            helper.assertTrue(trialOf(player) == null && !data.isInApostasyTrial(), "a Classic death did not end the trial");
            helper.assertTrue("runic_gods:aurex".equals(data.getChosenGodId()), "a failed trial unbound the player");
            helper.assertTrue(data.getScarData().getActiveScarCount() == 1
                            && data.getScarData().getScars().get(0).severity() == 1.5f,
                    "the failed trial's scar is not the deeper one");
            helper.assertTrue(data.hasCurseRecord(), "the failed trial left no curse");
            LatentCurseManager.tickCurseEffects(player);
            helper.assertTrue(player.hasEffect(MobEffects.WEAKNESS)
                            && player.getEffect(MobEffects.WEAKNESS).getAmplifier() == 1,
                    "Classic softened Aurex's authored curse");
            LatentCurseManager.endCurse(player, WorshipCause.ADMIN_COMMAND);
            helper.succeed();
        } finally {
            FaithPolicy.unpin();
        }
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "departure_migrate")
    public static void aMidTrial02SaveResumesAsAPausedRecord(GameTestHelper helper) {
        FaithPolicy.pin(ADVENTURER);
        try {
            ServerPlayer player = worshipper(helper, "aurex", 40f);
            PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
            // What 0.2 persisted for a player who logged out in phase 2: three flags and no record.
            data.setLastAbandonedGodId("aurex");
            data.setInApostasyTrial(true);
            data.setCurrentTrialPhase(2);
            data.setTrialPhaseStartMs(System.currentTimeMillis() - 30_000L);
            data.setTrial(null);

            ApostasyTrialManager.restoreTrial(player);

            TrialRecord record = trialOf(player);
            helper.assertTrue(record != null && record.status() == TrialRecord.Status.ACTIVE && record.phase() == 2,
                    "the 0.2 trial was not rebuilt at its phase: " + (record == null ? "none" : record.status() + "/" + record.phase()));
            helper.assertTrue(record.warmupTicks() == ApostasyTrialManager.TELEGRAPH_TICKS,
                    "the rebuilt trial resumed without a warning");
            helper.assertTrue("runic_gods:aurex".equals(record.abandonedGodId()), "the bare 0.2 god id was not resolved");
            helper.assertTrue("runic_gods:aurex".equals(data.getChosenGodId()) && Math.abs(data.getFavor() - 40f) < 0.5f,
                    "the migration cost the player their god or favor");
            ApostasyTrialManager.recover(player, true);
            helper.succeed();
        } finally {
            FaithPolicy.unpin();
        }
    }
}
