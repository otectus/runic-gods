package com.otectus.runic_gods.gametest;

import net.minecraft.core.registries.BuiltInRegistries;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.capability.DivineTier;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.content.MonumentBlockEntity;
import com.otectus.runic_gods.devotion.DevotionService;
import com.otectus.runic_gods.devotion.DevotionState;
import com.otectus.runic_gods.monument.MonumentActionResolver;
import com.otectus.runic_gods.monument.MonumentAbilityExecutor;
import com.otectus.runic_gods.monument.MonumentCooldowns;
import com.otectus.runic_gods.monument.MonumentGestures;
import com.otectus.runic_gods.monument.PendingConfirmation;
import com.otectus.runic_gods.monument.ritual.RitualRecall;
import com.otectus.runic_gods.monument.ritual.RitualService;
import com.otectus.runic_gods.registry.ModBlocks;
import com.otectus.runic_gods.registry.ModItems;
import com.otectus.runic_gods.worship.WorshipCause;
import com.otectus.runic_gods.worship.WorshipRequest;
import com.otectus.runic_gods.worship.WorshipService;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * RG-19: monument rituals do what their preview says, spend only when they
 * succeed, work on the offhand workpiece rather than the relic, keep chance
 * draws fixed once shown, and reach allies only.
 *
 * The player is {@link GameTestSupport#mockServerPlayer}, a directly constructed
 * {@code ServerPlayer}; the harness one dies logging in on a connection with no
 * netty channel before any mod code runs.
 */
@GameTestHolder(RunicGodsMod.MODID)
@PrefixGameTestTemplate(false)
public class MonumentAbilityTests {

    private static final BlockPos MONUMENT_POS = new BlockPos(3, 2, 3);
    private static final BlockPos PLAYER_POS = new BlockPos(4, 2, 3);

    private static ServerPlayer worshipper(GameTestHelper helper, String god, float favor) {
        ServerPlayer player = GameTestSupport.mockServerPlayer(helper, PLAYER_POS);
        WorshipService.submit(WorshipRequest.bind(player, WorshipCause.ADMIN_COMMAND, "runic_gods:" + god));
        WorshipService.submit(WorshipRequest.setFavor(player, WorshipCause.ADMIN_COMMAND, favor));
        return player;
    }

    private static PlayerDivinityData data(ServerPlayer player) {
        return PlayerDivinityCapability.getOrCreate(player);
    }

    private static MonumentBlockEntity monument(GameTestHelper helper, String god) {
        helper.setBlock(MONUMENT_POS, ModBlocks.MONUMENT.get());
        MonumentBlockEntity monument =
                (MonumentBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(MONUMENT_POS));
        monument.setGodId("runic_gods:" + god);
        return monument;
    }

    /** Arcane Study charges three levels and counts the offhand workpiece as research evidence. */
    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "monument_arcane_study")
    public static void arcaneStudyCountsTheWorkpieceAsResearch(GameTestHelper helper) {
        ServerPlayer player = worshipper(helper, "nyxara", 20f);
        player.giveExperienceLevels(5);
        MonumentBlockEntity monument = monument(helper, "nyxara");

        helper.assertFalse(MonumentAbilityExecutor.tryExecute(player, monument),
                "Arcane Study ran with nothing to study");
        helper.assertTrue(player.experienceLevel == 5, "a refused study still charged levels");

        var sharpness = helper.getLevel().registryAccess()
                .lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                .getOrThrow(Enchantments.SHARPNESS);
        player.setItemInHand(InteractionHand.OFF_HAND,
                EnchantedBookItem.createForEnchantment(new EnchantmentInstance(sharpness, 1)));
        helper.assertTrue(MonumentAbilityExecutor.tryExecute(player, monument), "Arcane Study refused an enchanted book");
        helper.assertTrue(player.experienceLevel == 2, "Arcane Study charges three levels, left " + player.experienceLevel);
        helper.assertFalse(player.getOffhandItem().isEmpty(), "the studied book was consumed");
        helper.assertTrue(data(player).getDevotion().progress("runic_gods:nyxara/arcane_breadth").progress() == 1,
                "the study did not count towards Arcane Breadth");

        long nowTick = helper.getLevel().getGameTime();
        helper.assertTrue(MonumentCooldowns.isOnCooldown(data(player), "runic_gods:nyxara", "arcane_study", nowTick),
                "the ritual started no cooldown on the player");
        player.giveExperienceLevels(5);
        helper.assertFalse(MonumentAbilityExecutor.tryExecute(player, monument),
                "the ritual ran twice inside its own cooldown");
        player.discard();
        helper.succeed();
    }

    /** Temper mends the offhand item with one unit of its material; with no material it changes nothing. */
    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "monument_temper")
    public static void temperSpendsOneMaterialAndMendsTheWorkpiece(GameTestHelper helper) {
        ServerPlayer player = worshipper(helper, "aurex", 12f);
        MonumentBlockEntity monument = monument(helper, "aurex");
        ItemStack pickaxe = new ItemStack(Items.IRON_PICKAXE);
        pickaxe.setDamageValue(100);
        player.setItemInHand(InteractionHand.OFF_HAND, pickaxe);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.FORGE_COMPASS.get()));

        helper.assertFalse(MonumentAbilityExecutor.tryExecute(player, monument), "Temper ran without any iron");
        helper.assertTrue(player.getOffhandItem().getDamageValue() == 100, "a refused temper changed the pickaxe");
        helper.assertFalse(MonumentCooldowns.isOnCooldown(data(player), "runic_gods:aurex", "temper_item",
                helper.getLevel().getGameTime()), "a refused temper started its cooldown");

        player.getInventory().add(new ItemStack(Items.IRON_INGOT, 3));
        helper.assertTrue(MonumentAbilityExecutor.tryExecute(player, monument), "Temper refused a pickaxe with iron at hand");
        helper.assertTrue(player.getOffhandItem().getDamageValue() == 100 - player.getOffhandItem().getMaxDamage() / 4,
                "Temper should mend a quarter of the durability, damage is " + player.getOffhandItem().getDamageValue());
        helper.assertTrue(player.getInventory().countItem(Items.IRON_INGOT) == 2, "Temper should spend exactly one ingot");
        helper.assertTrue(player.getMainHandItem().is(ModItems.FORGE_COMPASS.get()), "the relic was treated as the workpiece");
        player.discard();
        helper.succeed();
    }

    /** A confirmation commits only the plan that was previewed: a changed workpiece previews again. */
    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "monument_ritual_confirm")
    public static void aChangedWorkpieceRestartsTheConfirmation(GameTestHelper helper) {
        ServerPlayer player = worshipper(helper, "aurex", 12f);
        MonumentBlockEntity monument = monument(helper, "aurex");
        var token = PendingConfirmation.MonumentToken.of(helper.getLevel(), monument);
        player.getInventory().add(new ItemStack(Items.IRON_INGOT, 3));
        ItemStack pickaxe = new ItemStack(Items.IRON_PICKAXE);
        pickaxe.setDamageValue(100);
        player.setItemInHand(InteractionHand.OFF_HAND, pickaxe);

        RitualService.gesture(player, monument, token);
        helper.assertTrue(player.getOffhandItem().getDamageValue() == 100, "the preview performed the ritual");
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        sword.setDamageValue(80);
        player.setItemInHand(InteractionHand.OFF_HAND, sword);
        RitualService.gesture(player, monument, token);
        helper.assertTrue(player.getOffhandItem().getDamageValue() == 80, "a confirmation committed a different workpiece");
        RitualService.gesture(player, monument, token);
        helper.assertTrue(player.getOffhandItem().getDamageValue() < 80, "confirming the new preview did not temper the sword");
        PendingConfirmation.clearForPlayer(player.getUUID());
        player.discard();
        helper.succeed();
    }

    /** The locator is a ritual relic too: a plain use selects, a sneak-use performs. */
    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "monument_relic")
    public static void aLocatorFocusesTheGodsRituals(GameTestHelper helper) {
        ServerPlayer player = worshipper(helper, "aurex", 40f);
        MonumentBlockEntity monument = monument(helper, "aurex");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.FORGE_COMPASS.get()));
        helper.assertTrue(MonumentGestures.classify(player, monument, InteractionHand.MAIN_HAND)
                == MonumentActionResolver.Action.RITUAL_SELECT, "a plain use with the locator did not select a ritual");
        player.setShiftKeyDown(true);
        helper.assertTrue(MonumentGestures.classify(player, monument, InteractionHand.MAIN_HAND)
                == MonumentActionResolver.Action.RITUAL, "a sneak-use with the locator did not perform a ritual");
        player.setShiftKeyDown(false);

        // Devout unlocks two rituals; the highest is selected until the player chooses.
        helper.assertTrue("seal_item".equals(RitualService.selected(data(player),
                com.otectus.runic_gods.data.RunicGodsDataManager.getGods().get(
                        net.minecraft.resources.ResourceLocation.parse("runic_gods:aurex"))).type()),
                "the highest unlocked ritual was not the default");
        RitualService.cycle(player, monument);
        helper.assertTrue("temper_item".equals(data(player).getRituals().selected("runic_gods:aurex")),
                "cycling did not move to the next unlocked ritual");
        player.discard();
        helper.succeed();
    }

    /** The Gamble's draw is fixed by the player and the draw count, so previewing again changes nothing. */
    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "monument_gamble")
    public static void theGambleTakesItsStakeAndAdvancesTheDraw(GameTestHelper helper) {
        ServerPlayer player = worshipper(helper, "umbriel", 12f);
        MonumentBlockEntity monument = monument(helper, "umbriel");
        helper.assertTrue(data(player).getRituals().draws("runic_gods:umbriel", "the_gamble") == 0, "fresh draw count");
        helper.assertTrue(MonumentAbilityExecutor.tryExecute(player, monument), "the gamble refused a bound initiate");
        helper.assertTrue(Math.abs(data(player).getFavor() - 11f) < 0.01f, "the gamble did not take its one-favor stake");
        helper.assertTrue(data(player).getRituals().draws("runic_gods:umbriel", "the_gamble") == 1,
                "the draw count did not advance, so the next gamble would repeat this one");
        player.discard();
        helper.succeed();
    }

    /** Seasonal Rite grows each crop one stage, and the same plot not again the same day. */
    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "monument_seasonal")
    public static void seasonalRiteGrowsEachPlotOncePerDay(GameTestHelper helper) {
        ServerPlayer player = worshipper(helper, "viren", 40f);
        MonumentBlockEntity monument = monument(helper, "viren");
        data(player).getRituals().select("runic_gods:viren", "seasonal_rite");
        BlockPos plot = new BlockPos(5, 2, 5);
        helper.setBlock(plot.below(), Blocks.FARMLAND);
        helper.setBlock(plot, Blocks.WHEAT.defaultBlockState());
        helper.assertTrue(MonumentAbilityExecutor.tryExecute(player, monument), "the rite found no crop to grow");
        helper.assertTrue(helper.getLevel().getBlockState(helper.absolutePos(plot)).getValue(CropBlock.AGE) == 1,
                "the rite should grow the wheat exactly one stage");
        MonumentCooldowns.startTicks(data(player), "runic_gods:viren", "seasonal_rite", 0L, helper.getLevel().getGameTime());
        helper.assertFalse(MonumentAbilityExecutor.tryExecute(player, monument), "the same plot grew twice in one day");
        helper.assertTrue(helper.getLevel().getBlockState(helper.absolutePos(plot)).getValue(CropBlock.AGE) == 1,
                "a refused rite still grew the plot");
        player.discard();
        helper.succeed();
    }

    /** Bloom heals a villager and never the zombie standing beside it. */
    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "monument_bloom")
    public static void bloomHealsAlliesNotHostiles(GameTestHelper helper) {
        ServerPlayer player = worshipper(helper, "viren", 100f);
        DevotionService.recordAvatarVictory(player, "runic_gods:viren", false);
        helper.assertTrue(data(player).getCurrentTier() == DivineTier.ASCENDANT, "fixture did not reach Ascendant");
        MonumentBlockEntity monument = monument(helper, "viren");
        Villager villager = helper.spawn(EntityType.VILLAGER, new BlockPos(5, 2, 3));
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, new BlockPos(5, 2, 5));
        villager.setHealth(5f);
        zombie.setHealth(5f);
        zombie.setNoAi(true);
        helper.assertTrue(MonumentAbilityExecutor.tryExecute(player, monument), "Bloom refused an Ascendant");
        helper.assertTrue(villager.getHealth() > 5f, "Bloom did not heal the villager");
        helper.assertTrue(zombie.getHealth() == 5f, "Bloom healed a hostile zombie");
        villager.discard();
        zombie.discard();
        player.discard();
        helper.succeed();
    }

    /** Time Contract sets Chronyx's route and pays half again its favor on arrival. */
    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "monument_time_contract")
    public static void timeContractPaysHalfAgain(GameTestHelper helper) {
        ServerPlayer player = worshipper(helper, "chronyx", 12f);
        MonumentBlockEntity monument = monument(helper, "chronyx");
        helper.assertTrue(MonumentAbilityExecutor.tryExecute(player, monument), "Time Contract refused a bound initiate");
        DevotionState.Contract contract = data(player).getDevotion().contract();
        helper.assertTrue(contract != null && contract.data.getDouble("RewardMultiplier") == 1.5,
                "the ritual did not set a contract with its bonus");
        float before = data(player).getFavor();
        player.moveTo(contract.data.getInt("TX") + 0.5, player.getY(), contract.data.getInt("TZ") + 0.5);
        DevotionService.tick(player);
        float gained = data(player).getFavor() - before;
        helper.assertTrue(Math.abs(gained - 3.75f) < 0.01f, "the route should pay 2.5 x 1.5 favor, paid " + gained);
        player.discard();
        helper.succeed();
    }

    /** Ending a Wild Pact early removes exactly what it applied and leaves other effects alone. */
    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "monument_wild_pact")
    public static void endingAWildPactRemovesOnlyItsEffects(GameTestHelper helper) {
        ServerPlayer player = worshipper(helper, "umbriel", 40f);
        MonumentBlockEntity monument = monument(helper, "umbriel");
        data(player).getRituals().select("runic_gods:umbriel", "wild_pact");
        player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 6000, 0));
        helper.assertTrue(MonumentAbilityExecutor.tryExecute(player, monument), "the Wild Pact refused a Devout worshipper");
        helper.assertTrue(data(player).getRituals().pact() != null && data(player).getRituals().pact().effects().size() == 3,
                "the pact did not record its three effects");
        java.util.List<String> applied = data(player).getRituals().pact().effects();
        helper.assertTrue(RitualRecall.tryUse(player), "sneak-using the relic did not end the pact");
        helper.assertTrue(data(player).getRituals().pact() == null, "the pact survived its early end");
        helper.assertTrue(player.hasEffect(MobEffects.FIRE_RESISTANCE), "ending the pact removed an unrelated effect");
        for (String entry : applied) {
            String[] parts = entry.split("@");
            var effectOpt = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getHolder(
                    net.minecraft.resources.ResourceLocation.parse(parts[0]));
            MobEffectInstance left = effectOpt.map(player::getEffect).orElse(null);
            helper.assertTrue(left == null || left.getAmplifier() != Integer.parseInt(parts[1]),
                    "ending the pact left " + entry + " behind");
        }
        player.discard();
        helper.succeed();
    }
}
