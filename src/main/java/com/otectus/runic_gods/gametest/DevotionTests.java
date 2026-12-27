package com.otectus.runic_gods.gametest;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.capability.DivineTier;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.devotion.DevotionService;
import com.otectus.runic_gods.devotion.DevotionState;
import com.otectus.runic_gods.devotion.ObjectiveProgress;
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
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.TradeWithVillagerEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * RG-19: the devotion objectives, contracts, vows and the Ascendant feat
 * through the events the server actually raises. Each objective is checked
 * with the act that should count and with a cheap variant that must not.
 */
@GameTestHolder(RunicGodsMod.MODID)
@PrefixGameTestTemplate(false)
public class DevotionTests {

    private static final BlockPos PLAYER_POS = new BlockPos(3, 2, 3);

    private static ServerPlayer bound(GameTestHelper helper, String god) {
        ServerPlayer player = GameTestSupport.mockServerPlayer(helper, PLAYER_POS);
        WorshipService.submit(WorshipRequest.bind(player, WorshipCause.ADMIN_COMMAND, "runic_gods:" + god));
        return player;
    }

    private static PlayerDivinityData data(ServerPlayer player) {
        return PlayerDivinityCapability.get(player).orElseThrow();
    }

    private static ObjectiveProgress progress(ServerPlayer player, String key) {
        return data(player).getDevotion().progress(key);
    }

    private static void craft(ServerPlayer player, ItemStack stack) {
        MinecraftForge.EVENT_BUS.post(new PlayerEvent.ItemCraftedEvent(player, stack, new SimpleContainer(9)));
    }

    private static Zombie zombie(GameTestHelper helper, MobSpawnType spawnType) {
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, new BlockPos(5, 2, 5));
        zombie.finalizeSpawn(helper.getLevel(), helper.getLevel().getCurrentDifficultyAt(zombie.blockPosition()),
                spawnType, null, null);
        zombie.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, ItemStack.EMPTY);
        return zombie;
    }

    private static void slay(ServerPlayer player, Zombie zombie) {
        zombie.hurt(player.damageSources().playerAttack(player), 10_000f);
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 100, batch = "devotion_aurex")
    public static void aurexCountsKindsOfEquipmentNotCopies(GameTestHelper helper) {
        ServerPlayer player = bound(helper, "aurex");
        String key = "runic_gods:aurex/novel_equipment";
        craft(player, new ItemStack(Items.IRON_SWORD));
        craft(player, new ItemStack(Items.IRON_SWORD));
        helper.assertTrue(progress(player, key).progress() == 1, "a second sword counted as a new kind of equipment");
        craft(player, new ItemStack(Items.STICK, 4));
        helper.assertTrue(progress(player, key).progress() == 1, "crafting sticks counted as equipment");
        float before = data(player).getFavor();
        craft(player, new ItemStack(Items.IRON_AXE));
        helper.assertTrue(progress(player, key).completions() == 1, "two kinds of equipment did not complete the objective");
        helper.assertTrue(data(player).getFavor() > before, "the completed objective granted no favor");
        helper.assertTrue(data(player).getDevotion().mastery("runic_gods:aurex").completions("novel_equipment") == 1,
                "mastery did not record the completion");
        helper.succeed();
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 100, batch = "devotion_khelr")
    public static void khelrIgnoresSpawnerFoes(GameTestHelper helper) {
        ServerPlayer player = bound(helper, "khelr");
        String key = "runic_gods:khelr/worthy_foes";
        slay(player, zombie(helper, MobSpawnType.SPAWNER));
        helper.assertTrue(progress(player, key).progress() == 0, "a spawner zombie counted as a worthy foe");
        // Summoned foes are a farm: the player's own weapon summon, and an avatar's.
        Zombie owned = zombie(helper, MobSpawnType.NATURAL);
        owned.getPersistentData().putUUID(com.otectus.runic_gods.item.ability.WeaponSummons.OWNER, player.getUUID());
        slay(player, owned);
        helper.assertTrue(progress(player, key).progress() == 0, "the player's own weapon summon counted as a worthy foe");
        Zombie called = zombie(helper, MobSpawnType.NATURAL);
        called.addTag(com.otectus.runic_gods.boss.ability.SummonExpiryHandler.SUMMON_TAG_PREFIX + java.util.UUID.randomUUID());
        slay(player, called);
        helper.assertTrue(progress(player, key).progress() == 0, "an avatar's summon counted as a worthy foe");
        slay(player, zombie(helper, MobSpawnType.NATURAL));
        helper.assertTrue(progress(player, key).progress() == 1, "a natural zombie did not count");
        slay(player, zombie(helper, MobSpawnType.NATURAL));
        helper.assertTrue(progress(player, key).progress() == 1, "a second zombie counted as a different kind of foe");
        helper.succeed();
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 100, batch = "devotion_viren")
    public static void virenCountsAReplantedPlotOncePerWindow(GameTestHelper helper) {
        ServerPlayer player = bound(helper, "viren");
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        String key = "runic_gods:viren/harvest_and_replant";
        BlockPos plot = new BlockPos(4, 2, 4);
        helper.setBlock(plot.below().west(), Blocks.WATER);
        helper.setBlock(plot.below(), Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, 7));
        // Crops need light to be placed; wait for the async light engine rather than a fixed tick guess.
        helper.setBlock(plot.east(), Blocks.GLOWSTONE);
        BlockPos absolute = helper.absolutePos(plot);
        java.util.concurrent.atomic.AtomicBoolean ran = new java.util.concurrent.atomic.AtomicBoolean(false);
        helper.onEachTick(() -> {
            if (ran.get() || helper.getLevel().getRawBrightness(absolute, 0) < 8) {
                return;
            }
            ran.set(true);
            for (int cycle = 0; cycle < 2; cycle++) {
                helper.setBlock(plot.below(), Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, 7));
                helper.setBlock(plot, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7));
                player.gameMode.destroyBlock(absolute);
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WHEAT_SEEDS));
                BlockPos farmland = absolute.below();
                player.gameMode.useItemOn(player, helper.getLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND,
                        new BlockHitResult(Vec3.atCenterOf(farmland).add(0, 0.5, 0), Direction.UP, farmland, false));
                helper.assertTrue(helper.getLevel().getBlockState(absolute).is(Blocks.WHEAT),
                        "the replant did not place a crop (below=" + helper.getLevel().getBlockState(farmland)
                                + ", light=" + helper.getLevel().getRawBrightness(absolute, 0) + ")");
            }
            helper.assertTrue(progress(player, key).progress() == 1,
                    "replanting the same plot twice counted " + progress(player, key).progress() + " cycles");
            helper.succeed();
        });
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 100, batch = "devotion_meridian")
    public static void meridianIgnoresBuyingBackWhatWasSold(GameTestHelper helper) {
        ServerPlayer player = bound(helper, "meridian");
        String key = "runic_gods:meridian/fair_trader";
        Villager villager = EntityType.VILLAGER.create(helper.getLevel());
        MinecraftForge.EVENT_BUS.post(new TradeWithVillagerEvent(player,
                new MerchantOffer(new ItemStack(Items.WHEAT, 20), new ItemStack(Items.EMERALD), 16, 2, 0.05f), villager));
        helper.assertTrue(progress(player, key).progress() == 1, "selling wheat for an emerald did not count");
        MinecraftForge.EVENT_BUS.post(new TradeWithVillagerEvent(player,
                new MerchantOffer(new ItemStack(Items.EMERALD), new ItemStack(Items.WHEAT, 20), 16, 2, 0.05f), villager));
        helper.assertTrue(progress(player, key).progress() == 1, "buying back the wheat just sold counted as a trade");
        MinecraftForge.EVENT_BUS.post(new TradeWithVillagerEvent(player,
                new MerchantOffer(new ItemStack(Items.EMERALD), new ItemStack(Items.BREAD, 6), 16, 2, 0.05f), villager));
        helper.assertTrue(progress(player, key).progress() == 2, "a new good did not count");
        helper.succeed();
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 100, batch = "devotion_vow_broken")
    public static void aBrokenVowCostsItsStake(GameTestHelper helper) {
        ServerPlayer player = bound(helper, "mortyss");
        WorshipService.submit(WorshipRequest.setFavor(player, WorshipCause.ADMIN_COMMAND, 10f));
        DevotionService.swear(player);
        helper.assertTrue(data(player).getDevotion().vow() != null, "the vow was not sworn");
        MinecraftForge.EVENT_BUS.post(new LivingDeathEvent(player, player.damageSources().generic()));
        helper.assertTrue(data(player).getDevotion().vow() == null, "dying did not break the Vow of the Still Heart");
        helper.assertTrue(Math.abs(data(player).getFavor() - 9f) < 0.01f, "breaking the vow did not cost its stake");
        helper.assertTrue(data(player).getDevotion().mastery("runic_gods:mortyss").vowsBroken() == 1, "mastery missed the broken vow");
        helper.succeed();
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 100, batch = "devotion_vow_kept")
    public static void aKeptVowPaysAndRenouncingCostsNothing(GameTestHelper helper) {
        ServerPlayer player = bound(helper, "aurex");
        DevotionService.swear(player);
        DevotionState.Vow vow = data(player).getDevotion().vow();
        helper.assertTrue(vow != null, "the vow was not sworn");
        float before = data(player).getFavor();
        data(player).getClock().advanceForTests(vow.endOnline - vow.startOnline + 1);
        DevotionService.tick(player);
        helper.assertTrue(data(player).getDevotion().vow() == null, "the vow did not end when kept");
        helper.assertTrue(data(player).getFavor() > before, "keeping the vow granted no favor");
        helper.assertTrue(data(player).getDevotion().mastery("runic_gods:aurex").vowsKept() == 1, "mastery missed the kept vow");

        // The exit path: swear again after the cooldown and renounce.
        data(player).getClock().advanceForTests(20L * 3600L);
        DevotionService.swear(player);
        float held = data(player).getFavor();
        DevotionService.renounce(player);
        helper.assertTrue(data(player).getDevotion().vow() == null && data(player).getFavor() == held,
                "renouncing the vow changed favor");
        helper.succeed();
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 100, batch = "devotion_route")
    public static void aRouteFinishedEarlyAlsoCountsTimeToSpare(GameTestHelper helper) {
        ServerPlayer player = bound(helper, "chronyx");
        DevotionService.begin(player, "route_runner");
        DevotionState.Contract contract = data(player).getDevotion().contract();
        helper.assertTrue(contract != null, "the route contract did not begin");
        player.moveTo(contract.data.getInt("TX") + 0.5, player.getY(), contract.data.getInt("TZ") + 0.5);
        float before = data(player).getFavor();
        DevotionService.tick(player);
        helper.assertTrue(data(player).getDevotion().contract() == null, "arriving did not finish the route");
        helper.assertTrue(data(player).getFavor() > before, "the finished route granted no favor");
        helper.assertTrue(progress(player, "runic_gods:chronyx/time_to_spare").progress() == 1,
                "finishing with nearly all the time left did not count towards Time to Spare");
        helper.succeed();
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 100, batch = "devotion_deadline")
    public static void aLateContractPaysNothing(GameTestHelper helper) {
        ServerPlayer player = bound(helper, "chronyx");
        DevotionService.begin(player, "route_runner");
        DevotionState.Contract started = data(player).getDevotion().contract();
        helper.assertTrue(started != null, "the route contract did not begin");
        long now = helper.getLevel().getServer().overworld().getGameTime();
        data(player).getDevotion().setContract(new DevotionState.Contract(started.objective, now - 100L, now - 1L,
                started.seed, started.dimension, started.goal, started.data));
        float before = data(player).getFavor();
        player.moveTo(started.data.getInt("TX") + 0.5, player.getY(), started.data.getInt("TZ") + 0.5);
        DevotionService.tick(player);
        helper.assertTrue(data(player).getDevotion().contract() == null, "the expired contract was not dropped");
        helper.assertTrue(data(player).getFavor() == before, "a contract past its deadline still paid");
        helper.succeed();
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 100, batch = "devotion_wager")
    public static void aWonWagerReturnsTheStakeAndPays(GameTestHelper helper) {
        ServerPlayer player = bound(helper, "umbriel");
        // Armored, so the kills below are not also Risk Taker progress.
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        WorshipService.submit(WorshipRequest.setFavor(player, WorshipCause.ADMIN_COMMAND, 10f));
        DevotionService.begin(player, "umbriels_wager");
        helper.assertTrue(Math.abs(data(player).getFavor() - 9f) < 0.01f, "the wager did not take its published stake");
        for (int i = 0; i < 3; i++) {
            slay(player, zombie(helper, MobSpawnType.NATURAL));
        }
        helper.assertTrue(data(player).getDevotion().contract() == null, "three kills did not win the wager");
        helper.assertTrue(Math.abs(data(player).getFavor() - 13f) < 0.01f,
                "a won wager should return the stake and pay 3 favor, favor is " + data(player).getFavor());
        helper.succeed();
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 100, batch = "devotion_delivery")
    public static void aDeliveryTakesExactlyWhatIsOwed(GameTestHelper helper) {
        ServerPlayer player = bound(helper, "meridian");
        DevotionService.begin(player, "civic_tithe");
        DevotionState.Contract contract = data(player).getDevotion().contract();
        helper.assertTrue(contract != null, "the tithe did not begin");
        var item = ForgeRegistries.ITEMS.getValue(new ResourceLocation(contract.data.getString("Item")));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item, 64));
        helper.assertTrue(DevotionService.tryDeliver(player, InteractionHand.MAIN_HAND), "holding the tithe was not a delivery");
        helper.assertTrue(player.getMainHandItem().getCount() == 64 - contract.goal,
                "the delivery took " + (64 - player.getMainHandItem().getCount()) + " instead of " + contract.goal);
        helper.assertTrue(data(player).getDevotion().contract() == null, "the delivered tithe did not complete");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item, 8));
        helper.assertFalse(DevotionService.tryDeliver(player, InteractionHand.MAIN_HAND),
                "a use with no tithe owed was taken as a delivery");
        helper.succeed();
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 100, batch = "devotion_feat")
    public static void ascendantNeedsTheFeatNotJustFavor(GameTestHelper helper) {
        ServerPlayer player = bound(helper, "viren");
        WorshipService.submit(WorshipRequest.setFavor(player, WorshipCause.ADMIN_COMMAND, 100f));
        helper.assertTrue(data(player).getCurrentTier() == DivineTier.EXALTED,
                "favor alone made the player " + data(player).getCurrentTier());
        DevotionService.recordAvatarVictory(player, "runic_gods:viren", false);
        helper.assertTrue(data(player).getCurrentTier() == DivineTier.ASCENDANT, "the completed feat did not open Ascendant");
        helper.assertTrue(data(player).getDevotion().mastery("runic_gods:viren").feat(), "the feat was not recorded");
        helper.succeed();
    }
}
