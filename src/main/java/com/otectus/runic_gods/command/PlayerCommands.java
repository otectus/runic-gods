package com.otectus.runic_gods.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.apostasy.ApostasyHandler;
import com.otectus.runic_gods.apostasy.ApostasyTrialManager;
import com.otectus.runic_gods.apostasy.Atonement;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.content.MonumentBlockEntity;
import com.otectus.runic_gods.data.DisplaySnapshot;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.devotion.DevotionService;
import com.otectus.runic_gods.devotion.ObjectiveSpec;
import com.otectus.runic_gods.monument.RitualDeclaration;
import com.otectus.runic_gods.monument.ritual.RitualService;
import com.otectus.runic_gods.network.ModNetwork;
import com.otectus.runic_gods.prayer.PrayerManager;
import com.otectus.runic_gods.registry.ModItems;
import com.otectus.runic_gods.rivalry.RivalryService;
import com.otectus.runic_gods.status.StatusService;
import com.otectus.runic_gods.status.StatusSnapshot;
import com.otectus.runic_gods.status.Titles;
import com.otectus.runic_gods.worldstate.GodWorldState;
import com.otectus.runic_gods.worldstate.RewardDelivery;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Everything a player may do from chat without operator rights. Each command
 * acts only on the player who runs it and goes through the same services the
 * gestures use, so a command can never reach what a gesture could not.
 */
final class PlayerCommands {

    private PlayerCommands() {
    }

    static final SuggestionProvider<CommandSourceStack> GODS = (ctx, builder) ->
            SharedSuggestionProvider.suggestResource(DisplaySnapshot.current().gods().keySet(), builder);

    private static final SuggestionProvider<CommandSourceStack> RITUALS = (ctx, builder) -> {
        ServerPlayer player = ctx.getSource().getPlayer();
        List<String> types = new ArrayList<>();
        if (player != null) {
            PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
            for (RitualDeclaration ritual : RitualService.unlocked(data, god(data))) {
                types.add(ritual.type());
            }
        }
        return SharedSuggestionProvider.suggest(types, builder);
    };

    private static final SuggestionProvider<CommandSourceStack> OPTION_RITUALS = (ctx, builder) ->
            SharedSuggestionProvider.suggest(List.of("edict", "wild_pact"), builder);

    private static final SuggestionProvider<CommandSourceStack> OPTION_VALUES = (ctx, builder) ->
            SharedSuggestionProvider.suggest(RitualService.optionValues(StringArgumentType.getString(ctx, "ritual")), builder);

    private static final SuggestionProvider<CommandSourceStack> OBJECTIVES = (ctx, builder) -> {
        ServerPlayer player = ctx.getSource().getPlayer();
        List<String> ids = new ArrayList<>();
        if (player != null) {
            PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
            for (ObjectiveSpec spec : DevotionService.activeObjectives(player,
                    DevotionService.definition(DevotionService.godKey(data)))) {
                if (spec.type().contract()) ids.add(spec.id());
            }
        }
        return SharedSuggestionProvider.suggest(ids, builder);
    };

    private static final SuggestionProvider<CommandSourceStack> TITLES = (ctx, builder) -> {
        ServerPlayer player = ctx.getSource().getPlayer();
        return SharedSuggestionProvider.suggest(player == null ? List.of()
                : Titles.earned(PlayerDivinityCapability.getOrCreate(player)), builder);
    };

    static void attach(LiteralArgumentBuilder<CommandSourceStack> root) {
        root.then(Commands.literal("help").executes(PlayerCommands::help))
                .then(Commands.literal("status").executes(ctx -> {
                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                    ModNetwork.sendStatus(player, true);
                    return 1;
                }))
                .then(Commands.literal("gods").executes(PlayerCommands::gods))
                .then(Commands.literal("god")
                        .then(Commands.argument("god", ResourceLocationArgument.id()).suggests(GODS)
                                .executes(ctx -> god(ctx, ResourceLocationArgument.getId(ctx, "god")))))
                .then(Commands.literal("offerings").executes(ctx -> tab(ctx, StatusSnapshot.Tab.WORSHIP))
                        .then(Commands.argument("god", ResourceLocationArgument.id()).suggests(GODS)
                                .executes(ctx -> offerings(ctx, ResourceLocationArgument.getId(ctx, "god")))))
                .then(Commands.literal("prayer")
                        .then(Commands.literal("cancel").executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            if (!PrayerManager.isPlayerPraying(player.getUUID())) {
                                return fail(ctx, "runic_gods.command.prayer.none");
                            }
                            PrayerManager.cancelPrayer(player);
                            return ok(ctx, "runic_gods.command.prayer.cancelled");
                        })))
                .then(Commands.literal("trials")
                        .then(Commands.literal("status").executes(ctx -> tab(ctx, StatusSnapshot.Tab.AFFLICTIONS)))
                        .then(Commands.literal("cancel").executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            ctx.getSource().sendSuccess(() -> ApostasyTrialManager.cancel(player), false);
                            return 1;
                        }))
                        .then(Commands.literal("recover").executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            return ApostasyTrialManager.recover(player, false) ? 1
                                    : fail(ctx, "runic_gods.command.trials.nothing_to_recover");
                        })))
                .then(Commands.literal("rewards")
                        .executes(PlayerCommands::rewards)
                        .then(Commands.literal("claim").executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            int before = pending(player);
                            RewardDelivery.deliver(player);
                            int delivered = before - pending(player);
                            return delivered > 0 ? ok(ctx, "runic_gods.command.rewards.claimed", delivered)
                                    : fail(ctx, before > 0 ? "runic_gods.command.rewards.no_room" : "runic_gods.command.rewards.none");
                        })))
                .then(Commands.literal("codex").executes(ctx -> {
                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                    if (player.getInventory().hasAnyMatching(stack -> stack.is(ModItems.DIVINE_CODEX.get()))) {
                        return fail(ctx, "runic_gods.command.codex.have");
                    }
                    ItemHandlerHelper.giveItemToPlayer(player, new ItemStack(ModItems.DIVINE_CODEX.get()));
                    return ok(ctx, "runic_gods.command.codex.given");
                }))
                .then(Commands.literal("ritual")
                        .then(Commands.literal("select")
                                .then(Commands.argument("ritual", StringArgumentType.word()).suggests(RITUALS)
                                        .executes(ctx -> {
                                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                                            Component result = RitualService.select(player, StringArgumentType.getString(ctx, "ritual"));
                                            ctx.getSource().sendSuccess(() -> result, false);
                                            return 1;
                                        })))
                        .then(Commands.literal("option")
                                .then(Commands.argument("ritual", StringArgumentType.word()).suggests(OPTION_RITUALS)
                                        .then(Commands.argument("value", StringArgumentType.word()).suggests(OPTION_VALUES)
                                                .executes(ctx -> {
                                                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                                                    Component result = RitualService.setOption(player,
                                                            StringArgumentType.getString(ctx, "ritual"),
                                                            StringArgumentType.getString(ctx, "value"));
                                                    ctx.getSource().sendSuccess(() -> result, false);
                                                    return 1;
                                                })))))
                .then(Commands.literal("devotion")
                        .executes(ctx -> tab(ctx, StatusSnapshot.Tab.DEVOTION))
                        .then(Commands.literal("begin")
                                .then(Commands.argument("objective", StringArgumentType.word()).suggests(OBJECTIVES)
                                        .executes(ctx -> {
                                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                                            Component result = DevotionService.begin(player, StringArgumentType.getString(ctx, "objective"));
                                            ctx.getSource().sendSuccess(() -> result, false);
                                            return 1;
                                        })))
                        .then(Commands.literal("abandon").executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            Component result = DevotionService.abandon(player);
                            ctx.getSource().sendSuccess(() -> result, false);
                            return 1;
                        })))
                .then(Commands.literal("vow")
                        .then(Commands.literal("swear").executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            Component result = DevotionService.swear(player);
                            ctx.getSource().sendSuccess(() -> result, false);
                            return 1;
                        }))
                        .then(Commands.literal("renounce").executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            Component result = DevotionService.renounce(player);
                            ctx.getSource().sendSuccess(() -> result, false);
                            return 1;
                        })))
                .then(Commands.literal("title")
                        .executes(PlayerCommands::titles)
                        .then(Commands.literal("clear").executes(ctx -> {
                            Titles.choose(data(ctx), null);
                            return ok(ctx, "runic_gods.command.title.cleared");
                        }))
                        .then(Commands.literal("set")
                                .then(Commands.argument("title", StringArgumentType.greedyString()).suggests(TITLES)
                                        .executes(ctx -> {
                                            String title = StringArgumentType.getString(ctx, "title").trim();
                                            if (!Titles.choose(data(ctx), title)) {
                                                return fail(ctx, "runic_gods.command.title.unearned", title);
                                            }
                                            return ok(ctx, "runic_gods.command.title.set", Titles.name(title));
                                        }))))
                .then(Commands.literal("atone").executes(ctx -> {
                    PlayerDivinityData data = data(ctx);
                    if (!Atonement.hasSomethingToAtone(data)) {
                        return ok(ctx, "runic_gods.command.atone.nothing");
                    }
                    return ok(ctx, "runic_gods.command.atone.progress", data.getScarData().getAtonementProgress(),
                            Atonement.required());
                }))
                .then(Commands.literal("faith")
                        .then(Commands.literal("release").executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            ApostasyHandler.ApostasyResult result = ApostasyHandler.releaseMissingDeity(player, false);
                            return result.success() ? ok(ctx, result.messageKey(), result.messageArgs())
                                    : fail(ctx, result.messageKey(), result.messageArgs());
                        })))
                .then(Commands.literal("monument")
                        .then(Commands.literal("access")
                                .then(Commands.argument("mode", StringArgumentType.word())
                                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                                                List.of("private", "faith", "party"), builder))
                                        .executes(ctx -> access(ctx, StringArgumentType.getString(ctx, "mode")))))
                        .then(Commands.literal("party")
                                .then(Commands.literal("add").then(Commands.argument("player", EntityArgument.player())
                                        .executes(ctx -> party(ctx, EntityArgument.getPlayer(ctx, "player"), true))))
                                .then(Commands.literal("remove").then(Commands.argument("player", EntityArgument.player())
                                        .executes(ctx -> party(ctx, EntityArgument.getPlayer(ctx, "player"), false))))))
                .then(Commands.literal("site")
                        .then(Commands.literal("list").executes(PlayerCommands::listSites))
                        .then(Commands.literal("locate")
                                .executes(ctx -> locateSite(ctx, null))
                                .then(Commands.argument("god", ResourceLocationArgument.id()).suggests(GODS)
                                        .executes(ctx -> locateSite(ctx, ResourceLocationArgument.getId(ctx, "god")))))
                        .then(Commands.literal("register").requires(s -> s.hasPermission(2))
                                .then(Commands.argument("god", ResourceLocationArgument.id()).suggests(GODS)
                                        .then(Commands.argument("kind", StringArgumentType.word())
                                                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(List.of("shrine", "temple", "sanctuary", "custom"), b))
                                                .executes(ctx -> registerSite(ctx, ResourceLocationArgument.getId(ctx, "god"),
                                                        StringArgumentType.getString(ctx, "kind")))))))
                .then(Commands.literal("quest")
                        .executes(PlayerCommands::questStatus)
                        .then(Commands.literal("list").executes(PlayerCommands::questList))
                        .then(Commands.literal("accept")
                                .then(Commands.argument("quest", ResourceLocationArgument.id())
                                        .suggests((ctx, b) -> SharedSuggestionProvider.suggestResource(
                                                RunicGodsDataManager.getQuests().keySet(), b))
                                        .executes(ctx -> {
                                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                                            Component reply = com.otectus.runic_gods.quest.DivineQuestManager.accept(
                                                    player, ResourceLocationArgument.getId(ctx, "quest"));
                                            ctx.getSource().sendSuccess(() -> reply, false);
                                            return 1;
                                        })))
                        .then(Commands.literal("abandon").executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            Component reply = com.otectus.runic_gods.quest.DivineQuestManager.abandon(player);
                            ctx.getSource().sendSuccess(() -> reply, false);
                            return 1;
                        })))
                .then(Commands.literal("order")
                        .executes(ctx -> tab(ctx, StatusSnapshot.Tab.RIVALRY))
                        .then(Commands.literal("list").executes(PlayerCommands::orderList))
                        .then(Commands.literal("join")
                                .then(Commands.argument("order", ResourceLocationArgument.id())
                                        .suggests((ctx, b) -> SharedSuggestionProvider.suggestResource(
                                                RunicGodsDataManager.getOrders().keySet(), b))
                                        .executes(ctx -> {
                                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                                            Component reply = com.otectus.runic_gods.order.OrderService.joinOrder(
                                                    player, ResourceLocationArgument.getId(ctx, "order").toString());
                                            ctx.getSource().sendSuccess(() -> reply, false);
                                            return 1;
                                        })))
                        .then(Commands.literal("insignia").executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            PlayerDivinityData d = PlayerDivinityCapability.getOrCreate(player);
                            String orderId = d.getOrders().activeOrderId();
                            if (orderId == null && d.getChosenGodId() != null) {
                                orderId = com.otectus.runic_gods.order.OrderService.orderIdForGod(d.getChosenGodId());
                            }
                            if (orderId == null || !com.otectus.runic_gods.order.OrderService.grantInsigniaIfEligible(player, orderId)) {
                                return fail(ctx, "runic_gods.order.insignia.ineligible");
                            }
                            return 1;
                        })))
                .then(Commands.literal("attune").executes(ctx -> {
                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                    return com.otectus.runic_gods.item.DivineAttunement.tryAttune(player, player.getMainHandItem()) ? 1 : 0;
                }));
    }

    // --- Bodies -------------------------------------------------------------------------

    private static int help(CommandContext<CommandSourceStack> ctx) {
        for (String key : List.of("status", "gods", "god", "offerings", "prayer", "trials", "rewards", "codex", "ritual",
                "devotion", "vow", "title", "atone", "faith", "monument")) {
            ctx.getSource().sendSuccess(() -> Component.literal("/runic_gods " + key + " - ").withStyle(ChatFormatting.GOLD)
                    .append(Component.translatable("runic_gods.command.help." + key).withStyle(ChatFormatting.GRAY)), false);
        }
        return 1;
    }

    private static int gods(CommandContext<CommandSourceStack> ctx) {
        List<DisplaySnapshot.GodDisplay> gods = new ArrayList<>(DisplaySnapshot.current().gods().values());
        if (gods.isEmpty()) {
            return fail(ctx, "runic_gods.command.gods.none");
        }
        gods.sort(Comparator.comparing(DisplaySnapshot.GodDisplay::displayName));
        for (DisplaySnapshot.GodDisplay god : gods) {
            ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.gods.line", god.displayName(),
                    god.divineDomain(), god.id().toString()), false);
        }
        return gods.size();
    }

    private static int god(CommandContext<CommandSourceStack> ctx, ResourceLocation raw) {
        var resolved = RunicGodsCommands.resolveGod(raw);
        if (resolved == null) {
            return fail(ctx, "runic_gods.command.unknown_god", raw.toString());
        }
        GodDefinition god = resolved.getValue();
        DisplaySnapshot.GodDisplay display = DisplaySnapshot.current().god(god.id());
        var t = god.favor().thresholds();
        ctx.getSource().sendSuccess(() -> Component.literal(god.displayName()).withStyle(ChatFormatting.GOLD), false);
        ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.codex.patron.domain", god.divineDomain(),
                String.join(", ", god.domains())), false);
        ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.codex.patron.tiers", t.initiate(), t.devout(),
                t.exalted(), t.ascendant(), Math.round(god.favor().cap())), false);
        List<String> rivals = RivalryService.rivalsOf(god).stream().map(GodDefinition::displayName).toList();
        if (!rivals.isEmpty()) {
            ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.codex.patron.rivals",
                    String.join(", ", rivals)), false);
        }
        if (display != null) {
            List<String> accepted = new ArrayList<>(display.offerings().acceptItems());
            display.offerings().acceptTags().forEach(tag -> accepted.add("#" + tag));
            ctx.getSource().sendSuccess(() -> accepted.isEmpty()
                    ? Component.translatable("runic_gods.codex.patron.offers_anything")
                    : Component.translatable("runic_gods.codex.patron.offers", String.join(", ", accepted)), false);
        }
        return 1;
    }

    /** What one god accepts, from the public display data. */
    private static int offerings(CommandContext<CommandSourceStack> ctx, ResourceLocation raw) {
        var resolved = RunicGodsCommands.resolveGod(raw);
        DisplaySnapshot.GodDisplay display = resolved == null ? null : DisplaySnapshot.current().god(resolved.getKey());
        if (display == null) {
            return fail(ctx, "runic_gods.command.unknown_god", raw.toString());
        }
        List<String> accepted = new ArrayList<>(display.offerings().acceptItems());
        display.offerings().acceptTags().forEach(tag -> accepted.add("#" + tag));
        ctx.getSource().sendSuccess(() -> Component.literal(display.displayName()).withStyle(ChatFormatting.GOLD), false);
        ctx.getSource().sendSuccess(() -> accepted.isEmpty()
                ? Component.translatable("runic_gods.status.offering.anything")
                : Component.translatable("runic_gods.status.offering.accepts", String.join(", ", accepted)), false);
        for (String evidence : display.offerings().evidence()) {
            ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.status.offering.evidence." + evidence)
                    .withStyle(ChatFormatting.GRAY), false);
        }
        if (display.offerings().mustBeUnused()) {
            ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.status.offering.unused")
                    .withStyle(ChatFormatting.GRAY), false);
        }
        return 1;
    }

    /** One tab of the player's own status, as chat. */
    private static int tab(CommandContext<CommandSourceStack> ctx, StatusSnapshot.Tab tab) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        for (Component line : StatusService.build(player).lines(tab)) {
            ctx.getSource().sendSuccess(() -> line, false);
        }
        return 1;
    }

    private static int rewards(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        var pending = GodWorldState.get(player.getServer()).rewards().pendingFor(player.getUUID());
        if (pending.isEmpty()) {
            return ok(ctx, "runic_gods.command.rewards.none");
        }
        for (var entry : pending) {
            ItemStack stack = entry.stack();
            ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.rewards.line", stack.getHoverName(),
                    Component.translatable("runic_gods.reward.kind." + entry.kind().name().toLowerCase(Locale.ROOT))), false);
        }
        return ok(ctx, "runic_gods.command.rewards.how", pending.size());
    }

    private static int titles(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        PlayerDivinityData data = data(ctx);
        List<String> earned = Titles.earned(data);
        if (earned.isEmpty()) {
            return ok(ctx, "runic_gods.command.title.none");
        }
        for (String title : earned) {
            boolean shown = title.equals(data.getDevotion().title());
            ctx.getSource().sendSuccess(() -> Component.literal(shown ? "> " : "- ").append(Titles.name(title))
                    .append(Component.literal(" (" + title + ")").withStyle(ChatFormatting.GRAY)), false);
        }
        return earned.size();
    }

    private static int access(CommandContext<CommandSourceStack> ctx, String raw) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        MonumentBlockEntity monument = ownMonument(player);
        if (monument == null) {
            return fail(ctx, "runic_gods.command.monument.none");
        }
        MonumentBlockEntity.AccessMode mode;
        try {
            mode = MonumentBlockEntity.AccessMode.valueOf(raw.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return fail(ctx, "runic_gods.command.monument.bad_mode", raw);
        }
        monument.setAccessMode(mode);
        resync(monument);
        return ok(ctx, "runic_gods.command.monument.access", Component.translatable("runic_gods.monument.access." + mode.key()));
    }

    private static int party(CommandContext<CommandSourceStack> ctx, ServerPlayer member, boolean add) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        MonumentBlockEntity monument = ownMonument(player);
        if (monument == null) {
            return fail(ctx, "runic_gods.command.monument.none");
        }
        boolean changed = add ? monument.addPartyMember(member.getUUID()) : monument.removePartyMember(member.getUUID());
        if (!changed) {
            return fail(ctx, add ? "runic_gods.command.monument.party_full" : "runic_gods.command.monument.not_member",
                    member.getName());
        }
        resync(monument);
        return ok(ctx, add ? "runic_gods.command.monument.party_added" : "runic_gods.command.monument.party_removed",
                member.getName());
    }

    /** The monument the player is looking at, if theirs; else their home monument, if loaded. */
    @Nullable
    static MonumentBlockEntity ownMonument(ServerPlayer player) {
        HitResult hit = player.pick(6.0, 1.0f, false);
        if (hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK
                && player.level().getBlockEntity(block.getBlockPos()) instanceof MonumentBlockEntity looked
                && player.getUUID().equals(looked.getOwner())) {
            return looked;
        }
        PlayerDivinityData.HomeMonument home = PlayerDivinityCapability.getOrCreate(player).getHomeMonument();
        if (home == null || player.getServer() == null) return null;
        ResourceLocation dimension = ResourceLocation.tryParse(home.dimension());
        ServerLevel level = dimension == null ? null
                : player.getServer().getLevel(ResourceKey.create(Registries.DIMENSION, dimension));
        BlockPos pos = home.pos();
        if (level == null || !level.isLoaded(pos)) return null;
        return level.getBlockEntity(pos) instanceof MonumentBlockEntity monument && player.getUUID().equals(monument.getOwner())
                ? monument : null;
    }

    private static void resync(MonumentBlockEntity monument) {
        monument.setChanged();
        if (monument.getLevel() != null) {
            monument.getLevel().sendBlockUpdated(monument.getBlockPos(), monument.getBlockState(), monument.getBlockState(), 3);
        }
    }

    private static int listSites(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        var sites = GodWorldState.get(player.getServer()).sacredSites().all();
        if (sites.isEmpty()) {
            return ok(ctx, "runic_gods.command.site.none");
        }
        int shown = 0;
        for (var site : sites) {
            if (shown++ >= 16) break;
            ctx.getSource().sendSuccess(() -> Component.translatable("runic_gods.command.site.line",
                    Component.translatable("runic_gods.site.kind." + site.kind().key()),
                    com.otectus.runic_gods.monument.MonumentGestures.godName(site.godId()),
                    site.center().toShortString(), site.dimension()).withStyle(ChatFormatting.GOLD), false);
        }
        return shown;
    }

    private static int locateSite(CommandContext<CommandSourceStack> ctx, @Nullable ResourceLocation rawGod) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        String godId = null;
        if (rawGod != null) {
            var resolved = RunicGodsCommands.resolveGod(rawGod);
            if (resolved == null) return fail(ctx, "runic_gods.command.unknown_god", rawGod.toString());
            godId = resolved.getKey().toString();
        }
        var found = com.otectus.runic_gods.site.SacredSiteService.locateNearestSite(
                player.serverLevel(), player.blockPosition(), godId, null, true);
        if (found.isEmpty()) {
            return fail(ctx, "runic_gods.item.pilgrim_lantern.none");
        }
        var site = found.get();
        int dist = (int) Math.sqrt(site.center().distSqr(player.blockPosition()));
        return ok(ctx, "runic_gods.command.site.located",
                Component.translatable("runic_gods.site.kind." + site.kind().key()),
                com.otectus.runic_gods.monument.MonumentGestures.godName(site.godId()),
                dist, site.center().getX(), site.center().getY(), site.center().getZ());
    }

    private static int registerSite(CommandContext<CommandSourceStack> ctx, ResourceLocation rawGod, String kindStr) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        var resolved = RunicGodsCommands.resolveGod(rawGod);
        if (resolved == null) return fail(ctx, "runic_gods.command.unknown_god", rawGod.toString());
        var kind = com.otectus.runic_gods.site.SacredSiteRegistry.SiteKind.parse(kindStr);
        GodWorldState state = GodWorldState.get(player.getServer());
        var reg = state.sacredSites().registerOrGet(null, resolved.getKey().toString(), kind,
                player.level().dimension().location().toString(), player.blockPosition(),
                kind == com.otectus.runic_gods.site.SacredSiteRegistry.SiteKind.TEMPLE ? 18 : 10,
                "", player.getServer().overworld().getGameTime());
        state.setDirty();
        return ok(ctx, "runic_gods.command.site.registered",
                Component.translatable("runic_gods.site.kind." + reg.kind().key()),
                resolved.getValue().displayName(), reg.center().toShortString());
    }

    private static int questStatus(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        PlayerDivinityData d = PlayerDivinityCapability.getOrCreate(player);
        var active = com.otectus.runic_gods.quest.DivineQuestManager.activeDefinition(d);
        if (active == null) {
            return ok(ctx, "runic_gods.quest.none_active");
        }
        int idx = d.getQuests().stageIndex();
        var st = active.stages().get(Math.min(idx, active.stages().size() - 1));
        return ok(ctx, "runic_gods.quest.stage.current", idx + 1, active.stages().size(),
                Component.translatable(st.descriptionKey()), d.getQuests().stageProgress(), st.count());
    }

    private static int questList(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        var avail = com.otectus.runic_gods.quest.DivineQuestManager.availableFor(player, null);
        if (avail.isEmpty()) {
            return ok(ctx, "runic_gods.quest.none_available");
        }
        for (var q : avail) {
            ctx.getSource().sendSuccess(() -> Component.literal("- " + q.id() + ": ").withStyle(ChatFormatting.GOLD)
                    .append(Component.translatable(q.titleKey()).withStyle(ChatFormatting.WHITE)), false);
        }
        return avail.size();
    }

    private static int orderList(CommandContext<CommandSourceStack> ctx) {
        var orders = RunicGodsDataManager.getOrders().values();
        if (orders.isEmpty()) {
            return ok(ctx, "runic_gods.status.orders.none");
        }
        for (var o : orders) {
            ctx.getSource().sendSuccess(() -> Component.literal("- " + o.id() + ": ").withStyle(ChatFormatting.GOLD)
                    .append(Component.translatable(o.nameKey()).withStyle(ChatFormatting.WHITE)), false);
        }
        return orders.size();
    }

    // --- Helpers ------------------------------------------------------------------------

    @Nullable
    private static GodDefinition god(PlayerDivinityData data) {
        String id = data.getChosenGodId();
        return id == null ? null : com.otectus.runic_gods.util.RunicIds.tryResolve(id, RunicGodsMod.MODID)
                .map(key -> RunicGodsDataManager.getGods().get(key)).orElse(null);
    }

    private static PlayerDivinityData data(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        return PlayerDivinityCapability.getOrCreate(ctx.getSource().getPlayerOrException());
    }

    private static int pending(ServerPlayer player) {
        return GodWorldState.get(player.getServer()).rewards().pendingFor(player.getUUID()).size();
    }

    static int ok(CommandContext<CommandSourceStack> ctx, String key, Object... args) {
        ctx.getSource().sendSuccess(() -> Component.translatable(key, args), false);
        return 1;
    }

    static int fail(CommandContext<CommandSourceStack> ctx, String key, Object... args) {
        ctx.getSource().sendFailure(Component.translatable(key, args));
        return 0;
    }
}
