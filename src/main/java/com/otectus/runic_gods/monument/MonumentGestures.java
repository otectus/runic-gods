package com.otectus.runic_gods.monument;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.apostasy.ApostasyHandler;
import com.otectus.runic_gods.capability.BlessingState;
import com.otectus.runic_gods.capability.CapabilityHandler;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.content.MonumentBlockEntity;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.item.ChallengeTokenItem;
import com.otectus.runic_gods.item.DeitySigilItem;
import com.otectus.runic_gods.monument.MonumentActionResolver.Action;
import com.otectus.runic_gods.monument.MonumentActionResolver.ItemKind;
import com.otectus.runic_gods.monument.MonumentActionResolver.Standing;
import com.otectus.runic_gods.offering.OfferingCatalog;
import com.otectus.runic_gods.offering.OfferingService;
import com.otectus.runic_gods.prayer.PrayerManager;
import com.otectus.runic_gods.util.RunicIds;
import com.otectus.runic_gods.worship.WorshipCause;
import com.otectus.runic_gods.worship.WorshipRequest;
import com.otectus.runic_gods.worship.WorshipResult;
import com.otectus.runic_gods.worship.WorshipService;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.UUID;

/**
 * Everything a monument does when used, behind the single classification in
 * {@link MonumentActionResolver}. Classification runs on both sides with the
 * same inputs; only {@link #perform} touches the world, and only on the server.
 */
public final class MonumentGestures {

    private MonumentGestures() {
    }

    // --- Classification (both sides) --------------------------------------

    public static Action classify(Player player, MonumentBlockEntity monument, InteractionHand hand) {
        String godId = monument.getGodId();
        ItemKind main = kindOf(player, player.getMainHandItem(), godId);
        ItemKind off = kindOf(player, player.getOffhandItem(), godId);
        // Praying only chooses between two consuming actions, so the client,
        // which cannot see the session, never needs to know.
        boolean praying = !player.level().isClientSide() && PrayerManager.isPlayerPraying(player.getUUID());
        return MonumentActionResolver.resolve(hand, main, off, player.isShiftKeyDown(), praying,
                standing(player, monument));
    }

    /** What this stack means to a monument of {@code monumentGodId}. */
    public static ItemKind kindOf(Player player, ItemStack stack, @Nullable String monumentGodId) {
        if (stack.isEmpty()) {
            return ItemKind.EMPTY;
        }
        if (stack.getItem() instanceof DeitySigilItem || stack.getItem() instanceof com.otectus.runic_gods.item.GodLocatorItem) {
            ResourceLocation relicGod = relicGod(stack);
            return relicGod != null && relicGod.toString().equals(monumentGodId)
                    ? ItemKind.MATCHING_SIGIL : ItemKind.OTHER_SIGIL;
        }
        if (stack.getItem() instanceof ChallengeTokenItem) {
            ResourceLocation tokenGod = ChallengeTokenItem.getGodId(stack);
            if (tokenGod != null && tokenGod.toString().equals(monumentGodId)) {
                return ItemKind.MATCHING_TOKEN;
            }
            return monumentGodId != null && tokenGod != null
                    && com.otectus.runic_gods.rivalry.RivalryService.mayContest(monumentGodId, tokenGod.toString())
                    ? ItemKind.RIVAL_TOKEN : ItemKind.OTHER_TOKEN;
        }
        if (stack.is(ApostasyHandler.APOSTASY_ITEMS)) {
            return ItemKind.APOSTASY;
        }
        if (monumentGodId != null && OfferingCatalog.matches(player, monumentGodId, stack)) {
            return ItemKind.OFFERABLE;
        }
        if (stack.getItem() instanceof BlockItem) {
            return ItemKind.BLOCK;
        }
        return ItemKind.OTHER;
    }

    /**
     * The god a ritual relic belongs to: a deity sigil's bound god, or the god a
     * locator seeks. Either one focuses that god's rituals, so a player who has
     * never fought the avatar can still perform them.
     */
    @Nullable
    public static ResourceLocation relicGod(ItemStack stack) {
        if (stack.getItem() instanceof DeitySigilItem) {
            return DeitySigilItem.getGodId(stack);
        }
        if (stack.getItem() instanceof com.otectus.runic_gods.item.GodLocatorItem locator) {
            return ResourceLocation.tryParse(locator.getGodId());
        }
        return null;
    }

    /** The player's relationship to this monument, from what this side can see. */
    public static Standing standing(Player player, MonumentBlockEntity monument) {
        String godId = monument.getGodId();
        if (godId == null || godId.isEmpty()) {
            return Standing.UNCONSECRATED;
        }
        if (!permits(player, monument)) {
            return Standing.NOT_PERMITTED;
        }
        PlayerDivinityData data = PlayerDivinityCapability.get(player).orElse(null);
        if (data == null) {
            return Standing.OTHER_FAITH;
        }
        if (godId.equals(data.getChosenGodId()) && data.getBlessingState() != BlessingState.UNBOUND
                && data.getBlessingState() != BlessingState.UNBOUND_COOLDOWN) {
            return Standing.WORSHIPPER;
        }
        if (!player.level().isClientSide() && monument.isOwner(player.getUUID())
                && data.getBlessingState() == BlessingState.UNBOUND && monument.getBindingId() != null
                && !data.isInApostasyTrial()) {
            return Standing.RECONCILABLE;
        }
        return Standing.OTHER_FAITH;
    }

    /**
     * The access policy. Operators always pass so a stuck monument can be
     * inspected; the client cannot see the party list and errs towards admitting,
     * which only ever changes which explanation a hint shows.
     */
    public static boolean permits(Player player, MonumentBlockEntity monument) {
        UUID owner = monument.getOwner();
        if (owner == null || owner.equals(player.getUUID()) || player.hasPermissions(2)) {
            return true;
        }
        return switch (monument.getAccessMode()) {
            case PRIVATE -> false;
            case FAITH -> PlayerDivinityCapability.get(player)
                    .map(data -> monument.getGodId() != null && monument.getGodId().equals(data.getChosenGodId()))
                    .orElse(false);
            case PARTY -> player.level().isClientSide() || monument.getParty().contains(player.getUUID())
                    || com.otectus.runic_gods.compat.FtbTeamsCompat.areSameTeam(monument.getOwner(), player.getUUID());
        };
    }

    /** An owner deliberately (sneaking) breaking their own monument to move it. */
    public static boolean isRelocation(Player player, MonumentBlockEntity monument) {
        return player.isShiftKeyDown() && monument.isOwner(player.getUUID()) && relocationAllowed();
    }

    // --- Execution (server) -----------------------------------------------

    public static void perform(ServerPlayer player, MonumentBlockEntity monument, InteractionHand hand,
                               Action action) {
        ItemStack held = player.getItemInHand(hand);
        PendingConfirmation.MonumentToken token = PendingConfirmation.MonumentToken.of(player.level(), monument);
        switch (action) {
            case PRAY -> PrayerManager.startPrayer(player, monument);
            case CANCEL_PRAYER -> PrayerManager.cancelPrayer(player);
            case OFFER -> {
                // A delivery contract's tithe is handed over before anything is offered.
                if (!com.otectus.runic_gods.devotion.DevotionService.tryDeliver(player, hand)) {
                    OfferingService.quickOffer(player, monument, token, hand);
                }
            }
            case OFFER_BULK -> {
                if (!com.otectus.runic_gods.devotion.DevotionService.tryDeliver(player, hand)) {
                    OfferingService.bulkOffer(player, monument, token, hand);
                }
            }
            case STATUS -> MonumentStatus.open(player, monument);
            case PUBLIC_STATUS -> MonumentStatus.sendPublic(player, monument);
            case RITUAL -> MonumentRituals.gesture(player, monument, token);
            case RITUAL_SELECT -> MonumentRituals.select(player, monument);
            case CHALLENGE -> com.otectus.runic_gods.arena.ChallengeRite.gesture(player, monument, token, held);
            case FAITH_CHANGE -> com.otectus.runic_gods.apostasy.FaithChangeGesture.gesture(player, monument, token, held);
            case RECONCILE -> reconcile(player, monument, token);
            case CHALLENGE_NEEDS_SNEAK -> hint(player, "runic_gods.monument.hint.sneak_challenge");
            case FAITH_CHANGE_NEEDS_SNEAK -> hint(player, "runic_gods.monument.hint.sneak_faith");
            case WRONG_SIGIL -> refuse(player, Component.translatable("runic_gods.monument.wrong_sigil",
                    godName(relicGod(held)), godName(monument.getGodId())));
            case WRONG_TOKEN -> refuse(player, Component.translatable("runic_gods.monument.wrong_token",
                    godName(ChallengeTokenItem.getGodId(held)), godName(monument.getGodId())));
            case UNKNOWN_ITEM -> refuse(player, Component.translatable("runic_gods.monument.gesture_unknown"));
            case NOT_PERMITTED -> refuse(player, Component.translatable("runic_gods.monument.not_permitted",
                    monument.getOwnerName().isEmpty() ? "?" : monument.getOwnerName(),
                    Component.translatable("runic_gods.monument.access." + monument.getAccessMode().key())));
            case WRONG_GOD -> refuse(player, wrongGod(player, monument));
            case UNCONSECRATED -> refuse(player, Component.translatable("runic_gods.monument.unconsecrated"));
            case PASS, DEFER -> {
            }
        }
    }

    /**
     * The owner of a monument whose binding was lost - an interrupted save or an
     * operator unbind - may take it up again without spending a new rune. The
     * monument already is the rune's work.
     */
    private static void reconcile(ServerPlayer player, MonumentBlockEntity monument,
                                  PendingConfirmation.MonumentToken token) {
        GodDefinition god = resolveGod(monument.getGodId());
        if (god == null) {
            refuse(player, Component.translatable("runic_gods.monument.reconcile.missing", monument.getGodId()));
            return;
        }
        if (!PendingConfirmation.confirm(player, token, PendingConfirmation.Action.RECONCILE, god.id().toString())) {
            player.sendSystemMessage(Component.translatable("runic_gods.monument.reconcile.preview",
                    god.displayName()).withStyle(ChatFormatting.GOLD));
            player.sendSystemMessage(Component.translatable("runic_gods.monument.confirm_hint")
                    .withStyle(ChatFormatting.GRAY));
            return;
        }
        WorshipResult result = WorshipService.submit(
                WorshipRequest.bind(player, WorshipCause.BINDING, god.id().toString()));
        if (!result.accepted()) {
            result.rejection().ifPresent(rejection -> refuse(player, rejection.message()));
            return;
        }
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
        data.setHomeMonument(new PlayerDivinityData.HomeMonument(monument.getMonumentId(),
                player.level().dimension().location().toString(), monument.getBlockPos(), monument.getBindingId()));
        CapabilityHandler.syncToClient(player);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                new com.otectus.runic_gods.compat.RunicGodsEvents.PlayerBoundEvent(player, god));
        player.sendSystemMessage(Component.translatable("runic_gods.monument.reconcile.done", god.displayName())
                .withStyle(style -> style.withColor(0xFFD700)));
        RunicGodsMod.LOGGER.info("Player {} reconciled with their monument to {} at {}",
                player.getName().getString(), god.id(), monument.getBlockPos());
    }

    /** A relocated monument tells its owner's home record where it went. */
    public static void onRelocated(ServerLevel level, BlockPos pos, MonumentBlockEntity monument) {
        if (monument.getOwner() == null || level.getServer() == null) {
            return;
        }
        ServerPlayer owner = level.getServer().getPlayerList().getPlayer(monument.getOwner());
        if (owner == null) {
            return;
        }
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(owner);
        PlayerDivinityData.HomeMonument home = data.getHomeMonument();
        if (home != null && home.monumentId().equals(monument.getMonumentId())) {
            data.setHomeMonument(new PlayerDivinityData.HomeMonument(home.monumentId(),
                    level.dimension().location().toString(), pos.immutable(), home.bindingId()));
        }
    }

    private static Component wrongGod(ServerPlayer player, MonumentBlockEntity monument) {
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
        if (data.getChosenGodId() == null) {
            return Component.translatable("runic_gods.monument.wrong_god.unbound", godName(monument.getGodId()));
        }
        return Component.translatable("runic_gods.monument.wrong_god.other",
                godName(monument.getGodId()), godName(data.getChosenGodId()));
    }

    // --- Helpers ----------------------------------------------------------

    static void hint(ServerPlayer player, String key) {
        player.displayClientMessage(Component.translatable(key).withStyle(ChatFormatting.GRAY), true);
    }

    static void refuse(ServerPlayer player, Component message) {
        player.displayClientMessage(message.copy().withStyle(ChatFormatting.RED), true);
    }

    /** A god's display name, or its id when the definition is gone. */
    public static Component godName(@Nullable Object godId) {
        if (godId == null) {
            return Component.literal("?");
        }
        GodDefinition god = resolveGod(godId.toString());
        return Component.literal(god != null ? god.displayName() : godId.toString());
    }

    @Nullable
    public static GodDefinition resolveGod(@Nullable String godId) {
        if (godId == null) {
            return null;
        }
        return RunicIds.tryResolve(godId, RunicGodsMod.MODID)
                .map(id -> RunicGodsDataManager.getGods().get(id))
                .orElse(null);
    }

    public static Component stateName(BlessingState state) {
        return Component.translatable("runic_gods.blessing_state." + state.name().toLowerCase(Locale.ROOT));
    }

    private static boolean relocationAllowed() {
        try {
            return RunicGodsConfig.SERVER.allowOwnerRelocation.get();
        } catch (RuntimeException e) {
            return true;
        }
    }
}
