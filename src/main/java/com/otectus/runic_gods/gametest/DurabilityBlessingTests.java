package com.otectus.runic_gods.gametest;

import com.mojang.authlib.GameProfile;
import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.capability.BlessingState;
import com.otectus.runic_gods.capability.DivineTier;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.ScarData;
import com.otectus.runic_gods.effect.DurabilityDamage;
import com.otectus.runic_gods.effect.EffectProfileCache;
import com.otectus.runic_gods.util.PersistentData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Unbreakable;
import net.minecraft.world.item.enchantment.Enchantments;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(RunicGodsMod.MODID)
@PrefixGameTestTemplate(false)
public class DurabilityBlessingTests {
    private static final String CARRY_KEY = "runic_gods_durability_remainder";

    private static ServerPlayer aurex(GameTestHelper helper, DivineTier tier) {
        var player = GameTestSupport.mockServerPlayer(helper, new BlockPos(3, 2, 3));
        var data = PlayerDivinityCapability.getOrCreate(player);
        var saved = data.save();
        saved.putString("ChosenGodId", "aurex");
        saved.putString("CurrentTier", tier.name());
        saved.putString("BlessingState", BlessingState.ACTIVE.name());
        data.load(saved);
        EffectProfileCache.recompute(player);
        return player;
    }

    @GameTest(template = "gametest_arena", batch = "durability_blessings")
    public static void actualVanillaItemDamageHonorsBlessings(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var player = aurex(helper, DivineTier.ASCENDANT);
        try {
            var tool = new ItemStack(Items.DIAMOND_PICKAXE);
            tool.hurtAndBreak(20, level, player, ignored -> {});
            helper.assertTrue(tool.getDamageValue() == 10, "Vanilla hurtAndBreak did not apply Aurex's .5 multiplier");
            tool.hurtAndBreak(20, level, player, ignored -> {});
            helper.assertTrue(tool.getDamageValue() == 20, "Repeated hurtAndBreak skipped protection or double-scaled it");
            // Unbreaking III still runs after Aurex scaling (50 scaled wear -> < 50 final wear).
            var unbreakingTool = new ItemStack(Items.DIAMOND_PICKAXE);
            unbreakingTool.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
                    .getOrThrow(Enchantments.UNBREAKING), 3);
            for (int i = 0; i < 100; i++) {
                unbreakingTool.hurtAndBreak(1, level, player, ignored -> {});
            }
            helper.assertTrue(unbreakingTool.getDamageValue() > 0 && unbreakingTool.getDamageValue() < 50,
                    "Unbreaking III did not stack after Aurex scaling (damage=" + unbreakingTool.getDamageValue() + ")");
            EffectProfileCache.invalidate(player);
            tool.hurtAndBreak(20, level, player, ignored -> {});
            helper.assertTrue(tool.getDamageValue() == 40, "Unblessed item damage changed");
            helper.succeed();
        } finally {
            EffectProfileCache.invalidate(player);
            player.discard();
        }
    }

    @GameTest(template = "gametest_arena", batch = "durability_blessings")
    public static void onePointUsesAndPlayerCloneKeepFractionalDamage(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var player = aurex(helper, DivineTier.INITIATE);
        var clone = aurex(helper, DivineTier.INITIATE);
        try {
            var tool = new ItemStack(Items.IRON_PICKAXE);
            tool.hurtAndBreak(1, level, player, ignored -> {});
            DurabilityDamage.onClone(new PlayerEvent.Clone(clone, player, true));
            for (int i = 1; i < 10; i++) tool.hurtAndBreak(1, level, clone, ignored -> {});
            helper.assertTrue(tool.getDamageValue() == 9, "Small uses or cloning lost fractional durability accounting");
            helper.succeed();
        } finally {
            EffectProfileCache.invalidate(player);
            EffectProfileCache.invalidate(clone);
            player.discard();
            clone.discard();
        }
    }

    @GameTest(template = "gametest_arena", batch = "durability_blessings")
    public static void immunityBreakCallbacksAndScarDamageRemainCorrect(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var player = aurex(helper, DivineTier.ASCENDANT);
        try {
            var unbreakable = new ItemStack(Items.WOODEN_PICKAXE);
            unbreakable.set(DataComponents.UNBREAKABLE, new Unbreakable(true));
            unbreakable.hurtAndBreak(1000, level, player, ignored -> {});
            helper.assertTrue(unbreakable.getDamageValue() == 0 && !unbreakable.isEmpty(), "Unbreakable items lost immunity");
            var creative = new ItemStack(Items.WOODEN_PICKAXE);
            player.getAbilities().instabuild = true;
            creative.hurtAndBreak(1000, level, player, ignored -> {});
            helper.assertTrue(creative.getDamageValue() == 0 && !creative.isEmpty(), "Creative durability changed");
            player.getAbilities().instabuild = false;
            var fragile = new ItemStack(Items.WOODEN_PICKAXE);
            int[] broken = {0};
            fragile.hurtAndBreak(200, level, player, ignored -> broken[0]++);
            helper.assertTrue(fragile.isEmpty() && broken[0] == 1, "Blessing suppressed or duplicated the vanilla break callback");
            EffectProfileCache.invalidate(player);
            var data = PlayerDivinityCapability.getOrCreate(player);
            data.getScarData().addScar(new ScarData.ScarRecord("aurex", 0, 0, 0, 0, 0, .5f));
            var scarred = new ItemStack(Items.IRON_PICKAXE);
            scarred.hurtAndBreak(10, level, player, ignored -> {});
            helper.assertTrue(scarred.getDamageValue() == 15, "Apostasy durability penalty was never applied");
            helper.succeed();
        } finally {
            EffectProfileCache.invalidate(player);
            player.discard();
        }
    }

    @GameTest(template = "gametest_arena", batch = "durability_blessings")
    public static void negativeHurtRepairsDamagedAndBrokenThresholdStacks(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var unbound = GameTestSupport.mockServerPlayer(helper, new BlockPos(3, 2, 3));
        var blessed = aurex(helper, DivineTier.ASCENDANT);
        try {
            for (ServerPlayer actor : new ServerPlayer[]{null, unbound, blessed}) {
                var damaged = new ItemStack(Items.IRON_PICKAXE);
                damaged.setDamageValue(50);
                boolean[] broke = {false};
                damaged.hurtAndBreak(-50, level, actor, i -> broke[0] = true);
                helper.assertTrue(!broke[0] && damaged.getDamageValue() == 0 && damaged.getCount() == 1,
                        "Negative hurt failed to repair damaged item for actor=" + actor);
            }

            var fullRepair = new ItemStack(Items.IRON_PICKAXE);
            fullRepair.setDamageValue(fullRepair.getMaxDamage());
            boolean[] fullBroke = {false};
            fullRepair.hurtAndBreak(-fullRepair.getMaxDamage(), level, (ServerPlayer) null, i -> fullBroke[0] = true);
            helper.assertTrue(!fullBroke[0] && fullRepair.getDamageValue() == 0 && fullRepair.getCount() == 1,
                    "Full negative hurt on max-damage item returned broken or failed to repair");

            var partialRepair = new ItemStack(Items.IRON_PICKAXE);
            partialRepair.setDamageValue(partialRepair.getMaxDamage());
            boolean[] partialBroke = {false};
            partialRepair.hurtAndBreak(-100, level, blessed, i -> partialBroke[0] = true);
            helper.assertTrue(!partialBroke[0] && partialRepair.getDamageValue() == partialRepair.getMaxDamage() - 100
                            && partialRepair.getCount() == 1,
                    "Partial negative hurt on max-damage item returned broken or failed to repair");

            var overRepair = new ItemStack(Items.IRON_PICKAXE);
            overRepair.setDamageValue(overRepair.getMaxDamage());
            boolean[] overBroke = {false};
            overRepair.hurtAndBreak(-1000, level, (ServerPlayer) null, i -> overBroke[0] = true);
            helper.assertTrue(!overBroke[0] && overRepair.getDamageValue() == 0 && overRepair.getCount() == 1,
                    "Over-repair negative hurt did not clamp cleanly to 0");

            helper.succeed();
        } finally {
            EffectProfileCache.invalidate(unbound);
            EffectProfileCache.invalidate(blessed);
            unbound.discard();
            blessed.discard();
        }
    }

    @GameTest(template = "gametest_arena", batch = "durability_blessings")
    public static void zeroScaledPositiveWearExitsEarlyWithoutBreakingThresholdStack(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var player = aurex(helper, DivineTier.ASCENDANT);
        try {
            var atThreshold = new ItemStack(Items.IRON_PICKAXE);
            atThreshold.setDamageValue(atThreshold.getMaxDamage());
            boolean[] broke = {false};
            atThreshold.hurtAndBreak(1, level, player, i -> broke[0] = true);
            helper.assertTrue(!broke[0], "Zero-scaled positive hurt broke a max-damage stack");
            helper.assertTrue(atThreshold.getDamageValue() == atThreshold.getMaxDamage(),
                    "Zero-scaled positive hurt mutated damage value");

            var pristinePlayer = aurex(helper, DivineTier.ASCENDANT);
            try {
                var pristine = new ItemStack(Items.IRON_PICKAXE);
                helper.assertTrue(pristine.getComponentsPatch().isEmpty(),
                        "Test setup expected an unpatched pristine stack");

                boolean[] firstBroke = {false};
                pristine.hurtAndBreak(1, level, pristinePlayer, i -> firstBroke[0] = true);
                helper.assertTrue(!firstBroke[0] && pristine.getDamageValue() == 0
                                && pristine.getComponentsPatch().isEmpty(),
                        "Zero-scaled positive wear spuriously invoked setDamageValue");

                boolean[] secondBroke = {false};
                pristine.hurtAndBreak(1, level, pristinePlayer, i -> secondBroke[0] = true);
                helper.assertTrue(!secondBroke[0] && pristine.getDamageValue() == 1
                                && !pristine.getComponentsPatch().isEmpty(),
                        "Second hit after fractional carry did not apply 1 damage");
            } finally {
                EffectProfileCache.invalidate(pristinePlayer);
                pristinePlayer.discard();
            }

            helper.succeed();
        } finally {
            EffectProfileCache.invalidate(player);
            player.discard();
        }
    }

    @GameTest(template = "gametest_arena", batch = "durability_blessings")
    public static void fakePlayerOverflowCarryCleanupAndInvalidatedCapsRemainSafe(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var blessed = aurex(helper, DivineTier.ASCENDANT);
        var initiate = aurex(helper, DivineTier.INITIATE);
        try {
            FakePlayer fake = new FakePlayer(level, new GameProfile(blessed.getUUID(), "FakeAurex"));
            var fakeTool = new ItemStack(Items.DIAMOND_PICKAXE);
            fakeTool.hurtAndBreak(20, level, fake, ignored -> {});
            helper.assertTrue(fakeTool.getDamageValue() == 20,
                    "FakePlayer inherited divine durability scaling (damage=" + fakeTool.getDamageValue() + ")");
            CompoundTag fakeData = PersistentData.peek(fake);
            helper.assertTrue(fakeData == null || !fakeData.contains(CARRY_KEY),
                    "FakePlayer wrote durability carry into persistent data");

            var carryTool = new ItemStack(Items.IRON_PICKAXE);
            carryTool.hurtAndBreak(1, level, initiate, ignored -> {});
            EffectProfileCache.invalidate(initiate);
            carryTool.hurtAndBreak(1, level, initiate, ignored -> {});
            CompoundTag initiateData = PersistentData.peek(initiate);
            helper.assertTrue(initiateData == null || !initiateData.contains(CARRY_KEY),
                    "Neutral factor did not clear stale durability remainder");
            PlayerDivinityCapability.getOrCreate(initiate).getScarData()
                    .addScar(new ScarData.ScarRecord("aurex", 0, 0, 0, 0, 0, .15f));
            var postNeutralTool = new ItemStack(Items.IRON_PICKAXE);
            postNeutralTool.hurtAndBreak(1, level, initiate, ignored -> {});
            helper.assertTrue(postNeutralTool.getDamageValue() == 1,
                    "Stale carry leaked into later scar damage (damage=" + postNeutralTool.getDamageValue() + ")");

            EffectProfileCache.invalidate(blessed);
            PlayerDivinityCapability.getOrCreate(blessed).getScarData()
                    .addScar(new ScarData.ScarRecord("aurex", 0, 0, 0, 0, 0, .5f));
            var hugeTool = new ItemStack(Items.IRON_PICKAXE);
            hugeTool.setDamageValue(10);
            boolean[] hugeBroke = {false};
            hugeTool.hurtAndBreak(1_500_000_000, level, blessed, i -> hugeBroke[0] = true);
            helper.assertTrue(hugeBroke[0] && hugeTool.isEmpty(),
                    "Scar saturation wrapped damage negative instead of breaking");

            helper.succeed();
        } finally {
            EffectProfileCache.invalidate(blessed);
            EffectProfileCache.invalidate(initiate);
            blessed.discard();
            initiate.discard();
        }
    }
}
