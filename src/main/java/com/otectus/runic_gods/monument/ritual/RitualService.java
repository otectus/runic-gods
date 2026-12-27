package com.otectus.runic_gods.monument.ritual;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.capability.BlessingState;
import com.otectus.runic_gods.capability.DivineTier;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.content.MonumentBlockEntity;
import com.otectus.runic_gods.data.CompiledGod;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.monument.MonumentCooldowns;
import com.otectus.runic_gods.monument.PendingConfirmation;
import com.otectus.runic_gods.monument.RitualDeclaration;
import com.otectus.runic_gods.util.RunicIds;
import com.otectus.runic_gods.worship.FaithClock;
import com.otectus.runic_gods.worship.WorshipCause;
import com.otectus.runic_gods.worship.WorshipResult;
import com.otectus.runic_gods.worship.WorshipService;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Selecting, previewing and performing monument rituals.
 *
 * Every tier a player has reached unlocks that tier's ritual; the player picks
 * one by using the monument with their ritual relic (a deity sigil or the
 * god's locator) and performs it with a sneak-use. The first sneak-use shows
 * what the ritual will cost, whom it touches, how long it lasts and its
 * cooldown; a repeat within ten seconds commits, but only if a freshly made
 * plan still promises the same thing. Nothing is spent and no cooldown starts
 * unless the ritual actually completes.
 */
public final class RitualService {

    private static final Map<String, Ritual> RITUALS;

    static {
        Map<String, Ritual> rituals = new HashMap<>();
        RitualLibrary.registerAll(rituals);
        RITUALS = Collections.unmodifiableMap(rituals);
    }

    private RitualService() {
    }

    /** Every ritual type a god definition may name. */
    public static Set<String> knownTypes() {
        return RITUALS.keySet();
    }

    /** Clears transient in-memory ritual tracking on server stop. */
    public static void clearTransientState() {
        RitualLibrary.SeasonalRite.clearForTests();
    }

    // --- Selection ------------------------------------------------------------------

    /** The rituals this player has unlocked with their god, lowest tier first. */
    public static List<RitualDeclaration> unlocked(PlayerDivinityData data, @Nullable GodDefinition god) {
        List<RitualDeclaration> unlocked = new ArrayList<>();
        if (god == null) {
            return unlocked;
        }
        CompiledGod compiled = RunicGodsDataManager.getCompiled(god.id());
        if (compiled == null) {
            return unlocked;
        }
        int level = data.getCurrentTier().getLevel();
        for (int tier = 1; tier <= level; tier++) {
            RitualDeclaration ritual = compiled.rituals().get(DivineTier.fromLevel(tier));
            if (ritual != null && RITUALS.containsKey(ritual.type())) {
                unlocked.add(ritual);
            }
        }
        return unlocked;
    }

    /** The selected ritual, or the highest unlocked one when nothing (valid) is selected. */
    @Nullable
    public static RitualDeclaration selected(PlayerDivinityData data, @Nullable GodDefinition god) {
        List<RitualDeclaration> unlocked = unlocked(data, god);
        if (unlocked.isEmpty()) {
            return null;
        }
        String chosen = data.getRituals().selected(god.id().toString());
        for (RitualDeclaration ritual : unlocked) {
            if (ritual.type().equals(chosen)) {
                return ritual;
            }
        }
        return unlocked.get(unlocked.size() - 1);
    }

    /** Cycles to the next unlocked ritual and describes it. */
    public static void cycle(ServerPlayer player, MonumentBlockEntity monument) {
        PlayerDivinityData data = PlayerDivinityCapability.get(player).orElse(null);
        GodDefinition god = data == null ? null : godOf(data);
        List<RitualDeclaration> unlocked = data == null ? List.of() : unlocked(data, god);
        if (unlocked.isEmpty()) {
            player.displayClientMessage(Component.translatable("runic_gods.ritual.none_unlocked")
                    .withStyle(ChatFormatting.GRAY), true);
            return;
        }
        RitualDeclaration current = selected(data, god);
        int index = Math.max(0, unlocked.indexOf(current));
        RitualDeclaration next = unlocked.get((index + 1) % unlocked.size());
        data.getRituals().select(god.id().toString(), next.type());
        player.sendSystemMessage(Component.translatable("runic_gods.ritual.selected", name(next.type()),
                Component.translatable("runic_gods.tier." + next.tier().getTierKey()),
                unlocked.indexOf(next) + 1, unlocked.size()).withStyle(ChatFormatting.GOLD));
        player.sendSystemMessage(description(next.type()).copy().withStyle(ChatFormatting.GRAY));
        player.sendSystemMessage(Component.translatable("runic_gods.ritual.select_hint").withStyle(ChatFormatting.GRAY));
    }

    /** Selects by ritual type or tier name (for the command). */
    public static Component select(ServerPlayer player, String query) {
        PlayerDivinityData data = PlayerDivinityCapability.get(player).orElse(null);
        GodDefinition god = data == null ? null : godOf(data);
        for (RitualDeclaration ritual : data == null ? List.<RitualDeclaration>of() : unlocked(data, god)) {
            if (ritual.type().equals(query) || ritual.tier().getTierKey().equals(query)) {
                data.getRituals().select(god.id().toString(), ritual.type());
                return Component.translatable("runic_gods.ritual.selected", name(ritual.type()),
                        Component.translatable("runic_gods.tier." + ritual.tier().getTierKey()), 0, 0);
            }
        }
        return Component.translatable("runic_gods.ritual.not_unlocked", query).withStyle(ChatFormatting.RED);
    }

    /** The choices a ritual offers before it is performed; empty for a ritual without options. */
    public static List<String> optionValues(String type) {
        return switch (type) {
            case "edict" -> RitualLibrary.Edict.RULES;
            case "wild_pact" -> RitualLibrary.WildPact.DURATIONS;
            default -> List.of();
        };
    }

    /** Chooses a ritual's option for the next performance; refused for an unknown ritual or value. */
    public static Component setOption(ServerPlayer player, String type, String value) {
        PlayerDivinityData data = PlayerDivinityCapability.get(player).orElse(null);
        List<String> allowed = optionValues(type);
        if (data == null || allowed.isEmpty()) {
            return Component.translatable("runic_gods.ritual.option.none", name(type)).withStyle(ChatFormatting.RED);
        }
        if (!allowed.contains(value)) {
            return Component.translatable("runic_gods.ritual.option.invalid", value, String.join(", ", allowed))
                    .withStyle(ChatFormatting.RED);
        }
        data.getRituals().setOption(type, value);
        return Component.translatable("runic_gods.ritual.option.set", name(type), value);
    }

    // --- Performing -----------------------------------------------------------------

    /** The sneak-use: preview the selected ritual, or commit a live preview of the same plan. */
    public static void gesture(ServerPlayer player, MonumentBlockEntity monument, PendingConfirmation.MonumentToken token) {
        Prepared prepared = prepare(player, monument);
        if (prepared.refusal() != null) {
            PendingConfirmation.cancel(player, token, PendingConfirmation.Action.ABILITY);
            player.sendSystemMessage(prepared.refusal().copy().withStyle(ChatFormatting.RED));
            return;
        }
        String detail = prepared.context().ritual().type() + "#" + prepared.plan().fingerprint();
        if (!PendingConfirmation.confirm(player, token, PendingConfirmation.Action.ABILITY, detail)) {
            preview(player, prepared);
            player.sendSystemMessage(Component.translatable("runic_gods.ritual.confirm_hint")
                    .withStyle(ChatFormatting.GRAY));
            return;
        }
        commit(player, prepared);
    }

    /** Plans and performs the selected ritual at once; for callers that confirmed elsewhere. */
    public static boolean execute(ServerPlayer player, MonumentBlockEntity monument) {
        Prepared prepared = prepare(player, monument);
        if (prepared.refusal() != null) {
            player.sendSystemMessage(prepared.refusal().copy().withStyle(ChatFormatting.RED));
            return false;
        }
        return commit(player, prepared);
    }

    record Prepared(@Nullable Component refusal, @Nullable RitualContext context, @Nullable RitualPlan plan) {
        static Prepared refuse(Component reason) {
            return new Prepared(reason, null, null);
        }
    }

    static Prepared prepare(ServerPlayer player, MonumentBlockEntity monument) {
        if (!ritualsEnabled()) {
            return Prepared.refuse(Component.translatable("runic_gods.ritual.disabled"));
        }
        // Settle first, so a lapsed or trialled binding cannot fire a ritual it no longer grants.
        WorshipResult settled = WorshipService.settle(player, WorshipCause.DECAY_SETTLE);
        if (settled.newState() != BlessingState.ACTIVE) {
            return Prepared.refuse(Component.translatable("runic_gods.monument.ability_inactive",
                    com.otectus.runic_gods.monument.MonumentGestures.stateName(settled.newState())));
        }
        PlayerDivinityData data = PlayerDivinityCapability.get(player).orElse(null);
        GodDefinition god = data == null ? null : godOf(data);
        if (data == null || god == null) {
            return Prepared.refuse(Component.translatable("runic_gods.offering.unknown_god"));
        }
        RitualDeclaration declaration = selected(data, god);
        if (declaration == null) {
            return Prepared.refuse(Component.translatable("runic_gods.ritual.none_unlocked"));
        }
        long now = gameTime(player);
        if (MonumentCooldowns.isOnCooldown(data, god.id().toString(), declaration.type(), now)) {
            return Prepared.refuse(Component.translatable("runic_gods.ritual.cooling", name(declaration.type()),
                    FaithClock.describeTicks(MonumentCooldowns.remainingTicks(data, god.id().toString(),
                            declaration.type(), now))));
        }
        RitualContext context = new RitualContext(player, monument, data, god, declaration);
        RitualPlan plan = RITUALS.get(declaration.type()).plan(context);
        if (plan.refused()) {
            return Prepared.refuse(plan.refusal());
        }
        return new Prepared(null, context, plan);
    }

    private static boolean commit(ServerPlayer player, Prepared prepared) {
        RitualContext context = prepared.context();
        RitualDeclaration ritual = context.ritual();
        boolean done;
        try {
            done = RITUALS.get(ritual.type()).perform(context, prepared.plan());
        } catch (RuntimeException e) {
            RunicGodsMod.LOGGER.error("Ritual {} failed for {}", ritual.type(), player.getName().getString(), e);
            done = false;
        }
        if (!done) {
            return false;
        }
        long now = gameTime(player);
        MonumentCooldowns.pruneExpired(context.data(), now);
        MonumentCooldowns.startTicks(context.data(), context.godKey(), ritual.type(),
                FaithClock.ritualCooldownTicks(player, ritual), now);
        context.state().used(context.godKey(), ritual.type());
        RunicGodsMod.LOGGER.debug("Player {} performed ritual '{}' at {}", player.getName().getString(),
                ritual.type(), context.monument().getBlockPos());
        return true;
    }

    private static void preview(ServerPlayer player, Prepared prepared) {
        RitualContext context = prepared.context();
        RitualDeclaration ritual = context.ritual();
        player.sendSystemMessage(Component.translatable("runic_gods.ritual.preview.header", name(ritual.type()),
                Component.translatable("runic_gods.tier." + ritual.tier().getTierKey())).withStyle(ChatFormatting.GOLD));
        player.sendSystemMessage(description(ritual.type()).copy().withStyle(ChatFormatting.GRAY));
        for (Component line : prepared.plan().details()) {
            player.sendSystemMessage(Component.literal(" - ").append(line).withStyle(ChatFormatting.YELLOW));
        }
        player.sendSystemMessage(Component.translatable("runic_gods.ritual.preview.cooldown",
                FaithClock.describeTicks(FaithClock.ritualCooldownTicks(player, ritual))).withStyle(ChatFormatting.GRAY));
    }

    // --- Text -------------------------------------------------------------------------

    public static Component name(String type) {
        return Component.translatable("runic_gods.ritual." + type + ".name");
    }

    public static Component description(String type) {
        return Component.translatable("runic_gods.ritual." + type + ".desc");
    }

    // --- Helpers ----------------------------------------------------------------------

    @Nullable
    static GodDefinition godOf(PlayerDivinityData data) {
        return RunicIds.tryResolve(data.getChosenGodId(), RunicGodsMod.MODID)
                .map(id -> RunicGodsDataManager.getGods().get(id)).orElse(null);
    }

    static long gameTime(ServerPlayer player) {
        return player.serverLevel().getServer().overworld().getGameTime();
    }

    /** Remaining cooldown of the selected ritual in seconds; -1 when none is unlocked. */
    public static long selectedCooldownSeconds(ServerPlayer player) {
        PlayerDivinityData data = PlayerDivinityCapability.get(player).orElse(null);
        GodDefinition god = data == null ? null : godOf(data);
        RitualDeclaration ritual = data == null ? null : selected(data, god);
        if (ritual == null) {
            return -1L;
        }
        return MonumentCooldowns.remainingSeconds(data, god.id().toString(), ritual.type(), gameTime(player));
    }

    static boolean ritualsEnabled() {
        try {
            return RunicGodsConfig.SERVER.ritualsEnabled.get();
        } catch (RuntimeException e) {
            return true;
        }
    }

    /** A ritual's tracked task gained progress; completes and pays when it reaches its goal. */
    public static void taskProgress(ServerPlayer player, String kind, int amount) {
        PlayerDivinityData data = PlayerDivinityCapability.get(player).orElse(null);
        if (data == null || data.getRituals().task() == null || !data.getRituals().task().kind().equals(kind)) {
            return;
        }
        RitualState.Task task = data.getRituals().task();
        if (gameTime(player) > task.deadlineTick()) {
            data.getRituals().setTask(null);
            return;
        }
        RitualState.Task advanced = task.advanced(amount);
        if (advanced.progress() >= advanced.goal()) {
            data.getRituals().setTask(null);
            WorshipResult result = WorshipService.submit(
                    com.otectus.runic_gods.worship.WorshipRequest.devotion(player, advanced.reward()));
            float gained = result.accepted() ? Math.max(0f, result.newFavor() - result.oldFavor()) : 0f;
            player.sendSystemMessage(Component.translatable("runic_gods.ritual.task.complete",
                    String.format("%.1f", gained)).withStyle(ChatFormatting.GOLD));
        } else {
            data.getRituals().setTask(advanced);
            player.displayClientMessage(Component.translatable("runic_gods.ritual.task.progress",
                    advanced.progress(), advanced.goal()).withStyle(ChatFormatting.AQUA), true);
        }
    }
}
