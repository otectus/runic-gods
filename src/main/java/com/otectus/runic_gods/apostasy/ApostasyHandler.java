package com.otectus.runic_gods.apostasy;

import net.minecraft.core.registries.BuiltInRegistries;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.animation.PlayerAnimationType;
import com.otectus.runic_gods.capability.BlessingState;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.capability.ScarData;
import com.otectus.runic_gods.compat.RunicGodsEvents;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.config.TrialLogoutPolicy;
import com.otectus.runic_gods.content.MonumentBlockEntity;
import com.otectus.runic_gods.content.RuinedIdolBlockEntity;
import com.otectus.runic_gods.data.ApostasyDefinition;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.effect.EffectProfileCache;
import com.otectus.runic_gods.network.DivineVfxPacket;
import com.otectus.runic_gods.network.ModNetwork;
import com.otectus.runic_gods.network.PlayerAnimationPacket;
import com.otectus.runic_gods.registry.ModBlocks;
import com.otectus.runic_gods.util.RunicIds;
import com.otectus.runic_gods.worship.FaithClock;
import com.otectus.runic_gods.worship.FaithPolicy;
import com.otectus.runic_gods.worship.WorshipCause;
import com.otectus.runic_gods.worship.WorshipRequest;
import com.otectus.runic_gods.worship.WorshipResult;
import com.otectus.runic_gods.worship.WorshipService;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Central handler for the apostasy process.
 * Orchestrates desecration, trials, scar application, and state transitions.
 */
public class ApostasyHandler {

    /** The items a monument accepts as the price of abandoning a god. */
    public static final TagKey<Item> APOSTASY_ITEMS = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "apostasy_items"));

    /**
     * Result of an apostasy operation.
     */
    public record ApostasyResult(boolean success, String messageKey, Object... messageArgs) {
        public static ApostasyResult ok(String messageKey, Object... args) {
            return new ApostasyResult(true, messageKey, args);
        }

        public static ApostasyResult error(String messageKey, Object... args) {
            return new ApostasyResult(false, messageKey, args);
        }
    }

    /** The definition behind a stored god id, bare 0.2 ids included. */
    @Nullable
    static GodDefinition resolveGod(@Nullable String godId) {
        return ApostasyTrialManager.resolve(godId);
    }

    private static boolean sameGod(@Nullable String a, @Nullable String b) {
        if (a == null || b == null) {
            return false;
        }
        return Objects.equals(RunicIds.tryResolve(a, RunicGodsMod.MODID).orElse(null),
                RunicIds.tryResolve(b, RunicGodsMod.MODID).orElse(null));
    }

    /**
     * Check if player can initiate apostasy.
     */
    public static ApostasyResult canInitiateApostasy(ServerPlayer player, MonumentBlockEntity monument) {
        // Check if apostasy is enabled
        if (!RunicGodsConfig.COMMON.allowApostasy.get()) {
            return ApostasyResult.error("runic_gods.apostasy.disabled");
        }

        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);

        // Check if player is bound
        if (!data.isBound()) {
            return ApostasyResult.error("runic_gods.apostasy.not_bound");
        }

        // Check if already in trial
        if (data.isInApostasyTrial() || (data.getTrial() != null && data.getTrial().status().live())) {
            return ApostasyResult.error("runic_gods.apostasy.already_in_trial");
        }
        if (data.getTrial() != null && data.getTrial().status() == TrialRecord.Status.RECOVERY_REQUIRED) {
            return ApostasyResult.error("runic_gods.trial.recovery_pending");
        }

        // Check if player owns this monument. An unowned monument has a null
        // owner, which the ownership test used to dereference.
        if (monument != null && monument.getOwner() != null
                && !monument.getOwner().equals(player.getUUID())) {
            return ApostasyResult.error("runic_gods.apostasy.not_your_monument");
        }

        // Check if monument matches player's god
        if (monument != null && data.getChosenGodId() != null && !sameGod(data.getChosenGodId(), monument.getGodId())) {
            return ApostasyResult.error("runic_gods.apostasy.wrong_monument");
        }

        // A god that is no longer defined cannot run a trial; releasing it is the way out.
        if (resolveGod(data.getChosenGodId()) == null) {
            return ApostasyResult.error("runic_gods.apostasy.missing_deity");
        }

        return ApostasyResult.ok("runic_gods.apostasy.can_proceed");
    }

    /**
     * Everything a departure will cost, shown before it is confirmed: the
     * god, the blessings that end, the trial and its finale, whether it may be
     * cancelled and what a logout does, the curse, the scar, the rebind
     * cooldown, and the gentler alternatives.
     */
    public static List<Component> preview(ServerPlayer player) {
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
        GodDefinition god = resolveGod(data.getChosenGodId());
        List<Component> lines = new ArrayList<>();
        if (god == null) {
            return lines;
        }
        FaithPolicy policy = FaithPolicy.current();
        String name = god.displayName();
        lines.add(Component.translatable("runic_gods.apostasy.preview.title", name).withStyle(ChatFormatting.RED));
        lines.add(Component.translatable("runic_gods.apostasy.preview.blessings",
                Component.translatable("runic_gods.tier." + data.getCurrentTier().name().toLowerCase(java.util.Locale.ROOT)),
                Math.round(data.getFavor())).withStyle(ChatFormatting.GRAY));

        if (RunicGodsConfig.SERVER.enableApostasyTrials.get()) {
            ApostasyDefinition.TrialDefinition trials = god.apostasy().trials();
            TrialFinale finale = ApostasyTrialManager.finaleFor(god);
            lines.add(Component.translatable("runic_gods.apostasy.preview.trial",
                    trials.phase1().durationSeconds(), trials.phase2().durationSeconds(),
                    trials.phase3().durationSeconds()).withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable("runic_gods.apostasy.preview.finale",
                    Component.translatable("runic_gods.trial.finale." + finale.key() + ".goal", name))
                    .withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable(policy.classicDepartures()
                    ? "runic_gods.apostasy.preview.rules.classic" : "runic_gods.apostasy.preview.rules.adventurer")
                    .withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable(ApostasyTrialManager.logoutPolicy() == TrialLogoutPolicy.FAIL
                    ? "runic_gods.apostasy.preview.logout.fail" : "runic_gods.apostasy.preview.logout.pause")
                    .withStyle(ApostasyTrialManager.logoutPolicy() == TrialLogoutPolicy.FAIL
                            ? ChatFormatting.RED : ChatFormatting.GRAY));
        } else {
            lines.add(Component.translatable("runic_gods.apostasy.preview.no_trial").withStyle(ChatFormatting.GRAY));
        }

        ApostasyDefinition.CurseDefinition curse = LatentCurseManager.effectiveCurse(god.apostasy().latentCurse(),
                policy.classicDepartures());
        long curseMs = policy.curseOverrideTicks() > 0L ? policy.curseOverrideTicks() * 50L : curse.getDurationMs();
        lines.add(Component.translatable("runic_gods.apostasy.preview.curse", FaithClock.describe(curseMs),
                curseEffects(curse), Math.round((curse.damageMultiplier() - 1f) * 100f)).withStyle(ChatFormatting.GRAY));
        ApostasyDefinition.ScarModifiers scar = god.apostasy().scarModifiers();
        lines.add(Component.translatable("runic_gods.apostasy.preview.scar",
                Math.round(scar.healthReduction() * 100f), Math.round(scar.xpPenaltyBase() * 100f),
                Math.round(scar.durabilityPenalty() * 100f)).withStyle(ChatFormatting.GRAY));
        long cooldownMs = policy.clock() == com.otectus.runic_gods.config.MaintenanceClock.ONLINE
                ? policy.faithCooldownTicks() * 50L : policy.faithCooldownMs();
        lines.add(Component.translatable("runic_gods.apostasy.preview.cooldown", FaithClock.describe(cooldownMs))
                .withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("runic_gods.apostasy.preview.alternatives", name).withStyle(ChatFormatting.GRAY));
        return lines;
    }

    private static Component curseEffects(ApostasyDefinition.CurseDefinition curse) {
        if (curse.effects().isEmpty()) {
            return Component.translatable("runic_gods.apostasy.preview.curse.none");
        }
        net.minecraft.network.chat.MutableComponent out = Component.empty();
        for (int i = 0; i < curse.effects().size(); i++) {
            ApostasyDefinition.CurseEffect effect = curse.effects().get(i);
            ResourceLocation id = ResourceLocation.tryParse(effect.effectId());
            var mobEffect = id == null ? null : net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.get(id);
            if (i > 0) out.append(", ");
            out.append(mobEffect == null ? Component.literal(effect.effectId()) : mobEffect.getDisplayName());
            if (effect.amplifier() > 0) out.append(" " + (effect.amplifier() + 1));
        }
        return out;
    }

    /**
     * Initiate the apostasy process. With trials enabled the trial is checked
     * first and the player is only marked as in one once it has started;
     * without them the departure completes at once.
     */
    public static ApostasyResult initiateApostasy(ServerPlayer player, MonumentBlockEntity monument) {
        ApostasyResult canProceed = canInitiateApostasy(player, monument);
        if (!canProceed.success()) {
            return canProceed;
        }

        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
        String godId = data.getChosenGodId();
        GodDefinition god = resolveGod(godId);
        if (god == null) {
            return ApostasyResult.error("runic_gods.apostasy.missing_deity");
        }

        if (RunicGodsConfig.SERVER.enableApostasyTrials.get()) {
            if (!ApostasyTrialManager.canRun(god)) {
                return ApostasyResult.error("runic_gods.trial.cannot_start");
            }
            remember(player, data, god, monument);
            player.sendSystemMessage(Component.translatable("runic_gods.apostasy.trial_starting"));
            if (ApostasyTrialManager.startTrials(player, god, monument) == null) {
                data.setLastAbandonedGodId(null);
                data.clearApostasyMonumentPos();
                return ApostasyResult.error("runic_gods.trial.cannot_start");
            }

            // Send apostasy trial start VFX and struggle animation
            ModNetwork.sendToPlayer(player, new DivineVfxPacket(
                    DivineVfxPacket.VfxType.APOSTASY_TRIAL_START,
                    player.getX(), player.getY(), player.getZ(),
                    "", 0));
            ModNetwork.sendToTrackingAndSelf(player, new PlayerAnimationPacket(
                    player.getUUID(), PlayerAnimationType.APOSTASY_STRUGGLE, PlayerAnimationPacket.Action.PLAY));

            RunicGodsMod.LOGGER.info("Player {} started apostasy trials for god {}",
                    player.getName().getString(), god.id());

            return ApostasyResult.ok("runic_gods.apostasy.trial_started");
        }
        remember(player, data, god, monument);
        return completeApostasy(player);
    }

    private static void remember(ServerPlayer player, PlayerDivinityData data, GodDefinition god,
                                 @Nullable MonumentBlockEntity monument) {
        data.setLastAbandonedGodId(god.id().toString());
        if (monument != null) {
            BlockPos pos = monument.getBlockPos();
            data.setApostasyMonumentPos(player.level().dimension().location().toString(),
                    pos.getX(), pos.getY(), pos.getZ());
        }
    }

    /**
     * Complete the apostasy process.
     * Applies scars, curses, and transitions to UNBOUND_COOLDOWN state.
     */
    public static ApostasyResult completeApostasy(ServerPlayer player) {
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
        String godId = data.getLastAbandonedGodId();
        if (godId == null) {
            godId = data.getChosenGodId();
        }

        if (godId == null) {
            return ApostasyResult.error("runic_gods.apostasy.no_god");
        }

        GodDefinition god = resolveGod(godId);
        if (god != null) {
            godId = god.id().toString();
        }
        ApostasyDefinition apostasyDef = god != null ? god.apostasy() : ApostasyDefinition.defaultDefinition();

        // Remove active effects
        EffectProfileCache.invalidate(player);

        // Apply scar
        applyScar(player, godId, apostasyDef);

        // Apply latent curse
        applyCurse(player, god);

        // The faith-change cooldown runs on the profile's clock: thirty minutes of
        // play under Adventurer, apostasyCooldownDays of real time under Classic.
        FaithClock.startFaithCooldown(data, FaithPolicy.current(), System.currentTimeMillis());

        // Clear trial state before the WorshipService sync so the client receives clean trial HUD state.
        data.setTrial(null);
        data.setInApostasyTrial(false);
        data.setCurrentTrialPhase(0);
        data.setTrialPhaseStartMs(0L);

        // Transition to UNBOUND_COOLDOWN through the transaction, which clears the
        // binding and the favor the state implies and strips the divine effects.
        WorshipService.submit(WorshipRequest.setState(
                player, WorshipCause.APOSTASY_SUCCESS, BlessingState.UNBOUND_COOLDOWN));

        // Transform monument to ruined idol
        transformMonumentToRuinedIdol(player, data);

        // Send message
        String godName = god != null ? god.displayName() : godId;
        player.sendSystemMessage(Component.translatable("runic_gods.apostasy.completed", godName));
        if (RunicGodsConfig.SERVER.returnEnabled.get()) {
            player.sendSystemMessage(Component.translatable("runic_gods.return.hint", godName)
                    .withStyle(ChatFormatting.GRAY));
        }

        // Send apostasy completion VFX
        ModNetwork.sendToPlayer(player, new DivineVfxPacket(
                DivineVfxPacket.VfxType.APOSTASY_COMPLETE,
                player.getX(), player.getY(), player.getZ(),
                "", 0));

        RunicGodsMod.LOGGER.info("Player {} completed apostasy from god {}",
                player.getName().getString(), godId);

        // Recompute scar effects
        ScarEffectHandler.recomputeScarEffects(player);
        com.otectus.runic_gods.capability.CapabilityHandler.syncToClient(player);

        // Fire event for mod compatibility (KubeJS, FTB Quests, etc.)
        NeoForge.EVENT_BUS.post(new RunicGodsEvents.ApostasyCompleteEvent(
                player, godId, data.getScarData().getScarCount()));

        return ApostasyResult.ok("runic_gods.apostasy.completed", godName);
    }

    /**
     * Handle apostasy trial failure.
     * Applies harsher penalties.
     */
    public static ApostasyResult failApostasy(ServerPlayer player) {
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
        String godId = data.getLastAbandonedGodId();
        if (godId == null) {
            godId = data.getChosenGodId();
        }

        GodDefinition god = resolveGod(godId);
        if (god != null) {
            godId = god.id().toString();
        }
        ApostasyDefinition apostasyDef = god != null ? god.apostasy() : ApostasyDefinition.defaultDefinition();

        // Apply harsher scar (1.5x penalties)
        ApostasyDefinition.ScarModifiers scars = apostasyDef.scarModifiers();
        ScarData.ScarRecord scar = new ScarData.ScarRecord(
                godId != null ? godId : "unknown",
                System.currentTimeMillis(),
                scars.healthReduction() * 1.5f,
                scars.xpPenaltyBase() * 1.5f,
                scars.deathPenaltyIncrease() * 1.5f,
                scars.luckReduction() * 1.5f,
                scars.durabilityPenalty() * 1.5f,
                1.5f,
                true,
                data.getClock().mode().name().toLowerCase(java.util.Locale.ROOT)
        );
        data.getScarData().addScar(scar);

        // Apply longer curse
        ApostasyDefinition.CurseDefinition curse = apostasyDef.latentCurse();
        FaithPolicy policy = FaithPolicy.current();
        FaithClock.startCurse(data, policy, (long) (curse.getDurationMs() * 1.5), System.currentTimeMillis());
        if (policy.curseOverrideTicks() > 0L && data.getClock().mode() == com.otectus.runic_gods.config.MaintenanceClock.ONLINE) {
            data.getClock().setCurseEnd(data.getClock().onlineTicks() + (long) (policy.curseOverrideTicks() * 1.5));
        }

        // Capture trial phase before clearing
        int failedPhase = data.getCurrentTrialPhase();

        // Clear trial state but keep bound (trial failed, you're still bound).
        // The curse belongs to the god the player stays with.
        data.setTrial(null);
        data.setInApostasyTrial(false);
        data.setCurrentTrialPhase(0);
        data.setTrialPhaseStartMs(0L);
        data.setLastAbandonedGodId(godId);
        data.clearApostasyMonumentPos();

        String godName = god != null ? god.displayName() : (godId != null ? godId : "Unknown");
        player.sendSystemMessage(Component.translatable("runic_gods.apostasy.trial_failed", godName));
        if (RunicGodsConfig.SERVER.atonementEnabled.get()) {
            player.sendSystemMessage(Component.translatable("runic_gods.atonement.hint",
                    RunicGodsConfig.SERVER.atonementCompletions.get()).withStyle(ChatFormatting.GRAY));
        }

        RunicGodsMod.LOGGER.info("Player {} failed apostasy trials, remains bound to {}",
                player.getName().getString(), godId);

        ScarEffectHandler.recomputeScarEffects(player);
        com.otectus.runic_gods.capability.CapabilityHandler.syncToClient(player);

        // Fire event for mod compatibility (KubeJS, FTB Quests, etc.)
        String finalGodId = godId;
        NeoForge.EVENT_BUS.post(new RunicGodsEvents.ApostasyFailedEvent(
                player, finalGodId != null ? finalGodId : "unknown", failedPhase));

        return ApostasyResult.ok("runic_gods.apostasy.trial_failed", godName);
    }

    /**
     * Force apostasy without trials (for debug/admin).
     */
    public static ApostasyResult forceApostasy(ServerPlayer player) {
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);

        if (!data.isBound()) {
            return ApostasyResult.error("runic_gods.apostasy.not_bound");
        }

        data.setLastAbandonedGodId(data.getChosenGodId());
        return completeApostasy(player);
    }

    /**
     * Lets go of a god whose definition is gone (content removed, a datapack
     * dropped): no trial, scar, curse or cooldown, and anything a broken trial
     * left behind is cleared. Works with apostasy disabled; a player may do it
     * themselves when {@code faithReleaseEnabled} allows, an operator always.
     */
    public static ApostasyResult releaseMissingDeity(ServerPlayer player, boolean operator) {
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
        if (!operator && !RunicGodsConfig.SERVER.faithReleaseEnabled.get()) {
            return ApostasyResult.error("runic_gods.faith.release.disabled");
        }
        if (data.getChosenGodId() == null) {
            return ApostasyResult.error("runic_gods.apostasy.not_bound");
        }
        if (resolveGod(data.getChosenGodId()) != null) {
            return ApostasyResult.error("runic_gods.faith.release.god_present");
        }
        String released = data.getChosenGodId();
        ApostasyTrialManager.recover(player, true);
        WorshipResult result = WorshipService.submit(WorshipRequest.unbind(player, WorshipCause.FAITH_RELEASE));
        if (!result.accepted()) {
            return ApostasyResult.error("runic_gods.faith.release.refused");
        }
        RunicGodsMod.LOGGER.info("Released {} from missing deity {} ({})", player.getName().getString(), released,
                operator ? "operator" : "player");
        return ApostasyResult.ok("runic_gods.faith.release.done", released);
    }

    private static void applyScar(ServerPlayer player, String godId, ApostasyDefinition apostasyDef) {
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
        ApostasyDefinition.ScarModifiers scars = apostasyDef.scarModifiers();

        ScarData.ScarRecord scar = new ScarData.ScarRecord(
                godId,
                System.currentTimeMillis(),
                scars.healthReduction(),
                scars.xpPenaltyBase(),
                scars.deathPenaltyIncrease(),
                scars.luckReduction(),
                scars.durabilityPenalty(),
                1.0f,
                true,
                data.getClock().mode().name().toLowerCase(java.util.Locale.ROOT)
        );

        data.getScarData().addScar(scar);

        player.sendSystemMessage(Component.translatable("runic_gods.scar.notification",
                data.getScarData().getScarCount()));
    }

    private static void applyCurse(ServerPlayer player, GodDefinition god) {
        // Use LatentCurseManager to apply the curse effects
        LatentCurseManager.applyCurse(player, god);
    }

    /**
     * Transform the monument at the stored position into a ruined idol.
     */
    private static void transformMonumentToRuinedIdol(ServerPlayer player, PlayerDivinityData data) {
        if (!data.hasApostasyMonumentPos()) {
            return;
        }

        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }

        String dimKey = data.getApostasyMonumentDimension();
        ResourceLocation dimensionId = ResourceLocation.tryParse(dimKey);
        ServerLevel level = dimensionId == null ? null
                : server.getLevel(ResourceKey.create(Registries.DIMENSION, dimensionId));
        if (level == null) {
            RunicGodsMod.LOGGER.warn("Could not find dimension {} for monument transformation", dimKey);
            data.clearApostasyMonumentPos();
            return;
        }

        BlockPos pos = new BlockPos(
                data.getApostasyMonumentX(),
                data.getApostasyMonumentY(),
                data.getApostasyMonumentZ()
        );

        if (!level.isLoaded(pos)) {
            RunicGodsMod.LOGGER.debug("Monument chunk at {} is not loaded, skipping transformation", pos);
            data.clearApostasyMonumentPos();
            return;
        }

        BlockEntity existingBe = level.getBlockEntity(pos);
        if (!(existingBe instanceof MonumentBlockEntity monument)) {
            // Monument was destroyed or replaced
            RunicGodsMod.LOGGER.debug("Monument at {} no longer exists, skipping transformation", pos);
            data.clearApostasyMonumentPos();
            return;
        }

        // Store monument data before replacing
        String originalGodId = monument.getGodId();
        java.util.UUID originalOwner = monument.getOwner();

        // Replace with ruined idol
        level.setBlock(pos, ModBlocks.RUINED_IDOL.get().defaultBlockState(), 3);

        // Initialize the ruined idol block entity
        BlockEntity newBe = level.getBlockEntity(pos);
        if (newBe instanceof RuinedIdolBlockEntity ruinedIdol) {
            ruinedIdol.setOriginalGodId(originalGodId);
            ruinedIdol.setOriginalOwner(originalOwner);
            ruinedIdol.setOriginalOwnerName(monument.getOwnerName());
            ruinedIdol.setDesecrationTimeMs(System.currentTimeMillis());
        }

        RunicGodsMod.LOGGER.info("Transformed monument at {} into ruined idol", pos);

        // Clear the stored position
        data.clearApostasyMonumentPos();
    }

    /** The name a stored god id is shown under: the definition's, or the raw id for a removed god. */
    public static String displayName(@Nullable String godId) {
        GodDefinition god = resolveGod(godId);
        if (god != null) {
            return god.displayName();
        }
        return godId == null ? "?" : godId;
    }

    /** A god definition snapshot lookup kept for callers outside the package. */
    @Nullable
    public static GodDefinition definition(@Nullable String godId) {
        return godId == null ? null : resolveGod(godId);
    }

    static boolean dataLoaded() {
        return !RunicGodsDataManager.getGods().isEmpty();
    }
}
