package com.otectus.runic_gods.gametest;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.capability.EvidenceLedger;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.compat.RunicGodsEvents;
import com.otectus.runic_gods.config.MaintenanceClock;
import com.otectus.runic_gods.content.MonumentBlockEntity;
import com.otectus.runic_gods.monument.PendingConfirmation;
import com.otectus.runic_gods.offering.OfferingLedger;
import com.otectus.runic_gods.offering.OfferingService;
import com.otectus.runic_gods.registry.ModBlocks;
import com.otectus.runic_gods.worship.WorshipCause;
import com.otectus.runic_gods.worship.WorshipRequest;
import com.otectus.runic_gods.worship.WorshipService;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.Enchantments;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;
import java.util.function.Consumer;

/**
 * RG-12: the offering contract through the monument's own gestures. A plain
 * use takes exactly one unit, a bulk offering previews and then takes exactly
 * what it showed, protected items need the deliberate gesture, evidence and
 * the favor cap bound the units, remainders come back, and a cancelled or
 * exhausted offering takes nothing.
 */
@GameTestHolder(RunicGodsMod.MODID)
@PrefixGameTestTemplate(false)
public class OfferingTests {

    private static final BlockPos MONUMENT_POS = new BlockPos(3, 2, 3);
    private static final BlockPos PLAYER_POS = new BlockPos(3, 2, 5);

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 100, batch = "offering_quick")
    public static void aQuickOfferingTakesExactlyOneUnit(GameTestHelper helper) {
        Fixture fixture = Fixture.of(helper, "runic_gods:viren");
        fixture.hold(new ItemStack(Items.WHEAT, 5));

        OfferingService.quickOffer(fixture.player, fixture.monument, fixture.token, InteractionHand.MAIN_HAND);

        helper.assertTrue(fixture.held().getCount() == 4, "a quick offering took " + (5 - fixture.held().getCount())
                + " units instead of one");
        helper.assertTrue(fixture.data().getFavor() > 0f, "an accepted offering granted no favor");
        helper.assertTrue(fixture.data().getOfferingLedger().size() == 1, "the ledger did not record the offering's category");
        helper.succeed();
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 100, batch = "offering_bulk")
    public static void aBulkOfferingIsWorthExactlyItsUnitsOneByOne(GameTestHelper helper) {
        Fixture bulk = Fixture.of(helper, "runic_gods:viren");
        bulk.hold(new ItemStack(Items.WHEAT, 6));

        OfferingService.bulkOffer(bulk.player, bulk.monument, bulk.token, InteractionHand.MAIN_HAND);
        helper.assertTrue(bulk.held().getCount() == 6, "the bulk preview consumed something");
        OfferingService.bulkOffer(bulk.player, bulk.monument, bulk.token, InteractionHand.MAIN_HAND);
        helper.assertTrue(bulk.held().isEmpty(), "the confirmed bulk offering left "
                + bulk.held().getCount() + " units behind");

        Fixture split = Fixture.of(helper, "runic_gods:viren");
        split.hold(new ItemStack(Items.WHEAT, 6));
        for (int i = 0; i < 6; i++) {
            OfferingService.quickOffer(split.player, split.monument, split.token, InteractionHand.MAIN_HAND);
        }
        helper.assertTrue(split.held().isEmpty(), "six quick offerings did not take six units");
        float difference = Math.abs(bulk.data().getFavor() - split.data().getFavor());
        helper.assertTrue(difference < 0.001f, "bulk earned " + bulk.data().getFavor() + " but the same units one by one earned "
                + split.data().getFavor());
        helper.succeed();
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 100, batch = "offering_protected")
    public static void aProtectedItemNeedsTheDeliberateGesture(GameTestHelper helper) {
        Fixture fixture = Fixture.of(helper, "runic_gods:nyxara");
        var sharpness = helper.getLevel().registryAccess()
                .lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                .getOrThrow(Enchantments.SHARPNESS);
        fixture.hold(EnchantedBookItem.createForEnchantment(new EnchantmentInstance(sharpness, 1)));

        OfferingService.quickOffer(fixture.player, fixture.monument, fixture.token, InteractionHand.MAIN_HAND);
        helper.assertFalse(fixture.held().isEmpty(), "a quick offering took an enchanted book");
        helper.assertTrue(fixture.data().getFavor() == 0f, "a refused offering granted favor");

        OfferingService.bulkOffer(fixture.player, fixture.monument, fixture.token, InteractionHand.MAIN_HAND);
        helper.assertFalse(fixture.held().isEmpty(), "the deliberate preview consumed the book");
        OfferingService.bulkOffer(fixture.player, fixture.monument, fixture.token, InteractionHand.MAIN_HAND);
        helper.assertTrue(fixture.held().isEmpty(), "the confirmed deliberate offering kept the book");
        helper.assertTrue(fixture.data().getFavor() > 0f, "the deliberate offering granted no favor");
        helper.succeed();
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 100, batch = "offering_evidence")
    public static void evidenceBoundsTheUnitsAndRemaindersComeBack(GameTestHelper helper) {
        Fixture fixture = Fixture.of(helper, "runic_gods:khelr");
        fixture.hold(new ItemStack(Items.DRAGON_BREATH, 5));
        fixture.data().getEvidence().add(EvidenceLedger.Kind.KILL, "minecraft:dragon_breath", 2);

        OfferingService.bulkOffer(fixture.player, fixture.monument, fixture.token, InteractionHand.MAIN_HAND);
        OfferingService.bulkOffer(fixture.player, fixture.monument, fixture.token, InteractionHand.MAIN_HAND);

        helper.assertTrue(fixture.held().getCount() == 3, "evidence for two units let "
                + (5 - fixture.held().getCount()) + " be taken");
        helper.assertTrue(fixture.data().getEvidence().credits(EvidenceLedger.Kind.KILL, "minecraft:dragon_breath") == 0,
                "accepted units did not spend their kill credit");
        int bottles = fixture.player.getInventory().countItem(Items.GLASS_BOTTLE);
        helper.assertTrue(bottles == 2, "two offered bottles of breath returned " + bottles + " glass bottles");

        // With the credit spent, the rest is refused untouched.
        OfferingService.quickOffer(fixture.player, fixture.monument, fixture.token, InteractionHand.MAIN_HAND);
        helper.assertTrue(fixture.held().getCount() == 3, "an offering without evidence took an item");
        helper.succeed();
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 100, batch = "offering_cancel")
    public static void aCancelledOfferingChangesNothing(GameTestHelper helper) {
        Fixture fixture = Fixture.of(helper, "runic_gods:viren");
        fixture.hold(new ItemStack(Items.WHEAT, 3));
        UUID target = fixture.player.getUUID();
        Consumer<RunicGodsEvents.OfferingEvent.Pre> veto = event -> {
            if (event.getPlayer().getUUID().equals(target)) {
                event.setCanceled(true);
            }
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, RunicGodsEvents.OfferingEvent.Pre.class, veto);
        try {
            OfferingService.quickOffer(fixture.player, fixture.monument, fixture.token, InteractionHand.MAIN_HAND);
        } finally {
            NeoForge.EVENT_BUS.unregister(veto);
        }
        helper.assertTrue(fixture.held().getCount() == 3, "a cancelled offering took an item");
        helper.assertTrue(fixture.data().getFavor() == 0f, "a cancelled offering granted favor");
        helper.assertTrue(fixture.data().getOfferingLedger().size() == 0, "a cancelled offering was recorded");
        helper.succeed();
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 100, batch = "offering_exhausted")
    public static void anExhaustedCategoryIsRefusedNotConsumed(GameTestHelper helper) {
        Fixture fixture = Fixture.of(helper, "runic_gods:viren");
        fixture.hold(new ItemStack(Items.WHEAT, 3));
        PlayerDivinityData data = fixture.data();
        // Forty recent units: the next is worth far less than the minimum.
        boolean online = data.getClock().mode() == MaintenanceClock.ONLINE;
        data.getOfferingLedger().record(OfferingLedger.key("runic_gods:viren", "item:minecraft:wheat"), 40,
                online ? data.getClock().onlineTicks() : System.currentTimeMillis(),
                online ? 60L * 1200L : 12L * 3_600_000L);

        OfferingService.quickOffer(fixture.player, fixture.monument, fixture.token, InteractionHand.MAIN_HAND);
        helper.assertTrue(fixture.held().getCount() == 3, "an exhausted category still consumed an item");
        helper.assertTrue(data.getFavor() == 0f, "an exhausted category still granted favor");
        helper.succeed();
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 100, batch = "offering_capped")
    public static void aFullFavorOfferingExplainsItselfFirst(GameTestHelper helper) {
        Fixture fixture = Fixture.of(helper, "runic_gods:viren");
        WorshipService.submit(WorshipRequest.setFavor(fixture.player, WorshipCause.ADMIN_COMMAND, 100.0f));
        fixture.hold(new ItemStack(Items.WHEAT, 4));

        OfferingService.quickOffer(fixture.player, fixture.monument, fixture.token, InteractionHand.MAIN_HAND);
        helper.assertTrue(fixture.held().getCount() == 4, "a maintenance-only offering did not ask first");
        OfferingService.quickOffer(fixture.player, fixture.monument, fixture.token, InteractionHand.MAIN_HAND);
        helper.assertTrue(fixture.held().getCount() == 3, "the confirmed maintenance offering took "
                + (4 - fixture.held().getCount()) + " units");

        OfferingService.bulkOffer(fixture.player, fixture.monument, fixture.token, InteractionHand.MAIN_HAND);
        OfferingService.bulkOffer(fixture.player, fixture.monument, fixture.token, InteractionHand.MAIN_HAND);
        helper.assertTrue(fixture.held().getCount() == 2, "a bulk offering at full favor took more than one unit");
        helper.succeed();
    }

    /** A bound player standing at a monument of their god. */
    private record Fixture(ServerPlayer player, MonumentBlockEntity monument, PendingConfirmation.MonumentToken token) {
        static Fixture of(GameTestHelper helper, String godId) {
            ServerPlayer player = GameTestSupport.mockServerPlayer(helper, PLAYER_POS);
            WorshipService.submit(WorshipRequest.bind(player, WorshipCause.ADMIN_COMMAND, godId));
            helper.setBlock(MONUMENT_POS, ModBlocks.MONUMENT.get());
            MonumentBlockEntity monument =
                    (MonumentBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(MONUMENT_POS));
            monument.setGodId(godId);
            return new Fixture(player, monument, PendingConfirmation.MonumentToken.of(helper.getLevel(), monument));
        }

        void hold(ItemStack stack) {
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        }

        ItemStack held() {
            return player.getItemInHand(InteractionHand.MAIN_HAND);
        }

        PlayerDivinityData data() {
            return PlayerDivinityCapability.get(player).orElseThrow();
        }
    }
}
