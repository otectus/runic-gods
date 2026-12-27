package com.otectus.runic_gods.gametest;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.effect.DeathRetention;
import com.otectus.runic_gods.effect.EffectProfileCache;
import com.otectus.runic_gods.worship.FaithPolicy;
import com.otectus.runic_gods.worship.WorshipCause;
import com.otectus.runic_gods.worship.WorshipRequest;
import com.otectus.runic_gods.worship.WorshipService;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/**
 * Mortyss's death retention across one death's whole lifecycle: a retained
 * stack is in exactly one place (the drops or the pending record, never
 * both), the record survives a save, is delivered once on the respawn of a
 * real death and never on an End return, steps aside for keepInventory, and
 * two undelivered deaths merge rather than lose the first.
 */
@GameTestHolder(RunicGodsMod.MODID)
@PrefixGameTestTemplate(false)
public class DeathRetentionTests {

    private static final BlockPos AT = new BlockPos(12, 2, 12);
    private static final int STACKS = 40;

    private static ServerPlayer exaltedOfMortyss(GameTestHelper helper) {
        ServerPlayer player = GameTestSupport.mockServerPlayer(helper, AT);
        WorshipService.submit(WorshipRequest.bind(player, WorshipCause.ADMIN_COMMAND, "runic_gods:mortyss"));
        WorshipService.submit(WorshipRequest.setFavor(player, WorshipCause.ADMIN_COMMAND, 80f));
        EffectProfileCache.recompute(player);
        return player;
    }

    private static List<ItemEntity> drops(GameTestHelper helper, ServerPlayer player) {
        List<ItemEntity> drops = new ArrayList<>();
        for (int i = 0; i < STACKS; i++) {
            ItemStack stack = new ItemStack(Items.IRON_INGOT, 1 + i % 5);
            stack.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                    net.minecraft.network.chat.Component.literal("ingot " + i));
            drops.add(new ItemEntity(helper.getLevel(), player.getX(), player.getY(), player.getZ(), stack));
        }
        return drops;
    }

    private static int die(ServerPlayer player, List<ItemEntity> drops) {
        LivingDropsEvent event = new LivingDropsEvent(player, player.damageSources().generic(), drops, true);
        NeoForge.EVENT_BUS.post(event);
        return event.getDrops().size();
    }

    /** What a death clone carries: the persisted subtag, as {@code ServerPlayer.restoreFrom} copies it. */
    private static ServerPlayer respawned(GameTestHelper helper, ServerPlayer dead) {
        ServerPlayer fresh = GameTestSupport.mockServerPlayer(helper, AT);
        fresh.getPersistentData().put(Player.PERSISTED_NBT_TAG,
                dead.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).copy());
        return fresh;
    }

    private static int inventoryIngots(ServerPlayer player) {
        int stacks = 0;
        for (ItemStack stack : player.getInventory().items) {
            if (stack.is(Items.IRON_INGOT)) stacks++;
        }
        return stacks;
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "death_retention")
    public static void aRetainedStackIsInExactlyOnePlaceAndArrivesOnce(GameTestHelper helper) {
        FaithPolicy.pin(FaithPolicy.adventurer(1.0, true));
        try {
            ServerPlayer player = exaltedOfMortyss(helper);
            int dropped = die(player, drops(helper, player));
            int pending = DeathRetention.pendingItems(player);
            helper.assertTrue(dropped + pending == STACKS, "a stack was lost or duplicated: " + dropped + " dropped, "
                    + pending + " retained of " + STACKS);
            helper.assertTrue(pending > 0, "an Exalted worshipper of Mortyss retained nothing from " + STACKS + " stacks");

            // A disconnect before the respawn, or a restart: the record is part of the saved player.
            CompoundTag saved = player.saveWithoutId(new CompoundTag());
            ServerPlayer reloaded = GameTestSupport.mockServerPlayer(helper, AT);
            reloaded.load(saved);
            helper.assertTrue(DeathRetention.pendingItems(reloaded) == pending, "the pending record did not survive a save");

            ServerPlayer back = respawned(helper, reloaded);
            NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerRespawnEvent(back, false));
            helper.assertTrue(inventoryIngots(back) == pending, "the respawn delivered " + inventoryIngots(back)
                    + " of " + pending + " retained stacks");
            helper.assertTrue(back.getInventory().items.stream().anyMatch(stack -> stack.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME)),
                    "the retained stacks lost their NBT");
            NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerRespawnEvent(back, false));
            helper.assertTrue(inventoryIngots(back) == pending, "the retained stacks were delivered twice");
            helper.assertTrue(DeathRetention.pendingItems(back) == 0, "a delivered record lingered for the next death");
            helper.succeed();
        } finally {
            FaithPolicy.unpin();
        }
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "death_retention_end")
    public static void anEndReturnDeliversNothingAndASecondDeathKeepsTheFirst(GameTestHelper helper) {
        FaithPolicy.pin(FaithPolicy.adventurer(1.0, true));
        try {
            ServerPlayer player = exaltedOfMortyss(helper);
            die(player, drops(helper, player));
            int first = DeathRetention.pendingItems(player);

            NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerRespawnEvent(player, true));
            helper.assertTrue(DeathRetention.pendingItems(player) == first && inventoryIngots(player) == 0,
                    "an End return delivered or dropped a death's retention");

            // A later tick's death, with the first still undelivered.
            player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG)
                    .getCompound("runic_gods:death_retention").putLong("Tick", -1L);
            die(player, drops(helper, player));
            helper.assertTrue(DeathRetention.pendingItems(player) >= first,
                    "the second death dropped the first one's retained stacks");
            helper.succeed();
        } finally {
            FaithPolicy.unpin();
        }
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "death_retention_keep")
    public static void keepInventoryLeavesRetentionOutOfIt(GameTestHelper helper) {
        GameRules.BooleanValue rule = helper.getLevel().getGameRules().getRule(GameRules.RULE_KEEPINVENTORY);
        boolean before = rule.get();
        FaithPolicy.pin(FaithPolicy.adventurer(1.0, true));
        try {
            rule.set(true, helper.getLevel().getServer());
            ServerPlayer player = exaltedOfMortyss(helper);
            int dropped = die(player, drops(helper, player));
            helper.assertTrue(dropped == STACKS && DeathRetention.pendingItems(player) == 0,
                    "retention acted although keepInventory keeps everything");
            helper.succeed();
        } finally {
            rule.set(before, helper.getLevel().getServer());
            FaithPolicy.unpin();
        }
    }
}
