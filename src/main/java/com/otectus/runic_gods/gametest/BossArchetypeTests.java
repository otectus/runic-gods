package com.otectus.runic_gods.gametest;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.boss.ai.BossBowAttackGoal;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;

/**
 * Proves each god's boss picks up the weapon and combat archetype its JSON asks
 * for: Viren shoots, Aurex swings, and every declared weapon id resolves.
 *
 * Runs in its own batch and cleans up every entity it spawns, since arenas from
 * other batches share the same world coordinates.
 */
@GameTestHolder(RunicGodsMod.MODID)
@PrefixGameTestTemplate(false)
public class BossArchetypeTests {

    private static final String BATCH = "boss_archetype";
    private static final BlockPos SPAWN = new BlockPos(12, 2, 12);
    private static final String[] GOD_IDS = {
            "aurex", "chronyx", "khelr", "meridian", "mortyss", "nyxara", "umbriel", "viren"
    };

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
            timeoutTicks = 400, batch = BATCH)
    public static void allEightSpawnWithWeaponAndTexture(GameTestHelper helper) {
        List<GodBossEntity> spawned = new ArrayList<>();
        for (String path : GOD_IDS) {
            spawned.add(GameTestSupport.spawnBoss(helper, "runic_gods:" + path, SPAWN));
        }

        helper.runAfterDelay(2, () -> {
            for (int i = 0; i < GOD_IDS.length; i++) {
                GodBossEntity boss = spawned.get(i);
                GodDefinition god = definition(GOD_IDS[i]);
                helper.assertTrue(god != null, "no god definition loaded for " + GOD_IDS[i]);

                ResourceLocation held = ForgeRegistries.ITEMS.getKey(boss.getMainHandItem().getItem());
                helper.assertTrue(god.boss().weaponId().equals(held),
                        GOD_IDS[i] + " holds " + held + ", expected " + god.boss().weaponId());
                helper.assertTrue(god.boss().skinTexture() != null,
                        GOD_IDS[i] + " has no skin texture");
            }
            spawned.forEach(GodBossEntity::discard);
            helper.succeed();
        });
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
            timeoutTicks = 400, batch = BATCH)
    public static void weaponIdsResolve(GameTestHelper helper) {
        for (String path : GOD_IDS) {
            GodDefinition god = definition(path);
            helper.assertTrue(god != null, "no god definition loaded for " + path);
            helper.assertTrue(ForgeRegistries.ITEMS.containsKey(god.boss().weaponId()),
                    path + " weapon_id is not a registered item: " + god.boss().weaponId());
            helper.assertTrue(ForgeRegistries.ITEMS.containsKey(god.boss().fallbackWeaponId()),
                    path + " fallback_weapon_id is not a registered item: " + god.boss().fallbackWeaponId());
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
            timeoutTicks = 400, batch = BATCH)
    public static void virenRegistersBowGoal(GameTestHelper helper) {
        GodBossEntity viren = GameTestSupport.spawnBoss(helper, "runic_gods:viren", SPAWN);
        GodBossEntity aurex = GameTestSupport.spawnBoss(helper, "runic_gods:aurex", SPAWN);

        helper.runAfterDelay(2, () -> {
            helper.assertTrue(hasBowGoal(viren), "viren did not register a BossBowAttackGoal");
            helper.assertTrue(!hasBowGoal(aurex), "aurex registered a BossBowAttackGoal");
            viren.discard();
            aurex.discard();
            helper.succeed();
        });
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
            timeoutTicks = 600, batch = BATCH)
    public static void virenFiresArrow(GameTestHelper helper) {
        GodBossEntity viren = GameTestSupport.spawnBoss(helper, "runic_gods:viren", SPAWN);
        Player target = helper.makeMockSurvivalPlayer();

        helper.runAfterDelay(2, () -> {
            // Park the spell pool so the bow goal, not SpellcastingGoal, owns the movement flag
            viren.setSpellCooldown(2000);
            holdAtBowRange(viren, target);
        });

        helper.succeedWhen(() -> {
            // Keep the target at bow range; the melee goal would otherwise close in
            holdAtBowRange(viren, target);
            Arrow arrow = findArrowFrom(helper, viren);
            helper.assertTrue(arrow != null, "viren fired no arrow");
            arrow.discard();
            viren.discard();
        });
    }

    /** Places the target 12 blocks from the boss, inside the bow goal's 6-20 block band. */
    private static void holdAtBowRange(GodBossEntity boss, Player target) {
        target.moveTo(boss.getX() + 12.0, boss.getY(), boss.getZ(), 0.0F, 0.0F);
        boss.setTarget(target);
    }

    private static GodDefinition definition(String path) {
        return RunicGodsDataManager.getGods().get(new ResourceLocation(RunicGodsMod.MODID, path));
    }

    private static boolean hasBowGoal(GodBossEntity boss) {
        for (WrappedGoal wrapped : boss.combatGoalSelector().getAvailableGoals()) {
            if (wrapped.getGoal() instanceof BossBowAttackGoal) {
                return true;
            }
        }
        return false;
    }

    private static Arrow findArrowFrom(GameTestHelper helper, GodBossEntity boss) {
        for (Arrow arrow : helper.getLevel().getEntities(EntityTypeTest.forClass(Arrow.class),
                arrow -> arrow.getOwner() == boss)) {
            return arrow;
        }
        return null;
    }
}
