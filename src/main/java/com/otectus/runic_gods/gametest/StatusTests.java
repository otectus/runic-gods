package com.otectus.runic_gods.gametest;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.apostasy.ApostasyTrialManager;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.content.MonumentBlock;
import com.otectus.runic_gods.content.MonumentBlockEntity;
import com.otectus.runic_gods.data.DisplaySnapshot;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.item.CodexGift;
import com.otectus.runic_gods.monument.MonumentHalo;
import com.otectus.runic_gods.network.SyncDisplaySnapshotPacket;
import com.otectus.runic_gods.registry.ModItems;
import com.otectus.runic_gods.status.HudState;
import com.otectus.runic_gods.status.StatusService;
import com.otectus.runic_gods.status.StatusSnapshot;
import com.otectus.runic_gods.status.Titles;
import com.otectus.runic_gods.worship.FaithPolicy;
import com.otectus.runic_gods.worship.WorshipCause;
import com.otectus.runic_gods.worship.WorshipRequest;
import com.otectus.runic_gods.worship.WorshipService;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/**
 * RG-14: what the player is shown. The status snapshot covers every tab with
 * the server's own numbers and survives its packet; the display snapshot
 * carries every god; the HUD state reports a running trial; titles follow
 * mastery; the codex is given once; the halo follows the feat.
 */
@GameTestHolder(RunicGodsMod.MODID)
@PrefixGameTestTemplate(false)
public class StatusTests {

    private static final BlockPos AT = new BlockPos(12, 2, 12);
    private static final ResourceLocation AUREX = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "aurex");

    private static ServerPlayer worshipper(GameTestHelper helper, float favor) {
        ServerPlayer player = GameTestSupport.mockServerPlayer(helper, AT);
        WorshipService.submit(WorshipRequest.bind(player, WorshipCause.ADMIN_COMMAND, AUREX.toString()));
        WorshipService.submit(WorshipRequest.setFavor(player, WorshipCause.ADMIN_COMMAND, favor));
        return player;
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "status_snapshot")
    public static void theStatusCoversEveryTabAndSurvivesItsPacket(GameTestHelper helper) {
        FaithPolicy.pin(FaithPolicy.adventurer(1.0, true));
        try {
            ServerPlayer player = worshipper(helper, 40f);
            StatusSnapshot snapshot = StatusService.build(player);
            for (StatusSnapshot.Tab tab : StatusSnapshot.Tab.values()) {
                helper.assertFalse(snapshot.lines(tab).isEmpty(), "the " + tab + " tab is empty");
            }
            helper.assertTrue(snapshot.lines(StatusSnapshot.Tab.SUMMARY).get(0).getString().contains("Aurex")
                            || snapshot.lines(StatusSnapshot.Tab.SUMMARY).get(0).getContents().toString().contains("patron"),
                    "the summary does not open with the patron");
            helper.assertTrue(snapshot.lines(StatusSnapshot.Tab.BLESSINGS).size() > 1,
                    "a Devout worshipper's blessings were not listed");

            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            snapshot.encode(buf);
            StatusSnapshot decoded = StatusSnapshot.decode(buf);
            helper.assertTrue(decoded.session().equals(snapshot.session()) && decoded.revision() == snapshot.revision(),
                    "the status lost its session or revision");
            for (StatusSnapshot.Tab tab : StatusSnapshot.Tab.values()) {
                helper.assertTrue(decoded.lines(tab).size() == snapshot.lines(tab).size(), "the " + tab + " tab changed in transit");
            }

            StatusSnapshot unbound = StatusService.build(GameTestSupport.mockServerPlayer(helper, AT));
            helper.assertFalse(unbound.lines(StatusSnapshot.Tab.SUMMARY).isEmpty(), "an unbound player's status is blank");
            helper.succeed();
        } finally {
            FaithPolicy.unpin();
        }
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "status_display")
    public static void theDisplaySnapshotCarriesEveryGod(GameTestHelper helper) {
        DisplaySnapshot display = DisplaySnapshot.current();
        helper.assertTrue(display.gods().size() == RunicGodsDataManager.getGods().size(),
                "the display snapshot has " + display.gods().size() + " gods");
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        SyncDisplaySnapshotPacket.encode(new SyncDisplaySnapshotPacket(StatusService.SESSION, display), buf);
        SyncDisplaySnapshotPacket.decode(buf);
        helper.assertTrue(buf.readableBytes() == 0, "the display snapshot left " + buf.readableBytes() + " bytes unread");
        DisplaySnapshot.GodDisplay aurex = display.god(AUREX);
        helper.assertTrue(aurex != null && aurex.thresholds().length == 4 && !aurex.offerings().acceptTags().isEmpty(),
                "Aurex's display lost its thresholds or offerings");
        helper.succeed();
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "status_hud")
    public static void theHudReportsATrialAndItsCodecHolds(GameTestHelper helper) {
        FaithPolicy.pin(FaithPolicy.adventurer(1.0, true));
        try {
            ServerPlayer player = worshipper(helper, 40f);
            PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
            data.setLastAbandonedGodId(AUREX.toString());
            ApostasyTrialManager.startTrials(player, RunicGodsDataManager.getGods().get(AUREX), null);
            HudState hud = HudState.of(player, data);
            helper.assertTrue(hud.trialStatus() == 1 && hud.trialPhase() == 1 && hud.trialWarmupTicks() > 0
                    && hud.trialRemainingTicks() > 0 && hud.trialFinale().equals("mend"), "the HUD missed the trial: " + hud);

            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            hud.encode(buf);
            helper.assertTrue(HudState.decode(buf).equals(hud), "the HUD state changed in transit");
            ApostasyTrialManager.recover(player, true);
            helper.succeed();
        } finally {
            FaithPolicy.unpin();
        }
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "status_titles")
    public static void titlesFollowMasteryAndTheHaloFollowsTheFeat(GameTestHelper helper) {
        ServerPlayer player = worshipper(helper, 40f);
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
        String ascendant = Titles.id(AUREX.toString(), Titles.Kind.ASCENDANT);
        helper.assertFalse(Titles.choose(data, ascendant), "an unearned title was chosen");

        BlockPos at = helper.absolutePos(new BlockPos(9, 2, 12));
        helper.getLevel().setBlock(at, MonumentBlock.stateFor(AUREX, Direction.EAST), 3);
        MonumentBlockEntity monument = (MonumentBlockEntity) helper.getLevel().getBlockEntity(at);
        monument.initialize(player.getUUID(), "gametest", AUREX.toString(), UUID.randomUUID(), UUID.randomUUID(), 1L);
        data.setHomeMonument(new PlayerDivinityData.HomeMonument(monument.getMonumentId(),
                helper.getLevel().dimension().location().toString(), at, monument.getBindingId()));
        MonumentHalo.refresh(player);
        helper.assertFalse(monument.hasHalo(), "a monument wore the halo before its owner's feat");

        data.getDevotion().mastery(AUREX.toString()).unlockFeat(System.currentTimeMillis(), false);
        helper.assertTrue(Titles.choose(data, ascendant) && ascendant.equals(data.getDevotion().title()),
                "the earned Ascendant title could not be chosen");
        MonumentHalo.refresh(player);
        helper.assertTrue(monument.hasHalo(), "the feat did not crown the monument");
        helper.assertTrue(monument.getUpdateTag(helper.getLevel().registryAccess()).getBoolean("Halo"), "the halo is not sent to clients");
        helper.getLevel().removeBlock(at, false);
        helper.succeed();
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "status_codex")
    public static void theCodexIsGivenOnce(GameTestHelper helper) {
        ServerPlayer player = GameTestSupport.mockServerPlayer(helper, AT);
        helper.assertTrue(CodexGift.give(player), "a new player was not given the codex");
        helper.assertTrue(player.getInventory().hasAnyMatching(stack -> stack.is(ModItems.DIVINE_CODEX.get())),
                "the codex is not in the inventory");
        helper.assertFalse(CodexGift.give(player), "the codex was given twice");
        helper.succeed();
    }
}
