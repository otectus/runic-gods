package com.otectus.runic_gods.worship;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.capability.BlessingState;
import com.otectus.runic_gods.capability.CapabilityHandler;
import com.otectus.runic_gods.capability.DivineTier;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.compat.RunicGodsEvents;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.effect.EffectProfileCache;
import com.otectus.runic_gods.effect.OwnedEffectLedger;
import com.otectus.runic_gods.favor.FavorCalculator;
import com.otectus.runic_gods.prayer.PrayerManager;
import com.otectus.runic_gods.state.BlessingStateMachine;
import com.otectus.runic_gods.time.GameClock;
import com.otectus.runic_gods.time.ServerGameClock;
import com.otectus.runic_gods.util.RunicIds;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.MinecraftForge;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The one server-side path that may change a player's worship state.
 *
 * Every submission runs the same fixed order: validate the actor and cause,
 * settle elapsed time, apply the mutation, derive tier and blessing state,
 * reconcile effects, then persist, emit and sync. Validation happens entirely
 * before settlement, so a rejected transaction consumes nothing and leaves
 * every timestamp exactly as it found them.
 */
public final class WorshipService {

    private static final GameClock CLOCK = ServerGameClock.get();

    private WorshipService() {
    }

    /** Settle elapsed time and re-derive, without mutating anything else. */
    public static WorshipResult settle(ServerPlayer player, WorshipCause cause) {
        return submit(WorshipRequest.settle(player, cause));
    }

    public static WorshipResult submit(WorshipRequest request) {
        ServerPlayer actor = request.actor();
        if (actor == null) {
            return WorshipResult.rejected(WorshipRejection.of(WorshipRejection.Reason.NO_ACTOR));
        }
        if (actor.level().isClientSide()) {
            return WorshipResult.rejected(WorshipRejection.of(WorshipRejection.Reason.WRONG_SIDE));
        }

        // A dead player is removed about a second after dying, which invalidates its capabilities
        // until the respawn clone revives them. Settling then would work on a throwaway record:
        // the clock "converts" every interval and nothing it computes is kept.
        Optional<PlayerDivinityData> held = actor.getCapability(PlayerDivinityCapability.DIVINITY).resolve();
        if (held.isEmpty()) {
            return WorshipResult.rejected(WorshipRejection.of(WorshipRejection.Reason.NO_ACTOR));
        }
        PlayerDivinityData data = held.get();

        // --- 1. Validate. Nothing above this point has touched the capability. ---
        WorshipRejection rejection = validate(request, data);
        if (rejection != null) {
            RunicGodsMod.LOGGER.debug("Rejected {} transaction for {}: {}",
                    request.cause(), actor.getName().getString(), rejection.reason());
            return rejected(rejection, data);
        }

        long now = CLOCK.currentEpochMs();
        FaithPolicy policy = FaithPolicy.current();
        String oldGodId = data.getChosenGodId();
        String oldAbandonedGodId = data.getLastAbandonedGodId();
        float oldFavor = data.getFavor();
        DivineTier oldTier = data.getCurrentTier();
        BlessingState oldState = data.getBlessingState();

        // --- 2. Settle elapsed time before the mutation sees the favor. ---
        GodDefinition god = resolveGod(data.getChosenGodId());
        boolean praying = PrayerManager.hasValidActiveSession(actor);
        if (actor.getServer() != null) {
            FaithClock.sample(actor, data, praying, policy.pauseWhilePraying());
        }
        FaithClock.convertIfNeeded(data, god, policy, now);
        FavorSettlement.settle(data, god, now, praying, FavorSettlement.Policy.of(policy));

        // --- 3. Apply the mutation. ---
        boolean bindingEnds = request.resetProgress() || request.resetScars()
                || (request.targetGodId() != null && !request.targetGodId().equals(oldGodId))
                || request.targetState() == BlessingState.UNBOUND
                || request.targetState() == BlessingState.UNBOUND_COOLDOWN;
        if (bindingEnds && oldGodId != null) {
            // A contract's mark, vow terms, and ritual anchors/pacts belong to the binding that is ending.
            com.otectus.runic_gods.devotion.DevotionService.onBindingChanged(actor, data);
            data.getDevotion().endBinding();
            data.getRituals().endBinding();
        }
        applyMutation(request, data, god, now, policy);

        // --- 4. Derive tier and blessing state from the settled values. ---
        god = resolveGod(data.getChosenGodId());
        if (request.targetState() == null) {
            // An explicit operator state is authoritative; anything else re-derives.
            BlessingState derived = BlessingStateMachine.deriveState(data, god, now);
            if (derived != data.getBlessingState() && BlessingTransitions.isLegal(data.getBlessingState(), derived)) {
                data.setBlessingState(derived);
            }
        }
        data.setCurrentTier(deriveTier(data, god));
        String devotionGod = com.otectus.runic_gods.devotion.DevotionService.godKey(data);
        if (devotionGod != null && god != null) {
            data.getDevotion().mastery(devotionGod).noteTier(data.getCurrentTier());
            if (data.getCurrentTier() == DivineTier.EXALTED && oldFavor < god.favor().thresholds().ascendant()
                    && data.getFavor() >= god.favor().thresholds().ascendant()) {
                actor.sendSystemMessage(Component.translatable("runic_gods.feat.required", god.displayName())
                        .withStyle(net.minecraft.ChatFormatting.GOLD));
            }
        }

        // --- 5. Reconcile source-owned effects. ---
        boolean godChanged = !java.util.Objects.equals(data.getChosenGodId(), oldGodId);
        boolean effectsChanged = data.getCurrentTier() != oldTier || data.getBlessingState() != oldState || godChanged;
        // A datapack reload drops every cached profile, and nothing else would
        // rebuild it until the player's tier next moved. The settle cadence is
        // what makes reconciliation after a reload arrive on its own.
        if (effectsChanged || !EffectProfileCache.hasProfile(actor.getUUID())) {
            reconcileEffects(actor);
        }

        // --- 6. Persist, emit, sync. A settlement that changed nothing does not
        // earn a packet; the periodic cadence would otherwise sync every player
        // every few seconds for no reason.
        boolean changed = effectsChanged || data.getFavor() != oldFavor || godChanged;
        if (changed || !request.isSettleOnly()) {
            CapabilityHandler.syncToClient(actor);
        }
        List<String> events = plannedEvents(request.cause(), oldTier, data.getCurrentTier(), god != null);
        float prayerFavorGained = request.favorDelta() != null
                ? (request.favorDelta() > 0f && earnsGain(request.cause())
                    ? request.favorDelta() * (float) policy.favorGainMultiplier()
                    : request.favorDelta())
                : 0.0f;
        postEvents(actor, god, request, events, oldTier, data.getCurrentTier(), oldAbandonedGodId, prayerFavorGained);

        return new WorshipResult(
                oldGodId, data.getChosenGodId(),
                oldFavor, data.getFavor(),
                oldTier, data.getCurrentTier(),
                oldState, data.getBlessingState(),
                effectsChanged,
                events,
                FavorCalculator.graceRemainingMs(data, god, now),
                data.isInApostasyTrial(),
                Optional.empty());
    }

    /**
     * Brings the player's mob effects back in line with the committed state.
     * The profile applies and removes through {@link OwnedEffectLedger}, so a
     * beacon's buff, a drunk potion and another mod's effect are never removed
     * along with the mod's own - only what this mod applied is reconciled.
     */
    static void reconcileEffects(ServerPlayer player) {
        EffectProfileCache.recompute(player);
    }

    /**
     * The capability half of a death clone. God and favor are kept - dying is
     * not apostasy. A persisted trial record travels with the player (the
     * trial's own death rule has already run); a bare 0.2 trial flag with no
     * record describes a trial nothing can finish, so it is dropped.
     */
    public static void copyForDeathClone(PlayerDivinityData target, PlayerDivinityData source) {
        target.copyFrom(source);
        if (target.getTrial() == null) {
            clearTrialState(target);
        } else {
            target.setInApostasyTrial(target.getTrial().status().live());
        }
    }

    /**
     * Drops the trial - its record and its flags - and nothing else: the god,
     * the favor, the tier and the scars are all left where they were.
     */
    public static void clearTrialState(PlayerDivinityData data) {
        data.setTrial(null);
        data.setInApostasyTrial(false);
        data.setCurrentTrialPhase(0);
        data.setTrialPhaseStartMs(0L);
        data.clearApostasyMonumentPos();
    }

    /**
     * Which events a commit will post, in the order it posts them: the cause
     * first, then the consequence it produced.
     */
    public static List<String> plannedEvents(WorshipCause cause, DivineTier oldTier, DivineTier newTier, boolean bound) {
        List<String> events = new ArrayList<>(2);
        if (cause == WorshipCause.PRAYER) {
            events.add("PrayerCompleteEvent");
        }
        if (cause == WorshipCause.CURSE_EXPIRY) {
            events.add("CurseExpiredEvent");
        }
        if (bound && oldTier != newTier) {
            events.add("TierChangeEvent");
        }
        return events;
    }

    @Nullable
    static WorshipRejection validate(WorshipRequest request, PlayerDivinityData data) {
        if (request.favorDelta() != null && !Float.isFinite(request.favorDelta())) {
            return WorshipRejection.of(WorshipRejection.Reason.NON_FINITE_FAVOR);
        }
        if (request.favorAbsolute() != null && !Float.isFinite(request.favorAbsolute())) {
            return WorshipRejection.of(WorshipRejection.Reason.NON_FINITE_FAVOR);
        }
        if (request.targetGodId() != null && resolveGod(request.targetGodId()) == null) {
            return WorshipRejection.of(WorshipRejection.Reason.UNKNOWN_GOD, request.targetGodId());
        }
        if (data.isFutureSchema()) {
            return WorshipRejection.of(WorshipRejection.Reason.FUTURE_SCHEMA);
        }
        if (request.targetState() != null
                && !BlessingTransitions.isLegal(data.getBlessingState(), request.targetState())) {
            return WorshipRejection.of(WorshipRejection.Reason.ILLEGAL_TRANSITION,
                    data.getBlessingState().name(), request.targetState().name());
        }
        if ((request.markPrayer() || request.markOffering() || request.markMaintenance())
                && data.getChosenGodId() == null) {
            return WorshipRejection.of(WorshipRejection.Reason.NOT_BOUND);
        }
        return null;
    }

    private static void applyMutation(WorshipRequest request, PlayerDivinityData data,
                                      @Nullable GodDefinition god, long now, FaithPolicy policy) {
        if (request.resetScars()) {
            data.fullReset();
            data.advanceSettlement(now);
            return;
        }
        if (request.resetProgress()) {
            data.reset();
            data.advanceSettlement(now);
            return;
        }

        if (request.targetGodId() != null) {
            god = resolveGod(request.targetGodId());
            data.setChosenGodId(request.targetGodId());
            data.setFavor(0.0f);
            FaithClock.renewGrace(data, god, now);
            data.setLastPrayerEpochMs(0L);
            data.setLastFavorUpdateMs(now);
            data.advanceSettlement(now);
            data.getClock().setSettledOnline(data.getClock().onlineTicks());
            data.setApostasyCooldownEndMs(0L);
            data.getClock().setFaithCooldownEnd(0L);
            data.clearCurseDeadline();
            if (data.getBlessingState() == BlessingState.UNBOUND_COOLDOWN) {
                // Callers decide when a binding is allowed (BindingService waits out
                // the cooldown, a Return is exempt). Leaving the cooldown goes through
                // UNBOUND; the direct move is not a legal edge, and without this step
                // the new binding kept UNBOUND_COOLDOWN and never earned a tier.
                data.setBlessingState(BlessingState.UNBOUND);
            }
            if (BlessingTransitions.isLegal(data.getBlessingState(), BlessingState.ACTIVE)) {
                data.setBlessingState(BlessingState.ACTIVE);
            }
        }

        if (request.favorAbsolute() != null) {
            data.setFavor(FavorCalculator.clamp(request.favorAbsolute(), god));
            data.setLastFavorUpdateMs(now);
        }
        if (request.favorDelta() != null) {
            float delta = request.favorDelta();
            if (delta > 0f && earnsGain(request.cause())) {
                delta *= (float) policy.favorGainMultiplier();
            }
            BlessingStateMachine.Outcome outcome = request.markOffering()
                    ? BlessingStateMachine.onOfferingAccepted(data, god, delta)
                    : BlessingStateMachine.onPrayerCompleted(data, god, delta);
            data.setFavor(outcome.favor());
            data.setLastFavorUpdateMs(now);
            if (outcome.state() != data.getBlessingState()
                    && BlessingTransitions.isLegal(data.getBlessingState(), outcome.state())) {
                data.setBlessingState(outcome.state());
            }
        }

        boolean maintains = request.markOffering() || request.markMaintenance()
                || (request.markPrayer() && policy.prayerMaintains());
        if (maintains) {
            FaithClock.renewGrace(data, god, now);
            if (data.getBlessingState() == BlessingState.HALTED
                    && BlessingTransitions.isLegal(BlessingState.HALTED, BlessingState.ACTIVE)) {
                data.setBlessingState(BlessingState.ACTIVE);
            }
        }
        if (request.markPrayer()) {
            data.setLastPrayerEpochMs(now);
            data.getClock().markPrayer();
        }
        if (request.clearTrial()) {
            clearTrialState(data);
        }
        if (request.clearCurse()) {
            data.clearCurseDeadline();
            data.setLastAbandonedGodId(null);
        }
        if (request.targetState() != null) {
            data.setBlessingState(request.targetState());
            // Both unbound states imply no god and therefore no favor to hold.
            if (request.targetState() == BlessingState.UNBOUND
                    || request.targetState() == BlessingState.UNBOUND_COOLDOWN) {
                data.setChosenGodId(null);
                data.setFavor(0.0f);
            }
        }
    }

    /** Tier is always derived here and never trusted as an input. */
    private static DivineTier deriveTier(PlayerDivinityData data, @Nullable GodDefinition god) {
        BlessingState state = data.getBlessingState();
        if (god == null || state == BlessingState.UNBOUND || state == BlessingState.UNBOUND_COOLDOWN) {
            return DivineTier.NONE;
        }
        DivineTier tier = FavorCalculator.computeTier(god, data.getFavor());
        // The top threshold makes a player eligible; the god's feat makes them Ascendant.
        if (tier == DivineTier.ASCENDANT && !com.otectus.runic_gods.devotion.DevotionService.ascendantUnlocked(data, god)) {
            return DivineTier.EXALTED;
        }
        return tier;
    }

    private static void postEvents(ServerPlayer actor, @Nullable GodDefinition god, WorshipRequest request,
                                   List<String> events, DivineTier oldTier, DivineTier newTier,
                                   @Nullable String abandonedGodId, float prayerFavorGained) {
        for (String event : events) {
            if (event.equals("CurseExpiredEvent")) {
                MinecraftForge.EVENT_BUS.post(new RunicGodsEvents.CurseExpiredEvent(actor, abandonedGodId));
            } else if (event.equals("PrayerCompleteEvent")) {
                MinecraftForge.EVENT_BUS.post(new RunicGodsEvents.PrayerCompleteEvent(actor, god, prayerFavorGained));
            } else if (event.equals("TierChangeEvent")) {
                MinecraftForge.EVENT_BUS.post(new RunicGodsEvents.TierChangeEvent(actor, oldTier, newTier, god));
            }
        }
    }

    private static WorshipResult rejected(WorshipRejection rejection, PlayerDivinityData data) {
        return WorshipResult.rejected(rejection, data.getChosenGodId(), data.getFavor(),
                data.getCurrentTier(), data.getBlessingState(), data.isInApostasyTrial());
    }

    @Nullable
    private static GodDefinition resolveGod(@Nullable String godId) {
        if (godId == null) {
            return null;
        }
        return RunicIds.tryResolve(godId, RunicGodsMod.MODID)
                .map(id -> RunicGodsDataManager.getGods().get(id))
                .orElse(null);
    }

    /** Causes whose favor the world's gain multiplier scales; operator and API amounts are exact. */
    private static boolean earnsGain(WorshipCause cause) {
        return cause == WorshipCause.PRAYER || cause == WorshipCause.OFFERING || cause == WorshipCause.DEVOTION;
    }
}
