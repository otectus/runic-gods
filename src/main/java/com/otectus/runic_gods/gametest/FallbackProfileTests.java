package com.otectus.runic_gods.gametest;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.boss.ability.ActionContext;
import com.otectus.runic_gods.boss.ability.BossAbilityProfile;
import com.otectus.runic_gods.boss.ability.BossAbilityRegistry;
import com.otectus.runic_gods.boss.ability.BossAction;
import com.otectus.runic_gods.boss.ability.SummonExpiryHandler;
import com.otectus.runic_gods.boss.ability.profile.ChaosProfile;
import com.otectus.runic_gods.boss.ability.profile.LifeProfile;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/**
 * Proves the no-Iron's path is whole: every shipped spell entry falls back to an
 * action inside its own god's domain profile, and every one of those actions
 * runs to completion on a live server.
 *
 * Runs in its own batch and clears out everything it spawns - bosses, effect
 * clouds and pack summons - because the arenas are shared across batches.
 */
@GameTestHolder(RunicGodsMod.MODID)
@PrefixGameTestTemplate(false)
public class FallbackProfileTests {

    private static final String BATCH = "fallback_profiles";
    private static final String[] GOD_IDS = {
            "aurex", "chronyx", "khelr", "meridian", "mortyss", "nyxara", "umbriel", "viren"
    };
    /** One spot per god, spread far enough apart that their areas do not overlap. */
    private static final BlockPos[] SPOTS = {
            new BlockPos(4, 2, 4), new BlockPos(4, 2, 12), new BlockPos(4, 2, 20),
            new BlockPos(12, 2, 4), new BlockPos(12, 2, 12), new BlockPos(12, 2, 20),
            new BlockPos(20, 2, 4), new BlockPos(20, 2, 20)
    };
    private static final BlockPos SPAWN = new BlockPos(12, 2, 12);
    private static final double TARGET_OFFSET = 5.0;

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
            timeoutTicks = 600, batch = BATCH)
    public static void everySpellResolvesToOwnProfile(GameTestHelper helper) {
        List<GodBossEntity> spawned = new ArrayList<>();
        for (int i = 0; i < GOD_IDS.length; i++) {
            GodBossEntity boss = GameTestSupport.spawnBoss(helper, "runic_gods:" + GOD_IDS[i], SPOTS[i]);
            spawned.add(boss);

            GodDefinition god = definition(GOD_IDS[i]);
            helper.assertTrue(god != null, "no god definition loaded for " + GOD_IDS[i]);

            BossAbilityProfile profile = BossAbilityRegistry.get(god.boss().abilityProfile());
            String prefix = god.divineDomain() + "/";
            for (GodDefinition.SpellEntry entry : god.boss().spellPool()) {
                BossAction resolved = profile.resolveFallback(entry, boss);
                helper.assertTrue(resolved != null,
                        GOD_IDS[i] + " resolved no fallback for " + entry.spellId());
                helper.assertTrue(resolved.id().getPath().startsWith(prefix),
                        GOD_IDS[i] + " fell back to " + resolved.id() + " for " + entry.spellId());
            }
        }

        spawned.forEach(GodBossEntity::discard);
        helper.succeed();
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
            timeoutTicks = 600, batch = BATCH)
    public static void everyProfileActionExecutesWithoutError(GameTestHelper helper) {
        List<GodBossEntity> spawned = new ArrayList<>();
        List<String> failures = new ArrayList<>();
        Player target = helper.makeMockPlayer(net.minecraft.world.level.GameType.CREATIVE);

        for (int i = 0; i < GOD_IDS.length; i++) {
            GodBossEntity boss = GameTestSupport.spawnBoss(helper, "runic_gods:" + GOD_IDS[i], SPOTS[i]);
            spawned.add(boss);

            GodDefinition god = definition(GOD_IDS[i]);
            helper.assertTrue(god != null, "no god definition loaded for " + GOD_IDS[i]);
            BossAbilityProfile profile = BossAbilityRegistry.get(god.boss().abilityProfile());

            for (BossAction action : profile.actions()) {
                target.moveTo(boss.getX() + TARGET_OFFSET, boss.getY(), boss.getZ(), 0.0F, 0.0F);
                try {
                    action.execute().accept(context(helper, boss, target, god));
                } catch (Exception e) {
                    failures.add(action.id() + " threw " + e);
                }
            }
        }

        helper.runAfterDelay(5, () -> {
            helper.assertTrue(failures.isEmpty(), "actions failed: " + failures);
            cleanUp(helper, spawned);
            helper.succeed();
        });
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
            timeoutTicks = 600, batch = BATCH)
    public static void lifeHealRestoresHealth(GameTestHelper helper) {
        GodBossEntity viren = GameTestSupport.spawnBoss(helper, "runic_gods:viren", SPAWN);
        GameTestSupport.damageToPercent(viren, 0.5f);
        float before = viren.getHealth();

        BossAction heal = BossAbilityRegistry.findAction(LifeProfile.HEAL);
        helper.assertTrue(heal != null, "life/heal is not registered");
        heal.execute().accept(context(helper, viren, null, definition("viren")));

        helper.assertTrue(viren.getHealth() > before,
                "life/heal left health at " + viren.getHealth() + ", was " + before);
        viren.discard();
        helper.succeed();
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
            timeoutTicks = 600, batch = BATCH)
    public static void chaosBoltOnlyPicksKnownActions(GameTestHelper helper) {
        for (ResourceLocation id : ChaosProfile.BOLT_POOL) {
            helper.assertTrue(BossAbilityRegistry.findAction(id) != null,
                    "chaos bolt pool names an unregistered action: " + id);
        }

        GodBossEntity umbriel = GameTestSupport.spawnBoss(helper, "runic_gods:umbriel", SPAWN);
        Player target = helper.makeMockPlayer(net.minecraft.world.level.GameType.CREATIVE);
        target.moveTo(umbriel.getX() + TARGET_OFFSET, umbriel.getY(), umbriel.getZ(), 0.0F, 0.0F);

        BossAction bolt = BossAbilityRegistry.findAction(ChaosProfile.RANDOM_BOLT);
        helper.assertTrue(bolt != null, "chaos/random_bolt is not registered");
        ActionContext ctx = context(helper, umbriel, target, definition("umbriel"));
        for (int i = 0; i < 20; i++) {
            bolt.execute().accept(ctx);
        }

        umbriel.discard();
        helper.succeed();
    }

    // --- Helpers ---

    private static ActionContext context(GameTestHelper helper, GodBossEntity boss,
                                         Player target, GodDefinition god) {
        Vec3 aim = target != null ? target.position() : boss.position();
        String domain = god != null ? god.divineDomain() : "";
        return new ActionContext(boss, helper.getLevel(), target, aim, god, domain);
    }

    /** Removes the bosses plus anything their actions left behind in the arena. */
    private static void cleanUp(GameTestHelper helper, List<GodBossEntity> spawned) {
        ServerLevel level = helper.getLevel();
        for (AreaEffectCloud cloud : level.getEntities(
                EntityTypeTest.forClass(AreaEffectCloud.class), c -> true)) {
            cloud.discard();
        }
        for (Wolf wolf : level.getEntities(EntityTypeTest.forClass(Wolf.class),
                w -> w.getTags().stream().anyMatch(t -> t.startsWith(SummonExpiryHandler.SUMMON_TAG_PREFIX)))) {
            wolf.discard();
        }
        spawned.forEach(GodBossEntity::discard);
    }

    private static GodDefinition definition(String path) {
        return RunicGodsDataManager.getGods().get(ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, path));
    }
}
