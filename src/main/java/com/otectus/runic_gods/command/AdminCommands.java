package com.otectus.runic_gods.command;

import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.apostasy.ApostasyHandler;
import com.otectus.runic_gods.apostasy.ApostasyTrialManager;
import com.otectus.runic_gods.apostasy.ScarEffectHandler;
import com.otectus.runic_gods.capability.CapabilityHandler;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.data.CompiledGod;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.effect.BlessingCompiler;
import com.otectus.runic_gods.capability.DivineTier;
import com.otectus.runic_gods.rivalry.RivalryService;
import com.otectus.runic_gods.status.StatusService;
import com.otectus.runic_gods.status.StatusSnapshot;
import com.otectus.runic_gods.worldstate.GodWorldState;
import com.otectus.runic_gods.worldstate.RewardDelivery;
import com.otectus.runic_gods.worldstate.TowerAssignment;
import com.otectus.runic_gods.worship.FaithPolicy;
import com.otectus.runic_gods.worship.WorshipCause;
import com.otectus.runic_gods.worship.WorshipRequest;
import com.otectus.runic_gods.worship.WorshipResult;
import com.otectus.runic_gods.worship.WorshipService;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

/**
 * {@code /runic_gods admin}: operator tools that act on another player.
 * Every change goes through the worship transaction or the owning service and
 * is logged with the operator's name and, where asked for, a reason. Anything
 * destructive previews first and needs {@code confirm}.
 */
final class AdminCommands {

    private AdminCommands() {
    }

    static LiteralArgumentBuilder<CommandSourceStack> build() {
        return Commands.literal("admin")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("inspect")
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(ctx -> inspect(ctx, EntityArgument.getPlayer(ctx, "player")))))
                .then(Commands.literal("favor")
                        .then(Commands.literal("set").then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("amount", FloatArgumentType.floatArg(0))
                                        .executes(ctx -> favor(ctx, true, ""))
                                        .then(Commands.argument("reason", StringArgumentType.greedyString())
                                                .executes(ctx -> favor(ctx, true, StringArgumentType.getString(ctx, "reason")))))))
                        .then(Commands.literal("add").then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("amount", FloatArgumentType.floatArg(-1000, 1000))
                                        .executes(ctx -> favor(ctx, false, ""))
                                        .then(Commands.argument("reason", StringArgumentType.greedyString())
                                                .executes(ctx -> favor(ctx, false, StringArgumentType.getString(ctx, "reason"))))))))
                .then(Commands.literal("repair")
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(ctx -> repair(ctx, EntityArgument.getPlayer(ctx, "player")))))
                .then(Commands.literal("trial")
                        .then(Commands.literal("recover").then(Commands.argument("player", EntityArgument.player())
                                .executes(ctx -> {
                                    ServerPlayer target = EntityArgument.getPlayer(ctx, "player");
                                    boolean done = ApostasyTrialManager.recover(target, true);
                                    log(ctx, "trial recover", target, done ? "recovered" : "nothing to recover");
                                    return done ? PlayerCommands.ok(ctx, "runic_gods.command.admin.trial_recovered", target.getName())
                                            : PlayerCommands.fail(ctx, "runic_gods.command.trials.nothing_to_recover");
                                }))))
                .then(Commands.literal("faith")
                        .then(Commands.literal("release").then(Commands.argument("player", EntityArgument.player())
                                .executes(ctx -> {
                                    ServerPlayer target = EntityArgument.getPlayer(ctx, "player");
                                    ApostasyHandler.ApostasyResult result = ApostasyHandler.releaseMissingDeity(target, true);
                                    log(ctx, "faith release", target, result.messageKey());
                                    return result.success() ? PlayerCommands.ok(ctx, result.messageKey(), result.messageArgs())
                                            : PlayerCommands.fail(ctx, result.messageKey(), result.messageArgs());
                                }))))
                .then(Commands.literal("migration")
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(ctx -> migration(ctx, EntityArgument.getPlayer(ctx, "player")))))
                .then(Commands.literal("rewards")
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(ctx -> rewards(ctx, EntityArgument.getPlayer(ctx, "player"), false))
                                .then(Commands.literal("deliver")
                                        .executes(ctx -> rewards(ctx, EntityArgument.getPlayer(ctx, "player"), true)))
                                .then(Commands.literal("recover")
                                        .then(Commands.argument("id", StringArgumentType.greedyString())
                                                .executes(ctx -> recoverReward(ctx, EntityArgument.getPlayer(ctx, "player"),
                                                        StringArgumentType.getString(ctx, "id")))))))
                .then(Commands.literal("reset")
                        .then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("scope", StringArgumentType.word())
                                        .suggests((ctx, builder) -> net.minecraft.commands.SharedSuggestionProvider.suggest(
                                                List.of("all", "scars", "curse", "devotion", "rituals", "boss_progress"), builder))
                                        .executes(ctx -> reset(ctx, EntityArgument.getPlayer(ctx, "player"),
                                                StringArgumentType.getString(ctx, "scope"), false))
                                        .then(Commands.literal("confirm")
                                                .executes(ctx -> reset(ctx, EntityArgument.getPlayer(ctx, "player"),
                                                        StringArgumentType.getString(ctx, "scope"), true))))))
                .then(Commands.literal("diagnose")
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(ctx -> {
                                    ServerPlayer target = EntityArgument.getPlayer(ctx, "player");
                                    for (Component line : com.otectus.runic_gods.binding.BindingService.diagnose(target)) {
                                        ctx.getSource().sendSuccess(() -> line, false);
                                    }
                                    return 1;
                                })))
                .then(Commands.literal("arenas").executes(AdminCommands::arenas)
                        .then(Commands.literal("reconcile").executes(ctx -> {
                            int recovered = com.otectus.runic_gods.worldstate.BossReconciler.reconcile(ctx.getSource().getServer(), 1);
                            return PlayerCommands.ok(ctx, "runic_gods.command.admin.reconciled", recovered);
                        })))
                .then(Commands.literal("encounter")
                        .then(Commands.literal("reset")
                                .then(Commands.argument("god", ResourceLocationArgument.id()).suggests(PlayerCommands.GODS)
                                        .executes(ctx -> resetEncounter(ctx, ResourceLocationArgument.getId(ctx, "god"))))))
                .then(Commands.literal("migration")
                        .then(Commands.literal("world").executes(AdminCommands::worldMigration)))
                .then(Commands.literal("dump")
                        .then(Commands.argument("god", ResourceLocationArgument.id()).suggests(PlayerCommands.GODS)
                                .executes(ctx -> dump(ctx, ResourceLocationArgument.getId(ctx, "god")))))
                .then(Commands.literal("config")
                        .then(Commands.literal("effective").executes(AdminCommands::effective)))
                .then(Commands.literal("integrations").executes(ctx -> {
                    ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.admin.integrations")
                            .withStyle(ChatFormatting.GOLD), false);
                    for (Component line : com.otectus.runic_gods.compat.IntegrationRegistry.describe()) {
                        ctx.getSource().sendSuccess(() -> line, false);
                    }
                    return 1;
                }))
                .then(Commands.literal("omen")
                        .then(Commands.literal("trigger")
                                .then(Commands.argument("omen", ResourceLocationArgument.id())
                                        .suggests((ctx, b) -> net.minecraft.commands.SharedSuggestionProvider.suggestResource(
                                                RunicGodsDataManager.getOmens().keySet(), b))
                                        .executes(ctx -> {
                                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                                            ResourceLocation id = ResourceLocationArgument.getId(ctx, "omen");
                                            var def = RunicGodsDataManager.getOmens().get(id);
                                            if (def == null) {
                                                return PlayerCommands.fail(ctx, "runic_gods.omen.unknown", id.toString());
                                            }
                                            com.otectus.runic_gods.omen.OmenEventManager.trigger(player, def, true);
                                            return PlayerCommands.ok(ctx, "runic_gods.omen.triggered", id.toString());
                                        }))));
    }

    private static int inspect(CommandContext<CommandSourceStack> ctx, ServerPlayer target) {
        StatusSnapshot snapshot = StatusService.build(target);
        ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.admin.inspect", target.getName())
                .withStyle(ChatFormatting.GOLD), false);
        for (StatusSnapshot.Tab tab : StatusSnapshot.Tab.values()) {
            ctx.getSource().sendSuccess(() -> Component.literal("[").append(Component.translatable("runic_gods.status.tab." + tab.key()))
                    .append("]").withStyle(ChatFormatting.YELLOW), false);
            for (Component line : snapshot.lines(tab)) {
                ctx.getSource().sendSuccess(() -> line, false);
            }
        }
        return 1;
    }

    private static int favor(CommandContext<CommandSourceStack> ctx, boolean absolute, String reason) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer target = EntityArgument.getPlayer(ctx, "player");
        float amount = FloatArgumentType.getFloat(ctx, "amount");
        WorshipResult result = WorshipService.submit(absolute
                ? WorshipRequest.setFavor(target, WorshipCause.ADMIN_COMMAND, amount)
                : WorshipRequest.addFavor(target, WorshipCause.ADMIN_COMMAND, amount));
        if (!result.accepted()) {
            result.rejection().ifPresent(rejection -> ctx.getSource().sendFailure(rejection.message()));
            return 0;
        }
        log(ctx, absolute ? "favor set" : "favor add", target, amount + (reason.isEmpty() ? "" : " - " + reason));
        ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.admin.favor", target.getName(),
                String.format(java.util.Locale.ROOT, "%.1f", result.newFavor()),
                Component.translatable("runic_gods.tier." + result.newTier().getTierKey())), true);
        return 1;
    }

    /**
     * Puts a player's divine state back together without taking anything:
     * a broken trial is dropped, a bare trial flag cleared, tier and effects
     * re-derived, scars recomputed, and the client resynchronized.
     */
    private static int repair(CommandContext<CommandSourceStack> ctx, ServerPlayer target) {
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(target);
        boolean trial = false;
        if (data.getTrial() != null && data.getTrial().status() == com.otectus.runic_gods.apostasy.TrialRecord.Status.RECOVERY_REQUIRED
                || (data.getTrial() == null && data.isInApostasyTrial())) {
            trial = ApostasyTrialManager.recover(target, true);
        }
        WorshipService.settle(target, WorshipCause.ADMIN_COMMAND);
        ScarEffectHandler.recomputeScarEffects(target);
        CapabilityHandler.syncToClient(target);
        log(ctx, "repair", target, trial ? "trial cleared" : "re-derived");
        return PlayerCommands.ok(ctx, trial ? "runic_gods.command.admin.repaired_trial" : "runic_gods.command.admin.repaired",
                target.getName());
    }

    private static int migration(CommandContext<CommandSourceStack> ctx, ServerPlayer target) {
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(target);
        CompoundTag record = data.getMigrationRecord();
        ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.admin.migration.schema", target.getName(),
                data.getLoadedSchema(), PlayerDivinityData.CURRENT_SCHEMA), false);
        if (record == null) {
            return PlayerCommands.ok(ctx, "runic_gods.command.admin.migration.none");
        }
        ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.admin.migration.record",
                record.getInt("FromSchema"), String.format(java.util.Locale.ROOT, "%.1f", record.getFloat("Favor"))), false);
        return 1;
    }

    private static int rewards(CommandContext<CommandSourceStack> ctx, ServerPlayer target, boolean deliver) {
        var pending = GodWorldState.get(target.getServer()).rewards().pendingFor(target.getUUID());
        if (deliver) {
            RewardDelivery.deliver(target);
            int left = GodWorldState.get(target.getServer()).rewards().pendingFor(target.getUUID()).size();
            log(ctx, "rewards deliver", target, (pending.size() - left) + " delivered");
            return PlayerCommands.ok(ctx, "runic_gods.command.admin.rewards.delivered", pending.size() - left, left);
        }
        for (var entry : pending) {
            ctx.getSource().sendSuccess(() -> Component.literal(entry.id() + " ").append(entry.stack().getHoverName())
                    .append(" (" + entry.kind().key() + ", " + entry.godId() + ")").withStyle(ChatFormatting.GRAY), false);
        }
        return PlayerCommands.ok(ctx, "runic_gods.command.admin.rewards.count", target.getName(), pending.size());
    }

    /**
     * Resets one part of a player's state, previewed unless {@code confirm}:
     * {@code all} is the full reset; the others touch only their own part.
     */
    private static int reset(CommandContext<CommandSourceStack> ctx, ServerPlayer target, String scope, boolean confirm) {
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(target);
        if (!scope.equals("all")) {
            if (!List.of("scars", "curse", "devotion", "rituals", "boss_progress").contains(scope)) {
                return PlayerCommands.fail(ctx, "runic_gods.command.admin.reset.scope", scope);
            }
            if (!confirm) {
                ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.admin.reset.scope_preview",
                        target.getName(), scope).withStyle(ChatFormatting.YELLOW), false);
                return PlayerCommands.ok(ctx, "runic_gods.command.admin.reset.scope_hint", target.getName().getString(), scope);
            }
            switch (scope) {
                case "scars" -> {
                    data.getScarData().clear();
                    ScarEffectHandler.recomputeScarEffects(target);
                }
                case "curse" -> com.otectus.runic_gods.apostasy.LatentCurseManager.endCurse(target, WorshipCause.ADMIN_COMMAND);
                case "devotion" -> data.getDevotion().clearAll();
                case "rituals" -> data.getRituals().clearAll();
                case "boss_progress" -> GodWorldState.get(target.getServer()).clearProgress(target.getUUID());
                default -> {
                }
            }
            WorshipService.settle(target, WorshipCause.ADMIN_COMMAND);
            CapabilityHandler.syncToClient(target);
            log(ctx, "reset " + scope, target, "done");
            ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.admin.reset.scope_done", target.getName(), scope), true);
            return 1;
        }
        if (!confirm) {
            ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.admin.reset.preview", target.getName(),
                    data.getChosenGodId() == null ? "-" : data.getChosenGodId(),
                    String.format(java.util.Locale.ROOT, "%.1f", data.getFavor()), data.getScarData().getScarCount(),
                    data.getDevotion().allMastery().size()).withStyle(ChatFormatting.YELLOW), false);
            return PlayerCommands.ok(ctx, "runic_gods.command.admin.reset.confirm_hint", target.getName().getString());
        }
        ApostasyTrialManager.recover(target, true);
        WorshipResult result = WorshipService.submit(WorshipRequest.fullReset(target, WorshipCause.ADMIN_COMMAND));
        if (!result.accepted()) {
            result.rejection().ifPresent(rejection -> ctx.getSource().sendFailure(rejection.message()));
            return 0;
        }
        ScarEffectHandler.recomputeScarEffects(target);
        log(ctx, "reset", target, "full reset");
        ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.admin.reset.done", target.getName()), true);
        return 1;
    }

    /** Hands over one pending reward by its id; a delivered one is refused, so nothing is ever given twice. */
    private static int recoverReward(CommandContext<CommandSourceStack> ctx, ServerPlayer target, String id) {
        GodWorldState state = GodWorldState.get(target.getServer());
        var entry = state.rewards().get(id.trim());
        if (entry == null || !entry.player().equals(target.getUUID())) {
            return PlayerCommands.fail(ctx, "runic_gods.command.admin.rewards.unknown", id);
        }
        if (entry.state() != com.otectus.runic_gods.worldstate.RewardLedger.State.PENDING) {
            return PlayerCommands.fail(ctx, "runic_gods.command.admin.rewards.already", id, entry.deliveredTick());
        }
        net.neoforged.neoforge.items.ItemHandlerHelper.giveItemToPlayer(target, entry.stack());
        state.rewards().markDelivered(entry.id(), target.getServer().overworld().getGameTime());
        state.setDirty();
        log(ctx, "reward recover", target, id);
        return PlayerCommands.ok(ctx, "runic_gods.command.admin.rewards.recovered", entry.stack().getHoverName(), target.getName());
    }

    /** Puts a god's live avatars back to the start of their encounter, as if everyone had left. */
    private static int resetEncounter(CommandContext<CommandSourceStack> ctx, ResourceLocation raw) {
        var resolved = RunicGodsCommands.resolveGod(raw);
        if (resolved == null) {
            return PlayerCommands.fail(ctx, "runic_gods.command.unknown_god", raw.toString());
        }
        int reset = 0;
        for (net.minecraft.server.level.ServerLevel level : ctx.getSource().getServer().getAllLevels()) {
            for (var arena : GodWorldState.get(ctx.getSource().getServer()).arenasFor(resolved.getKey().toString())) {
                if (arena.bossEntityUUID() != null && arena.dimension().equals(level.dimension().location().toString())
                        && level.getEntity(arena.bossEntityUUID()) instanceof com.otectus.runic_gods.boss.GodBossEntity boss) {
                    boss.resetEncounter();
                    reset++;
                }
            }
        }
        return reset > 0 ? PlayerCommands.ok(ctx, "runic_gods.command.admin.encounter_reset", reset, resolved.getValue().displayName())
                : PlayerCommands.fail(ctx, "runic_gods.command.op.no_live_avatar", resolved.getValue().displayName());
    }

    /** What the world save was migrated from: the legacy flag and the kept 0.2 tower records. */
    private static int worldMigration(CommandContext<CommandSourceStack> ctx) {
        GodWorldState state = GodWorldState.get(ctx.getSource().getServer());
        ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.admin.migration.world",
                GodWorldState.SCHEMA_VERSION, Component.translatable(state.isLegacyWorld() ? "runic_gods.status.yes"
                        : "runic_gods.status.no"), state.legacyTowerCount(), state.getAllArenas().size()), false);
        return 1;
    }

    private static int arenas(CommandContext<CommandSourceStack> ctx) {
        GodWorldState state = GodWorldState.get(ctx.getSource().getServer());
        long now = ctx.getSource().getServer().overworld().getGameTime();
        for (TowerAssignment arena : state.getAllArenas()) {
            ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.admin.arena", arena.arenaId(),
                    arena.godId(), arena.source().key(), arena.dimension(), arena.center().toShortString(),
                    Component.translatable(arena.bossAlive() ? "runic_gods.command.admin.arena.alive"
                            : arena.awaitingPlayerSpawn() ? "runic_gods.command.admin.arena.waiting"
                            : "runic_gods.command.admin.arena.respawning", Math.max(0L, (arena.respawnDueTime() - now) / 20L)))
                    .withStyle(ChatFormatting.GRAY), false);
        }
        return PlayerCommands.ok(ctx, "runic_gods.command.admin.arenas", state.getAllArenas().size());
    }

    /** What a god compiled to: its tiers' blessings with their numbers, its rituals and devotion. */
    private static int dump(CommandContext<CommandSourceStack> ctx, ResourceLocation raw) {
        var resolved = RunicGodsCommands.resolveGod(raw);
        CompiledGod compiled = resolved == null ? null : RunicGodsDataManager.getCompiled(resolved.getKey());
        if (compiled == null) {
            return PlayerCommands.fail(ctx, "runic_gods.command.unknown_god", raw.toString());
        }
        GodDefinition god = resolved.getValue();
        ctx.getSource().sendSuccess(() -> Component.literal(god.displayName() + " (" + god.id() + ")").withStyle(ChatFormatting.GOLD), false);
        for (DivineTier tier : DivineTier.values()) {
            List<BlessingCompiler.CompiledEffect> effects = compiled.blessings().effectiveFor(tier);
            if (effects.isEmpty()) continue;
            ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.tier." + tier.getTierKey())
                    .withStyle(ChatFormatting.YELLOW), false);
            for (BlessingCompiler.CompiledEffect effect : effects) {
                ctx.getSource().sendSuccess(() -> Component.literal("  " + effect.id() + ": ")
                        .append(StatusService.summary(effect)), false);
            }
        }
        compiled.rituals().forEach((tier, ritual) -> ctx.getSource().sendSuccess(() -> Component.literal("  ritual "
                + tier.getTierKey() + ": " + ritual.type()).withStyle(ChatFormatting.GRAY), false));
        ctx.getSource().sendSuccess(() -> Component.literal("  devotion: " + compiled.devotion().objectives().size()
                + " objectives, vow " + (compiled.devotion().vow() == null ? "-" : compiled.devotion().vow().id())
                + ", feat " + (compiled.devotion().feat() == null ? "-" : compiled.devotion().feat().anyOf().size() + " road(s)"))
                .withStyle(ChatFormatting.GRAY), false);
        return 1;
    }

    /** The rules the running world actually applies, after AUTO and every override resolved. */
    private static int effective(CommandContext<CommandSourceStack> ctx) {
        FaithPolicy policy = FaithPolicy.current();
        List<String> lines = List.of(
                "profile: " + policy.profile(),
                "clock: " + policy.clock(),
                "offline decay: " + policy.offlineDecay(),
                "prayer maintains: " + policy.prayerMaintains(),
                "faith cooldown: " + (policy.clock() == com.otectus.runic_gods.config.MaintenanceClock.ONLINE
                        ? policy.faithCooldownTicks() / 20 + "s online" : policy.faithCooldownMs() / 1000 + "s real time"),
                "curse override: " + (policy.curseOverrideTicks() > 0 ? policy.curseOverrideTicks() / 20 + "s online" : "god's own"),
                "classic rituals: " + policy.classicRituals(),
                "classic departures: " + policy.classicDepartures(),
                "favor gain multiplier: " + policy.favorGainMultiplier(),
                "offline cap: " + policy.offlineCapMs() / 3_600_000L + "h",
                "pause while praying: " + policy.pauseWhilePraying(),
                "rivalry: " + RivalryService.mode() + (RivalryService.legacy() ? " (scheduler running)" : ""),
                "trials: " + RunicGodsConfig.SERVER.enableApostasyTrials.get() + ", logout " + ApostasyTrialManager.logoutPolicy(),
                "legacy world: " + GodWorldState.get(ctx.getSource().getServer()).isLegacyWorld());
        ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.admin.effective").withStyle(ChatFormatting.GOLD), false);
        for (String line : lines) {
            ctx.getSource().sendSuccess(() -> Component.literal("  " + line), false);
        }
        return 1;
    }

    private static void log(CommandContext<CommandSourceStack> ctx, String action, ServerPlayer target, String detail) {
        RunicGodsMod.LOGGER.info("[RunicGods] {} by {} on {}: {}", action, ctx.getSource().getTextName(),
                target.getName().getString(), detail);
    }
}
