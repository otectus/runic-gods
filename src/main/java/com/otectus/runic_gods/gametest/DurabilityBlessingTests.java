package com.otectus.runic_gods.gametest;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.capability.BlessingState;
import com.otectus.runic_gods.capability.DivineTier;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.ScarData;
import com.otectus.runic_gods.effect.DurabilityDamage;
import com.otectus.runic_gods.effect.EffectProfileCache;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(RunicGodsMod.MODID)
@PrefixGameTestTemplate(false)
public class DurabilityBlessingTests {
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
        var tool = new ItemStack(Items.DIAMOND_PICKAXE);
        tool.hurtAndBreak(20, player, ignored -> {});
        helper.assertTrue(tool.getDamageValue() == 10, "Vanilla hurtAndBreak did not apply Aurex's .5 multiplier");
        tool.hurt(20, player.getRandom(), player);
        helper.assertTrue(tool.getDamageValue() == 20, "Direct vanilla hurt skipped protection or double-scaled it");
        EffectProfileCache.invalidate(player);
        tool.hurtAndBreak(20, player, ignored -> {});
        helper.assertTrue(tool.getDamageValue() == 40, "Unblessed item damage changed");
        player.discard(); helper.succeed();
    }

    @GameTest(template = "gametest_arena", batch = "durability_blessings")
    public static void onePointUsesAndPlayerCloneKeepFractionalDamage(GameTestHelper helper) {
        var player = aurex(helper, DivineTier.INITIATE);
        var tool = new ItemStack(Items.IRON_PICKAXE);
        tool.hurtAndBreak(1, player, ignored -> {});
        var clone = aurex(helper, DivineTier.INITIATE);
        DurabilityDamage.onClone(new PlayerEvent.Clone(clone, player, true));
        for (int i = 1; i < 10; i++) tool.hurtAndBreak(1, clone, ignored -> {});
        helper.assertTrue(tool.getDamageValue() == 9, "Small uses or cloning lost fractional durability accounting");
        EffectProfileCache.invalidate(player); EffectProfileCache.invalidate(clone);
        player.discard(); clone.discard(); helper.succeed();
    }

    @GameTest(template = "gametest_arena", batch = "durability_blessings")
    public static void immunityBreakCallbacksAndScarDamageRemainCorrect(GameTestHelper helper) {
        var player = aurex(helper, DivineTier.ASCENDANT);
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
        player.discard(); helper.succeed();
    }
}
