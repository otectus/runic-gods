package com.otectus.runic_gods.status;

import net.minecraft.core.registries.BuiltInRegistries;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.apostasy.ApostasyTrialManager;
import com.otectus.runic_gods.apostasy.Atonement;
import com.otectus.runic_gods.apostasy.LatentCurseManager;
import com.otectus.runic_gods.apostasy.TrialRecord;
import com.otectus.runic_gods.arena.ChallengeRite;
import com.otectus.runic_gods.capability.BlessingState;
import com.otectus.runic_gods.capability.DivineTier;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.capability.ScarData;
import com.otectus.runic_gods.data.ApostasyDefinition;
import com.otectus.runic_gods.data.CompiledGod;
import com.otectus.runic_gods.data.DisplaySnapshot;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.devotion.DevotionDefinition;
import com.otectus.runic_gods.devotion.DevotionService;
import com.otectus.runic_gods.devotion.DevotionState;
import com.otectus.runic_gods.devotion.DevotionText;
import com.otectus.runic_gods.devotion.FeatSpec;
import com.otectus.runic_gods.devotion.Mastery;
import com.otectus.runic_gods.devotion.ObjectiveProgress;
import com.otectus.runic_gods.devotion.ObjectiveSpec;
import com.otectus.runic_gods.devotion.VowSpec;
import com.otectus.runic_gods.effect.BlessingCompiler;
import com.otectus.runic_gods.favor.FavorCalculator;
import com.otectus.runic_gods.monument.MonumentCooldowns;
import com.otectus.runic_gods.monument.MonumentGestures;
import com.otectus.runic_gods.monument.RitualDeclaration;
import com.otectus.runic_gods.monument.ritual.RitualService;
import com.otectus.runic_gods.rivalry.RivalryLedger;
import com.otectus.runic_gods.rivalry.RivalryService;
import com.otectus.runic_gods.util.RunicIds;
import com.otectus.runic_gods.worldstate.BossProgress;
import com.otectus.runic_gods.worldstate.GodWorldState;
import com.otectus.runic_gods.worldstate.RewardLedger;
import com.otectus.runic_gods.worldstate.TowerAssignment;
import com.otectus.runic_gods.worship.FaithClock;
import com.otectus.runic_gods.worship.FaithPolicy;
import com.otectus.runic_gods.worship.WorshipCause;
import com.otectus.runic_gods.worship.WorshipResult;
import com.otectus.runic_gods.worship.WorshipService;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Composes a player's {@link StatusSnapshot} from the live systems: the
 * settled favor and tier, the compiled blessings with their real numbers,
 * the prayer and maintenance clocks, devotion, rituals, afflictions,
 * encounters and rivalry. Every number shown here is the one the server
 * acts on, read from the same place the server reads it.
 */
public final class StatusService {

    /** Identifies this server run, so a client drops status written by an earlier one. */
    public static final UUID SESSION = UUID.randomUUID();

    private StatusService() {
    }

    public static StatusSnapshot build(ServerPlayer player) {
        WorshipResult settled = WorshipService.settle(player, WorshipCause.DECAY_SETTLE);
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
        GodDefinition god = resolve(data.getChosenGodId());
        CompiledGod compiled = god == null ? null : RunicGodsDataManager.getCompiled(god.id());
        long now = System.currentTimeMillis();
        long gameTime = player.getServer() == null ? 0L : player.getServer().overworld().getGameTime();

        Map<StatusSnapshot.Tab, List<Component>> tabs = new EnumMap<>(StatusSnapshot.Tab.class);
        tabs.put(StatusSnapshot.Tab.SUMMARY, summary(player, data, god, settled, now));
        tabs.put(StatusSnapshot.Tab.BLESSINGS, blessings(data, god, compiled));
        tabs.put(StatusSnapshot.Tab.WORSHIP, worship(data, god, compiled, now));
        tabs.put(StatusSnapshot.Tab.DEVOTION, devotion(player, data, god, gameTime));
        tabs.put(StatusSnapshot.Tab.RITUALS, rituals(data, god, compiled, gameTime));
        tabs.put(StatusSnapshot.Tab.AFFLICTIONS, afflictions(player, data));
        tabs.put(StatusSnapshot.Tab.ENCOUNTERS, encounters(player, data, god));
        tabs.put(StatusSnapshot.Tab.RIVALRY, rivalry(player, god));
        return new StatusSnapshot(SESSION, gameTime * 16 + (System.nanoTime() & 15), tabs);
    }

    // --- Summary ----------------------------------------------------------------------------

    private static List<Component> summary(ServerPlayer player, PlayerDivinityData data, @Nullable GodDefinition god,
                                           WorshipResult settled, long now) {
        List<Component> lines = new ArrayList<>();
        if (god == null) {
            if (data.getChosenGodId() != null) {
                lines.add(header("runic_gods.status.missing", data.getChosenGodId()));
                lines.add(muted("runic_gods.status.why.missing"));
            } else {
                lines.add(header("runic_gods.status.unbound"));
                lines.add(text(data.getBlessingState() == BlessingState.UNBOUND_COOLDOWN
                                ? "runic_gods.status.why.cooldown" : "runic_gods.status.why.unbound",
                        FaithClock.describe(FaithClock.faithCooldownRemainingMs(player, data))));
            }
            title(lines, data);
            return lines;
        }
        lines.add(header("runic_gods.status.patron", god.displayName()));
        lines.add(muted("runic_gods.status.domain", god.divineDomain(), String.join(", ", god.domains())));
        DivineTier tier = settled.newTier();
        lines.add(text("runic_gods.status.tier", tierName(tier), fmt(settled.newFavor()), fmt(FavorCalculator.maxFavor(god))));
        int[] thresholds = thresholds(god);
        DivineTier next = null;
        for (int i = 0; i < thresholds.length; i++) {
            if (settled.newFavor() < thresholds[i]) {
                next = DivineTier.fromLevel(i + 1);
                lines.add(text("runic_gods.status.next", tierName(next), thresholds[i],
                        fmt(thresholds[i] - settled.newFavor())));
                break;
            }
        }
        if (next == null) {
            lines.add(text(DevotionService.ascendantUnlocked(data, god) ? "runic_gods.status.next.max"
                    : "runic_gods.status.next.feat", god.displayName()));
        }
        lines.add(state(settled.newState()));
        Component why = whyInactive(data, god, tier, settled);
        if (why != null) {
            lines.add(why);
        }
        long prayer = FaithClock.prayerCooldownRemainingSeconds(data, god);
        lines.add(prayer <= 0 ? good("runic_gods.status.prayer.ready")
                : text("runic_gods.status.prayer.wait", FaithClock.describe(prayer * 1000L)));
        long grace = FavorCalculator.graceRemainingMs(data, god, now);
        lines.add(grace > 0 ? text("runic_gods.status.grace", FaithClock.describe(grace), FaithClock.clockLabel(data))
                : warn("runic_gods.status.grace.lapsed"));
        title(lines, data);
        lines.add(muted("runic_gods.status.more"));
        return lines;
    }

    @Nullable
    private static Component whyInactive(PlayerDivinityData data, GodDefinition god, DivineTier tier, WorshipResult settled) {
        if (data.getTrial() != null && data.getTrial().status().live()) {
            return warn("runic_gods.status.why.trial");
        }
        return switch (settled.newState()) {
            case HALTED -> warn("runic_gods.status.why.halted", god.displayName());
            case MISSING_DEITY -> warn("runic_gods.status.why.missing");
            case UNBOUND_COOLDOWN, UNBOUND -> warn("runic_gods.status.why.unbound");
            case ACTIVE -> tier == DivineTier.NONE
                    ? warn("runic_gods.status.why.no_tier", thresholds(god)[0]) : null;
        };
    }

    private static void title(List<Component> lines, PlayerDivinityData data) {
        String title = data.getDevotion().title();
        if (title != null) {
            lines.add(text("runic_gods.status.title", Titles.name(title)));
        }
    }

    // --- Blessings --------------------------------------------------------------------------

    private static List<Component> blessings(PlayerDivinityData data, @Nullable GodDefinition god, @Nullable CompiledGod compiled) {
        List<Component> lines = new ArrayList<>();
        if (god == null || compiled == null) {
            lines.add(muted("runic_gods.status.blessings.none"));
            return lines;
        }
        DivineTier tier = data.getCurrentTier();
        boolean flowing = data.getBlessingState() == BlessingState.ACTIVE && tier != DivineTier.NONE
                && (data.getTrial() == null || !data.getTrial().status().live());
        lines.add(header(flowing ? "runic_gods.status.blessings.active" : "runic_gods.status.blessings.inactive",
                tierName(tier)));
        for (BlessingCompiler.CompiledEffect effect : compiled.blessings().effectiveFor(tier)) {
            lines.add(effectLine(effect, flowing ? ChatFormatting.WHITE : ChatFormatting.GRAY));
        }
        if (tier.getLevel() < DivineTier.ASCENDANT.getLevel()) {
            DivineTier next = DivineTier.fromLevel(tier.getLevel() + 1);
            List<BlessingCompiler.CompiledEffect> upcoming = compiled.blessings().effectiveFor(next);
            if (!upcoming.isEmpty()) {
                lines.add(header("runic_gods.status.blessings.next", tierName(next)));
                for (BlessingCompiler.CompiledEffect effect : upcoming) {
                    lines.add(effectLine(effect, ChatFormatting.GRAY));
                }
            }
        }
        lines.add(muted("runic_gods.status.blessings.replace"));
        return lines;
    }

    /** A compiled effect's summary; arguments that are themselves translation keys are translated. */
    static Component effectLine(BlessingCompiler.CompiledEffect effect, ChatFormatting color) {
        return Component.literal("- ").append(summary(effect)).withStyle(color);
    }

    /** The one-line description of a compiled effect, for any audience. */
    public static Component summary(BlessingCompiler.CompiledEffect effect) {
        Object[] args = new Object[effect.summaryArgs().size()];
        for (int i = 0; i < args.length; i++) {
            String arg = effect.summaryArgs().get(i);
            args[i] = looksLikeKey(arg) ? Component.translatable(arg) : arg;
        }
        return Component.translatable(effect.summaryKey(), args);
    }

    private static boolean looksLikeKey(String arg) {
        return arg.matches("[a-z0-9_]+(\\.[a-z0-9_]+){2,}");
    }

    // --- Worship ----------------------------------------------------------------------------

    private static List<Component> worship(PlayerDivinityData data, @Nullable GodDefinition god,
                                           @Nullable CompiledGod compiled, long now) {
        List<Component> lines = new ArrayList<>();
        if (god == null) {
            lines.add(muted("runic_gods.status.worship.unbound"));
            return lines;
        }
        lines.add(header("runic_gods.status.worship.prayer"));
        long prayer = FaithClock.prayerCooldownRemainingSeconds(data, god);
        lines.add(prayer <= 0 ? good("runic_gods.status.prayer.ready")
                : text("runic_gods.status.prayer.wait", FaithClock.describe(prayer * 1000L)));
        if (compiled != null) {
            lines.add(muted("runic_gods.status.prayer.favor", fmt(compiled.prayerFavor() * FaithPolicy.current().favorGainMultiplier()),
                    god.worship().prayer().minSeconds()));
        }
        lines.add(header("runic_gods.status.worship.maintenance"));
        long grace = FavorCalculator.graceRemainingMs(data, god, now);
        lines.add(grace > 0 ? text("runic_gods.status.grace", FaithClock.describe(grace), FaithClock.clockLabel(data))
                : warn("runic_gods.status.grace.lapsed"));
        lines.add(muted(FaithPolicy.current().prayerMaintains() ? "runic_gods.status.maintenance.prayer_or_offering"
                : "runic_gods.status.maintenance.offering"));

        lines.add(header("runic_gods.status.worship.offerings"));
        DisplaySnapshot.GodDisplay display = DisplaySnapshot.current().god(god.id());
        DisplaySnapshot.OfferingSummary summary = display == null ? DisplaySnapshot.OfferingSummary.NONE : display.offerings();
        if (!summary.acceptItems().isEmpty() || !summary.acceptTags().isEmpty()) {
            List<String> accepted = new ArrayList<>(summary.acceptItems());
            summary.acceptTags().forEach(tag -> accepted.add("#" + tag));
            lines.add(text("runic_gods.status.offering.accepts", String.join(", ", accepted.subList(0, Math.min(12, accepted.size())))));
        } else {
            lines.add(text("runic_gods.status.offering.anything"));
        }
        for (String evidence : summary.evidence()) {
            lines.add(muted("runic_gods.status.offering.evidence." + evidence));
        }
        if (summary.mustBeUnused()) lines.add(muted("runic_gods.status.offering.unused"));
        if (!summary.minRarity().isEmpty()) lines.add(muted("runic_gods.status.offering.rarity", summary.minRarity()));
        var ledger = com.otectus.runic_gods.offering.OfferingService.ledgerSnapshot(data, god);
        if (ledger.isEmpty()) {
            lines.add(muted("runic_gods.status.offering.fresh"));
        } else {
            lines.add(muted("runic_gods.status.offering.recent"));
            ledger.entrySet().stream().sorted((a, b) -> Double.compare(b.getValue(), a.getValue())).limit(8)
                    .forEach(entry -> lines.add(text("runic_gods.status.offering.category", entry.getKey(),
                            Math.round(com.otectus.runic_gods.offering.OfferingService.nextUnitShare(god, entry.getValue()) * 100))));
        }
        return lines;
    }

    // --- Devotion ---------------------------------------------------------------------------

    private static List<Component> devotion(ServerPlayer player, PlayerDivinityData data, @Nullable GodDefinition god,
                                            long gameTime) {
        List<Component> lines = new ArrayList<>();
        if (god == null) {
            lines.add(muted("runic_gods.status.devotion.unbound"));
            mastery(lines, data);
            return lines;
        }
        DevotionDefinition definition = DevotionService.definition(god.id().toString());
        long online = data.getClock().onlineTicks();
        lines.add(header("runic_gods.status.devotion.objectives"));
        for (ObjectiveSpec spec : DevotionService.activeObjectives(player, definition)) {
            ObjectiveProgress progress = data.getDevotion().peek(spec.key());
            int done = progress == null ? 0 : progress.progress();
            long cooldown = progress == null ? 0L : progress.cooldownEnd() - online;
            MutableComponent line = Component.literal("- ").append(DevotionText.name(spec))
                    .append(Component.literal(": "));
            if (cooldown > 0) {
                line.append(Component.translatable("runic_gods.status.devotion.cooldown", FaithClock.describeTicks(cooldown)));
                lines.add(line.withStyle(ChatFormatting.GRAY));
            } else {
                line.append(Component.translatable("runic_gods.status.devotion.progress", done, Math.max(1, spec.goal()),
                        fmt(spec.favor())));
                lines.add(line);
            }
            lines.add(Component.literal("  ").append(DevotionText.description(spec)).withStyle(ChatFormatting.GRAY));
        }
        DevotionState.Contract contract = data.getDevotion().contract();
        if (contract != null) {
            lines.add(header("runic_gods.status.devotion.contract"));
            lines.add(text("runic_gods.status.devotion.contract.line", contract.objective, contract.progress, contract.goal,
                    FaithClock.describeTicks(Math.max(0L, contract.deadlineTick - gameTime))));
        }
        VowSpec vowSpec = definition.vow();
        DevotionState.Vow vow = data.getDevotion().vow();
        lines.add(header("runic_gods.status.devotion.vow"));
        if (vow != null && vowSpec != null) {
            lines.add(Component.literal("- ").append(DevotionText.name(vowSpec)).append(" ")
                    .append(Component.translatable("runic_gods.status.devotion.vow.left",
                            FaithClock.describeTicks(Math.max(0L, vow.endOnline - online)))));
        } else if (vowSpec != null) {
            long cooldown = data.getDevotion().vowCooldownEnd() - online;
            lines.add(cooldown > 0 ? muted("runic_gods.status.devotion.vow.cooldown", FaithClock.describeTicks(cooldown))
                    : Component.literal("- ").append(DevotionText.name(vowSpec)).append(" ")
                    .append(Component.translatable("runic_gods.status.devotion.vow.offer", fmt(vowSpec.reward()))));
            lines.add(Component.literal("  ").append(DevotionText.description(vowSpec)).withStyle(ChatFormatting.GRAY));
        } else {
            lines.add(muted("runic_gods.status.devotion.vow.none"));
        }
        lines.add(header("runic_gods.status.devotion.feat"));
        Mastery mastery = data.getDevotion().peekMastery(god.id().toString());
        if (DevotionService.ascendantUnlocked(data, god)) {
            lines.add(good(mastery != null && mastery.grandfathered() ? "runic_gods.status.feat.grandfathered"
                    : "runic_gods.status.feat.done", god.displayName()));
        } else if (definition.feat() != null) {
            for (FeatSpec.Alternative road : definition.feat().anyOf()) {
                lines.add(text("runic_gods.status.feat.road", featRoad(road, god)));
            }
        } else {
            lines.add(muted("runic_gods.status.feat.none"));
        }
        mastery(lines, data);
        // Active Divine Quest & Discovered Sacred Sites
        lines.add(header("runic_gods.status.quests.header"));
        var activeQuest = com.otectus.runic_gods.quest.DivineQuestManager.activeDefinition(data);
        if (activeQuest != null) {
            int idx = data.getQuests().stageIndex();
            var stage = activeQuest.stages().get(Math.min(idx, activeQuest.stages().size() - 1));
            lines.add(text("runic_gods.status.quests.active",
                    Component.translatable(activeQuest.titleKey()),
                    idx + 1, activeQuest.stages().size(),
                    data.getQuests().stageProgress(), stage.count()));
            lines.add(muted("runic_gods.status.quests.stage_desc", Component.translatable(stage.descriptionKey())));
        } else {
            lines.add(muted("runic_gods.status.quests.none", data.getQuests().completedQuests().size()));
        }
        lines.add(header("runic_gods.status.sites.header"));
        lines.add(text("runic_gods.status.sites.discovered", data.getPilgrimages().discoveredCount()));
        return lines;
    }

    /** One road to the Ascendant feat, in words. */
    public static Component featRoad(FeatSpec.Alternative road, GodDefinition god) {
        List<Component> parts = new ArrayList<>();
        if (road.allObjectives()) parts.add(Component.translatable("runic_gods.status.feat.all_objectives"));
        if (!road.objectives().isEmpty()) parts.add(Component.translatable("runic_gods.status.feat.objectives", road.objectives().size()));
        if (road.vowsKept() > 0) parts.add(Component.translatable("runic_gods.status.feat.vows", road.vowsKept()));
        if (road.contracts() > 0) parts.add(Component.translatable("runic_gods.status.feat.contracts", road.contracts()));
        if (road.avatar()) parts.add(Component.translatable("runic_gods.status.feat.avatar", god.displayName()));
        MutableComponent joined = Component.empty();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) joined.append(Component.translatable("runic_gods.status.and"));
            joined.append(parts.get(i));
        }
        return joined;
    }

    private static void mastery(List<Component> lines, PlayerDivinityData data) {
        if (data.getDevotion().allMastery().isEmpty()) {
            return;
        }
        lines.add(header("runic_gods.status.mastery"));
        data.getDevotion().allMastery().forEach((godId, mastery) -> lines.add(text("runic_gods.status.mastery.line",
                DevotionText.god(godId), mastery.totalObjectives(), mastery.contracts(), mastery.vowsKept(),
                mastery.avatarVictories(), mastery.flawlessVictories(),
                Component.translatable(mastery.feat() ? "runic_gods.status.yes" : "runic_gods.status.no"))));
        List<String> earned = Titles.earned(data);
        if (!earned.isEmpty()) {
            MutableComponent names = Component.empty();
            for (int i = 0; i < earned.size() && i < 12; i++) {
                if (i > 0) names.append(", ");
                names.append(Titles.name(earned.get(i)));
            }
            lines.add(muted("runic_gods.status.titles", names));
        }
    }

    // --- Rituals ----------------------------------------------------------------------------

    private static List<Component> rituals(PlayerDivinityData data, @Nullable GodDefinition god, @Nullable CompiledGod compiled,
                                           long gameTime) {
        List<Component> lines = new ArrayList<>();
        if (god == null || compiled == null) {
            lines.add(muted("runic_gods.status.rituals.unbound"));
            return lines;
        }
        RitualDeclaration selected = RitualService.selected(data, god);
        List<RitualDeclaration> unlocked = RitualService.unlocked(data, god);
        lines.add(header("runic_gods.status.rituals.unlocked"));
        if (unlocked.isEmpty()) {
            lines.add(muted("runic_gods.status.rituals.none"));
        }
        for (RitualDeclaration ritual : unlocked) {
            long seconds = MonumentCooldowns.remainingSeconds(data, god.id().toString(), ritual.type(), gameTime);
            MutableComponent line = Component.literal(selected != null && selected.type().equals(ritual.type()) ? "> " : "- ")
                    .append(RitualService.name(ritual.type())).append(": ")
                    .append(seconds > 0 ? Component.translatable("runic_gods.status.rituals.cooldown", FaithClock.describe(seconds * 1000L))
                            : Component.translatable("runic_gods.status.rituals.ready"));
            lines.add(line.withStyle(seconds > 0 ? ChatFormatting.GRAY : ChatFormatting.WHITE));
            lines.add(Component.literal("  ").append(RitualService.description(ritual.type())).withStyle(ChatFormatting.GRAY));
        }
        for (Map.Entry<DivineTier, RitualDeclaration> entry : compiled.rituals().entrySet()) {
            if (entry.getKey().getLevel() > data.getCurrentTier().getLevel()) {
                lines.add(muted("runic_gods.status.rituals.locked", RitualService.name(entry.getValue().type()), tierName(entry.getKey())));
            }
        }
        lines.add(muted("runic_gods.status.rituals.how"));
        return lines;
    }

    // --- Afflictions ------------------------------------------------------------------------

    private static List<Component> afflictions(ServerPlayer player, PlayerDivinityData data) {
        List<Component> lines = new ArrayList<>();
        TrialRecord trial = data.getTrial();
        if (trial != null) {
            GodDefinition trialGod = resolve(trial.abandonedGodId());
            lines.add(header("runic_gods.status.trial", trialGod == null ? trial.abandonedGodId() : trialGod.displayName()));
            if (trial.status() == TrialRecord.Status.RECOVERY_REQUIRED) {
                lines.add(warn("runic_gods.status.trial.recovery"));
            } else {
                ApostasyDefinition.PhaseConfig phase = trialGod == null ? null : trialGod.apostasy().trials().getPhase(trial.phase());
                long left = phase == null ? 0L : Math.max(0L, phase.durationSeconds() * 20L - trial.elapsedActiveTicks());
                lines.add(text("runic_gods.status.trial.phase", trial.phase(), FaithClock.describeTicks(left),
                        Component.translatable("runic_gods.trial.status." + trial.status().key())));
                lines.add(muted("runic_gods.status.trial.finale",
                        Component.translatable("runic_gods.trial.finale." + trial.finale().key() + ".goal",
                                trialGod == null ? "?" : trialGod.displayName())));
                lines.add(muted(ApostasyTrialManager.cancellable(trial) ? "runic_gods.status.trial.cancel"
                        : "runic_gods.status.trial.no_cancel"));
            }
        }
        lines.add(header("runic_gods.status.curse"));
        if (LatentCurseManager.hasCurse(player)) {
            ApostasyDefinition.CurseDefinition curse = LatentCurseManager.curseOf(data);
            lines.add(warn("runic_gods.status.curse.active", DevotionText.god(data.getLastAbandonedGodId()),
                    FaithClock.describe(LatentCurseManager.getRemainingCurseMs(player)), FaithClock.clockLabel(data)));
            for (ApostasyDefinition.CurseEffect effect : curse.effects()) {
                ResourceLocation id = ResourceLocation.tryParse(effect.effectId());
                var mobEffect = id == null ? null : net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.get(id);
                lines.add(Component.literal("- ").append(mobEffect == null ? Component.literal(effect.effectId())
                        : mobEffect.getDisplayName().copy()).append(" " + (effect.amplifier() + 1)).withStyle(ChatFormatting.GRAY));
            }
            lines.add(muted("runic_gods.status.curse.damage", Math.round((curse.damageMultiplier() - 1f) * 100f)));
            if (LatentCurseManager.inGrace(player)) lines.add(good("runic_gods.status.curse.grace"));
        } else {
            lines.add(muted("runic_gods.status.curse.none"));
        }
        ScarData scars = data.getScarData();
        lines.add(header("runic_gods.status.scars"));
        if (scars.getScarCount() == 0) {
            lines.add(muted("runic_gods.status.scars.none"));
        } else {
            lines.add(text("runic_gods.status.scars.count", scars.getScarCount(), scars.getActiveScarCount()));
            if (scars.getActiveScarCount() > 0) {
                lines.add(muted("runic_gods.status.scars.penalties", pct(scars.getTotalHealthReduction()),
                        pct(scars.getTotalXpPenalty()), pct(scars.getTotalDeathPenalty()),
                        fmt(scars.getTotalLuckReduction()), pct(scars.getTotalDurabilityPenalty())));
            }
        }
        if (Atonement.hasSomethingToAtone(data)) {
            lines.add(text("runic_gods.status.atonement", scars.getAtonementProgress(), Atonement.required()));
        }
        long nowTick = player.getServer() == null ? 0L : player.getServer().overworld().getGameTime();
        if (data.getOmens().hasActiveOmen(nowTick)) {
            String omenId = String.valueOf(data.getOmens().activeOmenId());
            String path = omenId.contains(":") ? omenId.substring(omenId.indexOf(':') + 1) : omenId;
            lines.add(header("runic_gods.status.omen.header"));
            lines.add(good("runic_gods.status.omen.active",
                    Component.translatableWithFallback("runic_gods.omen." + path + ".title", path),
                    FaithClock.describeTicks(Math.max(0L, data.getOmens().activeUntilTick() - nowTick))));
        }
        return lines;
    }

    // --- Encounters -------------------------------------------------------------------------

    private static List<Component> encounters(ServerPlayer player, PlayerDivinityData data, @Nullable GodDefinition god) {
        List<Component> lines = new ArrayList<>();
        if (player.getServer() == null) {
            return lines;
        }
        GodWorldState state = GodWorldState.get(player.getServer());
        if (god != null) {
            lines.add(header("runic_gods.status.encounters.patron", god.displayName()));
            long arenas = state.getAllArenas().stream().filter(arena -> god.id().toString().equals(arena.godId())).count();
            long alive = state.getAllArenas().stream()
                    .filter(arena -> god.id().toString().equals(arena.godId()) && arena.bossAlive()).count();
            lines.add(text("runic_gods.status.encounters.arenas", arenas, alive));
            lines.add(muted(com.otectus.runic_gods.compat.IntegrationRegistry.active(
                    com.otectus.runic_gods.compat.IntegrationRegistry.Integration.BATTLETOWERS)
                    ? "runic_gods.status.encounters.towers" : "runic_gods.status.encounters.no_towers"));
            Component refusal = ChallengeRite.preconditions(player, player.serverLevel());
            lines.add(refusal == null ? good("runic_gods.status.encounters.challenge.ready", god.displayName())
                    : muted("runic_gods.status.encounters.challenge.not", refusal));
        }
        lines.add(header("runic_gods.status.encounters.record"));
        int faced = 0;
        for (GodDefinition each : RunicGodsDataManager.getGods().values()) {
            BossProgress progress = state.getProgress(player.getUUID(), each.id());
            if (progress.kills() == 0) continue;
            faced++;
            int pity = each.boss().signatureWeaponPity();
            lines.add(text("runic_gods.status.encounters.victories", each.displayName(), progress.kills(),
                    Math.max(0, pity - progress.missesSinceWeapon())));
        }
        if (faced == 0) {
            lines.add(muted("runic_gods.status.encounters.none"));
        }
        List<RewardLedger.Entry> pending = state.rewards().pendingFor(player.getUUID());
        lines.add(header("runic_gods.status.rewards"));
        lines.add(pending.isEmpty() ? muted("runic_gods.status.rewards.none")
                : text("runic_gods.status.rewards.pending", pending.size()));
        return lines;
    }

    // --- Rivalry ----------------------------------------------------------------------------

    private static List<Component> rivalry(ServerPlayer player, @Nullable GodDefinition god) {
        List<Component> lines = new ArrayList<>();
        lines.add(header("runic_gods.status.rivalry.mode",
                Component.translatable("runic_gods.rivalry.mode." + RivalryService.mode().name().toLowerCase(Locale.ROOT))));
        if (god == null) {
            lines.add(muted("runic_gods.status.rivalry.unbound"));
            return lines;
        }
        Map<String, Double> named = RivalryService.namedRivals(god);
        for (GodDefinition rival : RivalryService.rivalsOf(god)) {
            Double weight = named.get(rival.id().toString());
            lines.add(text(weight == null ? "runic_gods.status.rivalry.named_by" : weight >= 1.0
                    ? "runic_gods.status.rivalry.primary" : "runic_gods.status.rivalry.secondary", rival.displayName()));
        }
        if (RivalryService.contests() && player.getServer() != null) {
            String dimension = player.level().dimension().location().toString();
            double pressure = RivalryService.pressureOn(player.getServer(), god, dimension, player.blockPosition());
            RivalryLedger.Standing standing = GodWorldState.get(player.getServer()).rivalry()
                    .standing(RivalryLedger.region(dimension, player.blockPosition()), god.id().toString());
            lines.add(text("runic_gods.status.rivalry.here", Math.round(pressure * 100), standing.victories(),
                    standing.reconciliations()));
            lines.add(muted("runic_gods.status.rivalry.how"));
        }
        // Religious Orders standing & Settlement Patronage
        PlayerDivinityData pData = PlayerDivinityCapability.getOrCreate(player);
        lines.add(header("runic_gods.status.orders.header"));
        if (pData.getOrders().allStanding().isEmpty()) {
            lines.add(muted("runic_gods.status.orders.none"));
        } else {
            pData.getOrders().allStanding().forEach((orderId, pts) -> {
                var rank = pData.getOrders().rank(orderId);
                lines.add(text("runic_gods.status.orders.line",
                        com.otectus.runic_gods.order.OrderService.displayName(orderId),
                        Component.translatable("runic_gods.order.rank." + rank.key()), pts));
            });
        }
        if (player.getServer() != null) {
            var settlement = com.otectus.runic_gods.order.SettlementFaithService.findAt(
                    player.serverLevel(), player.blockPosition());
            if (settlement.isPresent()) {
                var entry = settlement.get();
                lines.add(text("runic_gods.status.settlement.patron", entry.displayName(),
                        MonumentGestures.godName(entry.patronGodId()), entry.recognizedShrines()));
            }
        }
        return lines;
    }

    // --- Text helpers -----------------------------------------------------------------------

    @Nullable
    static GodDefinition resolve(@Nullable String id) {
        if (id == null) return null;
        return RunicIds.tryResolve(id, RunicGodsMod.MODID).map(key -> RunicGodsDataManager.getGods().get(key)).orElse(null);
    }

    private static int[] thresholds(GodDefinition god) {
        var t = god.favor().thresholds();
        return new int[]{t.initiate(), t.devout(), t.exalted(), t.ascendant()};
    }

    static Component tierName(DivineTier tier) {
        return Component.translatable("runic_gods.tier." + tier.getTierKey());
    }

    private static Component state(BlessingState state) {
        return Component.translatable("runic_gods.status.state", MonumentGestures.stateName(state));
    }

    static String fmt(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    private static String pct(double fraction) {
        return Math.round(fraction * 100) + "%";
    }

    static Component header(String key, Object... args) {
        return Component.translatable(key, args).withStyle(ChatFormatting.GOLD);
    }

    static Component text(String key, Object... args) {
        return Component.translatable(key, args);
    }

    static Component muted(String key, Object... args) {
        return Component.translatable(key, args).withStyle(ChatFormatting.GRAY);
    }

    static Component good(String key, Object... args) {
        return Component.translatable(key, args).withStyle(ChatFormatting.GREEN);
    }

    static Component warn(String key, Object... args) {
        return Component.translatable(key, args).withStyle(ChatFormatting.RED);
    }
}
