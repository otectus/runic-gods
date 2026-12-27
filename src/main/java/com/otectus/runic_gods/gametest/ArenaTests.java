package com.otectus.runic_gods.gametest;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.arena.ChallengeRite;
import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.content.MonumentBlock;
import com.otectus.runic_gods.content.MonumentBlockEntity;
import com.otectus.runic_gods.item.ChallengeTokenItem;
import com.otectus.runic_gods.monument.PendingConfirmation;
import com.otectus.runic_gods.worldstate.GodWorldState;
import com.otectus.runic_gods.worldstate.RewardLedger;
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
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/**
 * RG-11: the standalone Challenge Rite. Only a Devout worshipper may call an
 * avatar, the arena is checked and previewed first, the token is spent only
 * when the avatar is in the world, and an avatar that departs without a
 * victory gives the token back as a claim.
 */
@GameTestHolder(RunicGodsMod.MODID)
@PrefixGameTestTemplate(false)
public class ArenaTests {

    private static final ResourceLocation AUREX = new ResourceLocation(RunicGodsMod.MODID, "aurex");
    /**
     * Standing on the arena floor (relative y=1 is the template's floor layer),
     * facing east: the rite's 17x17 site lies wholly inside the 24x24 template.
     */
    private static final BlockPos MONUMENT_POS = new BlockPos(3, 2, 12);

    private static MonumentBlockEntity monument(GameTestHelper helper, ServerPlayer owner) {
        BlockPos at = helper.absolutePos(MONUMENT_POS);
        helper.getLevel().setBlock(at, MonumentBlock.stateFor(AUREX, Direction.EAST), 3);
        MonumentBlockEntity monument = (MonumentBlockEntity) helper.getLevel().getBlockEntity(at);
        monument.initialize(owner.getUUID(), "gametest", AUREX.toString(), UUID.randomUUID(), UUID.randomUUID(), 1L);
        return monument;
    }

    private static ServerPlayer worshipper(GameTestHelper helper, float favor) {
        ServerPlayer player = GameTestSupport.mockServerPlayer(helper, new BlockPos(4, 2, 12));
        WorshipService.submit(WorshipRequest.bind(player, WorshipCause.ADMIN_COMMAND, AUREX.toString()));
        WorshipService.submit(WorshipRequest.setFavor(player, WorshipCause.ADMIN_COMMAND, favor));
        player.setItemInHand(InteractionHand.MAIN_HAND, ChallengeTokenItem.createForGod(AUREX));
        return player;
    }

    /** Arenas left by earlier batches must not crowd this one. */
    private static void clearNearby(GameTestHelper helper) {
        GodWorldState state = GodWorldState.get(helper.getLevel().getServer());
        BlockPos center = helper.absolutePos(MONUMENT_POS);
        for (TowerAssignment arena : java.util.List.copyOf(state.getAllArenas())) {
            if (arena.center().distSqr(center) < 128 * 128) {
                state.removeArena(arena.arenaId());
            }
        }
        ChallengeRite.clearReservations();
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "arena_rite")
    public static void theRiteCallsAnAvatarAndReturnsTheTokenIfItDeparts(GameTestHelper helper) {
        GameTestSupport.whenArenaEntitiesReady(helper, () -> runRiteCallsAvatar(helper));
    }

    private static void runRiteCallsAvatar(GameTestHelper helper) {
        clearNearby(helper);
        ServerPlayer player = worshipper(helper, 12f);
        MonumentBlockEntity monument = monument(helper, player);
        var token = PendingConfirmation.MonumentToken.of(helper.getLevel(), monument);
        GodWorldState state = GodWorldState.get(helper.getLevel().getServer());

        ChallengeRite.gesture(player, monument, token, player.getMainHandItem());
        helper.assertFalse(PendingConfirmation.hasPending(player.getUUID(), token, PendingConfirmation.Action.CHALLENGE),
                "an Initiate reached the challenge preview");

        WorshipService.submit(WorshipRequest.setFavor(player, WorshipCause.ADMIN_COMMAND, 40f));
        var refusal = ChallengeRite.preconditions(player, helper.getLevel());
        helper.assertTrue(refusal == null, "a Devout worshipper was refused: " + (refusal == null ? "" : refusal.getString()));
        ChallengeRite.Site site = ChallengeRite.evaluate(helper.getLevel(), monument, player);
        helper.assertTrue(site.ok(), "the arena was judged unfit: "
                + site.problems().stream().map(net.minecraft.network.chat.Component::getString).toList());
        ChallengeRite.gesture(player, monument, token, player.getMainHandItem());
        helper.assertTrue(PendingConfirmation.hasPending(player.getUUID(), token, PendingConfirmation.Action.CHALLENGE),
                "a Devout worshipper on a sound arena got no preview");
        helper.assertTrue(player.getMainHandItem().getCount() == 1, "the preview consumed the token");

        ChallengeRite.gesture(player, monument, token, player.getMainHandItem());
        TowerAssignment arena = state.getAllArenas().stream()
                .filter(record -> player.getUUID().equals(record.summoner())).findFirst().orElse(null);
        helper.assertTrue(arena != null && arena.bossAlive() && arena.source() == TowerAssignment.Source.RITE,
                "the confirmed rite did not create a live rite arena");
        helper.assertTrue(player.getMainHandItem().isEmpty(), "the token was not spent once the avatar appeared");

        GodBossEntity boss = (GodBossEntity) helper.getLevel().getEntity(arena.bossEntityUUID());
        helper.assertTrue(boss != null && arena.arenaId().equals(boss.getArenaId()), "the avatar does not know its arena");
        boss.discard();
        helper.assertTrue(state.getArena(arena.arenaId()).isEmpty(), "the departed avatar's arena lingered");
        helper.assertTrue(state.rewards().pendingFor(player.getUUID()).stream()
                        .anyMatch(entry -> entry.kind() == RewardLedger.Kind.TOKEN_REFUND),
                "the token was not returned after the avatar departed without a victory");
        PendingConfirmation.clearForPlayer(player.getUUID());
        helper.succeed();
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "arena_rite_floor")
    public static void aHoleInTheFloorIsRefusedBeforeAnythingIsSpent(GameTestHelper helper) {
        clearNearby(helper);
        ServerPlayer player = worshipper(helper, 40f);
        MonumentBlockEntity monument = monument(helper, player);
        var token = PendingConfirmation.MonumentToken.of(helper.getLevel(), monument);
        // Knock out a 6x6 square of floor: well over the 15% the rite tolerates.
        for (int x = 10; x < 16; x++) {
            for (int z = 9; z < 15; z++) {
                helper.setBlock(new BlockPos(x, 1, z), Blocks.AIR);
            }
        }
        ChallengeRite.Site site = ChallengeRite.evaluate(helper.getLevel(), monument, player);
        helper.assertFalse(site.ok(), "a floor with a 36-block hole passed validation");
        helper.assertTrue(site.badFloor().size() >= 30, "the floor gaps were not found: " + site.badFloor().size());

        ChallengeRite.gesture(player, monument, token, player.getMainHandItem());
        helper.assertFalse(PendingConfirmation.hasPending(player.getUUID(), token, PendingConfirmation.Action.CHALLENGE),
                "an unfit arena still reached the preview");
        helper.assertTrue(player.getMainHandItem().getCount() == 1, "an unfit arena cost the token");
        helper.succeed();
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "arena_reset")
    public static void anEmptiedArenaResetsTheAvatar(GameTestHelper helper) {
        GodBossEntity boss = GameTestSupport.spawnBoss(helper, AUREX.toString(), new BlockPos(12, 2, 12));
        helper.runAfterDelay(2, () -> {
            boss.hurt(boss.damageSources().generic(), boss.getMaxHealth() * 0.4f);
            boss.participation().record(UUID.randomUUID(), 50f);
            boss.resetEncounter();
            helper.assertTrue(boss.getHealth() == boss.getMaxHealth(), "the reset did not restore the avatar's health");
            helper.assertTrue(boss.participation().isEmpty(), "contributions survived the reset");
            helper.assertTrue(boss.getEncounterController().phaseIndex() == 0, "the reset left the avatar in its final phase");
            boss.discard();
            helper.succeed();
        });
    }
}
