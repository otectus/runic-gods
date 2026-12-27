package com.otectus.runic_gods.codex;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.apostasy.ApostasyTrialManager;
import com.otectus.runic_gods.apostasy.LatentCurseManager;
import com.otectus.runic_gods.apostasy.TrialFinale;
import com.otectus.runic_gods.capability.DivineTier;
import com.otectus.runic_gods.compat.IntegrationRegistry;
import com.otectus.runic_gods.config.MaintenanceClock;
import com.otectus.runic_gods.config.RewardMode;
import com.otectus.runic_gods.config.RivalryMode;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.config.TrialLogoutPolicy;
import com.otectus.runic_gods.data.ApostasyDefinition;
import com.otectus.runic_gods.data.CompiledGod;
import com.otectus.runic_gods.data.DisplaySnapshot;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.devotion.DevotionDefinition;
import com.otectus.runic_gods.devotion.DevotionText;
import com.otectus.runic_gods.devotion.FeatSpec;
import com.otectus.runic_gods.devotion.ObjectiveSpec;
import com.otectus.runic_gods.devotion.VowSpec;
import com.otectus.runic_gods.effect.BlessingCompiler;
import com.otectus.runic_gods.item.ChallengeTokenItem;
import com.otectus.runic_gods.item.DeitySigilItem;
import com.otectus.runic_gods.item.ability.DefaultWeaponAbilities;
import com.otectus.runic_gods.item.ability.DivineAbilityDefinition;
import com.otectus.runic_gods.monument.RitualDeclaration;
import com.otectus.runic_gods.monument.ritual.RitualService;
import com.otectus.runic_gods.recipe.BindRuneRecipe;
import com.otectus.runic_gods.rivalry.RivalryService;
import com.otectus.runic_gods.status.StatusService;
import com.otectus.runic_gods.util.RunicIds;
import com.otectus.runic_gods.worship.FaithClock;
import com.otectus.runic_gods.worship.FaithPolicy;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeType;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/**
 * Writes the codex pages that only the server can write truthfully: the rules
 * this world runs by, read from its effective profile and configuration, and
 * each god's full reference, read from the compiled definitions every system
 * uses. Nothing here is a second copy of a number - a datapack god or a
 * changed setting is reflected the next time the page is opened.
 *
 * Every page is public knowledge: no player's own state appears on it, so a
 * request needs no permission and reveals nothing (the status screen is the
 * private view).
 */
public final class CodexService {

    /** The subject of the world-rules page. */
    public static final String WORLD = "world";
    /** Prefix of a patron page's subject, followed by the god id. */
    public static final String PATRON_PREFIX = "patron:";
    public static final int MAX_LINES = 192;
    public static final int MAX_SUBJECT = 256;

    private CodexService() {
    }

    /** The page for {@code subject}, or one saying why there is none. */
    public static List<CodexLine> compose(MinecraftServer server, String subject) {
        List<CodexLine> lines;
        if (WORLD.equals(subject)) {
            lines = world(server);
        } else if (subject.startsWith(PATRON_PREFIX)) {
            GodDefinition god = resolve(subject.substring(PATRON_PREFIX.length()));
            lines = god == null ? List.of(CodexLine.note(tr("runic_gods.codex.gen.unknown_god",
                    subject.substring(PATRON_PREFIX.length())))) : patron(server, god);
        } else {
            lines = List.of(CodexLine.note(tr("runic_gods.codex.gen.unknown_subject")));
        }
        if (lines.size() > MAX_LINES) {
            List<CodexLine> capped = new ArrayList<>(lines.subList(0, MAX_LINES - 1));
            capped.add(CodexLine.note(tr("runic_gods.codex.gen.truncated")));
            return capped;
        }
        return lines;
    }

    @Nullable
    static GodDefinition resolve(String raw) {
        return RunicIds.tryResolve(raw, RunicGodsMod.MODID).map(id -> RunicGodsDataManager.getGods().get(id)).orElse(null);
    }

    // --- Rules of this world ---------------------------------------------------------------

    static List<CodexLine> world(@Nullable MinecraftServer server) {
        Lines out = new Lines();
        FaithPolicy policy = FaithPolicy.current();
        var common = RunicGodsConfig.COMMON;
        var config = RunicGodsConfig.SERVER;
        boolean online = policy.clock() == MaintenanceClock.ONLINE;
        Component clock = tr(online ? "runic_gods.time.clock.online" : "runic_gods.time.clock.real_time");

        out.title(tr("runic_gods.codex.entry.world_rules"));
        out.text(tr("runic_gods.codex.gen.world.profile." + policy.profile().name().toLowerCase(Locale.ROOT)));

        out.header(tr("runic_gods.codex.gen.world.section.time"));
        out.text(tr(online ? "runic_gods.codex.gen.world.clock.online" : "runic_gods.codex.gen.world.clock.real_time"));
        if (!online) {
            out.text(policy.offlineDecay()
                    ? tr("runic_gods.codex.gen.world.offline_decay", FaithClock.describe(policy.offlineCapMs()))
                    : tr("runic_gods.codex.gen.world.no_offline_decay"));
        }
        out.text(tr(policy.prayerMaintains() ? "runic_gods.codex.gen.world.prayer_maintains"
                : "runic_gods.codex.gen.world.prayer_only_favor"));
        if (policy.pauseWhilePraying()) out.note(tr("runic_gods.codex.gen.world.prayer_pauses_decay"));
        if (Math.abs(policy.favorGainMultiplier() - 1.0) > 1.0e-6) {
            out.text(tr("runic_gods.codex.gen.world.favor_gain", fmt(policy.favorGainMultiplier())));
        }

        out.header(tr("runic_gods.codex.gen.world.section.binding"));
        out.text(tr(config.bindingEnabled.get() ? "runic_gods.codex.gen.world.binding.on" : "runic_gods.codex.gen.world.binding.off"));
        out.text(tr(config.allowReplacementMonuments.get() ? "runic_gods.codex.gen.world.replacement.on"
                : "runic_gods.codex.gen.world.replacement.off"));
        out.text(common.allowMonumentBreaking.get() ? tr("runic_gods.codex.gen.world.breaking.allowed")
                : tr(config.allowOwnerRelocation.get() ? "runic_gods.codex.gen.world.breaking.relocate"
                : "runic_gods.codex.gen.world.breaking.protected"));
        if (!common.locatorCraftingEnabled.get()) out.note(tr("runic_gods.codex.gen.world.locators_uncraftable"));

        out.header(tr("runic_gods.codex.gen.world.section.offerings"));
        out.text(tr("runic_gods.codex.gen.world.bulk", config.bulkOfferMaxUnits.get()));
        out.text(tr(config.protectValuables.get() ? "runic_gods.codex.gen.world.protect.on" : "runic_gods.codex.gen.world.protect.off"));
        out.text(tr("runic_gods.codex.gen.world.half_life", online
                ? FaithClock.describe(config.adventurerHalfLifeMinutes.get() * 60_000L)
                : FaithClock.describe(config.classicHalfLifeHours.get() * 3_600_000L), clock));

        out.header(tr("runic_gods.codex.gen.world.section.devotion"));
        out.text(tr(config.devotionEnabled.get() ? "runic_gods.codex.gen.world.devotion.on" : "runic_gods.codex.gen.world.devotion.off"));
        if (!config.vowsEnabled.get()) out.text(tr("runic_gods.codex.gen.world.vows.off"));
        if (config.timingLeniency.get() > 1.0 + 1.0e-6) {
            out.text(tr("runic_gods.codex.gen.world.leniency", fmt(config.timingLeniency.get())));
        }
        out.text(tr(config.ritualsEnabled.get()
                ? (policy.classicRituals() ? "runic_gods.codex.gen.world.rituals.classic" : "runic_gods.codex.gen.world.rituals.session")
                : "runic_gods.codex.gen.world.rituals.off"));
        if (config.ritualsEnabled.get() && Math.abs(config.ritualCooldownMultiplier.get() - 1.0) > 1.0e-6) {
            out.note(tr("runic_gods.codex.gen.world.ritual_multiplier", fmt(config.ritualCooldownMultiplier.get())));
        }

        out.header(tr("runic_gods.codex.gen.world.section.departure"));
        if (!common.allowApostasy.get()) {
            out.text(tr("runic_gods.codex.gen.world.departure.off"));
        } else {
            out.text(tr("runic_gods.codex.gen.world.faith_cooldown", online
                    ? FaithClock.describeTicks(policy.faithCooldownTicks()) : FaithClock.describe(policy.faithCooldownMs()), clock));
            out.text(policy.curseOverrideTicks() > 0L && online
                    ? tr("runic_gods.codex.gen.world.curse.fixed", FaithClock.describeTicks(policy.curseOverrideTicks()), clock)
                    : tr("runic_gods.codex.gen.world.curse.own"));
            out.text(tr(policy.classicDepartures() ? "runic_gods.codex.gen.world.curse.full"
                    : "runic_gods.codex.gen.world.curse.softened"));
            out.text(tr(policy.classicDepartures() ? "runic_gods.codex.gen.world.finale.legacy"
                    : "runic_gods.codex.gen.world.finale.own"));
            out.text(tr(config.trialLogoutPolicy.get() == TrialLogoutPolicy.FAIL
                    ? "runic_gods.codex.gen.world.logout.fail" : "runic_gods.codex.gen.world.logout.pause"));
            out.text(tr(policy.classicDepartures() ? "runic_gods.codex.gen.world.death.fail"
                    : "runic_gods.codex.gen.world.death.restart"));
            out.text(config.atonementEnabled.get()
                    ? tr("runic_gods.codex.gen.world.atonement.on", config.atonementCompletions.get())
                    : tr("runic_gods.codex.gen.world.atonement.off"));
            out.text(tr(config.returnEnabled.get() ? "runic_gods.codex.gen.world.return.on" : "runic_gods.codex.gen.world.return.off"));
            if (config.curseRespawnGraceSeconds.get() > 0) {
                out.note(tr("runic_gods.codex.gen.world.respawn_grace", config.curseRespawnGraceSeconds.get()));
            }
        }
        out.note(tr(config.faithReleaseEnabled.get() ? "runic_gods.codex.gen.world.release.on"
                : "runic_gods.codex.gen.world.release.off"));

        out.header(tr("runic_gods.codex.gen.world.section.avatars"));
        if (!common.bossesEnabled.get()) {
            out.text(tr("runic_gods.codex.gen.world.avatars.off"));
        } else {
            boolean towers = IntegrationRegistry.active(IntegrationRegistry.Integration.BATTLETOWERS);
            out.text(tr(towers ? "runic_gods.codex.gen.world.towers.on" : "runic_gods.codex.gen.world.towers.off"));
            if (towers) {
                out.text(tr(common.babtCollapseConqueredTowers.get() ? "runic_gods.codex.gen.world.towers.collapse.on"
                        : "runic_gods.codex.gen.world.towers.collapse.off"));
            }
            out.text(config.challengeEnabled.get()
                    ? tr("runic_gods.codex.gen.world.challenge.on",
                    tr("runic_gods.tier." + DivineTier.fromLevel(config.challengeMinimumTier.get()).getTierKey()),
                    config.challengeMaxConcurrent.get())
                    : tr("runic_gods.codex.gen.world.challenge.off"));
            out.text(tr(config.rewardMode.get() == RewardMode.SHARED ? "runic_gods.codex.gen.world.rewards.shared"
                    : "runic_gods.codex.gen.world.rewards.personal"));
            out.text(tr("runic_gods.codex.gen.world.participation",
                    pct(config.participationDamageFraction.get()), config.participationPresenceSeconds.get()));
            if (config.reconnectGraceSeconds.get() > 0) {
                out.note(tr("runic_gods.codex.gen.world.reconnect", FaithClock.describe(config.reconnectGraceSeconds.get() * 1000L)));
            }
            out.text(tr(common.sigilSummonEnabled.get() ? "runic_gods.codex.gen.world.sigil.on" : "runic_gods.codex.gen.world.sigil.off"));
            if (Math.abs(common.bossDifficultyMultiplier.get() - 1.0) > 1.0e-6) {
                out.text(tr("runic_gods.codex.gen.world.difficulty", fmt(common.bossDifficultyMultiplier.get())));
            }
            out.note(tr(common.multiplayerScalingEnabled.get() ? "runic_gods.codex.gen.world.scaling.on"
                    : "runic_gods.codex.gen.world.scaling.off"));
            out.note(tr("runic_gods.codex.gen.world.reset", FaithClock.describe(common.resetAfterSeconds.get() * 1000L)));
        }

        out.header(tr("runic_gods.codex.gen.world.section.rivalry"));
        RivalryMode mode = RivalryService.mode();
        // LEGACY still needs its common master switch before anything runs.
        String rivalry = mode == RivalryMode.LEGACY && !RivalryService.legacy() ? "off"
                : mode.name().toLowerCase(Locale.ROOT);
        out.text(tr("runic_gods.codex.gen.world.rivalry." + rivalry));
        if (mode == RivalryMode.CONTESTS) {
            out.note(tr("runic_gods.codex.gen.world.rivalry.numbers", fmt(config.rivalContestFavor.get()),
                    fmt(config.rivalReconciliationFavor.get()), config.rivalReconciliationRadius.get()));
        }
        return out.lines;
    }

    // --- A patron's reference ---------------------------------------------------------------

    static List<CodexLine> patron(@Nullable MinecraftServer server, GodDefinition god) {
        Lines out = new Lines();
        FaithPolicy policy = FaithPolicy.current();
        boolean online = policy.clock() == MaintenanceClock.ONLINE;
        Component clock = tr(online ? "runic_gods.time.clock.online" : "runic_gods.time.clock.real_time");
        CompiledGod compiled = RunicGodsDataManager.getCompiled(god.id());
        Component name = Component.literal(god.displayName());

        out.title(name.copy().withStyle(ChatFormatting.BOLD));
        out.text(tr("runic_gods.codex.patron.domain", god.divineDomain(), String.join(", ", god.domains())));
        if (!god.philosophy().isEmpty()) {
            out.text(Component.literal("“" + god.philosophy() + "”").withStyle(ChatFormatting.ITALIC));
        }
        List<GodDefinition> rivals = RivalryService.rivalsOf(god);
        if (!rivals.isEmpty()) {
            out.text(tr("runic_gods.codex.patron.rivals", String.join(", ", rivals.stream().map(GodDefinition::displayName).toList())));
        }

        // Favor and worship
        var thresholds = god.favor().thresholds();
        out.header(tr("runic_gods.codex.gen.patron.section.worship"));
        out.text(tr("runic_gods.codex.patron.tiers", thresholds.initiate(), thresholds.devout(), thresholds.exalted(),
                thresholds.ascendant(), Math.round(god.favor().cap())));
        out.text(tr(online ? "runic_gods.codex.gen.patron.decay.online" : "runic_gods.codex.gen.patron.decay.real_time",
                fmt(god.favor().decayPerDay())));
        var prayer = god.worship().prayer();
        float prayerFavor = (compiled == null ? prayer.favor() : compiled.prayerFavor()) * (float) policy.favorGainMultiplier();
        out.text(tr("runic_gods.codex.gen.patron.prayer", prayer.minSeconds(), fmt(prayerFavor),
                FaithClock.describe(prayer.cooldownSeconds() * 1000L)));
        long graceMs = online
                ? (compiled == null ? 0L : compiled.adventurerGraceTicks() * 50L)
                : FaithClock.classicGraceMs(god);
        out.text(tr(policy.prayerMaintains() ? "runic_gods.codex.gen.patron.grace.prayer"
                : "runic_gods.codex.gen.patron.grace.offering", FaithClock.describe(graceMs), clock));

        // Offerings
        out.header(tr("runic_gods.codex.gen.patron.section.offerings"));
        DisplaySnapshot.GodDisplay display = DisplaySnapshot.current().god(god.id());
        DisplaySnapshot.OfferingSummary offerings = display == null ? DisplaySnapshot.OfferingSummary.NONE : display.offerings();
        if (offerings.acceptItems().isEmpty() && offerings.acceptTags().isEmpty()) {
            out.text(tr("runic_gods.codex.patron.offers_anything"));
        } else {
            out.text(tr("runic_gods.codex.gen.patron.accepts", OfferingNames.accepted(offerings, 24)));
        }
        if (!offerings.denyTags().isEmpty()) {
            out.note(tr("runic_gods.codex.gen.patron.denies", OfferingNames.tags(offerings.denyTags())));
        }
        for (String evidence : offerings.evidence()) {
            out.note(tr("runic_gods.status.offering.evidence." + evidence));
        }
        if (offerings.mustBeUnused()) out.note(tr("runic_gods.status.offering.unused"));
        if (!offerings.minRarity().isEmpty()) out.note(tr("runic_gods.status.offering.rarity", offerings.minRarity()));

        // Recipes that carry this god
        if (server != null) {
            Component binding = bindingRecipe(server, god.id());
            if (binding != null) out.text(tr("runic_gods.codex.gen.patron.binding", binding));
            Component token = godRecipe(server, god.id(), stack -> stack.getItem() instanceof ChallengeTokenItem
                    ? ChallengeTokenItem.getGodId(stack) : null);
            if (token != null) out.text(tr("runic_gods.codex.gen.patron.token", token));
            Component sigil = godRecipe(server, god.id(), stack -> stack.getItem() instanceof DeitySigilItem
                    ? DeitySigilItem.getGodId(stack) : null);
            if (sigil != null) out.text(tr("runic_gods.codex.gen.patron.sigil", sigil));
        }

        // Blessings and rituals, tier by tier
        out.header(tr("runic_gods.codex.gen.patron.section.blessings"));
        if (compiled == null) {
            out.note(tr("runic_gods.codex.gen.patron.not_compiled"));
        } else {
            int[] needed = {0, thresholds.initiate(), thresholds.devout(), thresholds.exalted(), thresholds.ascendant()};
            for (DivineTier tier : DivineTier.values()) {
                if (tier.getLevel() <= 0) continue;
                out.subheader(tr("runic_gods.codex.gen.patron.tier", tr("runic_gods.tier." + tier.getTierKey()),
                        needed[Math.min(tier.getLevel(), needed.length - 1)]));
                List<BlessingCompiler.CompiledEffect> effects = compiled.blessings().effectiveFor(tier);
                if (effects.isEmpty()) out.note(tr("runic_gods.codex.gen.patron.no_blessings"));
                for (BlessingCompiler.CompiledEffect effect : effects) {
                    out.text(Component.literal("- ").append(StatusService.summary(effect)));
                }
                RitualDeclaration ritual = compiled.rituals().get(tier);
                if (ritual != null) {
                    out.text(tr("runic_gods.codex.gen.patron.ritual", RitualService.name(ritual.type()),
                            FaithClock.describeTicks(FaithClock.ritualCooldownTicks(ritual)), clock));
                    out.note(RitualService.description(ritual.type()));
                }
            }
            out.note(tr("runic_gods.status.blessings.replace"));
        }

        // Devotion
        out.header(tr("runic_gods.codex.gen.patron.section.devotion"));
        DevotionDefinition devotion = compiled == null ? null : compiled.devotion();
        if (devotion == null || (devotion.objectives().isEmpty() && devotion.vow() == null)) {
            out.note(tr("runic_gods.codex.gen.patron.no_devotion"));
        } else {
            for (ObjectiveSpec spec : devotion.objectives()) {
                out.text(Component.literal("- ").append(DevotionText.name(spec)).append(" ")
                        .append(tr(spec.type().contract() ? "runic_gods.codex.gen.patron.objective.contract"
                                : "runic_gods.codex.gen.patron.objective", fmt(spec.favor() * policy.favorGainMultiplier()))));
                out.note(DevotionText.description(spec));
            }
            VowSpec vow = devotion.vow();
            if (vow != null) {
                out.text(tr("runic_gods.codex.gen.patron.vow", DevotionText.name(vow)));
                out.note(DevotionText.description(vow));
                out.note(tr("runic_gods.codex.gen.patron.vow_terms", FaithClock.describeTicks(vow.durationTicks()),
                        fmt(vow.reward()), fmt(vow.stake())));
            }
            FeatSpec feat = devotion.feat();
            if (feat != null) {
                for (FeatSpec.Alternative road : feat.anyOf()) {
                    out.text(tr("runic_gods.status.feat.road", StatusService.featRoad(road, god)));
                }
            }
        }

        // Departure
        out.header(tr("runic_gods.codex.gen.patron.section.departure"));
        ApostasyDefinition apostasy = god.apostasy();
        ApostasyDefinition.TrialDefinition trials = apostasy.trials();
        if (ApostasyTrialManager.canRun(god)) {
            ApostasyDefinition.PhaseConfig one = trials.getPhase(1);
            ApostasyDefinition.PhaseConfig two = trials.getPhase(2);
            ApostasyDefinition.PhaseConfig three = trials.getPhase(3);
            out.text(tr("runic_gods.codex.gen.patron.trial", one.durationSeconds(), two.durationSeconds(), three.durationSeconds()));
            EntityType<?> pursuer = EntityType.byString(two.pursuerType()).orElse(null);
            if (pursuer != null && two.pursuerCount() > 0) {
                out.note(tr("runic_gods.codex.gen.patron.hunters", two.pursuerCount(), pursuer.getDescription()));
            }
            TrialFinale finale = ApostasyTrialManager.finaleFor(god);
            out.text(tr("runic_gods.codex.gen.patron.finale",
                    tr("runic_gods.codex.gen.finale." + finale.key()),
                    tr("runic_gods.trial.finale." + finale.key() + ".goal", god.displayName())));
        } else {
            out.note(tr("runic_gods.codex.gen.patron.no_trial"));
        }
        ApostasyDefinition.CurseDefinition curse = LatentCurseManager.effectiveCurse(apostasy.latentCurse(), policy.classicDepartures());
        MutableComponent effects = Component.empty();
        for (int i = 0; i < curse.effects().size(); i++) {
            ApostasyDefinition.CurseEffect effect = curse.effects().get(i);
            ResourceLocation id = ResourceLocation.tryParse(effect.effectId());
            var mobEffect = id == null ? null : BuiltInRegistries.MOB_EFFECT.get(id);
            if (mobEffect == null) continue;
            if (!effects.getSiblings().isEmpty()) effects.append(", ");
            effects.append(mobEffect.getDisplayName());
            if (effect.amplifier() > 0) {
                effects.append(" ").append(tr("enchantment.level." + (effect.amplifier() + 1)));
            }
        }
        Component curseLength = policy.curseOverrideTicks() > 0L && online
                ? tr("runic_gods.codex.gen.patron.curse_length.fixed", FaithClock.describeTicks(policy.curseOverrideTicks()), clock)
                : tr("runic_gods.codex.gen.patron.curse_length.hours", curse.durationHours());
        out.text(tr("runic_gods.codex.gen.patron.curse", effects.getSiblings().isEmpty()
                ? tr("runic_gods.codex.gen.patron.curse_none") : effects, curseLength));
        out.note(tr("runic_gods.codex.gen.patron.curse_strength", pct(curse.damageMultiplier() - 1.0f), fmt(curse.hungerDrain())));
        ApostasyDefinition.ScarModifiers scar = apostasy.scarModifiers();
        out.text(tr("runic_gods.codex.gen.patron.scar", pct(scar.healthReduction()), pct(scar.xpPenaltyBase()),
                pct(scar.deathPenaltyIncrease()), fmt(scar.luckReduction()), pct(scar.durabilityPenalty())));

        // The avatar and its weapon
        out.header(tr("runic_gods.codex.gen.patron.section.avatar"));
        var boss = god.boss();
        out.text(tr("runic_gods.codex.gen.patron.avatar",
                Component.translatableWithFallback("runic_gods.codex.gen.archetype." + boss.combatArchetype().getPath(),
                        boss.combatArchetype().getPath()),
                Math.round(boss.maxHealth()), Math.round(boss.armor())));
        ItemStack weapon = com.otectus.runic_gods.compat.ModIntegrationLayer.getWeaponForGod(boss);
        if (!weapon.isEmpty()) {
            out.text(tr("runic_gods.codex.gen.patron.weapon", weapon.getHoverName()));
            DivineAbilityDefinition ability = god.weaponAbility() != null ? god.weaponAbility()
                    : DefaultWeaponAbilities.get(god.id().getPath());
            String bare = god.id().getPath();
            if (ability != null) {
                out.note(tr("runic_gods.codex.gen.patron.ability",
                        Component.translatableWithFallback("runic_gods.weapon." + bare + ".ability", ability.name()),
                        Component.translatableWithFallback("runic_gods.weapon." + bare + ".ability.desc", ability.description()),
                        fmt(ability.cooldownTicks() / 20.0)));
            } else {
                ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(weapon.getItem());
                out.note(tr("runic_gods.codex.gen.patron.ability_item",
                        Component.translatableWithFallback("runic_gods.weapon." + itemId.getPath() + ".ability", ""),
                        Component.translatableWithFallback("runic_gods.weapon." + itemId.getPath() + ".ability.desc", "")));
            }
        }
        if (IntegrationRegistry.active(IntegrationRegistry.Integration.BATTLETOWERS)) {
            List<String> towers = boss.spawnTags().stream().filter(tag -> tag.startsWith("tower:"))
                    .map(tag -> tag.substring("tower:".length()).replaceAll("=.*$", "")).toList();
            if (!towers.isEmpty()) {
                MutableComponent kinds = Component.empty();
                for (int i = 0; i < towers.size(); i++) {
                    if (i > 0) kinds.append(", ");
                    kinds.append(Component.translatableWithFallback("runic_gods.codex.gen.tower." + towers.get(i), towers.get(i)));
                }
                out.note(tr("runic_gods.codex.gen.patron.towers", kinds));
            }
        }
        return out.lines;
    }

    // --- Recipes ----------------------------------------------------------------------------

    /** "an unbound Rune, a Forge Compass, ..." from the binding recipe the server loaded. */
    @Nullable
    static Component bindingRecipe(MinecraftServer server, ResourceLocation godId) {
        for (var holder : server.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)) {
            CraftingRecipe recipe = holder.value();
            if (recipe instanceof BindRuneRecipe bind && godId.toString().equals(bind.godId())) {
                MutableComponent parts = tr("runic_gods.codex.patron.unbound_rune");
                for (Ingredient ingredient : bind.declaredIngredients()) {
                    appendIngredient(parts, ingredient);
                }
                return parts;
            }
        }
        return null;
    }

    /** The ingredients of the first crafting recipe whose result is bound to {@code godId}. */
    @Nullable
    static Component godRecipe(MinecraftServer server, ResourceLocation godId,
                               Function<ItemStack, ResourceLocation> godOf) {
        for (var holder : server.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)) {
            CraftingRecipe recipe = holder.value();
            if (recipe instanceof BindRuneRecipe) continue;
            ItemStack result = recipe.getResultItem(server.registryAccess());
            if (result.isEmpty() || !godId.equals(godOf.apply(result))) continue;
            Map<Item, Integer> counts = new java.util.LinkedHashMap<>();
            for (Ingredient ingredient : recipe.getIngredients()) {
                ItemStack[] options = ingredient.getItems();
                if (options.length > 0) counts.merge(options[0].getItem(), 1, Integer::sum);
            }
            MutableComponent parts = Component.empty();
            counts.forEach((item, count) -> {
                if (!parts.getSiblings().isEmpty()) parts.append(", ");
                if (count > 1) parts.append(count + " × ");
                parts.append(item.getDescription());
            });
            return parts;
        }
        return null;
    }

    private static void appendIngredient(MutableComponent parts, Ingredient ingredient) {
        ItemStack[] options = ingredient.getItems();
        if (options.length > 0) {
            parts.append(", ").append(options[0].getHoverName());
        }
    }

    // --- Formatting -------------------------------------------------------------------------

    static MutableComponent tr(String key, Object... args) {
        return Component.translatable(key, args);
    }

    static String fmt(double value) {
        return Math.abs(value - Math.rint(value)) < 1.0e-6 ? String.valueOf((long) Math.rint(value))
                : String.format(Locale.ROOT, "%.2f", value).replaceAll("0+$", "").replaceAll("\\.$", "");
    }

    static String pct(double fraction) {
        return fmt(fraction * 100.0) + "%";
    }

    /** A page under construction, bounded as it grows. */
    private static final class Lines {
        final List<CodexLine> lines = new ArrayList<>();

        void title(Component text) {
            lines.add(CodexLine.title(text));
        }

        void header(Component text) {
            lines.add(CodexLine.header(text));
        }

        /** A heading within a section: set like prose, but never stranded at a page's foot. */
        void subheader(Component text) {
            lines.add(CodexLine.header(text.copy().withStyle(ChatFormatting.UNDERLINE)));
        }

        void text(Component text) {
            lines.add(CodexLine.text(text));
        }

        void note(Component text) {
            lines.add(CodexLine.note(text));
        }
    }
}
