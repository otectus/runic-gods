package com.otectus.runic_gods.gametest;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.item.DeitySigilItem;
import com.otectus.runic_gods.registry.ModItems;
import com.otectus.runic_gods.worldstate.BossProgress;
import com.otectus.runic_gods.worldstate.GodWorldState;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Proves each god resolves its own authoritative loot table, and that the
 * first-kill sigil and the pity-backed signature weapon land where they should.
 */
@GameTestHolder(RunicGodsMod.MODID)
@PrefixGameTestTemplate(false)
public class BossLootTests {

    private static final String[] GODS = {
            "aurex", "chronyx", "khelr", "meridian",
            "mortyss", "nyxara", "umbriel", "viren"
    };
    private static final ResourceLocation AUREX = new ResourceLocation(RunicGodsMod.MODID, "aurex");
    private static final BlockPos SPAWN = new BlockPos(12, 2, 12);

    private static GodWorldState freshState(GameTestHelper helper) {
        GodWorldState state = GodWorldState.get(helper.getLevel().getServer());
        state.clearAllForTests();
        return state;
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
            timeoutTicks = 400, batch = "boss_loot_dispatch")
    public static void lootTableDispatch(GameTestHelper helper) {
        freshState(helper);
        var lootData = helper.getLevel().getServer().getLootData();

        for (String god : GODS) {
            GodBossEntity boss = GameTestSupport.spawnBoss(helper, RunicGodsMod.MODID + ":" + god, SPAWN);
            ResourceLocation expected = new ResourceLocation(RunicGodsMod.MODID, "entities/god_boss_" + god);
            helper.assertTrue(expected.equals(boss.getLootTable()),
                    god + " resolved loot table " + boss.getLootTable() + ", expected " + expected);
            helper.assertTrue(lootData.getLootTable(expected) != LootTable.EMPTY,
                    "loot table " + expected + " did not load");
            boss.discard();
        }

        ResourceLocation generic = new ResourceLocation(RunicGodsMod.MODID, "entities/god_boss");
        helper.assertTrue(lootData.getLootTable(generic) != LootTable.EMPTY,
                "generic fallback loot table did not load");
        helper.succeed();
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
            timeoutTicks = 400, batch = "boss_loot_first_kill")
    public static void firstKillDropsSigilAndWeapon(GameTestHelper helper) {
        GodWorldState state = freshState(helper);
        GodBossEntity boss = GameTestSupport.spawnBoss(helper, AUREX.toString(), SPAWN);
        Player player = mockPlayerNear(helper, boss);

        helper.runAfterDelay(2, () -> {
            BossProgress before = state.getProgress(player.getUUID(), AUREX);
            Set<UUID> known = snapshotItems(helper);
            killBoss(helper, boss, player);

            List<ItemEntity> fresh = newItems(helper, known);
            List<ItemStack> drops = stacks(fresh);
            helper.assertTrue(findSigil(drops, AUREX) != null,
                    "no aurex deity sigil dropped on the first kill" + context(state, player, before, fresh));
            helper.assertTrue(hasItem(drops, ModItems.WORLDSHAPER_HAMMER.get()),
                    "the signature weapon was not guaranteed on the first kill"
                            + context(state, player, before, fresh));
            helper.assertTrue(state.getProgress(player.getUUID(), AUREX).kills() == 1,
                    "kill was not recorded: " + state.getProgress(player.getUUID(), AUREX));
            discardDrops(fresh);
            helper.succeed();
        });
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
            timeoutTicks = 400, batch = "boss_loot_pity")
    public static void pityGuaranteesWeapon(GameTestHelper helper) {
        GodWorldState state = freshState(helper);
        GodBossEntity boss = GameTestSupport.spawnBoss(helper, AUREX.toString(), SPAWN);
        Player player = mockPlayerNear(helper, boss);
        int pity = boss.getGodDefinition().boss().signatureWeaponPity();
        state.setProgress(player.getUUID(), AUREX, new BossProgress(1, pity));

        helper.runAfterDelay(2, () -> {
            BossProgress before = state.getProgress(player.getUUID(), AUREX);
            Set<UUID> known = snapshotItems(helper);
            killBoss(helper, boss, player);

            List<ItemEntity> fresh = newItems(helper, known);
            List<ItemStack> drops = stacks(fresh);
            helper.assertTrue(hasItem(drops, ModItems.WORLDSHAPER_HAMMER.get()),
                    "pity did not force the signature weapon" + context(state, player, before, fresh));
            helper.assertTrue(findSigil(drops, AUREX) == null,
                    "a sigil dropped on a repeat kill" + context(state, player, before, fresh));
            BossProgress after = state.getProgress(player.getUUID(), AUREX);
            helper.assertTrue(after.missesSinceWeapon() == 0,
                    "pity was not reset after the drop: " + after);
            discardDrops(fresh);
            helper.succeed();
        });
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
            timeoutTicks = 400, batch = "boss_loot_repeat")
    public static void repeatKillIncrementsMissOrDrops(GameTestHelper helper) {
        GodWorldState state = freshState(helper);
        GodBossEntity boss = GameTestSupport.spawnBoss(helper, AUREX.toString(), SPAWN);
        Player player = mockPlayerNear(helper, boss);
        state.setProgress(player.getUUID(), AUREX, new BossProgress(1, 0));

        helper.runAfterDelay(2, () -> {
            BossProgress before = state.getProgress(player.getUUID(), AUREX);
            Set<UUID> known = snapshotItems(helper);
            killBoss(helper, boss, player);

            List<ItemEntity> fresh = newItems(helper, known);
            List<ItemStack> drops = stacks(fresh);
            boolean dropped = hasItem(drops, ModItems.WORLDSHAPER_HAMMER.get());
            BossProgress after = state.getProgress(player.getUUID(), AUREX);
            if (dropped) {
                helper.assertTrue(after.missesSinceWeapon() == 0,
                        "weapon dropped but pity was " + after.missesSinceWeapon()
                                + context(state, player, before, fresh));
            } else {
                helper.assertTrue(after.missesSinceWeapon() == 1,
                        "weapon missed but pity was " + after.missesSinceWeapon()
                                + context(state, player, before, fresh));
            }
            discardDrops(fresh);
            helper.succeed();
        });
    }

    // --- Helpers ---

    private static Player mockPlayerNear(GameTestHelper helper, GodBossEntity boss) {
        Player player = helper.makeMockPlayer();
        player.setPos(boss.getX() + 3.0, boss.getY(), boss.getZ());
        return player;
    }

    /** Kills the boss, and proves it went down before anything else is asserted. */
    private static void killBoss(GameTestHelper helper, GodBossEntity boss, Player player) {
        boss.setLastHurtByPlayer(player);
        boss.hurt(boss.damageSources().playerAttack(player), 1.0E6F);
        helper.assertTrue(boss.isDeadOrDying() || boss.isRemoved(),
                "boss survived the killing blow, health=" + boss.getHealth());
    }

    /**
     * Every item entity in the level before the kill. Drops are identified by a
     * UUID diff against this snapshot rather than by a box around the corpse, so
     * a flung drop can never fall outside the net.
     */
    private static Set<UUID> snapshotItems(GameTestHelper helper) {
        Set<UUID> known = new HashSet<>();
        for (Entity entity : helper.getLevel().getAllEntities()) {
            if (entity instanceof ItemEntity item) {
                known.add(item.getUUID());
            }
        }
        return known;
    }

    /**
     * Item entities that appeared since the snapshot. Read on the same tick as
     * the kill - vanilla adds the death loot to the level inside {@code hurt},
     * and waiting lets the next batch's structure placement discard our drops.
     */
    private static List<ItemEntity> newItems(GameTestHelper helper, Set<UUID> known) {
        List<ItemEntity> fresh = new ArrayList<>();
        for (Entity entity : helper.getLevel().getAllEntities()) {
            if (entity instanceof ItemEntity item && !known.contains(item.getUUID())) {
                fresh.add(item);
            }
        }
        return fresh;
    }

    private static List<ItemStack> stacks(List<ItemEntity> items) {
        return items.stream().map(ItemEntity::getItem).toList();
    }

    private static void discardDrops(List<ItemEntity> items) {
        items.forEach(ItemEntity::discard);
    }

    /** Everything a failing loot assertion needs to explain itself. */
    private static String context(GodWorldState state, Player player, BossProgress before, List<ItemEntity> fresh) {
        String ids = fresh.stream()
                .map(item -> String.valueOf(ForgeRegistries.ITEMS.getKey(item.getItem().getItem())))
                .collect(Collectors.joining(", "));
        return " [progress before=" + before
                + ", after=" + state.getProgress(player.getUUID(), AUREX)
                + ", killer=" + player.getUUID()
                + ", new drops=" + (ids.isEmpty() ? "<none>" : ids) + "]";
    }

    private static boolean hasItem(List<ItemStack> drops, net.minecraft.world.item.Item expected) {
        return drops.stream().anyMatch(stack -> stack.is(expected));
    }

    private static ItemStack findSigil(List<ItemStack> drops, ResourceLocation godId) {
        for (ItemStack stack : drops) {
            if (stack.is(ModItems.DEITY_SIGIL.get()) && godId.equals(DeitySigilItem.getGodId(stack))) {
                return stack;
            }
        }
        return null;
    }
}
