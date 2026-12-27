package com.otectus.runic_gods.gametest;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.registry.ModItems;
import com.otectus.runic_gods.worldstate.BossProgress;
import com.otectus.runic_gods.worldstate.GodWorldState;
import com.otectus.runic_gods.worldstate.RewardLedger;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.loot.LootTable;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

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
    private static final ResourceLocation AUREX = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "aurex");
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
        var registries = helper.getLevel().getServer().reloadableRegistries();

        for (String god : GODS) {
            GodBossEntity boss = GameTestSupport.spawnBoss(helper, RunicGodsMod.MODID + ":" + god, SPAWN);
            var expected = net.minecraft.resources.ResourceKey.create(
                    net.minecraft.core.registries.Registries.LOOT_TABLE,
                    ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "entities/god_boss_" + god));
            helper.assertTrue(expected.equals(boss.getLootTable()),
                    god + " resolved loot table " + boss.getLootTable() + ", expected " + expected);
            helper.assertTrue(registries.getLootTable(expected) != LootTable.EMPTY,
                    "loot table " + expected.location() + " did not load");
            boss.discard();
        }

        var generic = net.minecraft.resources.ResourceKey.create(
                net.minecraft.core.registries.Registries.LOOT_TABLE,
                ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "entities/god_boss"));
        helper.assertTrue(registries.getLootTable(generic) != LootTable.EMPTY,
                "generic fallback loot table did not load");
        helper.succeed();
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
            timeoutTicks = 400, batch = "boss_loot_first_kill")
    public static void firstKillGrantsSigilAndWeaponClaims(GameTestHelper helper) {
        GodWorldState state = freshState(helper);
        GodBossEntity boss = GameTestSupport.spawnBoss(helper, AUREX.toString(), SPAWN);
        Player player = mockPlayerNear(helper, boss);

        helper.runAfterDelay(2, () -> {
            present(helper, boss, player);
            Set<UUID> known = snapshotItems(helper);
            killBoss(helper, boss, player);

            List<RewardLedger.Entry> claims = state.rewards().pendingFor(player.getUUID());
            helper.assertTrue(claim(claims, RewardLedger.Kind.SIGIL) != null,
                    "no aurex sigil claim on the first victory: " + claims);
            RewardLedger.Entry weapon = claim(claims, RewardLedger.Kind.WEAPON);
            helper.assertTrue(weapon != null && weapon.stack().is(ModItems.WORLDSHAPER_HAMMER.get()),
                    "the signature weapon claim was not guaranteed on the first victory: " + claims);
            helper.assertTrue(state.getProgress(player.getUUID(), AUREX).kills() == 1,
                    "kill was not recorded: " + state.getProgress(player.getUUID(), AUREX));
            // Unique rewards are claims, never items dropped into the arena.
            helper.assertTrue(newItems(helper, known).stream().noneMatch(item -> item.getItem().is(ModItems.DEITY_SIGIL.get())
                            || item.getItem().is(ModItems.WORLDSHAPER_HAMMER.get())),
                    "a unique reward was dropped as an item");
            discardDrops(newItems(helper, known));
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
            present(helper, boss, player);
            Set<UUID> known = snapshotItems(helper);
            killBoss(helper, boss, player);

            List<RewardLedger.Entry> claims = state.rewards().pendingFor(player.getUUID());
            helper.assertTrue(claim(claims, RewardLedger.Kind.WEAPON) != null, "pity did not force the weapon: " + claims);
            helper.assertTrue(claim(claims, RewardLedger.Kind.SIGIL) == null, "a sigil was granted on a repeat victory");
            BossProgress after = state.getProgress(player.getUUID(), AUREX);
            helper.assertTrue(after.missesSinceWeapon() == 0, "pity was not reset after the drop: " + after);
            discardDrops(newItems(helper, known));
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
            present(helper, boss, player);
            Set<UUID> known = snapshotItems(helper);
            killBoss(helper, boss, player);

            boolean dropped = claim(state.rewards().pendingFor(player.getUUID()), RewardLedger.Kind.WEAPON) != null;
            BossProgress after = state.getProgress(player.getUUID(), AUREX);
            helper.assertTrue(after.missesSinceWeapon() == (dropped ? 0 : 1),
                    (dropped ? "weapon granted" : "weapon missed") + " but pity was " + after.missesSinceWeapon());
            discardDrops(newItems(helper, known));
            helper.succeed();
        });
    }

    /** Personal mode: each victor's roll and pity are their own; a bystander and a late arrival get nothing. */
    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
            timeoutTicks = 400, batch = "boss_loot_personal")
    public static void eachVictorKeepsTheirOwnPity(GameTestHelper helper) {
        GodWorldState state = freshState(helper);
        GodBossEntity boss = GameTestSupport.spawnBoss(helper, AUREX.toString(), SPAWN);
        Player veteran = mockPlayerNear(helper, boss);
        Player newcomer = mockPlayerNear(helper, boss);
        Player bystander = mockPlayerNear(helper, boss);
        Player healer = mockPlayerNear(helper, boss);
        int pity = boss.getGodDefinition().boss().signatureWeaponPity();
        state.setProgress(veteran.getUUID(), AUREX, new BossProgress(3, pity));

        helper.runAfterDelay(2, () -> {
            present(helper, boss, veteran);
            present(helper, boss, newcomer);
            present(helper, boss, bystander);
            present(helper, boss, healer);
            boss.hurt(boss.damageSources().playerAttack(newcomer), boss.getMaxHealth() * 0.05f);
            boss.participation().recordSupport(healer.getUUID(),
                    com.otectus.runic_gods.boss.ParticipationLedger.supportThreshold(boss.getMaxHealth()));
            Set<UUID> known = snapshotItems(helper);
            killBoss(helper, boss, veteran);

            helper.assertTrue(claim(state.rewards().pendingFor(veteran.getUUID()), RewardLedger.Kind.WEAPON) != null,
                    "the veteran's own pity did not grant their weapon");
            helper.assertTrue(claim(state.rewards().pendingFor(newcomer.getUUID()), RewardLedger.Kind.SIGIL) != null
                            && claim(state.rewards().pendingFor(newcomer.getUUID()), RewardLedger.Kind.WEAPON) != null,
                    "a first victor did not receive their own sigil and weapon");
            helper.assertTrue(claim(state.rewards().pendingFor(healer.getUUID()), RewardLedger.Kind.SIGIL) != null,
                    "a healer who never struck the avatar was not counted as a victor");
            helper.assertTrue(state.rewards().pendingFor(bystander.getUUID()).isEmpty(),
                    "a bystander who only stood in the arena was rewarded");
            helper.assertTrue(state.getProgress(bystander.getUUID(), AUREX).kills() == 0, "the bystander's record changed");
            discardDrops(newItems(helper, known));
            helper.succeed();
        });
    }

    // --- Helpers ---

    /** Ten seconds in the arena: the presence the mock players cannot accrue by ticking. */
    private static void present(GameTestHelper helper, GodBossEntity boss, Player player) {
        boss.participation().recordPresence(player.getUUID(), 400, helper.getLevel().getGameTime());
    }

    private static RewardLedger.Entry claim(List<RewardLedger.Entry> claims, RewardLedger.Kind kind) {
        for (RewardLedger.Entry entry : claims) {
            if (entry.kind() == kind && AUREX.toString().equals(entry.godId())) {
                return entry;
            }
        }
        return null;
    }

    private static Player mockPlayerNear(GameTestHelper helper, GodBossEntity boss) {
        Player player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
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

    private static void discardDrops(List<ItemEntity> items) {
        items.forEach(ItemEntity::discard);
    }
}
