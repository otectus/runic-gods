package com.otectus.runic_gods.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.apostasy.ApostasyHandler;
import com.otectus.runic_gods.apostasy.LatentCurseManager;
import com.otectus.runic_gods.apostasy.ScarEffectHandler;
import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.boss.encounter.BossEncounterController;
import com.otectus.runic_gods.capability.BlessingState;
import com.otectus.runic_gods.capability.CapabilityHandler;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.capability.ScarData;
import com.otectus.runic_gods.content.RuneItem;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.data.validation.Diagnostic;
import com.otectus.runic_gods.data.validation.GodDefinitionValidator;
import com.otectus.runic_gods.registry.ModEntities;
import com.otectus.runic_gods.worship.WorshipCause;
import com.otectus.runic_gods.worship.WorshipRequest;
import com.otectus.runic_gods.worship.WorshipResult;
import com.otectus.runic_gods.worship.WorshipService;
import com.otectus.runic_gods.worldstate.BossProgress;
import com.otectus.runic_gods.worldstate.RespawnTickHandler;
import com.otectus.runic_gods.worldstate.GodWorldState;
import com.otectus.runic_gods.worldstate.TowerAssignment;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

public final class RunicGodsCommands {
    private RunicGodsCommands() {
    }

    private static final SuggestionProvider<CommandSourceStack> GOD_SUGGESTIONS = (ctx, builder) -> {
        return SharedSuggestionProvider.suggestResource(RunicGodsDataManager.getGods().keySet(), builder);
    };

    /**
     * Resolve a god ID to a GodDefinition, trying multiple namespace strategies:
     * 1. Exact match as-is (e.g. "runic_gods:khelr")
     * 2. With "runic_gods:" prefix when the namespace is Brigadier's default for a bare
     *    path (e.g. "minecraft:khelr" → "runic_gods:khelr")
     */
    static Map.Entry<ResourceLocation, GodDefinition> resolveGod(ResourceLocation godId) {
        if (godId == null) {
            return null;
        }
        Map<ResourceLocation, GodDefinition> gods = RunicGodsDataManager.getGods();

        // Try exact match first
        if (gods.containsKey(godId)) {
            return Map.entry(godId, gods.get(godId));
        }

        // A bare path parses as "minecraft:<path>" — retry under our own namespace
        if ("minecraft".equals(godId.getNamespace())) {
            ResourceLocation namespacedId = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, godId.getPath());
            if (gods.containsKey(namespacedId)) {
                return Map.entry(namespacedId, gods.get(namespacedId));
            }
        }

        return null;
    }

    /** String form of {@link #resolveGod(ResourceLocation)} for callers that hold raw text. */
    static Map.Entry<ResourceLocation, GodDefinition> resolveGod(String godIdStr) {
        return resolveGod(ResourceLocation.tryParse(godIdStr));
    }

    /** Operator gate for each operator command; the root itself is open to every player. */
    private static final java.util.function.Predicate<CommandSourceStack> OP = source -> source.hasPermission(2);

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("runic_gods");
        PlayerCommands.attach(root);
        root.then(AdminCommands.build());
        dispatcher.register(root
                .then(Commands.literal("listgods").requires(OP)
                        .executes(ctx -> {
                            var gods = RunicGodsDataManager.getGods();
                            if (gods.isEmpty()) {
                                ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.op.no_gods").withStyle(ChatFormatting.RED), false);
                                ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.op.no_gods_hint").withStyle(ChatFormatting.YELLOW), false);
                                return 0;
                            }
                            int count = 0;
                            for (var entry : gods.entrySet()) {
                                GodDefinition def = entry.getValue();
                                ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.op.god_line", entry.getKey().toString(), def.displayName())
                                        .withStyle(ChatFormatting.GREEN), false);
                                count++;
                            }
                            final int finalCount = count;
                            ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.op.loaded_gods", finalCount).withStyle(ChatFormatting.GOLD), false);
                            return count;
                        }))
                .then(Commands.literal("setrune").requires(OP)
                        .then(Commands.argument("god_id", ResourceLocationArgument.id())
                                .suggests(GOD_SUGGESTIONS)
                                .executes(ctx -> {
                                    ResourceLocation godIdArg = ResourceLocationArgument.getId(ctx, "god_id");
                                    String godIdStr = godIdArg.toString();
                                    try {
                                        var resolved = resolveGod(godIdStr);
                                        if (resolved == null) {
                                            ctx.getSource().sendFailure(Component.translatable("runic_gods.command.unknown_god", godIdStr));
                                            return 0;
                                        }
                                        ResourceLocation godId = resolved.getKey();
                                        GodDefinition god = resolved.getValue();

                                        ServerPlayer player = ctx.getSource().getPlayerOrException();
                                        ItemStack rune = RuneItem.createForGod(godId);
                                        player.getInventory().add(rune);

                                        ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.op.gave_rune", god.displayName()), true);
                                        return 1;
                                    } catch (Exception e) {
                                        RunicGodsMod.LOGGER.error("[RunicGods] Error in setrune command", e);
                                        ctx.getSource().sendFailure(Component.translatable("runic_gods.command.op.error", String.valueOf(e.getMessage())));
                                        return 0;
                                    }
                                })))
                .then(Commands.literal("getstatus")
                        .executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);

                            ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.status.screen.title").withStyle(ChatFormatting.GOLD), false);

                            if (data.getChosenGodId() == null) {
                                ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.status.unbound").withStyle(ChatFormatting.GRAY), false);
                            } else {
                                var resolvedGod = resolveGod(data.getChosenGodId());
                                GodDefinition god = resolvedGod == null ? null : resolvedGod.getValue();
                                String godName = god != null ? god.displayName() : data.getChosenGodId();
                                ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.status.patron", godName).withStyle(ChatFormatting.AQUA), false);
                            }

                            ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.op.favor", String.format("%.2f", data.getFavor())), false);
                            ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.op.tier", Component.translatable("runic_gods.tier." + data.getCurrentTier().getTierKey())), false);
                            ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.status.state", com.otectus.runic_gods.monument.MonumentGestures.stateName(data.getBlessingState())), false);

                            if (data.getLastPrayerEpochMs() > 0) {
                                long hoursSincePrayer = TimeUnit.MILLISECONDS.toHours(System.currentTimeMillis() - data.getLastPrayerEpochMs());
                                ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.op.last_prayer", hoursSincePrayer), false);
                            }

                            if (data.getLastOfferingEpochMs() > 0) {
                                long hoursSinceOffering = TimeUnit.MILLISECONDS.toHours(System.currentTimeMillis() - data.getLastOfferingEpochMs());
                                ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.op.last_offering", hoursSinceOffering), false);
                            }

                            return 1;
                        }))
                .then(Commands.literal("setfavor").requires(OP)
                        .then(Commands.argument("amount", FloatArgumentType.floatArg(0))
                                .executes(ctx -> {
                                    float amount = FloatArgumentType.getFloat(ctx, "amount");
                                    ServerPlayer player = ctx.getSource().getPlayerOrException();

                                    WorshipResult result = WorshipService.submit(
                                            WorshipRequest.setFavor(player, WorshipCause.ADMIN_COMMAND, amount));
                                    if (!result.accepted()) {
                                        result.rejection().ifPresent(rejection -> ctx.getSource().sendFailure(rejection.message()));
                                        return 0;
                                    }

                                    // The service derives the tier; the command never sets one.
                                    ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.op.set_favor", result.newFavor(),
                                            Component.translatable("runic_gods.tier." + result.newTier().getTierKey())), true);
                                    return 1;
                                })))
                .then(Commands.literal("unbind").requires(OP)
                        .executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();

                            WorshipResult result = WorshipService.submit(
                                    WorshipRequest.unbind(player, WorshipCause.ADMIN_COMMAND));
                            if (!result.accepted()) {
                                result.rejection().ifPresent(rejection -> ctx.getSource().sendFailure(rejection.message()));
                                return 0;
                            }

                            String oldGod = result.oldGodId();
                            if (oldGod != null) {
                                ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.op.unbound", oldGod).withStyle(ChatFormatting.YELLOW), true);
                            } else {
                                ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.op.already_unbound").withStyle(ChatFormatting.GRAY), false);
                            }
                            return 1;
                        }))
                .then(Commands.literal("setstate").requires(OP)
                        .then(Commands.argument("state", StringArgumentType.word())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                                        java.util.Arrays.stream(BlessingState.values()).map(Enum::name),
                                        builder
                                ))
                                .executes(ctx -> {
                                    String stateStr = StringArgumentType.getString(ctx, "state");
                                    BlessingState state;
                                    try {
                                        state = BlessingState.valueOf(stateStr.toUpperCase());
                                    } catch (IllegalArgumentException e) {
                                        ctx.getSource().sendFailure(Component.translatable("runic_gods.command.op.invalid_state", stateStr));
                                        return 0;
                                    }

                                    ServerPlayer player = ctx.getSource().getPlayerOrException();

                                    WorshipResult result = WorshipService.submit(
                                            WorshipRequest.setState(player, WorshipCause.ADMIN_COMMAND, state));
                                    if (!result.accepted()) {
                                        result.rejection().ifPresent(rejection -> ctx.getSource().sendFailure(rejection.message()));
                                        return 0;
                                    }

                                    ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.op.set_state", state.name()), true);
                                    return 1;
                                })))
                .then(Commands.literal("refreshoffering").requires(OP)
                        .executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();

                            WorshipResult result = WorshipService.submit(
                                    WorshipRequest.refreshOffering(player, WorshipCause.ADMIN_COMMAND));
                            if (!result.accepted()) {
                                result.rejection().ifPresent(rejection -> ctx.getSource().sendFailure(rejection.message()));
                                return 0;
                            }

                            ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.op.refreshed_offering").withStyle(ChatFormatting.GREEN), true);
                            return 1;
                        }))
                // Apostasy commands
                .then(Commands.literal("apostasy").requires(OP)
                        .executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            ApostasyHandler.ApostasyResult result = ApostasyHandler.forceApostasy(player);

                            if (result.success()) {
                                CapabilityHandler.syncToClient(player);
                                ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.op.apostasy_done").withStyle(ChatFormatting.RED), true);
                            } else {
                                ctx.getSource().sendFailure(Component.translatable(result.messageKey(), result.messageArgs()));
                            }
                            return result.success() ? 1 : 0;
                        }))
                .then(Commands.literal("clearcurse").requires(OP)
                        .executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);

                            if (!data.hasLatentCurse()) {
                                ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.op.no_curse").withStyle(ChatFormatting.GRAY), false);
                                return 0;
                            }

                            LatentCurseManager.clearCurse(player);
                            WorshipService.settle(player, WorshipCause.ADMIN_COMMAND);

                            ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.op.curse_cleared").withStyle(ChatFormatting.GREEN), true);
                            return 1;
                        }))
                .then(Commands.literal("clearscars").requires(OP)
                        .executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);

                            int scarCount = data.getScarData().getScarCount();
                            if (scarCount == 0) {
                                ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.op.no_scars").withStyle(ChatFormatting.GRAY), false);
                                return 0;
                            }

                            data.getScarData().clear();
                            ScarEffectHandler.recomputeScarEffects(player);
                            WorshipService.settle(player, WorshipCause.ADMIN_COMMAND);

                            final int count = scarCount;
                            ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.op.scars_cleared", count).withStyle(ChatFormatting.GREEN), true);
                            return 1;
                        }))
                .then(Commands.literal("scarstatus").requires(OP)
                        .executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
                            ScarData scars = data.getScarData();

                            ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.status.scars").withStyle(ChatFormatting.RED), false);
                            ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.op.scar_count", scars.getScarCount(), scars.getActiveScarCount()), false);

                            if (scars.getScarCount() > 0) {
                                ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.op.penalties").withStyle(ChatFormatting.YELLOW), false);
                                ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.op.penalty.health", String.format("%.1f", scars.getTotalHealthReduction() * 100)), false);
                                ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.op.penalty.xp", String.format("%.1f", scars.getTotalXpPenalty() * 100)), false);
                                ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.op.penalty.death", String.format("%.1f", scars.getTotalDeathPenalty() * 100)), false);
                                ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.op.penalty.luck", String.format("%.1f", scars.getTotalLuckReduction())), false);
                                ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.op.penalty.durability", String.format("%.1f", scars.getTotalDurabilityPenalty() * 100)), false);
                            }

                            if (data.hasLatentCurse()) {
                                ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.op.curse_remaining", com.otectus.runic_gods.worship.FaithClock.describe(LatentCurseManager.getRemainingCurseMs(player))).withStyle(ChatFormatting.LIGHT_PURPLE), false);
                            }

                            return 1;
                        }))
                .then(Commands.literal("fullreset").requires(OP)
                        .executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();

                            WorshipResult result = WorshipService.submit(
                                    WorshipRequest.fullReset(player, WorshipCause.ADMIN_COMMAND));
                            if (!result.accepted()) {
                                result.rejection().ifPresent(rejection -> ctx.getSource().sendFailure(rejection.message()));
                                return 0;
                            }
                            ScarEffectHandler.recomputeScarEffects(player);

                            ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.op.full_reset").withStyle(ChatFormatting.GOLD), true);
                            return 1;
                        }))
                // Boss commands
                .then(Commands.literal("boss").requires(OP)
                        .then(Commands.literal("spawn")
                                .then(Commands.argument("god_id", ResourceLocationArgument.id())
                                        .suggests(GOD_SUGGESTIONS)
                                        .executes(ctx -> {
                                            ResourceLocation godIdArg = ResourceLocationArgument.getId(ctx, "god_id");
                                            String godIdStr = godIdArg.toString();
                                            try {
                                                RunicGodsMod.LOGGER.info("[RunicGods] /runic_gods boss spawn '{}' — attempting...", godIdStr);

                                                var resolved = resolveGod(godIdStr);
                                                if (resolved == null) {
                                                    // List available gods for debugging
                                                    var keys = RunicGodsDataManager.getGods().keySet();
                                                    RunicGodsMod.LOGGER.warn("[RunicGods] God '{}' not found. Available: {}", godIdStr, keys);
                                                    ctx.getSource().sendFailure(Component.translatable("runic_gods.command.op.unknown_god_available", godIdStr, keys.toString()));
                                                    return 0;
                                                }

                                                ResourceLocation godId = resolved.getKey();
                                                GodDefinition god = resolved.getValue();
                                                RunicGodsMod.LOGGER.info("[RunicGods] Resolved god: {} ('{}')", godId, god.displayName());

                                                ServerPlayer player = ctx.getSource().getPlayerOrException();
                                                ServerLevel level = player.serverLevel();

                                                RunicGodsMod.LOGGER.info("[RunicGods] Creating GodBossEntity...");
                                                GodBossEntity boss = ModEntities.GOD_BOSS.get().create(level);
                                                if (boss == null) {
                                                    RunicGodsMod.LOGGER.error("[RunicGods] ModEntities.GOD_BOSS.get().create(level) returned null!");
                                                    ctx.getSource().sendFailure(Component.translatable("runic_gods.command.op.boss_create_failed"));
                                                    return 0;
                                                }
                                                RunicGodsMod.LOGGER.info("[RunicGods] Entity created successfully: {}", boss);

                                                boss.moveTo(player.getX(), player.getY(), player.getZ(), player.getYRot(), 0);
                                                RunicGodsMod.LOGGER.info("[RunicGods] Setting god ID to '{}' and applying stats...", godId);
                                                boss.initializeForGod(godId.toString());
                                                RunicGodsMod.LOGGER.info("[RunicGods] Stats applied. Health={}/{}, adding to world...",
                                                        boss.getHealth(), boss.getMaxHealth());

                                                boolean added = level.addFreshEntity(boss);
                                                RunicGodsMod.LOGGER.info("[RunicGods] addFreshEntity returned: {}. Entity ID: {}, UUID: {}",
                                                        added, boss.getId(), boss.getUUID());

                                                if (added) {
                                                    ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.op.boss_spawned", god.displayName())
                                                            .withStyle(ChatFormatting.GREEN), true);
                                                    return 1;
                                                } else {
                                                    ctx.getSource().sendFailure(Component.translatable("runic_gods.command.op.boss_rejected"));
                                                    return 0;
                                                }
                                            } catch (Exception e) {
                                                RunicGodsMod.LOGGER.error("[RunicGods] Exception in boss spawn command for '{}'", godIdStr, e);
                                                ctx.getSource().sendFailure(Component.translatable("runic_gods.command.op.error", String.valueOf(e.getMessage())));
                                                return 0;
                                            }
                                        })))
                        .then(Commands.literal("kill")
                                .then(Commands.argument("god_id", ResourceLocationArgument.id())
                                        .suggests(GOD_SUGGESTIONS)
                                        .executes(ctx -> {
                                            ResourceLocation godIdArg = ResourceLocationArgument.getId(ctx, "god_id");
                                            String godIdStr = godIdArg.toString();
                                            try {
                                                var resolved = resolveGod(godIdStr);
                                                String resolvedId = resolved != null ? resolved.getKey().toString() : godIdStr;
                                                String displayName = resolved != null ? resolved.getValue().displayName() : godIdStr;

                                                MinecraftServer server = ctx.getSource().getServer();
                                                GodWorldState state = GodWorldState.get(server);
                                                List<TowerAssignment> live = state.arenasFor(resolvedId).stream()
                                                        .filter(TowerAssignment::bossAlive).toList();

                                                if (live.isEmpty()) {
                                                    ctx.getSource().sendFailure(Component.translatable("runic_gods.command.op.no_live_avatar", displayName));
                                                    return 0;
                                                }

                                                // Each boss lives in its own dimension, whose chunk may not
                                                // be loaded; every record is retired either way.
                                                boolean entityKilled = false;
                                                for (TowerAssignment record : live) {
                                                    ServerLevel bossLevel = RespawnTickHandler.resolveLevel(server, record);
                                                    if (bossLevel != null && record.bossEntityUUID() != null
                                                            && bossLevel.getEntity(record.bossEntityUUID())
                                                                instanceof GodBossEntity bossEntity) {
                                                        bossEntity.kill();
                                                        entityKilled = true;
                                                    } else {
                                                        GodDefinition killedGod = resolved != null ? resolved.getValue() : null;
                                                        state.markBossLost(record.arenaId(),
                                                                bossLevel != null ? bossLevel.getGameTime()
                                                                        : server.overworld().getGameTime(),
                                                                killedGod != null ? killedGod.boss().respawnDelayTicks() : 72000);
                                                    }
                                                }

                                                final Component killMessage = Component.translatable(entityKilled
                                                        ? "runic_gods.command.op.boss_killed" : "runic_gods.command.op.boss_retired", displayName);
                                                ctx.getSource().sendSuccess(() -> killMessage.copy().withStyle(ChatFormatting.YELLOW), true);
                                                return 1;
                                            } catch (Exception e) {
                                                RunicGodsMod.LOGGER.error("[RunicGods] Error in boss kill command", e);
                                                ctx.getSource().sendFailure(Component.translatable("runic_gods.command.op.error", String.valueOf(e.getMessage())));
                                                return 0;
                                            }
                                        })))
                        .then(Commands.literal("locate")
                                .then(Commands.argument("god_id", ResourceLocationArgument.id())
                                        .suggests(GOD_SUGGESTIONS)
                                        .executes(ctx -> {
                                            ResourceLocation godIdArg = ResourceLocationArgument.getId(ctx, "god_id");
                                            String godIdStr = godIdArg.toString();
                                            try {
                                                var resolved = resolveGod(godIdStr);
                                                String resolvedId = resolved != null ? resolved.getKey().toString() : godIdStr;

                                                GodWorldState state = GodWorldState.get(ctx.getSource().getServer());
                                                List<TowerAssignment> arenas = state.arenasFor(resolvedId);

                                                if (arenas.isEmpty()) {
                                                    ctx.getSource().sendFailure(Component.translatable("runic_gods.command.op.no_arena_yet", resolvedId));
                                                    return 0;
                                                }

                                                for (TowerAssignment record : arenas) {
                                                    BlockPos pos = record.center();
                                                    ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.op.arena_at", record.arenaId(), record.source().key(),
                                                            pos.toShortString(), record.dimension()).withStyle(ChatFormatting.AQUA), false);
                                                }
                                                return arenas.size();
                                            } catch (Exception e) {
                                                RunicGodsMod.LOGGER.error("[RunicGods] Error in boss locate command", e);
                                                ctx.getSource().sendFailure(Component.translatable("runic_gods.command.op.error", String.valueOf(e.getMessage())));
                                                return 0;
                                            }
                                        })))
                        .then(Commands.literal("info")
                                .then(Commands.argument("god_id", ResourceLocationArgument.id())
                                        .suggests(GOD_SUGGESTIONS)
                                        .executes(ctx -> {
                                            ResourceLocation godIdArg = ResourceLocationArgument.getId(ctx, "god_id");
                                            String godIdStr = godIdArg.toString();
                                            try {
                                                var resolved = resolveGod(godIdStr);
                                                String resolvedId = resolved != null ? resolved.getKey().toString() : godIdStr;

                                                GodWorldState state = GodWorldState.get(ctx.getSource().getServer());
                                                List<TowerAssignment> arenas = state.arenasFor(resolvedId);

                                                if (arenas.isEmpty()) {
                                                    ctx.getSource().sendFailure(Component.translatable("runic_gods.command.op.no_arena", resolvedId));
                                                    return 0;
                                                }

                                                for (TowerAssignment record : arenas) {
                                                    // Read the clock of the arena's own dimension, not the caller's
                                                    ServerLevel recordLevel = RespawnTickHandler.resolveLevel(
                                                            ctx.getSource().getServer(), record);
                                                    long gameTime = recordLevel != null
                                                            ? recordLevel.getGameTime()
                                                            : ctx.getSource().getServer().overworld().getGameTime();
                                                    long respawnIn = record.bossAlive() ? 0 : Math.max(0, record.respawnDueTime() - gameTime);
                                                    ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.op.arena_info", record.arenaId(),
                                                            Component.translatable(record.bossAlive() ? "runic_gods.status.yes" : "runic_gods.status.no"),
                                                            record.source().key(), record.dimension(), respawnIn).withStyle(ChatFormatting.GOLD), false);
                                                }
                                                return arenas.size();
                                            } catch (Exception e) {
                                                RunicGodsMod.LOGGER.error("[RunicGods] Error in boss info command", e);
                                                ctx.getSource().sendFailure(Component.translatable("runic_gods.command.op.error", String.valueOf(e.getMessage())));
                                                return 0;
                                            }
                                        })))
                        .then(Commands.literal("state")
                                .then(Commands.argument("god_id", ResourceLocationArgument.id())
                                        .suggests(GOD_SUGGESTIONS)
                                        .executes(ctx -> reportEncounterState(ctx.getSource(),
                                                ResourceLocationArgument.getId(ctx, "god_id")))))
                        .then(Commands.literal("progress")
                                .then(Commands.argument("target", EntityArgument.player())
                                        .executes(ctx -> reportProgress(ctx.getSource(),
                                                EntityArgument.getPlayer(ctx, "target")))
                                        .then(Commands.literal("reset")
                                                .executes(ctx -> resetProgress(ctx.getSource(),
                                                        EntityArgument.getPlayer(ctx, "target"))))))
                        .then(Commands.literal("respawnall")
                                .executes(ctx -> {
                                    try {
                                        GodWorldState state = GodWorldState.get(ctx.getSource().getServer());

                                        int count = 0;
                                        // Arms the proximity trigger; the spawn itself still has to
                                        // succeed in the tower's own dimension before anything commits
                                        for (TowerAssignment record : List.copyOf(state.getAllArenas())) {
                                            if (!record.bossAlive() && record.respawns() && !record.awaitingPlayerSpawn()) {
                                                state.putArena(record.withAwaitingPlayerSpawn(true));
                                                count++;
                                            }
                                        }

                                        final int finalCount = count;
                                        if (finalCount == 0) {
                                            ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.op.no_dead_bosses", state.getAllArenas().size()).withStyle(ChatFormatting.GRAY), false);
                                        } else {
                                            ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.op.forced_respawn", finalCount).withStyle(ChatFormatting.GREEN), true);
                                        }
                                        return count;
                                    } catch (Exception e) {
                                        RunicGodsMod.LOGGER.error("[RunicGods] Error in respawnall command", e);
                                        ctx.getSource().sendFailure(Component.translatable("runic_gods.command.op.error", String.valueOf(e.getMessage())));
                                        return 0;
                                    }
                                })))
                // Force-spawn: bare entity test (no god lookup, just entity creation)
                .then(Commands.literal("testspawn").requires(OP)
                        .executes(ctx -> {
                            try {
                                ServerPlayer player = ctx.getSource().getPlayerOrException();
                                ServerLevel level = player.serverLevel();

                                RunicGodsMod.LOGGER.info("[RunicGods] /runic_gods testspawn — creating bare GodBossEntity...");
                                GodBossEntity boss = ModEntities.GOD_BOSS.get().create(level);
                                if (boss == null) {
                                    RunicGodsMod.LOGGER.error("[RunicGods] testspawn: create() returned null");
                                    ctx.getSource().sendFailure(Component.translatable("runic_gods.command.op.boss_create_failed"));
                                    return 0;
                                }

                                boss.moveTo(player.getX() + 2, player.getY(), player.getZ(), 0, 0);
                                // Don't set god ID — just spawn with default attributes
                                boolean added = level.addFreshEntity(boss);
                                RunicGodsMod.LOGGER.info("[RunicGods] testspawn: addFreshEntity={}, id={}, pos={},{},{}",
                                        added, boss.getId(), boss.getX(), boss.getY(), boss.getZ());

                                ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.op.test_spawned", String.valueOf(added),
                                        boss.getHealth(), boss.getMaxHealth()).withStyle(ChatFormatting.YELLOW), false);
                                return 1;
                            } catch (Exception e) {
                                RunicGodsMod.LOGGER.error("[RunicGods] testspawn exception", e);
                                ctx.getSource().sendFailure(Component.translatable("runic_gods.command.op.error", e.getClass().getSimpleName() + ": " + e.getMessage()));
                                return 0;
                            }
                        }))
                // Re-run load-time validation and replay the diagnostics from the last reload
                .then(Commands.literal("validate").requires(OP)
                        .executes(ctx -> {
                            ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.op.validation")
                                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);

                            GodDefinitionValidator validator = GodDefinitionValidator.production();
                            List<Diagnostic> diagnostics = new ArrayList<>();
                            Map<ResourceLocation, GodDefinition> gods = RunicGodsDataManager.getGods();
                            for (Map.Entry<ResourceLocation, GodDefinition> entry : gods.entrySet()) {
                                diagnostics.addAll(validator.validate(entry.getKey(), entry.getValue()));
                            }
                            // Diagnostics from the last load include gods strict mode rejected outright
                            diagnostics.addAll(RunicGodsDataManager.getLastDiagnostics());

                            if (diagnostics.isEmpty()) {
                                ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.op.validation_clean")
                                        .withStyle(ChatFormatting.GREEN), false);
                                return 1;
                            }

                            int errors = 0;
                            for (Diagnostic diagnostic : diagnostics) {
                                if (diagnostic.isError()) errors++;
                                ctx.getSource().sendSuccess(() -> Component.literal(diagnostic.format())
                                        .withStyle(diagnostic.isError() ? ChatFormatting.RED : ChatFormatting.YELLOW), false);
                            }

                            int errorCount = errors;
                            ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.op.validation_summary", gods.size(), errorCount,
                                    diagnostics.size() - errorCount)
                                    .withStyle(errorCount > 0 ? ChatFormatting.RED : ChatFormatting.YELLOW), false);
                            return errorCount > 0 ? 0 : 1;
                        }))
                // Debug/diagnostics command
                .then(Commands.literal("debug").requires(OP)
                        .executes(ctx -> {
                            ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.op.debug").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);

                            // Gods data
                            var gods = RunicGodsDataManager.getGods();
                            ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.op.loaded_gods", gods.size()).withStyle(
                                    gods.isEmpty() ? ChatFormatting.RED : ChatFormatting.GREEN), false);
                            for (var key : gods.keySet()) {
                                GodDefinition god = gods.get(key);
                                ctx.getSource().sendSuccess(() -> Component.literal("  " + key + " (" + god.displayName() + ") - HP:" +
                                        god.boss().maxHealth() + " ATK:" + god.boss().attackDamage() +
                                        " Weapon:" + god.boss().weaponId()), false);
                            }

                            // Arenas
                            GodWorldState state = GodWorldState.get(ctx.getSource().getServer());
                            var towers = state.getAllArenas();
                            ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.op.arena_count", towers.size()).withStyle(
                                    towers.isEmpty() ? ChatFormatting.RED : ChatFormatting.GREEN), false);
                            for (TowerAssignment r : towers) {
                                BlockPos p = r.center();
                                ctx.getSource().sendSuccess(() -> Component.literal("  " + r.arenaId() + " [" + r.godId() + "] at " +
                                        p.getX() + "," + p.getY() + "," + p.getZ() +
                                        " dim=" + r.dimension() +
                                        " alive=" + r.bossAlive() +
                                        " respawnDue=" + r.respawnDueTime()), false);
                            }

                            // Integrations, by what they actually do here
                            ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.op.compat").withStyle(ChatFormatting.AQUA), false);
                            for (Component line : com.otectus.runic_gods.compat.IntegrationRegistry.describe()) {
                                ctx.getSource().sendSuccess(() -> line, false);
                            }

                            return 1;
                        }))
        );
    }

    /** Prints every god this player has a boss record for. */
    /** Prints the live encounter controller state for a god's boss. */
    private static int reportEncounterState(CommandSourceStack source, ResourceLocation godIdArg) {
        var resolved = resolveGod(godIdArg);
        String resolvedId = resolved != null ? resolved.getKey().toString() : godIdArg.toString();

        GodBossEntity boss = null;
        for (ServerLevel level : source.getServer().getAllLevels()) {
            for (GodBossEntity candidate : level.getEntitiesOfClass(GodBossEntity.class,
                    net.minecraft.world.phys.AABB.ofSize(net.minecraft.world.phys.Vec3.ZERO,
                            6.0E7, 6.0E7, 6.0E7))) {
                if (candidate.getGodId().equals(resolvedId)) {
                    boss = candidate;
                    break;
                }
            }
            if (boss != null) break;
        }

        if (boss == null) {
            source.sendFailure(Component.translatable("runic_gods.command.op.no_live_boss", resolvedId));
            return 0;
        }

        BossEncounterController controller = boss.getEncounterController();
        source.sendSuccess(() -> Component.literal(
                resolvedId + " - state: " + controller.state()
                        + " | ticks: " + controller.ticksInState()
                        + " | phase index: " + controller.phaseIndex()
                        + " | scaled players: " + controller.scaledPlayerCount()
        ).withStyle(ChatFormatting.AQUA), false);
        return 1;
    }

    private static int reportProgress(CommandSourceStack source, ServerPlayer target) {
        GodWorldState state = GodWorldState.get(source.getServer());
        Map<String, BossProgress> progress = state.getAllProgress(target.getUUID());
        if (progress.isEmpty()) {
            source.sendSuccess(() -> Component.translatable("runic_gods.command.op.no_progress", target.getGameProfile().getName()).withStyle(ChatFormatting.GRAY), false);
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("runic_gods.command.op.progress_header", target.getGameProfile().getName()).withStyle(ChatFormatting.GOLD), false);
        for (var entry : progress.entrySet()) {
            source.sendSuccess(() -> Component.translatable("runic_gods.command.op.progress_line", entry.getKey(), entry.getValue().kills(),
                    entry.getValue().missesSinceWeapon()).withStyle(ChatFormatting.GRAY), false);
        }
        return progress.size();
    }

    /** Forgets every boss record this player has, re-arming their first-kill rewards. */
    private static int resetProgress(CommandSourceStack source, ServerPlayer target) {
        GodWorldState state = GodWorldState.get(source.getServer());
        state.clearProgress(target.getUUID());
        source.sendSuccess(() -> Component.translatable("runic_gods.command.op.progress_cleared", target.getGameProfile().getName()).withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

}
