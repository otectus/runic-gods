package com.otectus.runic_gods.gametest;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.arena.ChallengeRite;
import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.compat.RunicGodsEvents;
import com.otectus.runic_gods.config.RivalryMode;
import com.otectus.runic_gods.content.MonumentBlock;
import com.otectus.runic_gods.content.MonumentBlockEntity;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.item.ChallengeTokenItem;
import com.otectus.runic_gods.monument.MonumentActionResolver;
import com.otectus.runic_gods.monument.MonumentGestures;
import com.otectus.runic_gods.monument.PendingConfirmation;
import com.otectus.runic_gods.rivalry.EventExecutor;
import com.otectus.runic_gods.rivalry.RivalryLedger;
import com.otectus.runic_gods.rivalry.RivalryService;
import com.otectus.runic_gods.worldstate.GodWorldState;
import com.otectus.runic_gods.worldstate.TowerAssignment;
import com.otectus.runic_gods.worship.WorshipCause;
import com.otectus.runic_gods.worship.WorshipRequest;
import com.otectus.runic_gods.worship.WorshipService;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/**
 * RG-13: rivalry as optional texture. AUTO means voluntary contests and
 * reconciliation with no scheduler; a rival's token at your own altar calls a
 * contest that pays your patron's favor; rival worshippers who pray together
 * reconcile once a day; LEGACY never starts a raid unless a pack opts in.
 */
@GameTestHolder(RunicGodsMod.MODID)
@PrefixGameTestTemplate(false)
public class RivalryTests {

    private static final ResourceLocation KHELR = new ResourceLocation(RunicGodsMod.MODID, "khelr");
    private static final ResourceLocation MERIDIAN = new ResourceLocation(RunicGodsMod.MODID, "meridian");
    private static final ResourceLocation NYXARA = new ResourceLocation(RunicGodsMod.MODID, "nyxara");
    private static final BlockPos MONUMENT_POS = new BlockPos(3, 2, 12);

    private static ServerPlayer worshipper(GameTestHelper helper, ResourceLocation god, BlockPos at, float favor) {
        ServerPlayer player = GameTestSupport.mockServerPlayer(helper, at);
        WorshipService.submit(WorshipRequest.bind(player, WorshipCause.ADMIN_COMMAND, god.toString()));
        WorshipService.submit(WorshipRequest.setFavor(player, WorshipCause.ADMIN_COMMAND, favor));
        RivalryService.registerForTest(player);
        return player;
    }

    private static float favor(ServerPlayer player) {
        return PlayerDivinityCapability.getOrCreate(player).getFavor();
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "rivalry_mode")
    public static void autoMeansContestsAndNoScheduler(GameTestHelper helper) {
        helper.assertTrue(RivalryService.mode() == RivalryMode.CONTESTS, "AUTO resolved to " + RivalryService.mode());
        helper.assertFalse(RivalryService.legacy(), "the 0.2 scheduler runs without LEGACY being chosen");
        helper.assertTrue(RivalryService.areRivals(KHELR.toString(), MERIDIAN.toString())
                        && RivalryService.areRivals(MERIDIAN.toString(), KHELR.toString()),
                "a rivalry named by one god does not read from both sides");
        helper.assertFalse(RivalryService.areRivals(KHELR.toString(), NYXARA.toString()), "Khelr and Nyxara read as rivals");
        helper.assertTrue(EventExecutor.authoredEffects(RunicGodsDataManager.getGods().get(MERIDIAN), 600).stream()
                        .noneMatch(effect -> effect.getEffect() == MobEffects.BAD_OMEN),
                "a LEGACY faith test could start a raid without legacyRaidOmen");
        helper.assertFalse(EventExecutor.authoredEffects(RunicGodsDataManager.getGods()
                        .get(new ResourceLocation(RunicGodsMod.MODID, "viren")), 600).isEmpty(),
                "Viren's authored rival pressure was not read");
        helper.succeed();
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "rivalry_contest")
    public static void aRivalTokenAtYourOwnAltarCallsAContest(GameTestHelper helper) {
        GameTestSupport.whenArenaEntitiesReady(helper, () -> contest(helper));
    }

    private static void contest(GameTestHelper helper) {
        GodWorldState state = GodWorldState.get(helper.getLevel().getServer());
        for (TowerAssignment arena : List.copyOf(state.getAllArenas())) {
            if (arena.source() == TowerAssignment.Source.RITE
                    || arena.center().distSqr(helper.absolutePos(MONUMENT_POS)) < 128 * 128) {
                state.removeArena(arena.arenaId());
            }
        }
        ChallengeRite.clearReservations();
        ServerPlayer player = worshipper(helper, KHELR, new BlockPos(4, 2, 12), 40f);
        BlockPos at = helper.absolutePos(MONUMENT_POS);
        helper.getLevel().setBlock(at, MonumentBlock.stateFor(KHELR, Direction.EAST), 3);
        MonumentBlockEntity monument = (MonumentBlockEntity) helper.getLevel().getBlockEntity(at);
        monument.initialize(player.getUUID(), "gametest", KHELR.toString(), UUID.randomUUID(), UUID.randomUUID(), 1L);
        player.setItemInHand(InteractionHand.MAIN_HAND, ChallengeTokenItem.createForGod(MERIDIAN));

        helper.assertTrue(MonumentGestures.kindOf(player, player.getMainHandItem(), KHELR.toString())
                        == MonumentActionResolver.ItemKind.RIVAL_TOKEN, "a rival's token is not a contest token");
        helper.assertTrue(MonumentGestures.kindOf(player, ChallengeTokenItem.createForGod(NYXARA), KHELR.toString())
                        == MonumentActionResolver.ItemKind.OTHER_TOKEN, "a non-rival's token reads as a contest");

        var token = PendingConfirmation.MonumentToken.of(helper.getLevel(), monument);
        var refusal = ChallengeRite.preconditions(player, helper.getLevel());
        helper.assertTrue(refusal == null, "contest refused: " + (refusal == null ? "" : refusal.getString()));
        ChallengeRite.Site site = ChallengeRite.evaluate(helper.getLevel(), monument, player);
        helper.assertTrue(site.ok(), "contest site unfit: "
                + site.problems().stream().map(net.minecraft.network.chat.Component::getString).toList()
                + " badFloor=" + site.badFloor().size() + " blocked=" + site.blocked().size());
        ChallengeRite.gesture(player, monument, token, player.getMainHandItem());
        helper.assertTrue(PendingConfirmation.hasPending(player.getUUID(), token, PendingConfirmation.Action.CHALLENGE),
                "contest preview was not recorded on first gesture");
        ChallengeRite.gesture(player, monument, token, player.getMainHandItem());
        TowerAssignment arena = state.getAllArenas().stream()
                .filter(record -> player.getUUID().equals(record.summoner())).findFirst().orElse(null);
        helper.assertTrue(arena != null && MERIDIAN.toString().equals(arena.godId()),
                "the contest did not call Meridian's avatar: " + (arena == null ? "no arena" : arena.godId()));

        float before = favor(player);
        String region = RivalryLedger.region(arena.dimension(), arena.center());
        // The GameTest world is reused between runs, so standing is compared, not counted from zero.
        int victories = state.rivalry().standing(region, KHELR.toString()).victories();
        RivalryService.onAvatarDefeated(helper.getLevel().getServer(), arena, List.of(player.getUUID()), MERIDIAN);
        helper.assertTrue(Math.abs(favor(player) - before - RivalryService.contestFavor()) < 0.01f,
                "the contest paid " + (favor(player) - before) + " favor");
        helper.assertTrue(state.rivalry().standing(region, KHELR.toString()).victories() == victories + 1,
                "the contest earned Khelr no standing");

        GodBossEntity boss = (GodBossEntity) helper.getLevel().getEntity(arena.bossEntityUUID());
        helper.assertTrue(boss != null, "the contest's avatar is not in the world");
        boss.discard();
        helper.getLevel().removeBlock(at, false);
        PendingConfirmation.clearForPlayer(player.getUUID());
        helper.succeed();
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "rivalry_reconcile")
    public static void rivalWorshippersReconcileOncePerDay(GameTestHelper helper) {
        ServerPlayer khelr = worshipper(helper, KHELR, new BlockPos(10, 2, 10), 20f);
        ServerPlayer meridian = worshipper(helper, MERIDIAN, new BlockPos(12, 2, 10), 20f);
        long now = helper.getLevel().getServer().overworld().getGameTime();

        RivalryService.notePrayer(khelr, KHELR.toString(), now);
        MinecraftForge.EVENT_BUS.post(new RunicGodsEvents.PrayerCompleteEvent(meridian,
                RunicGodsDataManager.getGods().get(MERIDIAN), 1f));
        float gain = RivalryService.reconciliationFavor();
        // Meridian's own prayer may also move devotion; the reconciliation's share is what is checked.
        helper.assertTrue(Math.abs(favor(khelr) - 20f - gain) < 0.01f && favor(meridian) >= 20f + gain - 0.01f,
                "the reconciliation did not reward both: " + favor(khelr) + ", " + favor(meridian));

        RivalryService.notePrayer(khelr, KHELR.toString(), now);
        MinecraftForge.EVENT_BUS.post(new RunicGodsEvents.PrayerCompleteEvent(meridian,
                RunicGodsDataManager.getGods().get(MERIDIAN), 1f));
        helper.assertTrue(Math.abs(favor(khelr) - 20f - gain) < 0.01f, "the same pair reconciled twice in a day");
        helper.succeed();
    }
}
