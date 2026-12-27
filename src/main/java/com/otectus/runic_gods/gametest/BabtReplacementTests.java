package com.otectus.runic_gods.gametest;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.compat.BossSpawnResult;
import com.otectus.runic_gods.compat.BrassAmberBattletowersCompat;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.worldstate.GodWorldState;
import com.otectus.runic_gods.worldstate.TowerAssignment;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Proves the BABT golem replacement is transactional: the golem is only given
 * up when a boss really spawned, and running out of unassigned gods leaves the
 * tower's own guardian in place.
 *
 * Each test runs in its own batch and identifies its bosses through the tower
 * records the spawner itself committed, never by scanning a region: bosses have
 * AI, arenas sit metres apart, and a scan would count a neighbour's boss.
 */
@GameTestHolder(RunicGodsMod.MODID)
@PrefixGameTestTemplate(false)
public class BabtReplacementTests {

    private static final ResourceLocation LAND_GOLEM = ResourceLocation.fromNamespaceAndPath("ba_bt", "land_golem");
    private static final BlockPos SPAWN = new BlockPos(12, 2, 12);
    /** How far a freshly spawned boss may sit from the golem position it replaced. */
    private static final double MAX_SPAWN_OFFSET = 12.0;

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 400, batch = "babt_success")
    public static void successCancelsGolem(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        GodWorldState state = GodWorldState.get(level.getServer());
        state.clearAllForTests();

        BlockPos pos = helper.absolutePos(SPAWN);
        BossSpawnResult result = BrassAmberBattletowersCompat.handleGolemJoin(
                level, pos, LAND_GOLEM, level.getBiome(pos));

        helper.assertTrue(result == BossSpawnResult.SPAWNED,
                "expected SPAWNED for a fresh world state, got " + result);

        List<TowerAssignment> records = List.copyOf(state.getAllTowers());
        helper.assertTrue(records.size() == 1,
                "expected exactly one tower record after replacement, found " + records.size());
        TowerAssignment record = records.get(0);
        helper.assertTrue(record.center().equals(pos),
                "record centre " + record.center() + " is not the golem position " + pos);

        helper.succeedWhen(() -> {
            assertBossFor(helper, record);
            cleanUp(helper, records);
        });
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 400, batch = "babt_failure")
    public static void failureLeavesGolem(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        GodWorldState state = GodWorldState.get(level.getServer());
        state.clearAllForTests();

        // Every god already owns a tower, so nothing is left to spawn.
        String dimension = level.dimension().location().toString();
        int anchor = 0;
        for (ResourceLocation godId : RunicGodsDataManager.getGods().keySet()) {
            state.setTower(godId.toString(), dummyRecord(godId.toString(), dimension, anchor++));
        }

        BlockPos pos = helper.absolutePos(SPAWN);
        BossSpawnResult result = BrassAmberBattletowersCompat.handleGolemJoin(
                level, pos, LAND_GOLEM, level.getBiome(pos));

        helper.assertTrue(result == BossSpawnResult.NO_ELIGIBLE_GOD,
                "expected NO_ELIGIBLE_GOD once every god is assigned, got " + result);

        for (TowerAssignment record : state.getAllTowers()) {
            helper.assertTrue(record.bossEntityUUID() == null,
                    "a failed replacement recorded a boss for " + record.godId());
        }

        state.clearAllForTests();
        helper.succeed();
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 400, batch = "babt_exhaustion")
    public static void assignmentExhaustion(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        GodWorldState state = GodWorldState.get(level.getServer());
        state.clearAllForTests();

        int godCount = RunicGodsDataManager.getGods().size();
        helper.assertTrue(godCount == 8, "expected 8 built-in gods, found " + godCount);
        var templateSize = level.getStructureManager().getOrCreate(
                ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "gametest_arena")).getSize();

        for (int i = 0; i < 9; i++) {
            // Four columns keep all bosses inside the actual 24-block template.
            BlockPos relative = new BlockPos(2 + (i % 4) * 6, 2, 2 + (i / 4) * 6);
            helper.assertTrue(relative.getX() < templateSize.getX() - 1
                            && relative.getY() < templateSize.getY() - 1
                            && relative.getZ() < templateSize.getZ() - 1,
                    "Replacement fixture position falls outside its loaded arena: " + relative);
            BlockPos pos = helper.absolutePos(relative);
            BossSpawnResult result = BrassAmberBattletowersCompat.handleGolemJoin(
                    level, pos, LAND_GOLEM, level.getBiome(pos));
            BossSpawnResult expected = i < godCount
                    ? BossSpawnResult.SPAWNED : BossSpawnResult.NO_ELIGIBLE_GOD;
            helper.assertTrue(result == expected,
                    "golem " + i + " gave " + result + ", expected " + expected);
        }

        List<TowerAssignment> records = List.copyOf(state.getAllTowers());
        helper.assertTrue(records.size() == godCount,
                "expected " + godCount + " tower records, found " + records.size());

        helper.succeedWhen(() -> {
            Set<UUID> distinct = new HashSet<>();
            for (TowerAssignment record : records) {
                assertBossFor(helper, record);
                distinct.add(record.bossEntityUUID());
            }
            helper.assertTrue(distinct.size() == godCount,
                    "expected " + godCount + " distinct bosses, found " + distinct.size());

            cleanUp(helper, records);
        });
    }

    // --- Helpers ---

    /**
     * Resolves the one boss a record names and checks it is the boss the spawner
     * claims it is: alive, bound to the record's god, and standing where the
     * golem stood. The test retries these exact assertions within its timeout:
     * chunk entity-section visibility is asynchronous and has no one-tick
     * guarantee when an arena crosses a newly prepared chunk boundary. A
     * genuinely missing boss still fails; no other test's UUID can answer it.
     */
    private static void assertBossFor(GameTestHelper helper, TowerAssignment record) {
        UUID uuid = record.bossEntityUUID();
        helper.assertTrue(uuid != null, "record for " + record.godId() + " carries no boss UUID");

        Entity entity = helper.getLevel().getEntity(uuid);
        helper.assertTrue(entity instanceof GodBossEntity,
                "boss " + uuid + " for " + record.godId() + " did not resolve to a god boss");
        GodBossEntity boss = (GodBossEntity) entity;

        helper.assertTrue(boss.isAlive(), "boss for " + record.godId() + " is not alive");
        helper.assertTrue(boss.getGodId().equals(record.godId()),
                "boss reports god " + boss.getGodId() + ", record says " + record.godId());

        double distance = Math.sqrt(boss.distanceToSqr(
                record.center().getX() + 0.5, record.center().getY() + 0.5, record.center().getZ() + 0.5));
        helper.assertTrue(distance <= MAX_SPAWN_OFFSET,
                "boss for " + record.godId() + " spawned " + distance + " blocks from " + record.center());
    }

    /** Removes exactly the bosses these records name, then drops the assignments. */
    private static void cleanUp(GameTestHelper helper, List<TowerAssignment> records) {
        List<Entity> spawned = new ArrayList<>();
        for (TowerAssignment record : records) {
            UUID uuid = record.bossEntityUUID();
            if (uuid == null) continue;
            Entity entity = helper.getLevel().getEntity(uuid);
            if (entity != null) spawned.add(entity);
        }
        spawned.forEach(Entity::discard);
        GodWorldState.get(helper.getLevel().getServer()).clearAllForTests();
    }

    private static TowerAssignment dummyRecord(String godId, String dimension, int anchor) {
        // Assigned but with no boss up, so a wrongful replacement is the only
        // thing that could put an entity id on one of these records. Each tower
        // has its own anchor: an arena's identity is its place.
        return TowerAssignment.pending(godId, new BlockPos(anchor * 1000, 0, 0),
                new BoundingBox(0, 0, 0, 1, 1, 1), dimension);
    }
}
