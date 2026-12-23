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
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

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
        var player = aurex(helper, DivineTier.ASCENDANT);
        try {
            var tool = new ItemStack(Items.DIAMOND_PICKAXE);
            tool.hurtAndBreak(20, player, ignored -> {});
            helper.assertTrue(tool.getDamageValue() == 10, "Vanilla hurtAndBreak did not apply Aurex's .5 multiplier");
            tool.hurt(20, player.getRandom(), player);
            helper.assertTrue(tool.getDamageValue() == 20, "Direct vanilla hurt skipped protection or double-scaled it");
            // Seeded Unbreaking III still runs after Aurex scaling (50 scaled wear -> < 50 final wear).
            var unbreakingTool = new ItemStack(Items.DIAMOND_PICKAXE);
            unbreakingTool.enchant(Enchantments.UNBREAKING, 3);
            RandomSource seeded = RandomSource.create(42L);
            for (int i = 0; i < 100; i++) {
                unbreakingTool.hurt(1, seeded, player);
            }
            helper.assertTrue(unbreakingTool.getDamageValue() > 0 && unbreakingTool.getDamageValue() < 50,
                    "Unbreaking III did not stack after Aurex scaling (damage=" + unbreakingTool.getDamageValue() + ")");
            EffectProfileCache.invalidate(player);
            tool.hurtAndBreak(20, player, ignored -> {});
            helper.assertTrue(tool.getDamageValue() == 40, "Unblessed item damage changed");
            helper.succeed();
        } finally {
            EffectProfileCache.invalidate(player);
            player.discard();
        }
    }

    @GameTest(template = "gametest_arena", batch = "durability_blessings")
    public static void onePointUsesAndPlayerCloneKeepFractionalDamage(GameTestHelper helper) {
        var player = aurex(helper, DivineTier.INITIATE);
        var clone = aurex(helper, DivineTier.INITIATE);
        try {
            var tool = new ItemStack(Items.IRON_PICKAXE);
            tool.hurtAndBreak(1, player, ignored -> {});
            DurabilityDamage.onClone(new PlayerEvent.Clone(clone, player, true));
            for (int i = 1; i < 10; i++) tool.hurtAndBreak(1, clone, ignored -> {});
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
        var player = aurex(helper, DivineTier.ASCENDANT);
        try {
            var unbreakable = new ItemStack(Items.WOODEN_PICKAXE);
            unbreakable.getOrCreateTag().putBoolean("Unbreakable", true);
            unbreakable.hurtAndBreak(1000, player, ignored -> {});
            helper.assertTrue(unbreakable.getDamageValue() == 0 && !unbreakable.isEmpty(), "Unbreakable items lost immunity");
            var creative = new ItemStack(Items.WOODEN_PICKAXE);
            player.getAbilities().instabuild = true;
            creative.hurtAndBreak(1000, player, ignored -> {});
            helper.assertTrue(creative.getDamageValue() == 0 && !creative.isEmpty(), "Creative durability changed");
            player.getAbilities().instabuild = false;
            var fragile = new ItemStack(Items.WOODEN_PICKAXE);
            int[] broken = {0};
            fragile.hurtAndBreak(200, player, ignored -> broken[0]++);
            helper.assertTrue(fragile.isEmpty() && broken[0] == 1, "Blessing suppressed or duplicated the vanilla break callback");
            EffectProfileCache.invalidate(player);
            var data = PlayerDivinityCapability.getOrCreate(player);
            data.getScarData().addScar(new ScarData.ScarRecord("aurex", 0, 0, 0, 0, 0, .5f));
            var scarred = new ItemStack(Items.IRON_PICKAXE);
            scarred.hurtAndBreak(10, player, ignored -> {});
            helper.assertTrue(scarred.getDamageValue() == 15, "Apostasy durability penalty was never applied");
            helper.succeed();
        } finally {
            EffectProfileCache.invalidate(player);
            player.discard();
        }
    }

    @GameTest(template = "gametest_arena", batch = "durability_blessings")
    public static void negativeHurtRepairsDamagedAndBrokenThresholdStacks(GameTestHelper helper) {
        var unbound = GameTestSupport.mockServerPlayer(helper, new BlockPos(3, 2, 3));
        var blessed = aurex(helper, DivineTier.ASCENDANT);
        try {
            RandomSource random = helper.getLevel().getRandom();

            // Standard damaged item repair with null, unbound, and Aurex-blessed players.
            for (ServerPlayer actor : new ServerPlayer[]{null, unbound, blessed}) {
                var damaged = new ItemStack(Items.IRON_PICKAXE);
                damaged.setDamageValue(50);
                boolean broke = damaged.hurt(-50, random, actor);
                helper.assertTrue(!broke && damaged.getDamageValue() == 0 && damaged.getCount() == 1,
                        "Negative hurt failed to repair damaged item for actor=" + actor);
            }

            // Broken-threshold stack (damage == maxDamage, matching Afterwear broken state):
            // full repair, partial repair, and over-repair must all return false and preserve stack count.
            var fullRepair = new ItemStack(Items.IRON_PICKAXE);
            fullRepair.setDamageValue(fullRepair.getMaxDamage());
            boolean fullBroke = fullRepair.hurt(-fullRepair.getMaxDamage(), random, null);
            helper.assertTrue(!fullBroke && fullRepair.getDamageValue() == 0 && fullRepair.getCount() == 1,
                    "Full negative hurt on max-damage item returned broken or failed to repair");

            var partialRepair = new ItemStack(Items.IRON_PICKAXE);
            partialRepair.setDamageValue(partialRepair.getMaxDamage());
            boolean partialBroke = partialRepair.hurt(-100, random, blessed);
            helper.assertTrue(!partialBroke && partialRepair.getDamageValue() == partialRepair.getMaxDamage() - 100
                            && partialRepair.getCount() == 1,
                    "Partial negative hurt on max-damage item returned broken or failed to repair");

            var overRepair = new ItemStack(Items.IRON_PICKAXE);
            overRepair.setDamageValue(overRepair.getMaxDamage());
            boolean overBroke = overRepair.hurt(-1000, random, null);
            helper.assertTrue(!overBroke && overRepair.getDamageValue() == 0 && overRepair.getCount() == 1,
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
        var player = aurex(helper, DivineTier.ASCENDANT);
        try {
            RandomSource random = helper.getLevel().getRandom();

            // RG-DUR-002: 1 point of wear scaled to 0 by Aurex (0.5x, carry 0 -> 0.5) must take
            // vanilla's early `if (pAmount <= 0) return false;` exit, even at damage >= maxDamage.
            var atThreshold = new ItemStack(Items.IRON_PICKAXE);
            atThreshold.setDamageValue(atThreshold.getMaxDamage());
            boolean broke = atThreshold.hurt(1, random, player);
            helper.assertTrue(!broke, "Zero-scaled positive hurt returned broken on a max-damage stack");
            helper.assertTrue(atThreshold.getDamageValue() == atThreshold.getMaxDamage(),
                    "Zero-scaled positive hurt mutated damage value");

            // Fresh player to verify setDamageValue is not invoked when positive wear scales to 0
            // (a stack without the "Damage" tag key stays without it on hit 1, then writes Damage=1 on hit 2).
            var pristinePlayer = aurex(helper, DivineTier.ASCENDANT);
            try {
                var pristine = new ItemStack(Items.IRON_PICKAXE);
                pristine.getOrCreateTag().remove("Damage");
                helper.assertTrue(!pristine.getOrCreateTag().contains("Damage"),
                        "Test setup failed to clear Damage NBT key");

                boolean firstBroke = pristine.hurt(1, random, pristinePlayer);
                helper.assertTrue(!firstBroke && pristine.getDamageValue() == 0
                                && !pristine.getOrCreateTag().contains("Damage"),
                        "Zero-scaled positive wear spuriously invoked setDamageValue");

                boolean secondBroke = pristine.hurt(1, random, pristinePlayer);
                helper.assertTrue(!secondBroke && pristine.getDamageValue() == 1
                                && pristine.getOrCreateTag().contains("Damage"),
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
        var blessed = aurex(helper, DivineTier.ASCENDANT);
        var initiate = aurex(helper, DivineTier.INITIATE);
        try {
            RandomSource random = helper.getLevel().getRandom();

            // RG-DUR-004: FakePlayer sharing an Aurex player's UUID must take unscaled wear.
            FakePlayer fake = new FakePlayer(helper.getLevel(), new GameProfile(blessed.getUUID(), "FakeAurex"));
            var fakeTool = new ItemStack(Items.DIAMOND_PICKAXE);
            fakeTool.hurtAndBreak(20, fake, ignored -> {});
            helper.assertTrue(fakeTool.getDamageValue() == 20,
                    "FakePlayer inherited divine durability scaling (damage=" + fakeTool.getDamageValue() + ")");
            CompoundTag fakeData = PersistentData.peek(fake);
            helper.assertTrue(fakeData == null || !fakeData.contains(CARRY_KEY),
                    "FakePlayer wrote durability carry into persistent data");

            // RG-DUR-007: Stale carry is cleared once net factor returns to 1.0.
            var carryTool = new ItemStack(Items.IRON_PICKAXE);
            carryTool.hurtAndBreak(1, initiate, ignored -> {}); // 0.9x -> damage 0, carry 0.9
            EffectProfileCache.invalidate(initiate);
            carryTool.hurtAndBreak(1, initiate, ignored -> {}); // factor 1.0 -> damage 1, carry cleared
            CompoundTag initiateData = PersistentData.peek(initiate);
            helper.assertTrue(initiateData == null || !initiateData.contains(CARRY_KEY),
                    "Neutral factor did not clear stale durability remainder");
            PlayerDivinityCapability.getOrCreate(initiate).getScarData()
                    .addScar(new ScarData.ScarRecord("aurex", 0, 0, 0, 0, 0, .15f));
            var postNeutralTool = new ItemStack(Items.IRON_PICKAXE);
            postNeutralTool.hurtAndBreak(1, initiate, ignored -> {});
            helper.assertTrue(postNeutralTool.getDamageValue() == 1,
                    "Stale carry leaked into later scar damage (damage=" + postNeutralTool.getDamageValue() + ")");

            // RG-DUR-005: Scar scaling saturating huge damage on a damaged stack must break, not wrap negative.
            EffectProfileCache.invalidate(blessed);
            PlayerDivinityCapability.getOrCreate(blessed).getScarData()
                    .addScar(new ScarData.ScarRecord("aurex", 0, 0, 0, 0, 0, .5f));
            var hugeTool = new ItemStack(Items.IRON_PICKAXE);
            hugeTool.setDamageValue(10);
            boolean hugeBroke = hugeTool.hurt(1_500_000_000, random, blessed);
            helper.assertTrue(hugeBroke && hugeTool.getDamageValue() == Integer.MAX_VALUE,
                    "Scar saturation wrapped damage negative instead of breaking (broke=" + hugeBroke
                            + ", damage=" + hugeTool.getDamageValue() + ")");

            // RG-DUR-006: Invalidated capabilities fall back cleanly to 1.0x without throwing.
            blessed.invalidateCaps();
            var invalidatedTool = new ItemStack(Items.IRON_PICKAXE);
            invalidatedTool.hurt(5, random, blessed);
            helper.assertTrue(invalidatedTool.getDamageValue() == 5,
                    "Invalidated capabilities did not fall back to neutral wear");

            helper.succeed();
        } finally {
            EffectProfileCache.invalidate(blessed);
            EffectProfileCache.invalidate(initiate);
            blessed.discard();
            initiate.discard();
        }
    }
}
