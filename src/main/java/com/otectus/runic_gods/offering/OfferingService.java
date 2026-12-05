package com.otectus.runic_gods.offering;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.animation.PlayerAnimationType;
import com.otectus.runic_gods.capability.DivineTier;
import com.otectus.runic_gods.capability.EvidenceLedger;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.compat.RunicGodsEvents;
import com.otectus.runic_gods.config.MaintenanceClock;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.content.MonumentBlockEntity;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.favor.FavorCalculator;
import com.otectus.runic_gods.monument.PendingConfirmation;
import com.otectus.runic_gods.network.DivineVfxPacket;
import com.otectus.runic_gods.network.ModNetwork;
import com.otectus.runic_gods.network.PlayerAnimationPacket;
import com.otectus.runic_gods.util.RunicIds;
import com.otectus.runic_gods.worship.FaithClock;
import com.otectus.runic_gods.worship.FaithPolicy;
import com.otectus.runic_gods.worship.WorshipRequest;
import com.otectus.runic_gods.worship.WorshipResult;
import com.otectus.runic_gods.worship.WorshipService;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * The one offering transaction: evaluate, preview, commit.
 *
 * A plain use offers exactly one accepted unit and commits at once, unless the
 * stack is protected (then it refuses and points at the deliberate gesture) or
 * the offering could only renew grace (then it explains that and asks for a
 * repeat). A sneak-use previews the whole held stack and commits on a repeat.
 *
 * Every commit evaluates again from the live hand. Nothing is consumed,
 * spent or recorded until the worship transaction has accepted the favor, and
 * then exactly the evaluated units leave the hand - any crafting remainder
 * (a bucket, a bottle) comes back to the player.
 */
public final class OfferingService {

    private OfferingService() {
    }

    // --- Gestures -------------------------------------------------------------

    public static void quickOffer(ServerPlayer player, MonumentBlockEntity monument,
                                  PendingConfirmation.MonumentToken token, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        OfferingEvaluation evaluation = evaluate(player, held, 1);
        if (evaluation.refused()) {
            PendingConfirmation.cancel(player, token, PendingConfirmation.Action.OFFERING);
            refuse(player, evaluation.refusal());
            return;
        }
        if (evaluation.protection() != null && protectValuables()) {
            PendingConfirmation.cancel(player, token, PendingConfirmation.Action.OFFERING);
            refuse(player, Component.translatable("runic_gods.offering.protected_quick", held.getHoverName(),
                    Component.translatable("runic_gods.offering.protection." + evaluation.protection().key())));
            return;
        }
        if (evaluation.maintenanceOnly()
                && !PendingConfirmation.confirm(player, token, PendingConfirmation.Action.OFFERING,
                detail(held, evaluation))) {
            sendPreview(player, held, evaluation);
            player.sendSystemMessage(Component.translatable("runic_gods.offering.confirm_quick")
                    .withStyle(ChatFormatting.GRAY));
            return;
        }
        Result result = commit(player, hand, 1);
        if (!result.successful()) {
            refuse(player, result.message());
        }
    }

    public static void bulkOffer(ServerPlayer player, MonumentBlockEntity monument,
                                 PendingConfirmation.MonumentToken token, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        int units = Math.min(held.getCount(), bulkLimit());
        OfferingEvaluation evaluation = evaluate(player, held, units);
        if (evaluation.refused()) {
            PendingConfirmation.cancel(player, token, PendingConfirmation.Action.OFFERING);
            refuse(player, evaluation.refusal());
            return;
        }
        if (!PendingConfirmation.confirm(player, token, PendingConfirmation.Action.OFFERING,
                detail(held, evaluation))) {
            sendPreview(player, held, evaluation);
            player.sendSystemMessage(Component.translatable("runic_gods.offering.confirm_bulk")
                    .withStyle(ChatFormatting.GRAY));
            return;
        }
        Result result = commit(player, hand, units);
        if (!result.successful()) {
            refuse(player, result.message());
        }
    }

    // --- Evaluation -------------------------------------------------------------

    /**
     * What offering up to {@code requestedUnits} units of {@code held} would do
     * right now. Reads the player, the god and the ledgers; writes nothing.
     */
    public static OfferingEvaluation evaluate(ServerPlayer player, ItemStack held, int requestedUnits) {
        long revision = RunicGodsDataManager.getSnapshot().generation();
        int requested = Math.max(0, Math.min(requestedUnits, held.getCount()));
        if (held.isEmpty() || requested <= 0) {
            return OfferingEvaluation.refuse(Component.translatable("runic_gods.offering.empty"), 0, revision);
        }
        if (OfferingProtection.neverOffer(held)) {
            return OfferingEvaluation.refuse(Component.translatable("runic_gods.offering.never",
                    held.getHoverName()), requested, revision);
        }
        PlayerDivinityData data = PlayerDivinityCapability.get(player).orElse(null);
        if (data == null) {
            return OfferingEvaluation.refuse(Component.translatable("runic_gods.offering.error"), requested, revision);
        }
        if (data.getChosenGodId() == null) {
            return OfferingEvaluation.refuse(Component.translatable("runic_gods.offering.not_bound"), requested, revision);
        }
        GodDefinition god = RunicIds.tryResolve(data.getChosenGodId(), RunicGodsMod.MODID)
                .map(id -> RunicGodsDataManager.getGods().get(id))
                .orElse(null);
        if (god == null) {
            return OfferingEvaluation.refuse(Component.translatable("runic_gods.offering.unknown_god"), requested, revision);
        }

        OfferingValidator validator = OfferingValidatorRegistry.getValidator(
                god.worship().offering().validator(), god.id());
        ItemStack sample = held.copyWithCount(requested);
        ValidationResult validation = validator.validate(sample, player, god);
        if (!validation.valid()) {
            return OfferingEvaluation.refuse(validation.message(), requested, revision);
        }
        double unit = validator.unitValue(sample, player, god);
        double minimum = Math.max(0.0, validator.minimumUnitValue());
        if (!Double.isFinite(unit) || unit <= 0.0 || unit < minimum) {
            return OfferingEvaluation.refuse(Component.translatable("runic_gods.offering.worthless",
                    held.getHoverName(), god.displayName()), requested, revision);
        }

        // Evidence bounds the units first: one credit of each kind per unit.
        OfferingEvaluation.Limit limit = held.getCount() > requested
                ? OfferingEvaluation.Limit.BULK_LIMIT : OfferingEvaluation.Limit.NONE;
        int bound = requested;
        String itemId = itemId(held);
        for (EvidenceLedger.Kind kind : validator.evidenceKinds()) {
            int credits = data.getEvidence().credits(kind, itemId);
            if (credits < bound) {
                bound = credits;
                limit = OfferingEvaluation.Limit.EVIDENCE;
            }
        }
        if (bound <= 0) {
            return OfferingEvaluation.refuse(Component.translatable("runic_gods.offering.error"), requested, revision);
        }

        // Then the category ledger: each unit is worth a little less than the last.
        LedgerClock clock = LedgerClock.of(data);
        String category = validator.categoryOf(sample);
        boolean diminishing = god.worship().offering().diminishingReturns();
        double factor = diminishing ? Math.max(0.05, Math.min(1.0, validator.diminishingFactor())) : 1.0;
        double count = diminishing
                ? data.getOfferingLedger().count(OfferingLedger.key(god.id().toString(), category), clock.now(), clock.halfLife())
                : 0.0;
        OfferingLedger.Valuation valuation = OfferingLedger.value(count, bound, unit, factor, minimum);
        if (valuation.accepted() <= 0) {
            long recovery = OfferingLedger.recoveryTime(count, unit, factor, minimum, clock.halfLife());
            if (recovery == Long.MAX_VALUE) {
                return OfferingEvaluation.refuse(Component.translatable("runic_gods.offering.worthless",
                        held.getHoverName(), god.displayName()), requested, revision);
            }
            return OfferingEvaluation.refuse(Component.translatable("runic_gods.offering.exhausted",
                    god.displayName(), FaithClock.describe(recovery * clock.msPerUnit()),
                    FaithClock.clockLabel(data)), requested, revision);
        }
        int accepted = valuation.accepted();
        if (accepted < bound) {
            limit = OfferingEvaluation.Limit.EXHAUSTED;
        }

        // Finally the cap: never take units whose favor would have nowhere to go.
        double multiplier = FaithPolicy.current().favorGainMultiplier();
        double headroom = FavorCalculator.maxFavor(god) - data.getFavor();
        boolean maintenanceOnly = headroom <= 1.0e-4 || multiplier <= 0.0;
        if (maintenanceOnly) {
            if (accepted > 1) {
                limit = OfferingEvaluation.Limit.FAVOR_CAP;
            }
            accepted = 1;
        } else {
            int needed = OfferingLedger.unitsToReach(count, accepted, unit, factor, headroom / multiplier);
            if (needed < accepted) {
                accepted = needed;
                limit = OfferingEvaluation.Limit.FAVOR_CAP;
            }
        }
        float favor = (float) OfferingLedger.value(count, accepted, unit, factor, minimum).total();
        float gain = maintenanceOnly ? 0f : (float) Math.min(favor * multiplier, headroom);

        ItemStack remainder = held.hasCraftingRemainingItem()
                ? held.copyWithCount(1).getCraftingRemainingItem() : ItemStack.EMPTY;
        long graceMs = data.getClock().mode() == MaintenanceClock.ONLINE
                ? FaithClock.adventurerGraceTicks(god) * 50L : FaithClock.classicGraceMs(god);

        return new OfferingEvaluation(null, god, held.copyWithCount(accepted), requested, accepted, limit,
                favor, gain, (float) (unit * accepted), maintenanceOnly, graceMs,
                validator.evidenceKinds(), category, count, remainder,
                OfferingProtection.protectedReason(held), revision);
    }

    // --- Commit -------------------------------------------------------------------

    /**
     * Evaluates again from the live hand and, if the god still accepts, commits
     * exactly that evaluation. A cancelled, rejected or changed offering leaves
     * the hand, the evidence, the ledger and every timestamp as they were.
     */
    public static Result commit(ServerPlayer player, InteractionHand hand, int requestedUnits) {
        ItemStack live = player.getItemInHand(hand);
        OfferingEvaluation evaluation = evaluate(player, live, requestedUnits);
        if (evaluation.refused()) {
            return Result.fail(evaluation.refusal());
        }
        GodDefinition god = evaluation.god();
        PlayerDivinityData data = PlayerDivinityCapability.get(player).orElse(null);
        if (god == null || data == null) {
            return Result.fail(Component.translatable("runic_gods.offering.error"));
        }
        int accepted = evaluation.accepted();
        String originalId = itemId(live);
        int originalCount = live.getCount();

        // Listeners see a copy, so moving or editing it cannot touch the hand.
        RunicGodsEvents.OfferingEvent.Pre pre = new RunicGodsEvents.OfferingEvent.Pre(
                player, god, evaluation.offered().copy(), evaluation.favor());
        if (MinecraftForge.EVENT_BUS.post(pre)) {
            return Result.fail(Component.translatable("runic_gods.offering.cancelled"));
        }
        float favor = pre.getFavorValue();
        if (!Float.isFinite(favor) || favor < 0f) {
            RunicGodsMod.LOGGER.warn("An OfferingEvent.Pre listener set an invalid favor value {} for {}; offering refused",
                    favor, player.getName().getString());
            return Result.fail(Component.translatable("runic_gods.offering.error"));
        }
        favor = Math.min(favor, FavorCalculator.maxFavor(god));

        // A listener may have changed the inventory: the live hand must still hold the units.
        ItemStack hand2 = player.getItemInHand(hand);
        if (hand2.getCount() < accepted || !ItemStack.isSameItemSameTags(hand2, evaluation.offered())) {
            return Result.fail(Component.translatable("runic_gods.offering.changed"));
        }

        WorshipResult result = WorshipService.submit(WorshipRequest.offering(player, favor));
        if (!result.accepted()) {
            return Result.fail(result.rejection()
                    .map(rejection -> rejection.message())
                    .orElse(Component.translatable("runic_gods.offering.error")));
        }

        // Accepted: spend the evidence, count the units, take exactly them.
        for (EvidenceLedger.Kind kind : evaluation.evidence()) {
            data.getEvidence().spend(kind, originalId, accepted);
        }
        if (god.worship().offering().diminishingReturns()) {
            LedgerClock clock = LedgerClock.of(data);
            data.getOfferingLedger().record(OfferingLedger.key(god.id().toString(), evaluation.category()),
                    accepted, clock.now(), clock.halfLife());
        }
        ItemStack taken = hand2.copyWithCount(accepted);
        Component takenName = taken.getHoverName();
        hand2.shrink(accepted);
        returnRemainders(player, evaluation.remainderPerUnit(), accepted);

        feedback(player, god, data, evaluation, favor, takenName, result);

        // Posted only after the commit succeeded, so a listener never sees an
        // offering that never happened.
        MinecraftForge.EVENT_BUS.post(new RunicGodsEvents.OfferingEvent.Post(player, god, taken.copy(), favor));

        RunicGodsMod.LOGGER.info("Player {} offered {} x{} (of {} held) to {}: {} favor submitted, favor now {}",
                player.getName().getString(), originalId, accepted, originalCount, god.id(),
                String.format("%.2f", favor), String.format("%.2f", data.getFavor()));
        return Result.success(Component.translatable("runic_gods.offering.accepted", god.displayName(), takenName),
                favor, accepted);
    }

    public record Result(boolean successful, Component message, float favorGained, int consumed) {
        public static Result success(Component message, float favorGained, int consumed) {
            return new Result(true, message, favorGained, consumed);
        }

        public static Result fail(Component message) {
            return new Result(false, message, 0f, 0);
        }
    }

    // --- Presentation ------------------------------------------------------------

    /** The preview: count, item, favor, value after recent offerings, grace, and any limit. */
    public static void sendPreview(ServerPlayer player, ItemStack held, OfferingEvaluation evaluation) {
        GodDefinition god = evaluation.god();
        if (god == null) {
            return;
        }
        PlayerDivinityData data = PlayerDivinityCapability.get(player).orElse(null);
        Component clock = data == null ? Component.empty() : FaithClock.clockLabel(data);
        player.sendSystemMessage(Component.translatable("runic_gods.offering.preview",
                evaluation.accepted(), held.getHoverName(), god.displayName(),
                String.format("%.1f", evaluation.favorGain())).withStyle(ChatFormatting.GOLD));
        if (evaluation.diminished()) {
            player.sendSystemMessage(Component.translatable("runic_gods.offering.preview.diminished",
                    String.format("%.0f", evaluation.valuePercent())).withStyle(ChatFormatting.GRAY));
        }
        Component grace = FaithClock.describe(evaluation.graceRenewalMs());
        player.sendSystemMessage((evaluation.maintenanceOnly()
                ? Component.translatable("runic_gods.offering.preview.maintenance_only", grace, clock)
                : Component.translatable("runic_gods.offering.preview.maintenance", grace, clock))
                .withStyle(ChatFormatting.GRAY));
        if (evaluation.limit() != OfferingEvaluation.Limit.NONE) {
            player.sendSystemMessage(Component.translatable("runic_gods.offering.preview.limit."
                            + evaluation.limit().name().toLowerCase(java.util.Locale.ROOT),
                    evaluation.accepted(), held.getCount()).withStyle(ChatFormatting.GRAY));
        }
        if (evaluation.evidenceCost() > 0) {
            player.sendSystemMessage(Component.translatable("runic_gods.offering.preview.evidence",
                    evaluation.evidenceCost()).withStyle(ChatFormatting.GRAY));
        }
        if (!evaluation.remainderPerUnit().isEmpty()) {
            player.sendSystemMessage(Component.translatable("runic_gods.offering.preview.remainder",
                    evaluation.accepted() * evaluation.remainderPerUnit().getCount(),
                    evaluation.remainderPerUnit().getHoverName()).withStyle(ChatFormatting.GRAY));
        }
        if (evaluation.protection() != null) {
            player.sendSystemMessage(Component.translatable("runic_gods.offering.preview.protected",
                    Component.translatable("runic_gods.offering.protection." + evaluation.protection().key()))
                    .withStyle(ChatFormatting.YELLOW));
        }
    }

    private static void feedback(ServerPlayer player, GodDefinition god, PlayerDivinityData data,
                                 OfferingEvaluation evaluation, float favor, Component takenName,
                                 WorshipResult result) {
        float gained = Math.max(0f, result.newFavor() - result.oldFavor());
        Component message;
        if (evaluation.maintenanceOnly() || gained <= 0f) {
            message = Component.translatable("runic_gods.offering.favor_full", god.displayName(),
                    FaithClock.describe(evaluation.graceRenewalMs()), FaithClock.clockLabel(data));
        } else if (evaluation.diminished()) {
            message = Component.translatable("runic_gods.offering.favor_gained_diminished",
                    god.displayName(), String.format("%.1f", gained), String.format("%.1f", data.getFavor()),
                    String.format("%.0f", evaluation.valuePercent()));
        } else {
            message = Component.translatable("runic_gods.offering.favor_gained",
                    god.displayName(), String.format("%.1f", gained), String.format("%.1f", data.getFavor()));
        }
        player.displayClientMessage(message, true);

        String domain = god.divineDomain();
        ModNetwork.sendToPlayer(player, new DivineVfxPacket(
                DivineVfxPacket.VfxType.OFFERING_ACCEPTED,
                player.getX(), player.getY(), player.getZ(),
                domain, (int) Math.min(1000, Math.max(1f, favor * 10f))));
        ModNetwork.sendToTrackingAndSelf(player, new PlayerAnimationPacket(
                player.getUUID(), PlayerAnimationType.OFFERING_PRESENT, PlayerAnimationPacket.Action.PLAY));

        DivineTier previousTier = result.oldTier();
        DivineTier newTier = result.newTier();
        if (newTier.getLevel() > previousTier.getLevel()) {
            ModNetwork.sendToPlayer(player, new DivineVfxPacket(
                    DivineVfxPacket.VfxType.TIER_UP,
                    player.getX(), player.getY(), player.getZ(),
                    domain, newTier.getLevel()));
            ModNetwork.sendToTrackingAndSelf(player, new PlayerAnimationPacket(
                    player.getUUID(), PlayerAnimationType.TIER_UP_CELEBRATE, PlayerAnimationPacket.Action.PLAY));
            player.sendSystemMessage(Component.translatable(
                            "runic_gods.tier.advanced", newTier.getTierKey())
                    .withStyle(style -> style.withColor(0xFFD700)));
        }
    }

    private static void refuse(ServerPlayer player, Component message) {
        player.displayClientMessage(message.copy().withStyle(ChatFormatting.RED), true);
    }

    /**
     * What a confirmation promises: the exact item, its data, and the units.
     * Any change to the held stack or to what the god would take starts over.
     */
    private static String detail(ItemStack held, OfferingEvaluation evaluation) {
        return itemId(held) + "#" + (held.getTag() == null ? 0 : held.getTag().hashCode())
                + "x" + evaluation.accepted() + "/" + evaluation.requested();
    }

    private static void returnRemainders(ServerPlayer player, ItemStack perUnit, int units) {
        if (perUnit.isEmpty() || units <= 0) {
            return;
        }
        if (perUnit.isStackable()) {
            int total = perUnit.getCount() * units;
            while (total > 0) {
                int batch = Math.min(total, perUnit.getMaxStackSize());
                ItemHandlerHelper.giveItemToPlayer(player, perUnit.copyWithCount(batch));
                total -= batch;
            }
        } else {
            for (int i = 0; i < units; i++) {
                ItemHandlerHelper.giveItemToPlayer(player, perUnit.copy());
            }
        }
    }

    static String itemId(ItemStack stack) {
        return String.valueOf(ForgeRegistries.ITEMS.getKey(stack.getItem()));
    }

    private static boolean protectValuables() {
        try {
            return RunicGodsConfig.SERVER.protectValuables.get();
        } catch (RuntimeException e) {
            return true;
        }
    }

    private static int bulkLimit() {
        try {
            return RunicGodsConfig.SERVER.bulkOfferMaxUnits.get();
        } catch (RuntimeException e) {
            return 64;
        }
    }

    /**
     * The categories this player has recently offered to {@code god}, with
     * their decayed counts, for the status screen.
     */
    public static java.util.Map<String, Double> ledgerSnapshot(PlayerDivinityData data, GodDefinition god) {
        LedgerClock clock = LedgerClock.of(data);
        String prefix = OfferingLedger.key(god.id().toString(), "");
        java.util.Map<String, Double> out = new java.util.LinkedHashMap<>();
        data.getOfferingLedger().snapshot(clock.now(), clock.halfLife()).forEach((key, count) -> {
            if (key.startsWith(prefix) && count > 0.01) {
                out.put(key.substring(prefix.length()), count);
            }
        });
        return out;
    }

    /** What the next unit of a category offered {@code count} times recently is worth, as a share of a fresh one. */
    public static double nextUnitShare(GodDefinition god, double count) {
        if (!god.worship().offering().diminishingReturns()) {
            return 1.0;
        }
        OfferingValidator validator = OfferingValidatorRegistry.getValidator(god.worship().offering().validator(), god.id());
        double factor = Math.max(0.05, Math.min(1.0, validator.diminishingFactor()));
        return Math.pow(factor, count);
    }

    /**
     * The offering ledger's clock: online ticks with a half-life in minutes of
     * play, or epoch milliseconds with a half-life in real hours, following the
     * player's own maintenance clock.
     */
    record LedgerClock(long now, long halfLife, long msPerUnit) {
        static LedgerClock of(PlayerDivinityData data) {
            if (data.getClock().mode() == MaintenanceClock.ONLINE) {
                int minutes;
                try {
                    minutes = RunicGodsConfig.SERVER.adventurerHalfLifeMinutes.get();
                } catch (RuntimeException e) {
                    minutes = 60;
                }
                return new LedgerClock(data.getClock().onlineTicks(), minutes * 1200L, 50L);
            }
            int hours;
            try {
                hours = RunicGodsConfig.SERVER.classicHalfLifeHours.get();
            } catch (RuntimeException e) {
                hours = 12;
            }
            return new LedgerClock(System.currentTimeMillis(), hours * 3_600_000L, 1L);
        }
    }
}
