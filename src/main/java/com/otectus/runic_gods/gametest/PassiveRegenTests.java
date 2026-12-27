package com.otectus.runic_gods.gametest;

import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.capability.BlessingState;
import com.otectus.runic_gods.capability.DivineTier;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.effect.EffectEventHandler;
import com.otectus.runic_gods.effect.EffectProfile;
import com.otectus.runic_gods.effect.EffectProfileCache;
import com.otectus.runic_gods.effect.OwnedEffectLedger;
import com.otectus.runic_gods.effect.effects.PassiveRegenEffect;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

@GameTestHolder(RunicGodsMod.MODID)
@PrefixGameTestTemplate(false)
public class PassiveRegenTests {
    private static final BlockPos PLAYER_POS = new BlockPos(3, 2, 3);

    private static void bless(ServerPlayer player, DivineTier tier) {
        var data = PlayerDivinityCapability.getOrCreate(player);
        var saved = data.save();
        saved.putString("ChosenGodId", "aurex");
        saved.putString("CurrentTier", tier.name());
        saved.putString("BlessingState", BlessingState.ACTIVE.name());
        data.load(saved);
        EffectProfileCache.recompute(player);
    }

    @GameTest(template = "gametest_arena", batch = "passive_regen")
    public static void authoredFractionsHealThroughServerPlayerTick(GameTestHelper helper) {
        var player = GameTestSupport.mockServerPlayer(helper, PLAYER_POS);
        DivineTier[] tiers = {DivineTier.DEVOUT, DivineTier.EXALTED, DivineTier.ASCENDANT};
        float[] rates = {.3f, .5f, .8f};
        for (int tier = 0; tier < tiers.length; tier++) {
            bless(player, tiers[tier]);
            player.setHealth(10);
            for (int tick = 1; tick <= 20; tick++) {
                player.tickCount = tick;
                EffectEventHandler.onPlayerTick(new PlayerTickEvent.Post(player));
            }
            helper.assertTrue(Math.abs(player.getHealth() - (10 + rates[tier])) < .0001f,
                    tiers[tier] + " did not heal its authored fractional HP per second");
            helper.assertFalse(player.hasEffect(MobEffects.REGENERATION), "Passive healing still granted a potion");
        }
        EffectProfileCache.invalidate(player);
        player.setHealth(10);
        player.tickCount = 25;
        EffectEventHandler.onPlayerTick(new PlayerTickEvent.Post(player));
        helper.assertTrue(player.getHealth() == 10, "Healing continued after blessing removal");
        player.discard(); helper.succeed();
    }

    @GameTest(template = "gametest_arena", batch = "passive_regen", timeoutTicks = 240)
    public static void conditionsRefreshAndAlwaysOnRatesRemainBounded(GameTestHelper helper) {
        var level = helper.getLevel();
        var column = helper.absolutePos(new BlockPos(3, 14, 3));
        helper.assertTrue(level.hasChunkAt(column), "Sky fixture must stay in the loaded arena chunk");
        int skyY = Math.max(column.getY(), level.getHeight(
                net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, column.getX(), column.getZ()) + 2);
        var player = GameTestSupport.mockServerPlayer(helper, PLAYER_POS);
        player.moveTo(column.getX() + .5, skyY, column.getZ() + .5, 0, 0);
        var effect = new PassiveRegenEffect(.8f, true, true);
        var profile = new EffectProfile(List.of(effect));
        var roof = player.blockPosition().above(3);
        var previousRoof = level.getBlockState(roof);
        Runnable cleanup = () -> {
            level.setBlock(roof, previousRoof, 3);
            player.discard();
        };
        helper.runAtTickTime(239, cleanup);
        // canSeeSky reads the asynchronous SKY light layer. Height alone and same-tick cover edits
        // do not establish the condition, so each transition waits for actual light propagation.
        helper.startSequence()
                .thenIdle(20)
                .thenWaitUntil(() -> assertSky(helper, player, true))
                .thenExecute(cleanupOnFailure(cleanup, () -> {
                    player.setHealth(10); player.getFoodData().setFoodLevel(18);
                    PassiveRegenEffect.healFromProfile(player, profile);
                    helper.assertTrue(Math.abs(player.getHealth() - 10.4f) < .0001f, "Open-sky healing was wrong");
                    level.setBlock(roof, Blocks.STONE.defaultBlockState(), 3);
                }))
                .thenIdle(20)
                .thenWaitUntil(() -> assertSky(helper, player, false))
                .thenExecute(cleanupOnFailure(cleanup, () -> {
                    PassiveRegenEffect.healFromProfile(player, profile);
                    helper.assertTrue(Math.abs(player.getHealth() - 10.6f) < .0001f, "New cover did not restore the base rate");
                    level.setBlock(roof, previousRoof, 3);
                }))
                .thenIdle(20)
                .thenWaitUntil(() -> assertSky(helper, player, true))
                .thenExecute(cleanupOnFailure(cleanup, () -> {
                    PassiveRegenEffect.healFromProfile(player, profile);
                    helper.assertTrue(Math.abs(player.getHealth() - 11) < .0001f, "Removing cover required a profile rebuild");
                    player.getFoodData().setFoodLevel(17);
                    PassiveRegenEffect.healFromProfile(player, profile);
                    helper.assertTrue(Math.abs(player.getHealth() - 11) < .0001f, "Satiation loss did not stop healing");
                    player.getFoodData().setFoodLevel(18);
                    PassiveRegenEffect.healFromProfile(player, profile);
                    helper.assertTrue(Math.abs(player.getHealth() - 11.4f) < .0001f, "Satiation recovery required a profile rebuild");
                    var cap = new EffectProfile(List.of(new PassiveRegenEffect(20, true, false), new PassiveRegenEffect(20, true, false)));
                    player.setHealth(1);
                    PassiveRegenEffect.healFromProfile(player, cap);
                    helper.assertTrue(player.getHealth() == 6, "Multiple effects bypassed the aggregate 20HP/sec cap");
                    cleanup.run();
                }))
                .thenSucceed();
    }

    private static void assertSky(GameTestHelper helper, ServerPlayer player, boolean visible) {
        var pos = player.blockPosition();
        helper.assertTrue(helper.getLevel().canSeeSky(pos) == visible,
                "Waiting for sky visibility=" + visible + " at " + pos + ", sky light="
                        + helper.getLevel().getBrightness(net.minecraft.world.level.LightLayer.SKY, pos));
    }

    private static Runnable cleanupOnFailure(Runnable cleanup, Runnable action) {
        return () -> {
            try { action.run(); }
            catch (RuntimeException failure) { cleanup.run(); throw failure; }
        };
    }

    @GameTest(template = "gametest_arena", batch = "passive_regen")
    public static void legacyClaimsRetireWithoutRemovingExternalRegeneration(GameTestHelper helper) {
        var player = GameTestSupport.mockServerPlayer(helper, PLAYER_POS);
        OwnedEffectLedger.apply(player, OwnedEffectLedger.SOURCE_TIER,
                new MobEffectInstance(MobEffects.REGENERATION, MobEffectInstance.INFINITE_DURATION, 0, true, false, true));
        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 400, 1, false, true, true));
        bless(player, DivineTier.DEVOUT);
        var current = player.getEffect(MobEffects.REGENERATION);
        helper.assertTrue(current != null && current.getDuration() == 400 && current.getAmplifier() == 1,
                "Migrating the old passive buff erased or changed an external regeneration potion");
        CompoundTag savedEffect = current.save() instanceof CompoundTag ct ? ct : new CompoundTag();
        helper.assertFalse(savedEffect.contains("HiddenEffect"),
                "The obsolete infinite tier buff survived behind the finite potion");
        helper.assertFalse(OwnedEffectLedger.isOwned(player, MobEffects.REGENERATION),
                "Direct healing claimed ownership of external regeneration");
        EffectProfileCache.invalidate(player);
        helper.assertTrue(player.hasEffect(MobEffects.REGENERATION), "Blessing cleanup erased the external potion");
        player.discard(); helper.succeed();
    }
}
