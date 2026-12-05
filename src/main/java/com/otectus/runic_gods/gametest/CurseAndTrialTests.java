package com.otectus.runic_gods.gametest;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.apostasy.ApostasyTrialManager;
import com.otectus.runic_gods.apostasy.LatentCurseManager;
import com.otectus.runic_gods.capability.BlessingState;
import com.otectus.runic_gods.capability.DivineTier;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.worship.WorshipService;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * The two lifecycle failures a live server keeps to itself: a latent curse that
 * never expires, and an apostasy trial flag that outlives the trial.
 *
 * Both are driven at the layer below the packet. The mock server player this
 * harness hands out has a connection with no channel, so the real
 * {@code onCurseExpired} and {@code restoreTrial} entry points - which message
 * and sync the player - crash inside the helper rather than in the code under
 * test. What runs here is a plain mock player's real capability, the real
 * definitions the server loaded, and the same decisions and commits the live
 * paths make.
 */
@GameTestHolder(RunicGodsMod.MODID)
@PrefixGameTestTemplate(false)
public class CurseAndTrialTests {

    private static final long HOUR_MS = 3_600_000L;

    /**
     * The expiry the 0.2.0 guard could never reach: once the deadline passes,
     * {@code hasLatentCurse()} is already false, so the tick handler skipped the
     * cleanup it was supposed to run. It has to fire exactly once, and a restart
     * must not replay it.
     */
    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "curse_expiry")
    public static void aCurseExpiresOnceAndStaysExpired(GameTestHelper helper) {
        Player player = helper.makeMockPlayer();
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);

        long now = System.currentTimeMillis();
        data.setLatentCurseEndMs(now + HOUR_MS);
        data.setLastAbandonedGodId("runic_gods:aurex");

        helper.assertTrue(LatentCurseManager.hasCurseMetadata(data), "the curse was not recorded");
        helper.assertFalse(LatentCurseManager.isCurseExpired(data, now),
                "a curse with an hour left expired immediately");

        // The deadline passes. hasLatentCurse() is false from here on, which is
        // exactly why the guard is on the metadata instead.
        data.setLatentCurseEndMs(now - 1L);
        helper.assertFalse(data.hasLatentCurse(), "the curse should no longer read as active");
        helper.assertTrue(LatentCurseManager.isCurseExpired(data, now),
                "the expiry is due and the tick handler would skip it");

        // What the CURSE_EXPIRY transaction commits.
        data.setLatentCurseEndMs(0L);
        data.setLastAbandonedGodId(null);

        helper.assertFalse(LatentCurseManager.isCurseExpired(data, now),
                "a second tick would lift the same curse again");

        // A restart: the capability is what persists.
        PlayerDivinityCapability capability = new PlayerDivinityCapability();
        CompoundTag saved = data.save();
        capability.deserializeNBT(saved);
        PlayerDivinityData reloaded = capability.getCapability(PlayerDivinityCapability.DIVINITY, null)
                .orElseThrow(() -> new IllegalStateException("the capability lost its data"));

        helper.assertFalse(LatentCurseManager.hasCurseMetadata(reloaded),
                "the lifted curse came back after a restart");
        helper.assertFalse(LatentCurseManager.isCurseExpired(reloaded, now + HOUR_MS),
                "the expiry replays on every restart");
        helper.succeed();
    }

    /**
     * A trial flag with no live record behind it is cleared on login, and the
     * player keeps the god and the favor they had - the orphan is a bookkeeping
     * failure, not an apostasy they went through.
     */
    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "orphan_trial")
    public static void anOrphanedTrialIsClearedAndCostsNothing(GameTestHelper helper) {
        Player player = helper.makeMockPlayer();
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);

        GodDefinition aurex = RunicGodsDataManager.getGods()
                .get(new ResourceLocation(RunicGodsMod.MODID, "aurex"));
        helper.assertTrue(aurex != null, "no definition loaded for aurex");

        // A 0.2.0 save of a player who logged out mid-trial: the flag persisted,
        // the live record did not.
        data.load(stuckSave(2, System.currentTimeMillis() - 5_000L));

        helper.assertTrue(ApostasyTrialManager.classify(data, aurex, System.currentTimeMillis())
                        == ApostasyTrialManager.TrialRestore.RESTORED,
                "a complete record should be rebuilt, not cleared");

        // The restart case: the live record is gone and the phase is meaningless.
        data.load(stuckSave(0, System.currentTimeMillis() - 5_000L));
        helper.assertTrue(ApostasyTrialManager.classify(data, aurex, System.currentTimeMillis())
                        == ApostasyTrialManager.TrialRestore.ORPHANED,
                "a flag nothing can finish was treated as a live trial");
        helper.assertFalse(ApostasyTrialManager.isInTrial(player.getUUID()),
                "the live record cannot exist for a player who just logged in");

        WorshipService.clearTrialState(data);

        helper.assertFalse(data.isInApostasyTrial(), "the orphan flag survived the clear");
        helper.assertTrue("runic_gods:aurex".equals(data.getChosenGodId()),
                "clearing an orphan unbound the player");
        helper.assertTrue(data.getFavor() == 62.0f, "clearing an orphan cost the player favor");
        helper.assertTrue(data.getBlessingState() == BlessingState.ACTIVE,
                "clearing an orphan changed the blessing state");
        helper.assertTrue(ApostasyTrialManager.classify(data, aurex, System.currentTimeMillis())
                        == ApostasyTrialManager.TrialRestore.NONE,
                "the next login would clear the same orphan again");
        helper.succeed();
    }

    /** The persisted shape of a player stranded mid-trial, favor and all. */
    private static CompoundTag stuckSave(int phase, long phaseStartMs) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("SchemaVersion", PlayerDivinityData.CURRENT_SCHEMA);
        tag.putString("ChosenGodId", "runic_gods:aurex");
        tag.putFloat("Favor", 62.0f);
        tag.putString("BlessingState", BlessingState.ACTIVE.name());
        tag.putString("CurrentTier", DivineTier.EXALTED.name());
        tag.putString("LastAbandonedGodId", "runic_gods:aurex");
        tag.putBoolean("InApostasyTrial", true);
        tag.putInt("CurrentTrialPhase", phase);
        tag.putLong("TrialPhaseStartMs", phaseStartMs);
        return tag;
    }
}
