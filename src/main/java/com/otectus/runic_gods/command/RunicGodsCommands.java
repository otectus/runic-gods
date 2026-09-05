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
import com.otectus.runic_gods.capability.DivineTier;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.capability.ScarData;
import com.otectus.runic_gods.content.RuneItem;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.data.validation.Diagnostic;
import com.otectus.runic_gods.data.validation.GodDefinitionValidator;
import com.otectus.runic_gods.registry.ModEntities;
import com.otectus.runic_gods.worldstate.BossProgress;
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
            ResourceLocation namespacedId = new ResourceLocation(RunicGodsMod.MODID, godId.getPath());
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

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("runic_gods")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("listgods")
                        .executes(ctx -> {
                            var gods = RunicGodsDataManager.getGods();
                            if (gods.isEmpty()) {
                                ctx.getSource().sendSuccess(() -> Component.literal("No gods loaded! The data pack may not have been applied.").withStyle(ChatFormatting.RED), false);
                                ctx.getSource().sendSuccess(() -> Component.literal("Try /reload to refresh data packs, then /runic_gods listgods again.").withStyle(ChatFormatting.YELLOW), false);
                                return 0;
                            }
                            int count = 0;
                            for (var entry : gods.entrySet()) {
                                GodDefinition def = entry.getValue();
                                ctx.getSource().sendSuccess(() -> Component.literal(entry.getKey() + " - " + def.displayName())
                                        .withStyle(ChatFormatting.GREEN), false);
                                count++;
                            }
                            final int finalCount = count;
                            ctx.getSource().sendSuccess(() -> Component.literal("Loaded gods: " + finalCount).withStyle(ChatFormatting.GOLD), false);
                            return count;
                        }))
                .then(Commands.literal("setrune")
                        .then(Commands.argument("god_id", ResourceLocationArgument.id())
                                .suggests(GOD_SUGGESTIONS)
                                .executes(ctx -> {
                                    ResourceLocation godIdArg = ResourceLocationArgument.getId(ctx, "god_id");
                                    String godIdStr = godIdArg.toString();
                                    try {
                                        var resolved = resolveGod(godIdStr);
                                        if (resolved == null) {
                                            ctx.getSource().sendFailure(Component.literal("Unknown god: " + godIdStr));
                                            return 0;
                                        }
                                        ResourceLocation godId = resolved.getKey();
                                        GodDefinition god = resolved.getValue();

                                        ServerPlayer player = ctx.getSource().getPlayerOrException();
                                        ItemStack rune = RuneItem.createForGod(godId);
                                        player.getInventory().add(rune);

                                        ctx.getSource().sendSuccess(() -> Component.literal("Gave rune of " + god.displayName()), true);
                                        return 1;
                                    } catch (Exception e) {
                                        RunicGodsMod.LOGGER.error("[RunicGods] Error in setrune command", e);
                                        ctx.getSource().sendFailure(Component.literal("Error: " + e.getMessage()));
                                        return 0;
                                    }
                                })))
                .then(Commands.literal("getstatus")
                        .executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);

                            ctx.getSource().sendSuccess(() -> Component.literal("=== Divine Status ===").withStyle(ChatFormatting.GOLD), false);

                            if (data.getChosenGodId() == null) {
                                ctx.getSource().sendSuccess(() -> Component.literal("God: Unbound").withStyle(ChatFormatting.GRAY), false);
                            } else {
                                GodDefinition god = RunicGodsDataManager.getGods().get(new ResourceLocation(data.getChosenGodId()));
                                String godName = god != null ? god.displayName() : data.getChosenGodId();
                                ctx.getSource().sendSuccess(() -> Component.literal("God: " + godName).withStyle(ChatFormatting.AQUA), false);
                            }

                            ctx.getSource().sendSuccess(() -> Component.literal("Favor: " + String.format("%.2f", data.getFavor())), false);
                            ctx.getSource().sendSuccess(() -> Component.literal("Tier: " + data.getCurrentTier().name()), false);
                            ctx.getSource().sendSuccess(() -> Component.literal("State: " + data.getBlessingState().name()), false);

                            if (data.getLastPrayerEpochMs() > 0) {
                                long hoursSincePrayer = TimeUnit.MILLISECONDS.toHours(System.currentTimeMillis() - data.getLastPrayerEpochMs());
                                ctx.getSource().sendSuccess(() -> Component.literal("Last Prayer: " + hoursSincePrayer + " hours ago"), false);
                            }

                            if (data.getLastOfferingEpochMs() > 0) {
                                long hoursSinceOffering = TimeUnit.MILLISECONDS.toHours(System.currentTimeMillis() - data.getLastOfferingEpochMs());
                                ctx.getSource().sendSuccess(() -> Component.literal("Last Offering: " + hoursSinceOffering + " hours ago"), false);
                            }

                            return 1;
                        }))
                .then(Commands.literal("setfavor")
                        .then(Commands.argument("amount", FloatArgumentType.floatArg(0))
                                .executes(ctx -> {
                                    float amount = FloatArgumentType.getFloat(ctx, "amount");
                                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                                    PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);

                                    data.setFavor(amount);

                                    if (data.getChosenGodId() != null) {
                                        GodDefinition god = RunicGodsDataManager.getGods().get(new ResourceLocation(data.getChosenGodId()));
                                        if (god != null) {
                                            data.setCurrentTier(DivineTier.computeFromFavor(amount, god));
                                        }
                                    }

                                    CapabilityHandler.syncToClient(player);

                                    ctx.getSource().sendSuccess(() -> Component.literal("Set favor to " + amount + " (Tier: " + data.getCurrentTier().name() + ")"), true);
                                    return 1;
                                })))
                .then(Commands.literal("unbind")
                        .executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);

                            String oldGod = data.getChosenGodId();
                            data.reset();

                            CapabilityHandler.syncToClient(player);

                            if (oldGod != null) {
                                ctx.getSource().sendSuccess(() -> Component.literal("Unbound from " + oldGod).withStyle(ChatFormatting.YELLOW), true);
                            } else {
                                ctx.getSource().sendSuccess(() -> Component.literal("Player was already unbound").withStyle(ChatFormatting.GRAY), false);
                            }
                            return 1;
                        }))
                .then(Commands.literal("setstate")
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
                                        ctx.getSource().sendFailure(Component.literal("Invalid state: " + stateStr));
                                        return 0;
                                    }

                                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                                    PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
                                    data.setBlessingState(state);

                                    CapabilityHandler.syncToClient(player);

                                    ctx.getSource().sendSuccess(() -> Component.literal("Set blessing state to " + state.name()), true);
                                    return 1;
                                })))
                .then(Commands.literal("refreshoffering")
                        .executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);

                            data.setLastOfferingEpochMs(System.currentTimeMillis());

                            if (data.getBlessingState() == BlessingState.HALTED) {
                                data.setBlessingState(BlessingState.ACTIVE);
                            }

                            CapabilityHandler.syncToClient(player);

                            ctx.getSource().sendSuccess(() -> Component.literal("Refreshed offering timer").withStyle(ChatFormatting.GREEN), true);
                            return 1;
                        }))
                // Apostasy commands
                .then(Commands.literal("apostasy")
                        .executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            ApostasyHandler.ApostasyResult result = ApostasyHandler.forceApostasy(player);

                            if (result.success()) {
                                CapabilityHandler.syncToClient(player);
                                ctx.getSource().sendSuccess(() -> Component.literal("Apostasy completed").withStyle(ChatFormatting.RED), true);
                            } else {
                                ctx.getSource().sendFailure(Component.translatable(result.messageKey(), result.messageArgs()));
                            }
                            return result.success() ? 1 : 0;
                        }))
                .then(Commands.literal("clearcurse")
                        .executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);

                            if (!data.hasLatentCurse()) {
                                ctx.getSource().sendSuccess(() -> Component.literal("No active curse to clear").withStyle(ChatFormatting.GRAY), false);
                                return 0;
                            }

                            LatentCurseManager.clearCurse(player);
                            CapabilityHandler.syncToClient(player);

                            ctx.getSource().sendSuccess(() -> Component.literal("Cleared latent curse").withStyle(ChatFormatting.GREEN), true);
                            return 1;
                        }))
                .then(Commands.literal("clearscars")
                        .executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);

                            int scarCount = data.getScarData().getScarCount();
                            if (scarCount == 0) {
                                ctx.getSource().sendSuccess(() -> Component.literal("No scars to clear").withStyle(ChatFormatting.GRAY), false);
                                return 0;
                            }

                            data.getScarData().clear();
                            ScarEffectHandler.recomputeScarEffects(player);
                            CapabilityHandler.syncToClient(player);

                            final int count = scarCount;
                            ctx.getSource().sendSuccess(() -> Component.literal("Cleared " + count + " scars").withStyle(ChatFormatting.GREEN), true);
                            return 1;
                        }))
                .then(Commands.literal("scarstatus")
                        .executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
                            ScarData scars = data.getScarData();

                            ctx.getSource().sendSuccess(() -> Component.literal("=== Scar Status ===").withStyle(ChatFormatting.DARK_RED), false);
                            ctx.getSource().sendSuccess(() -> Component.literal("Apostasy Count: " + scars.getScarCount()), false);

                            if (scars.getScarCount() > 0) {
                                ctx.getSource().sendSuccess(() -> Component.literal("Cumulative Penalties:").withStyle(ChatFormatting.YELLOW), false);
                                ctx.getSource().sendSuccess(() -> Component.literal("  Health: -" + String.format("%.1f%%", scars.getTotalHealthReduction() * 100)), false);
                                ctx.getSource().sendSuccess(() -> Component.literal("  XP Gain: -" + String.format("%.1f%%", scars.getTotalXpPenalty() * 100)), false);
                                ctx.getSource().sendSuccess(() -> Component.literal("  Death Penalty: +" + String.format("%.1f%%", scars.getTotalDeathPenalty() * 100)), false);
                                ctx.getSource().sendSuccess(() -> Component.literal("  Luck: -" + String.format("%.1f%%", scars.getTotalLuckReduction() * 100)), false);
                                ctx.getSource().sendSuccess(() -> Component.literal("  Durability Loss: +" + String.format("%.1f%%", scars.getTotalDurabilityPenalty() * 100)), false);
                            }

                            if (data.hasLatentCurse()) {
                                long remainingHours = LatentCurseManager.getRemainingCurseHours(player);
                                ctx.getSource().sendSuccess(() -> Component.literal("Curse remaining: " + remainingHours + " hours").withStyle(ChatFormatting.DARK_PURPLE), false);
                            }

                            return 1;
                        }))
                .then(Commands.literal("fullreset")
                        .executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);

                            data.fullReset();
                            ScarEffectHandler.recomputeScarEffects(player);
                            CapabilityHandler.syncToClient(player);

                            ctx.getSource().sendSuccess(() -> Component.literal("Full reset complete (including scars)").withStyle(ChatFormatting.GOLD), true);
                            return 1;
                        }))
                // Boss commands
                .then(Commands.literal("boss")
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
                                                    ctx.getSource().sendFailure(Component.literal("Unknown god: " + godIdStr + ". Available: " + keys));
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
                                                    ctx.getSource().sendFailure(Component.literal("Failed to create boss entity — EntityType.create returned null."));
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
                                                    ctx.getSource().sendSuccess(() -> Component.literal("Spawned " + god.displayName() + " boss at your location.")
                                                            .withStyle(ChatFormatting.GREEN), true);
                                                    return 1;
                                                } else {
                                                    ctx.getSource().sendFailure(Component.literal("addFreshEntity returned false — boss may have been rejected by the world."));
                                                    return 0;
                                                }
                                            } catch (Exception e) {
                                                RunicGodsMod.LOGGER.error("[RunicGods] Exception in boss spawn command for '{}'", godIdStr, e);
                                                ctx.getSource().sendFailure(Component.literal("Error spawning boss: " + e.getMessage()));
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

                                                ServerLevel level = ctx.getSource().getLevel();
                                                GodWorldState state = GodWorldState.get(level.getServer());
                                                var optRecord = state.getTower(resolvedId);

                                                if (optRecord.isEmpty() || !optRecord.get().bossAlive()) {
                                                    ctx.getSource().sendFailure(Component.literal(displayName + " boss is not currently alive (or not yet assigned to a tower)."));
                                                    return 0;
                                                }

                                                TowerAssignment record = optRecord.get();
                                                if (record.bossEntityUUID() != null) {
                                                    var entity = level.getEntity(record.bossEntityUUID());
                                                    if (entity instanceof GodBossEntity bossEntity) {
                                                        bossEntity.kill();
                                                    }
                                                }
                                                state.markBossAlive(resolvedId, false);

                                                ctx.getSource().sendSuccess(() -> Component.literal("Killed " + displayName + " boss.").withStyle(ChatFormatting.YELLOW), true);
                                                return 1;
                                            } catch (Exception e) {
                                                RunicGodsMod.LOGGER.error("[RunicGods] Error in boss kill command", e);
                                                ctx.getSource().sendFailure(Component.literal("Error: " + e.getMessage()));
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
                                                var optRecord = state.getTower(resolvedId);

                                                if (optRecord.isEmpty()) {
                                                    ctx.getSource().sendFailure(Component.literal("No tower has manifested " + resolvedId +
                                                            " yet. Clear BrassAmber Battletowers to bind gods to towers."));
                                                    return 0;
                                                }

                                                TowerAssignment record = optRecord.get();
                                                BlockPos pos = record.center();
                                                ctx.getSource().sendSuccess(() -> Component.literal(
                                                        resolvedId + " tower at [" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + "] in " + record.dimension()
                                                ).withStyle(ChatFormatting.AQUA), false);
                                                return 1;
                                            } catch (Exception e) {
                                                RunicGodsMod.LOGGER.error("[RunicGods] Error in boss locate command", e);
                                                ctx.getSource().sendFailure(Component.literal("Error: " + e.getMessage()));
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
                                                var optRecord = state.getTower(resolvedId);

                                                if (optRecord.isEmpty()) {
                                                    ctx.getSource().sendFailure(Component.literal("No tower assignment found for " + resolvedId + "."));
                                                    return 0;
                                                }

                                                TowerAssignment record = optRecord.get();
                                                long gameTime = ctx.getSource().getLevel().getGameTime();
                                                long respawnIn = record.bossAlive() ? 0 : Math.max(0, record.respawnDueTime() - gameTime);

                                                ctx.getSource().sendSuccess(() -> Component.literal(
                                                        resolvedId + " - Alive: " + (record.bossAlive() ? "Yes" : "No") +
                                                                " | Respawn in: " + respawnIn + " ticks"
                                                ).withStyle(ChatFormatting.GOLD), false);
                                                return 1;
                                            } catch (Exception e) {
                                                RunicGodsMod.LOGGER.error("[RunicGods] Error in boss info command", e);
                                                ctx.getSource().sendFailure(Component.literal("Error: " + e.getMessage()));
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
                                        ServerLevel level = ctx.getSource().getLevel();
                                        GodWorldState state = GodWorldState.get(level.getServer());

                                        int count = 0;
                                        for (TowerAssignment record : state.getAllTowers()) {
                                            if (!record.bossAlive()) {
                                                state.markBossSpawned(record.godId(), null);
                                                count++;
                                            }
                                        }

                                        final int finalCount = count;
                                        if (finalCount == 0) {
                                            ctx.getSource().sendSuccess(() -> Component.literal("No dead bosses to respawn (towers assigned: " +
                                                    state.getAllTowers().size() + ").").withStyle(ChatFormatting.GRAY), false);
                                        } else {
                                            ctx.getSource().sendSuccess(() -> Component.literal("Forced respawn of " + finalCount +
                                                    " bosses. They will appear on the next tick cycle.").withStyle(ChatFormatting.GREEN), true);
                                        }
                                        return count;
                                    } catch (Exception e) {
                                        RunicGodsMod.LOGGER.error("[RunicGods] Error in respawnall command", e);
                                        ctx.getSource().sendFailure(Component.literal("Error: " + e.getMessage()));
                                        return 0;
                                    }
                                })))
                // Force-spawn: bare entity test (no god lookup, just entity creation)
                .then(Commands.literal("testspawn")
                        .executes(ctx -> {
                            try {
                                ServerPlayer player = ctx.getSource().getPlayerOrException();
                                ServerLevel level = player.serverLevel();

                                RunicGodsMod.LOGGER.info("[RunicGods] /runic_gods testspawn — creating bare GodBossEntity...");
                                GodBossEntity boss = ModEntities.GOD_BOSS.get().create(level);
                                if (boss == null) {
                                    RunicGodsMod.LOGGER.error("[RunicGods] testspawn: create() returned null");
                                    ctx.getSource().sendFailure(Component.literal("Entity creation returned null."));
                                    return 0;
                                }

                                boss.moveTo(player.getX() + 2, player.getY(), player.getZ(), 0, 0);
                                // Don't set god ID — just spawn with default attributes
                                boolean added = level.addFreshEntity(boss);
                                RunicGodsMod.LOGGER.info("[RunicGods] testspawn: addFreshEntity={}, id={}, pos={},{},{}",
                                        added, boss.getId(), boss.getX(), boss.getY(), boss.getZ());

                                ctx.getSource().sendSuccess(() -> Component.literal("Spawned bare GodBossEntity (no god). Added=" + added +
                                        " HP=" + boss.getHealth() + "/" + boss.getMaxHealth()).withStyle(ChatFormatting.YELLOW), false);
                                return 1;
                            } catch (Exception e) {
                                RunicGodsMod.LOGGER.error("[RunicGods] testspawn exception", e);
                                ctx.getSource().sendFailure(Component.literal("Exception: " + e.getClass().getSimpleName() + ": " + e.getMessage()));
                                return 0;
                            }
                        }))
                // Re-run load-time validation and replay the diagnostics from the last reload
                .then(Commands.literal("validate")
                        .executes(ctx -> {
                            ctx.getSource().sendSuccess(() -> Component.literal("=== Runic Gods Validation ===")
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
                                ctx.getSource().sendSuccess(() -> Component.literal("No validation issues.")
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
                            ctx.getSource().sendSuccess(() -> Component.literal(
                                    gods.size() + " gods checked, " + errorCount + " errors, "
                                            + (diagnostics.size() - errorCount) + " warnings")
                                    .withStyle(errorCount > 0 ? ChatFormatting.RED : ChatFormatting.YELLOW), false);
                            return errorCount > 0 ? 0 : 1;
                        }))
                // Debug/diagnostics command
                .then(Commands.literal("debug")
                        .executes(ctx -> {
                            ctx.getSource().sendSuccess(() -> Component.literal("=== Runic Gods Debug ===").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);

                            // Gods data
                            var gods = RunicGodsDataManager.getGods();
                            ctx.getSource().sendSuccess(() -> Component.literal("Gods loaded: " + gods.size()).withStyle(
                                    gods.isEmpty() ? ChatFormatting.RED : ChatFormatting.GREEN), false);
                            for (var key : gods.keySet()) {
                                GodDefinition god = gods.get(key);
                                ctx.getSource().sendSuccess(() -> Component.literal("  " + key + " (" + god.displayName() + ") - HP:" +
                                        god.boss().maxHealth() + " ATK:" + god.boss().attackDamage() +
                                        " Weapon:" + god.boss().weaponId()), false);
                            }

                            // Towers
                            GodWorldState state = GodWorldState.get(ctx.getSource().getServer());
                            var towers = state.getAllTowers();
                            ctx.getSource().sendSuccess(() -> Component.literal("Towers assigned: " + towers.size()).withStyle(
                                    towers.isEmpty() ? ChatFormatting.RED : ChatFormatting.GREEN), false);
                            for (TowerAssignment r : towers) {
                                BlockPos p = r.center();
                                ctx.getSource().sendSuccess(() -> Component.literal("  " + r.godId() + " at " +
                                        p.getX() + "," + p.getY() + "," + p.getZ() +
                                        " dim=" + r.dimension() +
                                        " alive=" + r.bossAlive() +
                                        " respawnDue=" + r.respawnDueTime()), false);
                            }

                            // Compat mods
                            ctx.getSource().sendSuccess(() -> Component.literal("--- Mod Compat ---").withStyle(ChatFormatting.AQUA), false);
                            ctx.getSource().sendSuccess(() -> Component.literal("  SimplySwords: " +
                                    com.otectus.runic_gods.compat.ModCompatHandler.SIMPLY_SWORDS_LOADED), false);
                            ctx.getSource().sendSuccess(() -> Component.literal("  Iron's Spells: " +
                                    com.otectus.runic_gods.compat.ModCompatHandler.IRONS_SPELLS_LOADED), false);
                            ctx.getSource().sendSuccess(() -> Component.literal("  GeckoLib: " +
                                    com.otectus.runic_gods.compat.ModCompatHandler.JADE_LOADED + " (Jade)"), false);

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
            source.sendFailure(Component.literal("No live boss for " + resolvedId + "."));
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
            source.sendSuccess(() -> Component.literal(target.getGameProfile().getName()
                    + " has not defeated any god.").withStyle(ChatFormatting.GRAY), false);
            return 0;
        }
        source.sendSuccess(() -> Component.literal("Boss progress for "
                + target.getGameProfile().getName() + ":").withStyle(ChatFormatting.GOLD), false);
        for (var entry : progress.entrySet()) {
            source.sendSuccess(() -> Component.literal("  " + entry.getKey()
                    + " — kills: " + entry.getValue().kills()
                    + ", misses since weapon: " + entry.getValue().missesSinceWeapon()
            ).withStyle(ChatFormatting.GRAY), false);
        }
        return progress.size();
    }

    /** Forgets every boss record this player has, re-arming their first-kill rewards. */
    private static int resetProgress(CommandSourceStack source, ServerPlayer target) {
        GodWorldState state = GodWorldState.get(source.getServer());
        state.clearProgress(target.getUUID());
        source.sendSuccess(() -> Component.literal("Cleared boss progress for "
                + target.getGameProfile().getName()).withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

}
