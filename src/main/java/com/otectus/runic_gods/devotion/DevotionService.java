package com.otectus.runic_gods.devotion;

import net.minecraft.core.registries.BuiltInRegistries;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.capability.BlessingState;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.compat.RunicGodsEvents;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.data.CompiledGod;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.util.RunicIds;
import com.otectus.runic_gods.worship.FaithClock;
import com.otectus.runic_gods.worship.WorshipCause;
import com.otectus.runic_gods.worship.WorshipRequest;
import com.otectus.runic_gods.worship.WorshipResult;
import com.otectus.runic_gods.worship.WorshipService;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * The devotion transaction: objectives progressing from ordinary play,
 * contracts begun on request, the optional vow, and the Ascendant feat.
 *
 * Handlers in {@link DevotionEvents} decide what an event means for which
 * objective type; this class owns the accounting (windows, cooldowns, limits,
 * category diminishing returns), the favor commit through
 * {@link WorshipService}, the messages, and the API events. Objectives and
 * vows run on the online clock; contracts are short timed tasks on server game
 * ticks, so a stalled server cannot fast-forward one.
 */
public final class DevotionService {

    /** Each recent completion in a category is worth this fraction of the one before. */
    static final double CATEGORY_FACTOR = 0.75;
    /** A completion is never worth less than this share of its authored favor. */
    static final double CATEGORY_FLOOR = 0.25;

    private DevotionService() {
    }

    // --- Definitions --------------------------------------------------------------

    /** The canonical id of the player's god, or null when unbound. */
    @Nullable
    public static String godKey(PlayerDivinityData data) {
        String raw = data.getChosenGodId();
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        return RunicIds.tryResolve(raw, RunicGodsMod.MODID).map(ResourceLocation::toString).orElse(raw);
    }

    public static DevotionDefinition definition(@Nullable String godKey) {
        if (godKey == null) {
            return DevotionDefinition.NONE;
        }
        ResourceLocation id = ResourceLocation.tryParse(godKey);
        CompiledGod compiled = id == null ? null : RunicGodsDataManager.getCompiled(id);
        return compiled == null ? DevotionDefinition.NONE : compiled.devotion();
    }

    /** Bound, worshipping and allowed to progress. */
    public static boolean participating(PlayerDivinityData data) {
        if (!enabled() || data.isFutureSchema() || data.getChosenGodId() == null) {
            return false;
        }
        BlessingState state = data.getBlessingState();
        return state == BlessingState.ACTIVE || state == BlessingState.HALTED;
    }

    /**
     * The objectives this player works on right now: the god's declared ones,
     * each replaced by its fallback where this world lacks what it needs, minus
     * any the operator disabled.
     */
    public static List<ObjectiveSpec> activeObjectives(ServerPlayer player, DevotionDefinition definition) {
        List<ObjectiveSpec> active = new ArrayList<>();
        List<? extends String> disabled = disabledObjectives();
        for (ObjectiveSpec spec : definition.objectives()) {
            ObjectiveSpec effective = spec;
            if (spec.requires() != null && !requirementMet(player, spec.requires())) {
                effective = spec.fallback();
            }
            if (effective != null && !disabled.contains(effective.key()) && !disabled.contains(spec.key())) {
                active.add(effective);
            }
        }
        return active;
    }

    /** The declared objective a (possibly fallback) spec stands in for. */
    static ObjectiveSpec declaredFor(DevotionDefinition definition, ObjectiveSpec spec) {
        for (ObjectiveSpec declared : definition.objectives()) {
            if (declared == spec || declared.fallback() == spec) {
                return declared;
            }
        }
        return spec;
    }

    static boolean requirementMet(ServerPlayer player, String requirement) {
        if ("inventory_drops".equals(requirement)) {
            // Graves, corpse containers and keepInventory leave no dropped belongings to recover.
            return !player.serverLevel().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)
                    && !ModList.get().isLoaded("tombstone")
                    && !ModList.get().isLoaded("gravestone")
                    && !ModList.get().isLoaded("corpse")
                    && !ModList.get().isLoaded("yigd");
        }
        return false;
    }

    // --- Progress from ordinary play ------------------------------------------------

    /**
     * Offers progress to every active objective of {@code type} that
     * {@code filter} accepts. {@code key} identifies what was done (a category,
     * an item, a plot) for distinct and per-kind accounting.
     */
    public static void progress(ServerPlayer player, ObjectiveType type, String key, int amount,
                                Predicate<ObjectiveSpec> filter) {
        progress(player, type, spec -> filter.test(spec) ? key : null, amount);
    }

    /**
     * Offers progress to every active objective of {@code type}; {@code keyFor}
     * names what was done for that objective, or null when it does not count.
     */
    public static void progress(ServerPlayer player, ObjectiveType type,
                                java.util.function.Function<ObjectiveSpec, String> keyFor, int amount) {
        PlayerDivinityData data = PlayerDivinityCapability.get(player).orElse(null);
        if (data == null || !participating(data)) {
            return;
        }
        DevotionDefinition definition = definition(godKey(data));
        long now = data.getClock().onlineTicks();
        for (ObjectiveSpec spec : activeObjectives(player, definition)) {
            if (spec.type() != type) {
                continue;
            }
            String key = keyFor.apply(spec);
            if (key == null) {
                continue;
            }
            ObjectiveProgress progress = data.getDevotion().progress(spec.key());
            ObjectiveProgress.Offer result = progress.offer(key, amount, distinct(spec), perKeyCap(spec), now, spec);
            settleOffer(player, data, definition, spec, progress, result);
        }
    }

    /** Fractional progress (healing points); converted to whole units as they accrue. */
    public static void progressPartial(ServerPlayer player, ObjectiveType type, String key, double amount) {
        PlayerDivinityData data = PlayerDivinityCapability.get(player).orElse(null);
        if (data == null || !participating(data) || !(amount > 0.0)) {
            return;
        }
        DevotionDefinition definition = definition(godKey(data));
        long now = data.getClock().onlineTicks();
        for (ObjectiveSpec spec : activeObjectives(player, definition)) {
            if (spec.type() != type) {
                continue;
            }
            ObjectiveProgress progress = data.getDevotion().progress(spec.key());
            int before = progress.progress();
            ObjectiveProgress.Offer result = progress.offerPartial(key, amount, perKeyCap(spec), now, spec);
            if (result == ObjectiveProgress.Offer.COUNTED && progress.progress() == before) {
                continue;
            }
            settleOffer(player, data, definition, spec, progress, result);
        }
    }

    /** The progress record of an active objective, for handlers that keep type-specific state. */
    @Nullable
    public static ObjectiveProgress progressFor(ServerPlayer player, ObjectiveType type) {
        PlayerDivinityData data = PlayerDivinityCapability.get(player).orElse(null);
        if (data == null || !participating(data)) {
            return null;
        }
        for (ObjectiveSpec spec : activeObjectives(player, definition(godKey(data)))) {
            if (spec.type() == type) {
                return data.getDevotion().progress(spec.key());
            }
        }
        return null;
    }

    /** The first active objective of a type, for handlers that read its parameters. */
    @Nullable
    public static ObjectiveSpec activeSpec(ServerPlayer player, ObjectiveType type) {
        PlayerDivinityData data = PlayerDivinityCapability.get(player).orElse(null);
        if (data == null || !participating(data)) {
            return null;
        }
        for (ObjectiveSpec spec : activeObjectives(player, definition(godKey(data)))) {
            if (spec.type() == type) {
                return spec;
            }
        }
        return null;
    }

    private static void settleOffer(ServerPlayer player, PlayerDivinityData data, DevotionDefinition definition,
                                    ObjectiveSpec spec, ObjectiveProgress progress, ObjectiveProgress.Offer result) {
        if (result != ObjectiveProgress.Offer.COUNTED) {
            if (result == ObjectiveProgress.Offer.COOLDOWN || result == ObjectiveProgress.Offer.LIMITED) {
                hintBlocked(player, data, spec, progress, result);
            }
            return;
        }
        if (completionReady(spec, progress)) {
            complete(player, data, definition, spec, progress, false, null);
        } else {
            player.displayClientMessage(Component.translatable("runic_gods.devotion.progress",
                    DevotionText.god(godKey(data)), DevotionText.name(spec), progress.progress(), spec.goal())
                    .withStyle(ChatFormatting.AQUA), true);
        }
    }

    private static boolean completionReady(ObjectiveSpec spec, ObjectiveProgress progress) {
        if (!progress.reached(spec)) {
            return false;
        }
        if (spec.type() == ObjectiveType.PLANT_HABITAT) {
            return progress.kinds().size() >= spec.intParam("kinds", 3);
        }
        return true;
    }

    /** At most once a minute per objective, so a blocked objective explains itself without spamming. */
    private static void hintBlocked(ServerPlayer player, PlayerDivinityData data, ObjectiveSpec spec,
                                    ObjectiveProgress progress, ObjectiveProgress.Offer result) {
        long now = data.getClock().onlineTicks();
        CompoundTag scratch = progress.scratch();
        if (now - scratch.getLong("LastHint") < 1200L && scratch.contains("LastHint")) {
            return;
        }
        scratch.putLong("LastHint", now);
        Component message = result == ObjectiveProgress.Offer.COOLDOWN
                ? Component.translatable("runic_gods.devotion.cooling", DevotionText.name(spec),
                FaithClock.describeTicks(progress.cooldownEnd() - now))
                : Component.translatable("runic_gods.devotion.limited", DevotionText.name(spec));
        player.displayClientMessage(message.copy().withStyle(ChatFormatting.GRAY), true);
    }

    static boolean distinct(ObjectiveSpec spec) {
        return switch (spec.type()) {
            case CRAFT_CATEGORY, ENCHANT_CATEGORY, BREW_DISTINCT, AFFLICT_DISTINCT, VARIED_TRADES, RISK_KILLS,
                 HARVEST_REPLANT, PLANT_HABITAT, MEMORIAL -> true;
            case DISTINCT_KILLS -> spec.boolParam("distinct", false);
            case REPAIR -> spec.boolParam("distinct", true);
            default -> false;
        };
    }

    static int perKeyCap(ObjectiveSpec spec) {
        return switch (spec.type()) {
            case DISTINCT_KILLS -> spec.intParam("per_type_cap", 0);
            case HEAL_ALLIES -> spec.intParam("per_target_cap", 10);
            case SETTLEMENT_DEFENSE -> 0;
            default -> 0;
        };
    }

    // --- Completion ------------------------------------------------------------------

    /**
     * Grants one completion: favor diminished by recent completions in the same
     * category, a renewal of grace, mastery, cooldown, message and API event.
     */
    static void complete(ServerPlayer player, PlayerDivinityData data, DevotionDefinition definition,
                         ObjectiveSpec spec, ObjectiveProgress progress, boolean contract,
                         @Nullable DevotionState.Contract finished) {
        String god = godKey(data);
        long now = data.getClock().onlineTicks();
        long halfLife = categoryHalfLife();
        String categoryKey = com.otectus.runic_gods.offering.OfferingLedger.key(god, spec.category());
        double recent = data.getDevotion().categories().count(categoryKey, now, halfLife);
        double baseFavor = spec.type() == ObjectiveType.WAGER
                ? spec.doubleParam("payout", spec.favor()) : spec.favor();
        float reward = (float) (baseFavor * Math.max(CATEGORY_FLOOR, Math.pow(CATEGORY_FACTOR, recent)));
        if (finished != null && finished.data.contains("RewardMultiplier")) {
            reward *= (float) finished.data.getDouble("RewardMultiplier");
        }
        data.getDevotion().categories().record(categoryKey, 1.0, now, halfLife);
        progress.markCompleted(now, spec);
        ObjectiveSpec declared = declaredFor(definition, spec);
        Mastery mastery = data.getDevotion().mastery(god);
        mastery.objectiveCompleted(declared.id());
        if (contract) {
            mastery.contractCompleted();
        }

        WorshipResult result = WorshipService.submit(WorshipRequest.devotion(player, reward));
        float gained = result.accepted() ? Math.max(0f, result.newFavor() - result.oldFavor()) : 0f;
        player.sendSystemMessage(Component.translatable(reward < spec.favor() - 1.0e-3f
                        ? "runic_gods.devotion.complete_diminished" : "runic_gods.devotion.complete",
                DevotionText.god(god), DevotionText.name(spec), String.format("%.1f", gained))
                .withStyle(ChatFormatting.GOLD));
        RunicGodsMod.LOGGER.debug("Devotion: {} completed {} for {} favor", player.getName().getString(), spec.key(), reward);
        NeoForge.EVENT_BUS.post(new RunicGodsEvents.DevotionCompletedEvent(player, god, spec.key(), reward, contract));

        if (contract && finished != null) {
            double remaining = finished.remainingFraction(player.serverLevel().getServer().overworld().getGameTime());
            progress(player, ObjectiveType.RESERVED_TIME, spec.key(), 1,
                    reserved -> remaining >= reserved.doubleParam("min_remaining", 0.4));
        }
        checkFeat(player, data);
    }

    // --- Contracts -------------------------------------------------------------------

    /** Begins a contract objective, publishing its seeded terms. */
    public static Component begin(ServerPlayer player, String objectiveId) {
        return begin(player, objectiveId, 1.0);
    }

    /**
     * Begins a contract whose completion favor is scaled by {@code rewardMultiplier}
     * (a ritual that sets the task pays half again as much).
     */
    public static Component begin(ServerPlayer player, String objectiveId, double rewardMultiplier) {
        PlayerDivinityData data = PlayerDivinityCapability.get(player).orElse(null);
        if (data == null || !participating(data)) {
            return refusal("runic_gods.devotion.not_participating");
        }
        DevotionDefinition definition = definition(godKey(data));
        ObjectiveSpec spec = null;
        for (ObjectiveSpec candidate : activeObjectives(player, definition)) {
            if (candidate.id().equals(objectiveId) || candidate.key().equals(objectiveId)
                    || declaredFor(definition, candidate).id().equals(objectiveId)) {
                spec = candidate;
            }
        }
        if (spec == null) {
            return refusal("runic_gods.devotion.unknown_objective", objectiveId);
        }
        if (!spec.type().contract()) {
            return refusal("runic_gods.devotion.not_contract", DevotionText.name(spec));
        }
        DevotionState state = data.getDevotion();
        if (state.contract() != null) {
            ObjectiveSpec current = definition.objective(state.contract().objective);
            return refusal("runic_gods.devotion.contract_active",
                    current == null ? Component.literal(state.contract().objective) : DevotionText.name(current));
        }
        long now = data.getClock().onlineTicks();
        ObjectiveProgress progress = state.progress(spec.key());
        progress.roll(now, spec);
        ObjectiveProgress.Offer blocked = progress.blocked(now, spec);
        if (blocked == ObjectiveProgress.Offer.COOLDOWN) {
            return refusal("runic_gods.devotion.cooling", DevotionText.name(spec),
                    FaithClock.describeTicks(progress.cooldownEnd() - now));
        }
        if (blocked == ObjectiveProgress.Offer.LIMITED) {
            return refusal("runic_gods.devotion.limited", DevotionText.name(spec));
        }

        // Seeded by the player, the objective and how often it was completed: abandoning
        // and beginning again offers the same terms, so there is nothing to reroll.
        long seed = seed(player.getUUID(), spec.key(), progress.completions());
        RandomSource random = RandomSource.create(seed);
        long gameTime = player.serverLevel().getServer().overworld().getGameTime();
        double leniency = timingLeniency();
        CompoundTag terms = new CompoundTag();
        int goal = spec.goal();
        long duration = Math.round(spec.durationTicks() * leniency);
        Component published;
        switch (spec.type()) {
            case COMMISSION, DELIVERY -> {
                var pool = spec.params().getAsJsonArray("pool");
                var entry = pool.get(random.nextInt(pool.size())).getAsJsonObject();
                Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(entry.get("item").getAsString()));
                if (item == null) {
                    return refusal("runic_gods.devotion.unavailable");
                }
                goal = entry.get("count").getAsInt();
                terms.putString("Item", entry.get("item").getAsString());
                published = Component.translatable(spec.type() == ObjectiveType.COMMISSION
                                ? "runic_gods.devotion.terms.commission" : "runic_gods.devotion.terms.delivery",
                        goal, new ItemStack(item).getHoverName(), FaithClock.describeTicks(duration));
            }
            case TIMED_ROUTE -> {
                int min = spec.intParam("min_distance", 48);
                int max = Math.max(min, spec.intParam("max_distance", 96));
                double distance = min + random.nextDouble() * (max - min);
                double angle = random.nextDouble() * Math.PI * 2.0;
                int tx = (int) Math.round(player.getX() + Math.cos(angle) * distance);
                int tz = (int) Math.round(player.getZ() + Math.sin(angle) * distance);
                int radius = spec.intParam("radius", 4);
                duration = Math.round((distance * spec.doubleParam("seconds_per_block", 1.0)
                        + spec.intParam("bonus_seconds", 20)) * 20.0 * leniency);
                terms.putInt("TX", tx);
                terms.putInt("TZ", tz);
                terms.putInt("Radius", radius);
                published = Component.translatable("runic_gods.devotion.terms.route", tx, tz,
                        (int) Math.round(distance), compass(angle), FaithClock.describeTicks(duration));
            }
            case PROTECT_WARD -> {
                LivingEntity ward = nearestAlly(player, spec.intParam("ally_radius", 8));
                if (ward == null) {
                    return refusal("runic_gods.devotion.no_ally", spec.intParam("ally_radius", 8));
                }
                terms.putUUID("Ward", ward.getUUID());
                terms.putString("WardName", ward.getName().getString());
                terms.putLong("AttackerMemoryTicks", spec.intParam("attacker_memory_ticks", 200));
                published = Component.translatable("runic_gods.devotion.terms.ward", ward.getName(), goal,
                        FaithClock.describeTicks(duration));
            }
            case HOLD_GROUND -> {
                int radius = spec.intParam("radius", 24);
                terms.putInt("CX", player.getBlockX());
                terms.putInt("CY", player.getBlockY());
                terms.putInt("CZ", player.getBlockZ());
                terms.putInt("Radius", radius);
                terms.putLong("OutsideSince", -1L);
                published = Component.translatable("runic_gods.devotion.terms.hold", goal, radius,
                        FaithClock.describeTicks(spec.intParam("leave_grace_ticks", 200)),
                        FaithClock.describeTicks(duration));
            }
            case WAGER -> {
                float stake = (float) spec.doubleParam("stake", 1.0);
                if (data.getFavor() < stake) {
                    return refusal("runic_gods.devotion.cannot_stake", String.format("%.1f", stake));
                }
                if (stake > 0f) {
                    WorshipResult taken = WorshipService.submit(WorshipRequest.wager(player, -stake));
                    if (!taken.accepted()) {
                        return refusal("runic_gods.devotion.unavailable");
                    }
                }
                goal = spec.intParam("kills", spec.goal());
                terms.putFloat("Stake", stake);
                double payout = spec.doubleParam("payout", spec.favor());
                published = Component.translatable("runic_gods.devotion.terms.wager", String.format("%.1f", stake),
                        goal, FaithClock.describeTicks(duration), String.format("%.1f", payout));
            }
            case MARKED_HUNT -> {
                var marks = spec.params().getAsJsonArray("marks");
                String markId = marks.get(random.nextInt(marks.size())).getAsString();
                var markOpt = BuiltInRegistries.MOB_EFFECT.getHolder(ResourceLocation.parse(markId));
                if (markOpt.isEmpty()) {
                    return refusal("runic_gods.devotion.unavailable");
                }
                var mark = markOpt.get();
                int amplifier = spec.intParam("amplifier", 0);
                goal = spec.intParam("kills", spec.goal());
                terms.putString("Mark", markId);
                terms.putInt("Amplifier", amplifier);
                player.addEffect(new MobEffectInstance(mark, (int) Math.min(Integer.MAX_VALUE, duration), amplifier,
                        false, true, true));
                published = Component.translatable("runic_gods.devotion.terms.marked", mark.value().getDisplayName(), goal,
                        FaithClock.describeTicks(duration));
            }
            default -> {
                return refusal("runic_gods.devotion.not_contract", DevotionText.name(spec));
            }
        }
        if (rewardMultiplier != 1.0) {
            terms.putDouble("RewardMultiplier", Math.max(0.0, Math.min(3.0, rewardMultiplier)));
        }
        state.setContract(new DevotionState.Contract(spec.key(), gameTime, gameTime + Math.max(20L, duration), seed,
                player.level().dimension().location().toString(), Math.max(1, goal), terms));
        player.sendSystemMessage(Component.translatable("runic_gods.devotion.contract_begun",
                DevotionText.god(godKey(data)), DevotionText.name(spec)).withStyle(ChatFormatting.GOLD));
        player.sendSystemMessage(published.copy().withStyle(ChatFormatting.YELLOW));
        return Component.translatable("runic_gods.devotion.contract_begun", DevotionText.god(godKey(data)),
                DevotionText.name(spec));
    }

    /** Gives up the active contract. A wager's stake stays forfeit, as its terms said. */
    public static Component abandon(ServerPlayer player) {
        PlayerDivinityData data = PlayerDivinityCapability.get(player).orElse(null);
        if (data == null || data.getDevotion().contract() == null) {
            return refusal("runic_gods.devotion.no_contract");
        }
        endContract(player, data, data.getDevotion().contract());
        player.sendSystemMessage(Component.translatable("runic_gods.devotion.contract_abandoned")
                .withStyle(ChatFormatting.GRAY));
        return Component.translatable("runic_gods.devotion.contract_abandoned");
    }

    /** Offers contract progress when the active contract is of {@code type} and {@code filter} accepts it. */
    public static void contractProgress(ServerPlayer player, ObjectiveType type, int amount,
                                        Predicate<DevotionState.Contract> filter) {
        PlayerDivinityData data = PlayerDivinityCapability.get(player).orElse(null);
        if (data == null || !participating(data)) {
            return;
        }
        DevotionState.Contract contract = data.getDevotion().contract();
        if (contract == null) {
            return;
        }
        DevotionDefinition definition = definition(godKey(data));
        ObjectiveSpec spec = specFor(player, definition, contract.objective);
        if (spec == null || spec.type() != type || !filter.test(contract)) {
            return;
        }
        long gameTime = player.serverLevel().getServer().overworld().getGameTime();
        if (gameTime > contract.deadlineTick) {
            return;
        }
        contract.progress = Math.min(contract.goal, contract.progress + Math.max(0, amount));
        if (contract.progress >= contract.goal) {
            succeed(player, data, definition, spec, contract);
        } else {
            player.displayClientMessage(Component.translatable("runic_gods.devotion.progress",
                    DevotionText.god(godKey(data)), DevotionText.name(spec), contract.progress, contract.goal)
                    .withStyle(ChatFormatting.AQUA), true);
        }
    }

    /** The active contract of a type, for handlers that need its terms. */
    @Nullable
    public static DevotionState.Contract activeContract(ServerPlayer player, ObjectiveType type) {
        PlayerDivinityData data = PlayerDivinityCapability.get(player).orElse(null);
        if (data == null || !participating(data)) {
            return null;
        }
        DevotionState.Contract contract = data.getDevotion().contract();
        if (contract == null) {
            return null;
        }
        ObjectiveSpec spec = specFor(player, definition(godKey(data)), contract.objective);
        return spec != null && spec.type() == type ? contract : null;
    }

    /**
     * A delivery contract's tithe handed over at a monument: consumes exactly the
     * units still owed from the hand. Returns true when the use was a delivery.
     */
    public static boolean tryDeliver(ServerPlayer player, InteractionHand hand) {
        DevotionState.Contract contract = activeContract(player, ObjectiveType.DELIVERY);
        if (contract == null) {
            return false;
        }
        ItemStack held = player.getItemInHand(hand);
        ResourceLocation heldId = BuiltInRegistries.ITEM.getKey(held.getItem());
        if (held.isEmpty() || heldId == null || !heldId.toString().equals(contract.data.getString("Item"))) {
            return false;
        }
        int owed = contract.goal - contract.progress;
        int given = Math.min(owed, held.getCount());
        if (given <= 0) {
            return false;
        }
        held.shrink(given);
        contractProgress(player, ObjectiveType.DELIVERY, given, c -> true);
        return true;
    }

    private static void succeed(ServerPlayer player, PlayerDivinityData data, DevotionDefinition definition,
                                ObjectiveSpec spec, DevotionState.Contract contract) {
        data.getDevotion().setContract(null);
        cleanupContract(player, spec, contract);
        if (spec.type() == ObjectiveType.WAGER) {
            float stake = contract.data.getFloat("Stake");
            if (stake > 0f) {
                WorshipService.submit(WorshipRequest.wager(player, stake));
            }
        }
        ObjectiveProgress progress = data.getDevotion().progress(spec.key());
        complete(player, data, definition, spec, progress, true, contract);
    }

    private static void fail(ServerPlayer player, PlayerDivinityData data, DevotionState.Contract contract,
                             String reasonKey) {
        endContract(player, data, contract);
        player.sendSystemMessage(Component.translatable("runic_gods.devotion.contract_failed",
                Component.translatable(reasonKey)).withStyle(ChatFormatting.RED));
    }

    private static void endContract(ServerPlayer player, PlayerDivinityData data, DevotionState.Contract contract) {
        data.getDevotion().setContract(null);
        ObjectiveSpec spec = specFor(player, definition(godKey(data)), contract.objective);
        if (spec != null) {
            cleanupContract(player, spec, contract);
        }
    }

    private static void cleanupContract(ServerPlayer player, ObjectiveSpec spec, DevotionState.Contract contract) {
        if (spec.type() == ObjectiveType.MARKED_HUNT) {
            ResourceLocation markId = ResourceLocation.tryParse(contract.data.getString("Mark"));
            var markOpt = markId == null ? java.util.Optional.<net.minecraft.core.Holder.Reference<MobEffect>>empty()
                    : BuiltInRegistries.MOB_EFFECT.getHolder(markId);
            MobEffectInstance active = markOpt.map(player::getEffect).orElse(null);
            if (active != null && active.getAmplifier() == contract.data.getInt("Amplifier")) {
                player.removeEffect(markOpt.get());
            }
        }
    }

    /** A contract's ward or mark was lost; the handlers call this. */
    public static void failActive(ServerPlayer player, ObjectiveType type, String reasonKey) {
        PlayerDivinityData data = PlayerDivinityCapability.get(player).orElse(null);
        DevotionState.Contract contract = activeContract(player, type);
        if (data != null && contract != null) {
            fail(player, data, contract, reasonKey);
        }
    }

    private static void tickContract(ServerPlayer player, PlayerDivinityData data) {
        DevotionState.Contract contract = data.getDevotion().contract();
        if (contract == null) {
            return;
        }
        if (!participating(data)) {
            endContract(player, data, contract);
            return;
        }
        DevotionDefinition definition = definition(godKey(data));
        ObjectiveSpec spec = specFor(player, definition, contract.objective);
        if (spec == null) {
            // The objective left the datapack: drop the contract, never pay for it.
            data.getDevotion().setContract(null);
            return;
        }
        long gameTime = player.serverLevel().getServer().overworld().getGameTime();
        if (gameTime > contract.deadlineTick) {
            fail(player, data, contract, "runic_gods.devotion.reason.time");
            return;
        }
        String dimension = player.level().dimension().location().toString();
        switch (spec.type()) {
            case TIMED_ROUTE -> {
                double dx = player.getX() - contract.data.getInt("TX");
                double dz = player.getZ() - contract.data.getInt("TZ");
                int radius = contract.data.getInt("Radius");
                if (dimension.equals(contract.dimension) && dx * dx + dz * dz <= (double) radius * radius) {
                    contract.progress = contract.goal;
                    succeed(player, data, definition, spec, contract);
                }
            }
            case HOLD_GROUND -> {
                double dx = player.getX() - contract.data.getInt("CX");
                double dz = player.getZ() - contract.data.getInt("CZ");
                int radius = contract.data.getInt("Radius");
                boolean inside = dimension.equals(contract.dimension) && dx * dx + dz * dz <= (double) radius * radius;
                long outsideSince = contract.data.getLong("OutsideSince");
                if (inside) {
                    contract.data.putLong("OutsideSince", -1L);
                } else if (outsideSince < 0L) {
                    contract.data.putLong("OutsideSince", gameTime);
                    player.displayClientMessage(Component.translatable("runic_gods.devotion.hold_return")
                            .withStyle(ChatFormatting.RED), true);
                } else if (gameTime - outsideSince > Math.round(spec.intParam("leave_grace_ticks", 200) * timingLeniency())) {
                    fail(player, data, contract, "runic_gods.devotion.reason.left");
                }
            }
            case MARKED_HUNT -> {
                ResourceLocation markId = ResourceLocation.tryParse(contract.data.getString("Mark"));
                if (markId != null) {
                    BuiltInRegistries.MOB_EFFECT.getHolder(markId).ifPresent(mark -> {
                        if (!player.hasEffect(mark)) {
                            player.addEffect(new MobEffectInstance(mark, (int) Math.max(20L, contract.deadlineTick - gameTime),
                                    contract.data.getInt("Amplifier"), false, true, true));
                        }
                    });
                }
            }
            default -> {
            }
        }
    }

    // --- Vows ---------------------------------------------------------------------------

    public static Component swear(ServerPlayer player) {
        PlayerDivinityData data = PlayerDivinityCapability.get(player).orElse(null);
        if (data == null || !participating(data) || !vowsEnabled()) {
            return refusal("runic_gods.vow.unavailable");
        }
        DevotionDefinition definition = definition(godKey(data));
        VowSpec spec = definition.vow();
        if (spec == null) {
            return refusal("runic_gods.vow.none");
        }
        DevotionState state = data.getDevotion();
        if (state.vow() != null) {
            return refusal("runic_gods.vow.already");
        }
        long now = data.getClock().onlineTicks();
        if (now < state.vowCooldownEnd()) {
            return refusal("runic_gods.vow.cooling", FaithClock.describeTicks(state.vowCooldownEnd() - now));
        }
        Mastery mastery = state.mastery(godKey(data));
        long seed = seed(player.getUUID(), spec.key(), mastery.vowsKept() + mastery.vowsBroken());
        CompoundTag terms = new CompoundTag();
        Component detail = Component.empty();
        if (spec.type() == VowType.KEEP_WARD) {
            int radius = spec.params().has("ally_radius") ? spec.params().get("ally_radius").getAsInt() : 8;
            LivingEntity ward = nearestAlly(player, radius);
            if (ward == null) {
                return refusal("runic_gods.devotion.no_ally", radius);
            }
            terms.putUUID("Ward", ward.getUUID());
            detail = Component.translatable("runic_gods.vow.ward", ward.getName());
        } else if (spec.type() == VowType.CARRY_MARK) {
            var marks = spec.params().getAsJsonArray("marks");
            String markId = marks.get(RandomSource.create(seed).nextInt(marks.size())).getAsString();
            var markOpt = BuiltInRegistries.MOB_EFFECT.getHolder(ResourceLocation.parse(markId));
            if (markOpt.isEmpty()) {
                return refusal("runic_gods.vow.unavailable");
            }
            var mark = markOpt.get();
            int amplifier = spec.params().has("amplifier") ? spec.params().get("amplifier").getAsInt() : 0;
            terms.putString("Mark", markId);
            terms.putInt("Amplifier", amplifier);
            player.addEffect(new MobEffectInstance(mark, (int) Math.min(Integer.MAX_VALUE, spec.durationTicks()),
                    amplifier, false, true, true));
            detail = Component.translatable("runic_gods.vow.mark", mark.value().getDisplayName());
        }
        state.setVow(new DevotionState.Vow(spec.key(), now, now + spec.durationTicks(), seed, terms));
        player.sendSystemMessage(Component.translatable("runic_gods.vow.sworn", DevotionText.god(godKey(data)),
                DevotionText.name(spec)).withStyle(ChatFormatting.GOLD));
        player.sendSystemMessage(DevotionText.description(spec).copy().withStyle(ChatFormatting.YELLOW));
        if (!detail.getString().isEmpty()) {
            player.sendSystemMessage(detail.copy().withStyle(ChatFormatting.YELLOW));
        }
        player.sendSystemMessage(Component.translatable("runic_gods.vow.terms", FaithClock.describeTicks(spec.durationTicks()),
                String.format("%.1f", spec.reward()), String.format("%.1f", spec.stake())).withStyle(ChatFormatting.GRAY));
        return Component.translatable("runic_gods.vow.sworn", DevotionText.god(godKey(data)), DevotionText.name(spec));
    }

    /** The exit path: no reward, no penalty, a shorter cooldown. */
    public static Component renounce(ServerPlayer player) {
        PlayerDivinityData data = PlayerDivinityCapability.get(player).orElse(null);
        if (data == null || data.getDevotion().vow() == null) {
            return refusal("runic_gods.vow.no_vow");
        }
        VowSpec spec = vowSpec(data);
        endVow(player, data, spec, spec == null ? 0L : spec.cooldownTicks() / 2, RunicGodsEvents.VowEndedEvent.Outcome.RENOUNCED);
        player.sendSystemMessage(Component.translatable("runic_gods.vow.renounced").withStyle(ChatFormatting.GRAY));
        return Component.translatable("runic_gods.vow.renounced");
    }

    /** The active vow was broken by {@code type}'s restriction; costs its stake. */
    public static void violate(ServerPlayer player, VowType type, String reasonKey) {
        PlayerDivinityData data = PlayerDivinityCapability.get(player).orElse(null);
        if (data == null || data.getDevotion().vow() == null) {
            return;
        }
        VowSpec spec = vowSpec(data);
        if (spec == null || spec.type() != type) {
            return;
        }
        endVow(player, data, spec, spec.cooldownTicks(), RunicGodsEvents.VowEndedEvent.Outcome.BROKEN);
        data.getDevotion().mastery(godKey(data)).vowBroken();
        if (spec.stake() > 0f) {
            WorshipService.submit(WorshipRequest.wager(player, -spec.stake()));
        }
        player.sendSystemMessage(Component.translatable("runic_gods.vow.broken", DevotionText.name(spec),
                Component.translatable(reasonKey), String.format("%.1f", spec.stake())).withStyle(ChatFormatting.RED));
    }

    /** The active vow of {@code type}, or null. */
    @Nullable
    public static DevotionState.Vow activeVow(ServerPlayer player, VowType type) {
        PlayerDivinityData data = PlayerDivinityCapability.get(player).orElse(null);
        if (data == null || data.getDevotion().vow() == null) {
            return null;
        }
        VowSpec spec = vowSpec(data);
        return spec != null && spec.type() == type ? data.getDevotion().vow() : null;
    }

    @Nullable
    static VowSpec vowSpec(PlayerDivinityData data) {
        DevotionState.Vow vow = data.getDevotion().vow();
        VowSpec spec = definition(godKey(data)).vow();
        return vow != null && spec != null && spec.key().equals(vow.vow) ? spec : null;
    }

    private static void endVow(ServerPlayer player, PlayerDivinityData data, @Nullable VowSpec spec, long cooldown,
                               RunicGodsEvents.VowEndedEvent.Outcome outcome) {
        DevotionState.Vow vow = data.getDevotion().vow();
        data.getDevotion().setVow(null);
        data.getDevotion().setVowCooldownEnd(data.getClock().onlineTicks() + Math.max(0L, cooldown));
        if (vow != null && vow.data.contains("Mark")) {
            ResourceLocation markId = ResourceLocation.tryParse(vow.data.getString("Mark"));
            var markOpt = markId == null ? java.util.Optional.<net.minecraft.core.Holder.Reference<MobEffect>>empty()
                    : BuiltInRegistries.MOB_EFFECT.getHolder(markId);
            MobEffectInstance active = markOpt.map(player::getEffect).orElse(null);
            if (active != null && active.getAmplifier() == vow.data.getInt("Amplifier")) {
                player.removeEffect(markOpt.get());
            }
        }
        if (vow != null) {
            NeoForge.EVENT_BUS.post(new RunicGodsEvents.VowEndedEvent(player, String.valueOf(godKey(data)),
                    vow.vow, outcome));
        }
    }

    private static void tickVow(ServerPlayer player, PlayerDivinityData data) {
        DevotionState.Vow vow = data.getDevotion().vow();
        if (vow == null) {
            return;
        }
        VowSpec spec = vowSpec(data);
        if (spec == null || !participating(data)) {
            // The vow's god or content is gone: it ends without reward or penalty.
            endVow(player, data, spec, 0L, RunicGodsEvents.VowEndedEvent.Outcome.ENDED_WITH_BINDING);
            return;
        }
        long now = data.getClock().onlineTicks();
        if (now >= vow.endOnline) {
            endVow(player, data, spec, spec.cooldownTicks(), RunicGodsEvents.VowEndedEvent.Outcome.KEPT);
            data.getDevotion().mastery(godKey(data)).vowKept();
            WorshipResult result = WorshipService.submit(WorshipRequest.devotion(player, spec.reward()));
            float gained = result.accepted() ? Math.max(0f, result.newFavor() - result.oldFavor()) : 0f;
            player.sendSystemMessage(Component.translatable("runic_gods.vow.kept", DevotionText.name(spec),
                    String.format("%.1f", gained)).withStyle(ChatFormatting.GOLD));
            checkFeat(player, data);
            return;
        }
        if (spec.type() == VowType.CARRY_MARK) {
            ResourceLocation markId = ResourceLocation.tryParse(vow.data.getString("Mark"));
            if (markId != null) {
                BuiltInRegistries.MOB_EFFECT.getHolder(markId).ifPresent(mark -> {
                    if (!player.hasEffect(mark)) {
                        player.addEffect(new MobEffectInstance(mark, (int) Math.max(20L, vow.endOnline - now),
                                vow.data.getInt("Amplifier"), false, true, true));
                    }
                });
            }
        }
    }

    // --- Ascendant feat ------------------------------------------------------------------

    /** Whether favor at the top threshold makes this player Ascendant, or only eligible. */
    public static boolean ascendantUnlocked(PlayerDivinityData data, @Nullable GodDefinition god) {
        if (god == null) {
            return true;
        }
        DevotionDefinition definition = definition(god.id().toString());
        if (definition.feat() == null) {
            return true;
        }
        Mastery mastery = data.getDevotion().peekMastery(god.id().toString());
        return mastery != null && mastery.feat();
    }

    public static boolean featSatisfied(DevotionDefinition definition, Mastery mastery) {
        FeatSpec feat = definition.feat();
        if (feat == null) {
            return true;
        }
        for (FeatSpec.Alternative alternative : feat.anyOf()) {
            boolean ok = true;
            if (alternative.allObjectives()) {
                for (ObjectiveSpec spec : definition.objectives()) {
                    ok &= mastery.completions(spec.id()) > 0;
                }
            }
            for (String id : alternative.objectives()) {
                ok &= mastery.completions(id) > 0;
            }
            ok &= mastery.vowsKept() >= alternative.vowsKept();
            ok &= mastery.contracts() >= alternative.contracts();
            ok &= !alternative.avatar() || mastery.avatarVictories() > 0;
            if (ok) {
                return true;
            }
        }
        return false;
    }

    /** Unlocks the feat when an alternative now holds, then re-derives the tier. */
    public static void checkFeat(ServerPlayer player, PlayerDivinityData data) {
        String god = godKey(data);
        if (god == null) {
            return;
        }
        DevotionDefinition definition = definition(god);
        if (definition.feat() == null) {
            return;
        }
        Mastery mastery = data.getDevotion().mastery(god);
        if (mastery.feat() || !featSatisfied(definition, mastery)) {
            return;
        }
        mastery.unlockFeat(System.currentTimeMillis(), false);
        player.sendSystemMessage(Component.translatable("runic_gods.feat.unlocked", DevotionText.god(god))
                .withStyle(style -> style.withColor(0xFFD700)));
        NeoForge.EVENT_BUS.post(new RunicGodsEvents.AscendantFeatEvent(player, god));
        WorshipService.submit(WorshipRequest.settle(player, WorshipCause.DEVOTION));
    }

    /** Records an avatar victory for the god whose avatar fell. */
    public static void recordAvatarVictory(ServerPlayer player, String bossGodId, boolean flawless) {
        PlayerDivinityData data = PlayerDivinityCapability.get(player).orElse(null);
        if (data == null || data.isFutureSchema()) {
            return;
        }
        String key = RunicIds.tryResolve(bossGodId, RunicGodsMod.MODID).map(ResourceLocation::toString).orElse(bossGodId);
        data.getDevotion().mastery(key).avatarVictory(flawless);
        if (key.equals(godKey(data))) {
            checkFeat(player, data);
        }
    }

    // --- Tick ----------------------------------------------------------------------------

    /** Once a second per player: contract deadlines and positions, vow completion. */
    public static void tick(ServerPlayer player) {
        PlayerDivinityData data = PlayerDivinityCapability.get(player).orElse(null);
        if (data == null || data.isFutureSchema()) {
            return;
        }
        tickContract(player, data);
        tickVow(player, data);
    }

    /** The binding ended or changed god: its contract and vow end, with any mark lifted. */
    public static void onBindingChanged(ServerPlayer player, PlayerDivinityData data) {
        DevotionState.Contract contract = data.getDevotion().contract();
        if (contract != null) {
            endContract(player, data, contract);
        }
        if (data.getDevotion().vow() != null) {
            endVow(player, data, vowSpec(data), 0L, RunicGodsEvents.VowEndedEvent.Outcome.ENDED_WITH_BINDING);
        }
    }

    // --- Helpers --------------------------------------------------------------------------

    @Nullable
    static ObjectiveSpec specFor(ServerPlayer player, DevotionDefinition definition, String key) {
        for (ObjectiveSpec spec : activeObjectives(player, definition)) {
            if (spec.key().equals(key)) {
                return spec;
            }
        }
        return null;
    }

    /**
     * The nearest legitimate ally: another player, a villager, an iron golem, or
     * someone's tamed animal - never a hostile creature and never one of the
     * player's own weapon summons.
     */
    @Nullable
    public static LivingEntity nearestAlly(ServerPlayer player, int radius) {
        ServerLevel level = player.serverLevel();
        List<LivingEntity> candidates = level.getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(radius), entity -> entity != player && entity.isAlive()
                        && isLegitimateAlly(entity));
        return candidates.stream().min(Comparator.comparingDouble(entity -> entity.distanceToSqr(player))).orElse(null);
    }

    public static boolean isLegitimateAlly(Entity entity) {
        if (entity instanceof Enemy) {
            return false;
        }
        if (entity instanceof Mob mob && com.otectus.runic_gods.util.PersistentData.hasUUID(mob, com.otectus.runic_gods.item.ability.WeaponSummons.OWNER)) {
            return false;
        }
        if (entity instanceof ServerPlayer other) {
            return !other.isSpectator();
        }
        return com.otectus.runic_gods.compat.ModEntityRelations.isFriendlyCitizen(entity, null)
                || com.otectus.runic_gods.compat.ModEntityRelations.isCompanion(entity);
    }

    static long seed(UUID player, String key, int generation) {
        long seed = player.getMostSignificantBits() ^ Long.rotateLeft(player.getLeastSignificantBits(), 17);
        seed ^= key.hashCode() * 0x9E3779B97F4A7C15L;
        seed ^= (long) generation * 0xBF58476D1CE4E5B9L;
        return seed;
    }

    private static Component compass(double angle) {
        // Minecraft: +X is east, +Z is south.
        String[] names = {"east", "south_east", "south", "south_west", "west", "north_west", "north", "north_east"};
        int index = (int) Math.round(angle / (Math.PI / 4.0)) & 7;
        return Component.translatable("runic_gods.direction." + names[index]);
    }

    static Component refusal(String key, Object... args) {
        return Component.translatable(key, args).withStyle(ChatFormatting.RED);
    }

    static boolean enabled() {
        try {
            return RunicGodsConfig.SERVER.devotionEnabled.get();
        } catch (RuntimeException e) {
            return true;
        }
    }

    static boolean vowsEnabled() {
        try {
            return RunicGodsConfig.SERVER.vowsEnabled.get();
        } catch (RuntimeException e) {
            return true;
        }
    }

    public static double timingLeniency() {
        try {
            return RunicGodsConfig.SERVER.timingLeniency.get();
        } catch (RuntimeException e) {
            return 1.0;
        }
    }

    private static List<? extends String> disabledObjectives() {
        try {
            return RunicGodsConfig.SERVER.disabledObjectives.get();
        } catch (RuntimeException e) {
            return List.of();
        }
    }

    static long categoryHalfLife() {
        try {
            return RunicGodsConfig.SERVER.adventurerHalfLifeMinutes.get() * 1200L;
        } catch (RuntimeException e) {
            return 60L * 1200L;
        }
    }
}
