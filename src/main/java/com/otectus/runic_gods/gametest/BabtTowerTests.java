package com.otectus.runic_gods.gametest;

import net.minecraft.core.registries.BuiltInRegistries;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.compat.BrassAmberBattletowersCompat;
import com.otectus.runic_gods.compat.TowerType;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.worldstate.GodWorldState;
import com.otectus.runic_gods.worldstate.RespawnTickHandler;
import com.otectus.runic_gods.worldstate.TowerAssignment;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * The BrassAmber tower hears of its avatar's defeat. Generated only when
 * BrassAmber Battletowers is on the runtime classpath
 * ({@code runGameTestServer -PwithBattletowers}); the default lane has no BABT
 * entities to drive.
 *
 * Each test builds a real BABT Land obelisk (the entity that keeps a tower's
 * state) with a golem chest on its first floor, puts a god avatar in charge of
 * an arena above it, and checks what BABT itself then does: the chest unlocks,
 * and the collapse entity appears - or, with collapse switched off, does not.
 */
@GameTestHolder(RunicGodsMod.MODID)
public class BabtTowerTests {

    private static final String TEMPLATE = RunicGodsMod.MODID + ":gametest_arena";
    private static final String AUREX = RunicGodsMod.MODID + ":aurex";
    private static final BlockPos OBELISK = new BlockPos(4, 2, 4);
    private static final BlockPos CHEST = new BlockPos(7, 2, 4);
    private static final BlockPos SUMMIT = new BlockPos(12, 2, 12);

    @GameTestGenerator
    public static Collection<TestFunction> towerTests() {
        if (!ModList.get().isLoaded(TowerType.BABT_MODID)) return List.of();
        return List.of(
                test("babt_tower_collapse", "babtDefeatOpensVaultAndCollapses", BabtTowerTests::defeatCollapses),
                test("babt_tower_stands", "babtDefeatOpensVaultTowerStands", BabtTowerTests::defeatStands),
                test("babt_tower_repair", "babtPastDefeatIsSettled", BabtTowerTests::pastDefeatSettled));
    }

    private static TestFunction test(String batch, String name, Consumer<GameTestHelper> body) {
        return new TestFunction(batch, name, TEMPLATE, 600, 0L, true, body);
    }

    static void defeatCollapses(GameTestHelper helper) {
        GodWorldState state = fresh(helper);
        Entity obelisk = placeTower(helper);
        TowerAssignment arena = towerArena(helper);
        GodBossEntity boss = holdTower(helper, state, arena);
        Player player = helper.makeMockPlayer(net.minecraft.world.level.GameType.CREATIVE);

        helper.runAfterDelay(2, () -> {
            Set<UUID> before = items(helper);
            kill(helper, boss, player);

            helper.assertTrue(golemDead(obelisk), "the obelisk never heard that its guardian fell");
            helper.assertTrue(state.getArena(arena.arenaId()).isEmpty(),
                    "a collapsing tower's arena was kept, so its avatar would return to empty air");
            assertDropped(helper, before, TowerType.LAND.guardianEyeItem());

            helper.succeedWhen(() -> {
                helper.assertTrue(chestUnlocked(helper), "BABT did not unlock the golem chest");
                helper.assertTrue(!destructions(helper).isEmpty(), "BABT did not start the tower collapse");
                cleanUp(helper, obelisk);
            });
        });
    }

    static void defeatStands(GameTestHelper helper) {
        GodWorldState state = fresh(helper);
        RunicGodsConfig.COMMON.babtCollapseConqueredTowers.set(false);
        Entity obelisk = placeTower(helper);
        TowerAssignment arena = towerArena(helper);
        GodBossEntity boss = holdTower(helper, state, arena);
        Player player = helper.makeMockPlayer(net.minecraft.world.level.GameType.CREATIVE);

        helper.runAfterDelay(2, () -> {
            try {
                Set<UUID> before = items(helper);
                kill(helper, boss, player);

                helper.assertTrue(golemDead(obelisk), "the obelisk never heard that its guardian fell");
                TowerAssignment after = state.getArena(arena.arenaId()).orElse(null);
                helper.assertTrue(after != null && !after.bossAlive() && after.respawnDueTime() > 0,
                        "a standing tower's arena should await its avatar's return, got " + after);
                assertDropped(helper, before, TowerType.LAND.guardianEyeItem());
            } finally {
                RunicGodsConfig.COMMON.babtCollapseConqueredTowers.set(true);
            }

            // Long enough for the obelisk to have spawned a collapse, had it been allowed to.
            helper.runAfterDelay(60, () -> helper.succeedWhen(() -> {
                helper.assertTrue(chestUnlocked(helper), "BABT did not unlock the golem chest");
                helper.assertTrue(destructions(helper).isEmpty(), "the tower collapsed with collapse switched off");
                cleanUp(helper, obelisk);
            }));
        });
    }

    static void pastDefeatSettled(GameTestHelper helper) {
        GodWorldState state = fresh(helper);
        Entity obelisk = placeTower(helper);
        ServerLevel level = helper.getLevel();
        long now = level.getGameTime();
        // A 0.3.0 world: the avatar fell, the tower was never told, and the arena waits to respawn it.
        TowerAssignment arena = towerArena(helper).markDead(Math.max(1L, now - 100L), now + 100_000L);
        state.putArena(arena);
        ServerPlayer player = GameTestSupport.mockServerPlayer(helper, SUMMIT);

        helper.runAfterDelay(2, () -> {
            boolean retired = RespawnTickHandler.settlePastConquest(state, level, arena, player);
            helper.assertTrue(retired, "a conquered, collapsing tower's arena was not retired");
            helper.assertTrue(golemDead(obelisk), "the obelisk never heard of the past defeat");
            helper.assertTrue(state.getArena(arena.arenaId()).isEmpty(), "the retired arena is still recorded");
            Item eye = BuiltInRegistries.ITEM.get(TowerType.LAND.guardianEyeItem());
            helper.assertTrue(eye != null && player.getInventory().countItem(eye) == 1,
                    "the challenger did not receive the guardian eye the tower never gave");
            RespawnTickHandler.settlePastConquest(state, level, arena, player);
            helper.assertTrue(player.getInventory().countItem(eye) == 1,
                    "a second settlement handed out another eye");

            helper.succeedWhen(() -> {
                helper.assertTrue(chestUnlocked(helper), "BABT did not unlock the golem chest");
                cleanUp(helper, obelisk);
            });
        });
    }

    // --- Fixture ---

    private static GodWorldState fresh(GameTestHelper helper) {
        GodWorldState state = GodWorldState.get(helper.getLevel().getServer());
        state.clearAllForTests();
        return state;
    }

    /** A Land obelisk whose golem has already been called, and that tower's golem chest beside it. */
    private static Entity placeTower(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Block chest = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath(TowerType.BABT_MODID, "land_golem_chest"));
        helper.assertTrue(chest != null && chest != Blocks.AIR, "ba_bt:land_golem_chest is not registered");
        helper.setBlock(CHEST, chest.defaultBlockState());

        CompoundTag tag = new CompoundTag();
        tag.putString("id", TowerType.BABT_MODID + ":land_obelisk");
        tag.putString("Tower", "LAND");
        // The golem has been called, so the obelisk spawns no cultists and checks no spawners.
        tag.putBoolean("GolemSpawned", true);
        tag.putInt("GenerationState", 4);
        BlockPos at = helper.absolutePos(OBELISK);
        Entity obelisk = EntityType.loadEntityRecursive(tag, level, e -> {
            e.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0.0f, 0.0f);
            return e;
        });
        helper.assertTrue(obelisk != null && level.addFreshEntity(obelisk), "could not place a BABT obelisk");
        helper.assertTrue(BrassAmberBattletowersCompat.obeliskType(obelisk).orElse(null) == TowerType.LAND,
                "the obelisk was not recognised as a Land tower's");
        return obelisk;
    }

    private static TowerAssignment towerArena(GameTestHelper helper) {
        BlockPos center = helper.absolutePos(SUMMIT);
        BoundingBox bounds = new BoundingBox(center.getX() - 10, center.getY() - 4, center.getZ() - 10,
                center.getX() + 10, center.getY() + 10, center.getZ() + 10);
        return TowerAssignment.pending(AUREX, center, bounds, helper.getLevel().dimension().location().toString());
    }

    private static GodBossEntity holdTower(GameTestHelper helper, GodWorldState state, TowerAssignment arena) {
        GodBossEntity boss = GameTestSupport.spawnBoss(helper, AUREX, SUMMIT);
        boss.setArenaId(arena.arenaId());
        state.putArena(arena.markAlive(boss.getUUID()));
        return boss;
    }

    private static void kill(GameTestHelper helper, GodBossEntity boss, Player player) {
        boss.setLastHurtByPlayer(player);
        boss.hurt(boss.damageSources().playerAttack(player), 1.0E6F);
        helper.assertTrue(boss.isDeadOrDying() || boss.isRemoved(),
                "boss survived the killing blow, health=" + boss.getHealth());
    }

    // --- Observations of BABT's own state ---

    private static boolean golemDead(Entity obelisk) {
        try {
            return obelisk.getClass().getField("golemDead").getBoolean(obelisk);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("BABT obelisk has no golemDead flag: " + e);
        }
    }

    private static boolean chestUnlocked(GameTestHelper helper) {
        BlockEntity chest = helper.getLevel().getBlockEntity(helper.absolutePos(CHEST));
        if (chest == null) return false;
        try {
            return (boolean) chest.getClass().getMethod("isUnlocked").invoke(chest);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("BABT chest has no isUnlocked(): " + e);
        }
    }

    private static List<Entity> destructions(GameTestHelper helper) {
        BlockPos at = helper.absolutePos(OBELISK);
        AABB around = new AABB(at).inflate(8.0, 128.0, 8.0);
        return helper.getLevel().getEntities((Entity) null, around, e -> {
            ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
            return id != null && TowerType.BABT_MODID.equals(id.getNamespace()) && id.getPath().endsWith("_destruction");
        });
    }

    private static Set<UUID> items(GameTestHelper helper) {
        Set<UUID> known = new HashSet<>();
        for (Entity entity : helper.getLevel().getAllEntities()) {
            if (entity instanceof ItemEntity) known.add(entity.getUUID());
        }
        return known;
    }

    private static void assertDropped(GameTestHelper helper, Set<UUID> before, ResourceLocation itemId) {
        List<ItemEntity> drops = new ArrayList<>();
        for (Entity entity : helper.getLevel().getAllEntities()) {
            if (entity instanceof ItemEntity item && !before.contains(item.getUUID())) drops.add(item);
        }
        long matching = drops.stream()
                .filter(d -> itemId.equals(BuiltInRegistries.ITEM.getKey(d.getItem().getItem())))
                .count();
        drops.forEach(Entity::discard);
        helper.assertTrue(matching == 1, "expected exactly one " + itemId + " among the drops, found " + matching);
    }

    /** The collapse would level everything above the obelisk once its delay ran out; nothing of it may outlive the test. */
    private static void cleanUp(GameTestHelper helper, Entity obelisk) {
        destructions(helper).forEach(Entity::discard);
        obelisk.discard();
        helper.setBlock(CHEST, Blocks.AIR.defaultBlockState());
        GodWorldState.get(helper.getLevel().getServer()).clearAllForTests();
    }
}
