package com.otectus.runic_gods.gametest;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.item.DeitySigilItem;
import com.otectus.runic_gods.worldstate.GodWorldState;
import com.otectus.runic_gods.worldstate.TowerAssignment;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Covers the deity sigil rematch loop: a sigil spends itself only when the
 * god's tower is here, in reach, and empty.
 *
 * Each test runs in its own batch because it wipes the server-global world
 * state, and identifies its boss through the UUID the summon path recorded on
 * the tower, never by scanning a region another arena's boss can wander into.
 */
@GameTestHolder(RunicGodsMod.MODID)
@PrefixGameTestTemplate(false)
public class SigilTests {

    private static final ResourceLocation AUREX = new ResourceLocation(RunicGodsMod.MODID, "aurex");
    private static final BlockPos CENTER = new BlockPos(12, 2, 12);

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 400, batch = "sigil_summon")
    public static void sigilSummonsRematchAtTower(GameTestHelper helper) {
        GameTestSupport.whenArenaEntitiesReady(helper, () -> runSigilSummonsRematch(helper));
    }

    private static void runSigilSummonsRematch(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        GodWorldState state = GodWorldState.get(level.getServer());
        state.clearAllForTests();

        BlockPos center = helper.absolutePos(CENTER);
        state.setTower(AUREX.toString(), towerAt(level, center, false));

        Player player = helper.makeMockPlayer();
        player.setPos(center.getX() + 0.5, center.getY(), center.getZ() + 0.5);
        ItemStack sigil = DeitySigilItem.createForGod(AUREX);
        player.setItemInHand(InteractionHand.MAIN_HAND, sigil);

        sigil.use(level, player, InteractionHand.MAIN_HAND);
        helper.assertTrue(sigil.getCount() == 0,
                "sigil was not consumed, count is " + sigil.getCount());

        // The summon path commits its record synchronously, so the UUID is readable now.
        TowerAssignment record = state.getTower(AUREX.toString()).orElseThrow();
        helper.assertTrue(record.bossAlive(), "tower was not marked alive after the rematch");
        UUID uuid = record.bossEntityUUID();
        helper.assertTrue(uuid != null, "the rematch recorded no boss UUID");

        // Wait a few ticks before reading the entity: newly placed GameTest chunks may
        // need more than one tick for their entity section UUID index to become visible.
        helper.runAfterDelay(4, () -> {
            Entity entity = level.getEntity(uuid);
            helper.assertTrue(entity instanceof GodBossEntity,
                    "boss " + uuid + " did not resolve to a god boss");
            GodBossEntity boss = (GodBossEntity) entity;
            helper.assertTrue(boss.isAlive(), "the summoned boss is not alive");
            helper.assertTrue(AUREX.toString().equals(boss.getGodId()),
                    "summoned boss is " + boss.getGodId() + ", expected " + AUREX);

            boss.discard();
            state.clearAllForTests();
            helper.succeed();
        });
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 400, batch = "sigil_boss_alive")
    public static void sigilRefusedWhileBossAlive(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        GodWorldState state = GodWorldState.get(level.getServer());
        state.clearAllForTests();

        BlockPos center = helper.absolutePos(CENTER);
        state.setTower(AUREX.toString(), towerAt(level, center, true));

        assertRefused(helper, level, center, "a living god was summoned twice");
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 400, batch = "sigil_far_away")
    public static void sigilRefusedFarAway(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        GodWorldState state = GodWorldState.get(level.getServer());
        state.clearAllForTests();

        BlockPos center = helper.absolutePos(CENTER);
        BlockPos farCenter = center.offset(200, 0, 0);
        state.setTower(AUREX.toString(), towerAt(level, farCenter, false));

        assertRefused(helper, level, center, "a distant tower accepted the sigil");
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 400, batch = "sigil_no_tower")
    public static void sigilRefusedWithoutTower(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        GodWorldState.get(level.getServer()).clearAllForTests();

        BlockPos center = helper.absolutePos(CENTER);
        assertRefused(helper, level, center, "a sigil with no tower still summoned a god");
    }

    // --- Helpers ---

    /**
     * Uses a sigil at {@code from} and proves nothing was spent and that no tower
     * record moved - the only trace a wrongful summon could leave. A record that
     * was already alive names a stand-in boss, so the check is against the
     * snapshot rather than against a null id. The summon path commits its record
     * synchronously, so this reads on the same tick.
     */
    private static void assertRefused(GameTestHelper helper, ServerLevel level,
                                      BlockPos from, String message) {
        GodWorldState state = GodWorldState.get(level.getServer());
        Map<String, TowerAssignment> before = new HashMap<>();
        for (TowerAssignment record : state.getAllTowers()) {
            before.put(record.godId(), record);
        }

        Player player = helper.makeMockPlayer();
        player.setPos(from.getX() + 0.5, from.getY(), from.getZ() + 0.5);
        ItemStack sigil = DeitySigilItem.createForGod(AUREX);
        player.setItemInHand(InteractionHand.MAIN_HAND, sigil);

        sigil.use(level, player, InteractionHand.MAIN_HAND);
        helper.assertTrue(sigil.getCount() == 1,
                "sigil was consumed on a refusal, count is " + sigil.getCount());

        for (TowerAssignment record : state.getAllTowers()) {
            helper.assertTrue(record.equals(before.get(record.godId())),
                    message + " (record for " + record.godId() + " changed)");
        }

        state.clearAllForTests();
        helper.succeed();
    }

    /** A 24x12x24 leash box around the given absolute centre, in this level. */
    private static TowerAssignment towerAt(ServerLevel level, BlockPos center, boolean bossAlive) {
        BoundingBox bounds = new BoundingBox(
                center.getX() - 12, center.getY() - 6, center.getZ() - 12,
                center.getX() + 12, center.getY() + 6, center.getZ() + 12
        );
        TowerAssignment record = TowerAssignment.pending(AUREX.toString(), center, bounds,
                level.dimension().location().toString());
        // A live record has to name an entity, so a stand-in id goes with it
        return bossAlive ? record.markAlive(UUID.randomUUID()) : record;
    }
}
